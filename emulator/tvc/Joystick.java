package emulator.tvc;

import java.awt.event.KeyEvent;
import java.io.DataInputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.util.logging.Logger;

/**
 * Reads joystick #1 from the Linux joystick device and feeds it into the
 * keyboard matrix (row 8). Proof of concept: axis 0 is left/right, axis 1 is
 * up/down, button 0 is fire.
 */
public class Joystick implements Runnable {

    private static final String DEVICE = "/dev/input/js0";
    private static final int EVENT_BUTTON = 0x01;
    private static final int EVENT_AXIS = 0x02;
    private static final int AXIS_THRESHOLD = 16384;

    private static final Logger LOG = Logger.getLogger(Joystick.class.getName());

    private final Keyboard keyboard;
    private boolean left, right, up, down, fire;

    public Joystick(Keyboard keyboard) {
        this.keyboard = keyboard;
    }

    public void start() {
        java.io.File dev = new java.io.File(DEVICE);
        if (!dev.exists()) {
            return;
        }
        Thread t = new Thread(this, "joystick");
        t.setDaemon(true);
        t.start();
    }

    @Override
    public void run() {
        try (DataInputStream in = new DataInputStream(new FileInputStream(DEVICE))) {
            LOG.info("Joystick: reading " + DEVICE);
            byte[] ev = new byte[8];
            while (true) {
                in.readFully(ev);
                int value = (short) ((ev[4] & 0xff) | (ev[5] << 8));
                int type = ev[6] & ~0x80; // strip JS_EVENT_INIT
                int number = ev[7] & 0xff;
                if (type == EVENT_AXIS) {
                    handleAxis(number, value);
                } else if (type == EVENT_BUTTON && number == 0) {
                    fire = value != 0;
                    keyboard.setMatrix(KeyEvent.VK_PAGE_DOWN, fire);
                }
            }
        } catch (IOException e) {
            LOG.info("Joystick: " + e.getMessage());
        } finally {
            releaseAll();
        }
    }

    private void handleAxis(int number, int value) {
        if (number == 0) {
            boolean newLeft = value < -AXIS_THRESHOLD;
            boolean newRight = value > AXIS_THRESHOLD;
            if (newLeft != left) {
                left = newLeft;
                keyboard.setMatrix(KeyEvent.VK_LEFT, left);
            }
            if (newRight != right) {
                right = newRight;
                keyboard.setMatrix(KeyEvent.VK_RIGHT, right);
            }
        } else if (number == 1) {
            boolean newUp = value < -AXIS_THRESHOLD;
            boolean newDown = value > AXIS_THRESHOLD;
            if (newUp != up) {
                up = newUp;
                keyboard.setMatrix(KeyEvent.VK_UP, up);
            }
            if (newDown != down) {
                down = newDown;
                keyboard.setMatrix(KeyEvent.VK_DOWN, down);
            }
        }
    }

    private void releaseAll() {
        if (left) keyboard.setMatrix(KeyEvent.VK_LEFT, left = false);
        if (right) keyboard.setMatrix(KeyEvent.VK_RIGHT, right = false);
        if (up) keyboard.setMatrix(KeyEvent.VK_UP, up = false);
        if (down) keyboard.setMatrix(KeyEvent.VK_DOWN, down = false);
        if (fire) keyboard.setMatrix(KeyEvent.VK_PAGE_DOWN, fire = false);
    }
}
