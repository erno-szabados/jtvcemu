package emulator.tvc;

import java.awt.event.KeyEvent;

/**
 * Runs a .cas program without the GUI: boots the ROM, presses Enter past the boot animation,
 * loads the file, types RUN, then reports the emulated clock rate and audio delivery counters.
 *
 * Usage: java -Djava.awt.headless=true -cp build:. emulator.tvc.Headless file.cas [seconds]
 */
public class Headless {

    private static final long BOOT_TIMEOUT_MS = 30000;
    private static final long IDLE_LOOP_STABLE_MS = 1000;   // PC must stay in one 16-byte window this long
    private static final long KEY_HOLD_MS = 150;            // about 468750 T-states at 3.125 MHz
    private static final long KEY_GAP_MS = 150;

    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: Headless <file.cas> [seconds]");
            System.exit(2);
        }
        String casPath = args[0];
        long runSeconds = args.length > 1 ? Long.parseLong(args[1]) : 20;

        Log.getInstance().open();
        TVC tvc = new TVC(null);
        tvc.start();

        waitForIdleLoop(tvc);
        System.out.println("Boot finished, pressing Enter.");
        tapKey(tvc, KeyEvent.VK_ENTER);
        Thread.sleep(1000);

        System.out.println("Loading " + casPath);
        tvc.runOnEmulator(() -> tvc.getFileIO().loadCAS(casPath));
        Thread.sleep(1000);

        System.out.println("Typing RUN.");
        tapKey(tvc, KeyEvent.VK_R);
        tapKey(tvc, KeyEvent.VK_U);
        tapKey(tvc, KeyEvent.VK_N);
        tapKey(tvc, KeyEvent.VK_ENTER);

        long t0 = tvc.getZ80().t;
        long startNs = System.nanoTime();
        Thread.sleep(runSeconds * 1000);
        long tStates = tvc.getZ80().t - t0;
        double seconds = (System.nanoTime() - startNs) / 1e9;

        System.out.printf("Emulated clock: %.3f MHz over %.1f s%n", tStates / seconds / 1e6, seconds);
        System.out.println("Audio: " + tvc.getSound().getAudioStats());
        tvc.shutdown();
    }

    /** Waits until the PC stays in one small window for a while, which means the ROM is idling at the keyboard. */
    private static void waitForIdleLoop(TVC tvc) throws InterruptedException {
        long deadline = System.currentTimeMillis() + BOOT_TIMEOUT_MS;
        int windowBase = -1;
        long stableSince = System.currentTimeMillis();
        while (System.currentTimeMillis() < deadline) {
            int pc = tvc.getZ80().PC.r;
            long now = System.currentTimeMillis();
            if (windowBase < 0 || pc < windowBase || pc >= windowBase + 16) {
                windowBase = pc & 0xFFF0;
                stableSince = now;
            } else if (now - stableSince >= IDLE_LOOP_STABLE_MS) {
                return;
            }
            Thread.sleep(50);
        }
        throw new IllegalStateException("Emulator did not reach the keyboard wait loop within " + BOOT_TIMEOUT_MS + " ms");
    }

    /** Presses and releases one key on the emulator thread. */
    private static void tapKey(TVC tvc, int keyCode) throws InterruptedException {
        tvc.post(() -> tvc.getKeyboard().setMatrix(keyCode, true));
        Thread.sleep(KEY_HOLD_MS);
        tvc.post(() -> tvc.getKeyboard().setMatrix(keyCode, false));
        Thread.sleep(KEY_GAP_MS);
    }
}
