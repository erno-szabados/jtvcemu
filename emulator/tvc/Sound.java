package emulator.tvc;

import java.util.ArrayList;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;
import javax.sound.sampled.*;

/**
 * Sound HW emulation
 *
 */
public class Sound {

    public static final int[] RATE_OPTIONS = {8000, 11025, 22050, 44100};   // Selectable sampling rates (Hz)
    public static final int[] BUFFER_MS_OPTIONS = {50, 100, 200, 400};      // Selectable audio line buffer lengths (ms)
    public static final int DEFAULT_RATE = 22050;
    public static final int DEFAULT_BUFFER_MS = 200;                        // max. 200 ms delay on the audio playback
    private static final int CPU_CLOCK = 3125000;
    private static final String PREF_MIXER_KEY = "sound_mixer";
    private static final String PREF_RATE_KEY = "sound_rate";
    private static final String PREF_BUFFER_MS_KEY = "sound_buffer_ms";

    private int counter12bit;
    private int counter4bit;
    private int pitch;
    private int amp;
    private int sampler;
    private int sindx;
    private boolean SoundIntEn;
    private boolean SoundEn;
    private boolean intLevelPrev;
    private boolean intPending;
    private SourceDataLine line;
    private boolean lineOpen;
    private byte buffer[];
    private int samplingRate;
    private int bufferMs;
    private String mixerName;                           // null: Java default mixer
    private int audioBuffSize;
    private volatile boolean reopenRequested;
    private final int SAMPLE_BUFF_SIZE = 100;           // ~6.4 ms
    private final int SAMPLE_SIZE = 1;                  // Audio sample size in bytes
    private int nsample;                                // CPU cycles for an audio sample
    public static final boolean AudioPlay = true;

    public void setAmp(int port6) {
        this.amp = port6 & 0x03c;
    }

    public void setPitchHigh(int port5) {
        this.pitch = (pitch & 0x0ff) | ((port5 & 0x0f) << 8);
        this.SoundEn = (boolean)((port5 & 0x10) != 0);
        this.SoundIntEn = (boolean)((port5 & 0x20) != 0);
    }

    public void setPitchLow(int port4) {
        this.pitch = (pitch & 0xf00) | (port4 & 0xff);
    }

    public Sound() {
        SoundIntEn = false;
        SoundEn = true;
        sampler = 0;
        sindx  = 0;
        buffer = new byte[SAMPLE_BUFF_SIZE];
        loadSettings();
    }

    private void loadSettings() {
        Preferences prefs = Preferences.userRoot();
        int rate = prefs.getInt(PREF_RATE_KEY, DEFAULT_RATE);
        samplingRate = contains(RATE_OPTIONS, rate) ? rate : DEFAULT_RATE;
        int ms = prefs.getInt(PREF_BUFFER_MS_KEY, DEFAULT_BUFFER_MS);
        bufferMs = contains(BUFFER_MS_OPTIONS, ms) ? ms : DEFAULT_BUFFER_MS;
        mixerName = prefs.get(PREF_MIXER_KEY, null);
        String mixerProp = System.getProperty("tvc.audio.mixer");
        if (mixerProp != null) {
            mixerName = mixerProp;
        }
        updateDerived();
    }

    private void saveSettings() {
        Preferences prefs = Preferences.userRoot();
        if (mixerName != null) {
            prefs.put(PREF_MIXER_KEY, mixerName);
        } else {
            prefs.remove(PREF_MIXER_KEY);
        }
        prefs.putInt(PREF_RATE_KEY, samplingRate);
        prefs.putInt(PREF_BUFFER_MS_KEY, bufferMs);
        try {
            prefs.flush();
        } catch (BackingStoreException e) {
            System.out.println("Can not save sound settings.");
        }
    }

    private void updateDerived() {
        nsample = (CPU_CLOCK + samplingRate - 1) / samplingRate;
        audioBuffSize = samplingRate * bufferMs / 1000;   // 8 bit mono: one byte per frame
    }

    private static boolean contains(int[] values, int value) {
        for (int v : values) {
            if (v == value) {
                return true;
            }
        }
        return false;
    }

    /**
     * Stores new audio output settings. They are saved to the user preferences and
     * applied by the emulator thread, which reopens the audio line.
     * A null mixer name selects the Java default mixer.
     */
    public void applySettings(String mixer, int rate, int bufMs) {
        this.mixerName = mixer;
        this.samplingRate = rate;
        this.bufferMs = bufMs;
        saveSettings();
        reopenRequested = true;
    }

    public String getMixerName() {
        return mixerName;
    }

