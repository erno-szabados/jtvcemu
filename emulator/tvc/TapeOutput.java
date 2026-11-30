package emulator.tvc;

import java.util.Arrays;

/**
 * The tape-out signal: the T-states at which port 50h toggled the output level.
 * The level starts low and every write to port 50h flips it. The recording is rendered as a WAV
 * recording that {@link TapeCodec} can decode.
 */
public class TapeOutput {
    private static final int INITIAL_CAPACITY = 4096;
    private static final int HIGH_LEVEL = 0xE0;
    private static final int LOW_LEVEL = 0x20;

    private final long startT;
    private long[] toggles = new long[INITIAL_CAPACITY];
    private int count;
    private boolean motorRunning;
    private long runStartT;
    private long elapsedT;

    /** Creates a recording at the given CPU T-state. The counter runs only while the motor is on. */
    public TapeOutput(long cpuT, boolean motorOn) {
        this.startT = cpuT;
        this.motorRunning = motorOn;
        this.runStartT = cpuT;
    }

    /** Starts or stops the record counter at the given CPU T-state, following the tape motor. */
    public void setMotor(long cpuT, boolean on) {
        if (on == motorRunning) {
            return;
        }
        if (on) {
            runStartT = cpuT;
        } else {
            elapsedT += cpuT - runStartT;
        }
        motorRunning = on;
    }

    /** Returns the recorded motor-on time in CPU T-states at the given CPU T-state. */
    public long elapsedT(long cpuT) {
        return motorRunning ? elapsedT + cpuT - runStartT : elapsedT;
    }

    /** Records a level change at the given CPU T-state. */
    public void toggle(long cpuT) {
        if (count == toggles.length) {
            toggles = Arrays.copyOf(toggles, toggles.length * 2);
        }
        toggles[count++] = cpuT;
    }

    /**
     * Renders the recorded signal as a mono 8-bit WAV recording at {@link TapeCodec#SAMPLE_RATE}.
     * Rendering starts at the first toggle, so time before the ROM starts writing is not included.
     */
    public byte[] toWav() {
        long origin = count == 0 ? 0 : toggles[0];
        long endT = count == 0 ? 0 : toggles[count - 1] - origin + 1;
        int samples = (int) (endT * TapeCodec.SAMPLE_RATE / TapeInput.CPU_HZ) + 1;
        byte[] pcm = new byte[samples];
        int edge = 0;
        boolean high = false;
        for (int i = 0; i < samples; i++) {
            long t = origin + i * TapeInput.CPU_HZ / TapeCodec.SAMPLE_RATE;
            while (edge < count && toggles[edge] <= t) {
                high = !high;
                edge++;
            }
            pcm[i] = (byte) (high ? HIGH_LEVEL : LOW_LEVEL);
        }
        return TapeCodec.wavFile(pcm);
    }
}
