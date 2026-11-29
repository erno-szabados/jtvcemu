package emulator.tvc;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class SoundTest {

    private static final int PITCH = 0xFDC;
    private static final int PERIOD = 16 * (4096 - PITCH);

    private static Sound toneWithInterrupt() {
        Sound sound = new Sound();
        sound.setPitchLow(PITCH & 0xFF);
        sound.setPitchHigh((PITCH >> 8) | 0x30);
        return sound;
    }

    /** The tape reader syncs on this interrupt, so it must not fire before a full tone period has passed. */
    @Test
    public void interruptComesOneTonePeriodAfterDividerReset() {
        Sound sound = toneWithInterrupt();
        sound.resetOscillator();

        sound.run(PERIOD - 1);
        assertFalse(sound.isIntPending());

        sound.run(1);
        assertTrue(sound.isIntPending());
    }

    @Test
    public void interruptRepeatsEveryTonePeriod() {
        Sound sound = toneWithInterrupt();
        sound.resetOscillator();
        sound.run(PERIOD);
        sound.clearIntPending();

        sound.run(PERIOD - 1);
        assertFalse(sound.isIntPending());

        sound.run(1);
        assertTrue(sound.isIntPending());
    }

    @Test
    public void noInterruptWhileDisabled() {
        Sound sound = new Sound();
        sound.setPitchLow(PITCH & 0xFF);
        sound.setPitchHigh(PITCH >> 8);
        sound.resetOscillator();

        sound.run(3 * PERIOD);
        assertFalse(sound.isIntPending());
    }
}
