package emulator.tvc;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.logging.Logger;

/**
 * @author Gabor
 *
 * Top-level class for the emulated computer.
 *
 * Singleton.
 *
 * The emulated machine is owned by a single emulator thread. Other threads (the GUI) never touch
 * the machine state directly; they queue work with {@link #post(Runnable)} or
 * {@link #runOnEmulator(EmulatorTask)}, which the emulator thread runs between CPU instructions.
 */
public class TVC implements Runnable {

    /** Work that must run on the emulator thread. */
    public interface EmulatorTask {
        void execute() throws IOException;
    }

    private static final long PAUSE_POLL_MS = 5;
    private static final long NS_PER_T_STATE = 320;             // Z80 clock 3.125 MHz
    private static final long MAX_PACE_LAG_NS = 100000000L;     // restart pacing after falling 100 ms behind
    private Memory memory;
    private Z80 z80;
    private Port port;
    private Screen screen;
    private Keyboard keyboard;
    private FileIO fileIO;
    private static final Logger LOG = Logger.getLogger(TVC.class.getName());
    private volatile File tapeFile;
    private Sound soundhw;
    private Debugger debugger;
    private static TVC instance = null;
    private volatile boolean running;
    private volatile boolean paused;
    private volatile Thread emulatorThread;
    private final ConcurrentLinkedQueue<Runnable> commands = new ConcurrentLinkedQueue<Runnable>();


    public Screen getScreen() {
        return screen;
    }

    public Z80 getZ80() {
        return z80;
    }

    public Port getPort() {
        return port;
    }

    public Memory getMemory() {
        return memory;
    }

    public FileIO getFileIO() {
        return fileIO;
    }

    public Sound getSound() {
        return soundhw;
    }

    public Keyboard getKeyboard() {
        return keyboard;
    }

    /**
     * Inserts a cassette WAV recording into the tape input. The WAV file is parsed on the calling thread;
     * the tape starts when the motor is switched on.
     */
    public void insertTape(File wavFile) throws IOException {
        TapeInput tape = TapeInput.fromWav(Files.readAllBytes(wavFile.toPath()));
        runOnEmulator(() -> {
            port.tape = tape;
            port.startTape();
        });
        tapeFile = wavFile;
    }

    /** Returns the WAV file of the inserted tape, or null when no tape is inserted. */
    public File getTapeFile() {
        return tapeFile;
    }

    public void ejectTape() {
        post(() -> {
            port.stopTape();
            port.tape = null;
        });
        tapeFile = null;
    }

    /** Resumes tape playback from the current position. */
    public void playTape() {
        post(port::playTape);
    }

    public void stopTape() {
        post(port::stopTape);
    }

    /** Moves the tape position by the given number of seconds (negative rewinds). */
    public void skipTape(int seconds) {
        post(() -> port.skipTape(seconds * TapeInput.CPU_HZ));
    }

    /** Starts recording the tape-out signal. Replaces any recording already in progress. */
    public void startTapeRecording() {
        post(() -> port.tapeOut = new TapeOutput(port.cpu.t, port.isMotor1On() || port.isMotor2On()));
    }

    /**
     * Stops the tape-out recording and returns it as a WAV recording, or null when no recording was in progress.
     */
    public byte[] stopTapeRecording() throws IOException {
        TapeOutput[] recorded = new TapeOutput[1];
        runOnEmulator(() -> {
            recorded[0] = port.tapeOut;
            port.tapeOut = null;
        });
        return recorded[0] == null ? null : recorded[0].toWav();
    }

    public void requestColdReset() {
        post(() -> reset(true));
    }

    public void requestWarmReset() {
        post(() -> reset(false));
    }

    /** Starts the emulator thread. It runs until {@link #shutdown()}. */
    public void start() {
        if (emulatorThread != null) {
            return;
        }
        running = true;
        emulatorThread = new Thread(this, "emulator");
        emulatorThread.start();
        screen.transferFocus();
    }

    /** Suspends or resumes CPU execution. Queued commands still run while paused. */
    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    /** Queues a command to run on the emulator thread, between CPU instructions. */
    public void post(Runnable command) {
        commands.add(command);
    }