    public int getSamplingRate() {
        return samplingRate;
    }

    public int getBufferMs() {
        return bufferMs;
    }

    /**
     * Returns the names of the mixers that can play the emulator's 8 bit mono audio.
     */
    public static List<String> listOutputMixers() {
        AudioFormat format = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, AudioSystem.NOT_SPECIFIED,
                                             8, 1, 1, AudioSystem.NOT_SPECIFIED, true);
        DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
        List<String> names = new ArrayList<String>();
        for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
            if (AudioSystem.getMixer(mi).isLineSupported(info)) {
                names.add(mi.getName());
            }
        }
        return names;
    }

    public void Reset() {
        amp = 0;
        pitch = pitch & 0x0FF;
        SoundEn = false;
        SoundIntEn = false;
        intLevelPrev = false;
        intPending = false;
    }

    public void Open() {
        reopenRequested = false;
        updateDerived();
        sampler = 0;
        sindx = 0;
        if (AudioPlay) {
            //Open up audio output, using the selected sampling rate, 8 bit samples, mono, and big
            // endian byte ordering
            AudioFormat format = new AudioFormat(samplingRate, (SAMPLE_SIZE * 8), 1, true, true);
            DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);

            if (!AudioSystem.isLineSupported(info)){
               System.out.println("Line matching " + info + " is not supported.");
            }
            try {
                line = (SourceDataLine) getAudioLine(info);
                line.open(format, audioBuffSize);
                line.start();
                lineOpen = true;
            } catch (Exception e) {
                System.out.println("Can not access audio line.");
                return;
            }

            // Make our buffer size match audio system's buffer
            int buffsize = line.getBufferSize();
            String log = String.format("Audio buffer size: %d", buffsize);
            System.out.println(log);
        }
    }

    /**
     * Returns the output line from the selected mixer, or from the Java
     * default mixer if none is selected.
     */
    private Line getAudioLine(DataLine.Info info) throws LineUnavailableException {
        if (mixerName != null) {
            for (Mixer.Info mi : AudioSystem.getMixerInfo()) {
                if (mi.getName().equals(mixerName)) {
                    Mixer mixer = AudioSystem.getMixer(mi);
                    if (mixer.isLineSupported(info)) {
                        return mixer.getLine(info);
                    }
                }
            }
            System.out.println("Audio mixer not found or unsupported: " + mixerName);
        }
        return AudioSystem.getLine(info);
    }

    public void Close() {
        if (AudioPlay && lineOpen) {
            line.stop();
            line.flush();
            line.close();
            lineOpen = false;
        }
    }

    /** Sound interrupt request, set on a rising edge of the sound signal until cleared. */
    public final boolean isIntPending() {
        return intPending;
    }

    public final void clearIntPending() {
        intPending = false;
    }

    /** Restarts the frequency divider from its initial state (read of port 5Bh/5Fh). */
    public void resetOscillator() {
        counter12bit = pitch;
        counter4bit = 0;
    }

    public final void run(int cycles_320ns) {

        if (reopenRequested) {
            Close();
            Open();
        }

        for (int i = cycles_320ns; i > 0; i--) {
            // increment counter chain
            counter12bit++;
            if (counter12bit >= 4096) {
                counter12bit = pitch;
                if (pitch != 4095) {
                    counter4bit = (counter4bit +1) & 0x0f;
                }
            }
            // sound interrupt: rising edge of the divided sound signal, gated by SoundIntEn
            boolean intLevel = ((counter4bit & 0x08) != 0) && SoundIntEn;
            if (intLevel && !intLevelPrev) {
                intPending = true;
            }
            intLevelPrev = intLevel;
            if (AudioPlay && lineOpen) {
                // Generate wave for playback
                sampler++;
                if (sampler == nsample) {
                    sampler = 0;
                    byte sample = SoundEn ? (((counter4bit & 0x08) != 0)? (byte)amp : 0) : ((byte)amp);
                    buffer[sindx++] = sample;
                    if (sindx == SAMPLE_BUFF_SIZE) {
                        int offs = 0;
                        do {
                            int lineava = line.available();
                            if (lineava > 0) {
                                int len = (lineava > sindx) ? sindx: lineava;
                                sindx  -= len;
                                try {
                                    line.write(buffer, offs, len);
                                    offs += len;
                                } catch (Exception e) {
                                    System.out.println("Can not write audio line.");
                                }
                            } else {
                                try {
                                  Thread.sleep(1);
                                } catch (Exception e) {
                                }
                            }
                        } while (sindx != 0);
                    }
                }
            }
        }
    }
}
