package emulator.tvc;

import java.io.IOException;

/**
 * The tape-in signal: a digitised cassette recording played back in Z80 T-states.
 * The level seen on port 59h bit 5 is the recording level at the current play position.
 */
public class TapeInput {
    /** Z80 clock of the TVC in T-states per second. */
    public static final long CPU_HZ = 3125000L;

    private final int rate;
    private final boolean[] levels;
    private long startT;

    TapeInput(int rate, boolean[] levels) {
        this.rate = rate;
        this.levels = levels;
    }

    /** Parses a WAV recording (8/16-bit PCM) into a tape-in signal, positioned at its start. */
    public static TapeInput fromWav(byte[] wav) throws IOException {
        TapeCodec.Wav parsed = TapeCodec.parseWav(wav);
        return new TapeInput(parsed.rate, TapeCodec.digitize(parsed.samples));
    }

    /** Starts playback at the given CPU T-state; the play position is zero at this time. */
    public void start(long cpuT) {
        startT = cpuT;
    }

    /** Returns the tape-in level at the given CPU T-state. Silence after the end of the recording. */
    public boolean levelAt(long cpuT) {
        long pos = (cpuT - startT) * rate / CPU_HZ;
        if (pos < 0 || pos >= levels.length) {
            return false;
        }
        return levels[(int) pos];
    }
}