    /**
     * Runs a task on the emulator thread and waits for it to finish, rethrowing any exception it threw.
     * Use this when the caller needs the outcome, for example to report a failed file load.
     */
    public void runOnEmulator(EmulatorTask task) throws IOException {
        if (emulatorThread == null || Thread.currentThread() == emulatorThread) {
            task.execute();
            return;
        }
        FutureTask<Void> future = new FutureTask<Void>(() -> {
            task.execute();
            return null;
        });
        commands.add(future);
        try {
            future.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for the emulator thread", e);
        } catch (ExecutionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof IOException) {
                throw (IOException) cause;
            }
            if (cause instanceof RuntimeException) {
                throw (RuntimeException) cause;
            }
            throw new IOException(cause);
        }
    }

    public void shutdown() {
        running = false;
        if (emulatorThread != null) {
            try {
                emulatorThread.join();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        LOG.info("Shutting down.");
        Logging.close();
        System.exit(0);
    }

    public TVC(GUI gui) {
        LOG.info("Videoton TV-Computer Emulator started.");
        LOG.info("(C) Hoffer Gabor, 2003");

        keyboard = new Keyboard();
        new Joystick(keyboard).start();
        memory  = new Memory();
        screen  = new Screen(this, memory);
        soundhw = new Sound();
        fileIO  = new FileIO(memory);
        screen.requestFocus();
        KeyboardListener keyblistener = new KeyboardListener(keyboard, gui);
        screen.addKeyListener(keyblistener);
        screen.addFocusListener(keyblistener);
        port = new Port(keyboard, memory, screen, soundhw);
        // port.tracePORT = true;
        debugger = new Debugger();
        port.debugger = debugger;
        z80 = new Z80(memory, port);
        port.cpu = z80;
        z80.traceCPU = 0;
        fileIO.loadRomSet();
    }

    private void reset(boolean cold) {
        // Enable cold or warm reset
        if (cold) {
            // Picks up a machine model change made since the last cold reset.
            fileIO.loadRomSet();
            getMemory().U0.set(0x0b21, 0xFF);
        } else {
            getMemory().U0.set(0x0b21, 0x00);
        }
        // SYS-U1-VID-CART
        this.port.setPort(2, 0);
        screen.Reset();
        soundhw.Reset();
        z80.reset();
    }

    private void runPendingCommands() {
        Runnable command;
        while ((command = commands.poll()) != null) {
            try {
                command.run();
            } catch (RuntimeException e) {
                LOG.info("Emulator command failed: " + e);
            }
        }
    }

    private static void sleepQuietly(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
        }
    }

    public void run() {
        long instCount;
        long m1, paceStartNs;
        long paceStartT;
        long t0;
        double d1, d2;
        Thread.currentThread().setPriority(Thread.MIN_PRIORITY);
        soundhw.Open();
        z80.t = 0;
        instCount = 0;
        paceStartNs = System.nanoTime();
        paceStartT = z80.t;
        m1 = System.currentTimeMillis();
        while (running) {
            runPendingCommands();
            if (paused) {
                sleepQuietly(PAUSE_POLL_MS);
                continue;
            }
            t0 = z80.t;
            if (screen.getCursorInt() == 0 || soundhw.isIntPending()) {
                z80.interrupt();
            }
            if (debugger.isPCBreakpoint(z80.PC.r)) {
                debugger.dump("PC breakpoint", z80, memory);
                paused = true;
                continue;
            }
            // An unknown opcode pauses emulation, as a breakpoint does.
            if (!z80.run()) {
                paused = true;
            }
            if (debugger.hasPortHit()) {
                debugger.dump(debugger.getPortHitReason(), z80, memory);
                paused = true;
            }
            instCount++;
            int mcycles = (int)(z80.t - t0);
            soundhw.run(mcycles);
            screen.run(mcycles);
            // Emulated time advances by T-states, so the emulator runs at the Z80 clock rate
            // whether or not audio is available. Sleep only while ahead of real time.
            long emuNs = (z80.t - paceStartT) * NS_PER_T_STATE;
            long aheadNs = emuNs - (System.nanoTime() - paceStartNs);
            if (aheadNs < -MAX_PACE_LAG_NS) {
                // Behind by too much (after a pause or a slow host): restart the clock instead of bursting.
                paceStartNs = System.nanoTime();
                paceStartT = z80.t;
            } else if (aheadNs >= 1000000L) {
                sleepQuietly(aheadNs / 1000000L);
            }
        }

        m1 = System.currentTimeMillis() - m1;
        LOG.info("Elapsed time: " + Long.toString(m1));
        LOG.info("Executed instuctions: " + Long.toString(instCount));
        LOG.info("T Cycles:" + Long.toString(z80.t));
        d1 = z80.t;
        d2 = (double) m1 / 1000;
        LOG.info("Frequency: " + Double.toString((d1 / d2) / 1000000));
        soundhw.Close();
    }
}
