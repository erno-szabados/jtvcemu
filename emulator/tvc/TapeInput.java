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
    /** T-states of playback accumulated before the current run. */
    private long playedT;
    private long startT;
    private boolean running;

    TapeInput(int rate, boolean[] levels) {
        this.rate = rate;
        this.levels = levels;
    }

    /** Parses a WAV recording (8/16-bit PCM) into a tape-in signal. Playback is stopped until started. */
    public static TapeInput fromWav(byte[] wav) throws IOException {
        TapeCodec.Wav parsed = TapeCodec.parseWav(wav);
        return new TapeInput(parsed.rate, TapeCodec.digitize(parsed.samples));
    }

    /** Resumes playback from the current position at the given CPU T-state. */
    public void start(long cpuT) {
        if (running) {
            return;
        }
        startT = cpuT;
        running = true;
    }

    /** Stops playback at the given CPU T-state, keeping the position for a later start. */
    public void pause(long cpuT) {
        if (!running) {
            return;
        }
        playedT += cpuT - startT;
        running = false;
    }

    /** Returns the play position in T-states at the given CPU T-state, counting only time spent running. */
    public long positionT(long cpuT) {
        return running ? playedT + cpuT - startT : playedT;
    }

    /** Returns the tape-in level at the given CPU T-state. Silence while stopped and after the end. */
    public boolean levelAt(long cpuT) {
        if (!running) {
            return false;
        }
        long pos = (playedT + cpuT - startT) * rate / CPU_HZ;
        if (pos < 0 || pos >= levels.length) {
            return false;
        }
        return levels[(int) pos];
    }
}
