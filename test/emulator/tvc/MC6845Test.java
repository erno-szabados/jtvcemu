package emulator.tvc;

import static org.junit.Assert.assertEquals;

import org.junit.Before;
import org.junit.Test;

public class MC6845Test {

    private MC6845 crtc;

    @Before
    public void setUp() {
        crtc = new MC6845();
        crtc.reset();
    }

    @Test
    public void addressRegisterKeepsLowFiveBits() {
        crtc.writeAddress(0xE5);
        assertEquals(0x05, crtc.readAddress());
    }

    @Test
    public void writeOnlyRegistersReadAsFF() {
        crtc.writeAddress(MC6845.HORIZONTAL_TOTAL_REG);
        crtc.writeReg(0x42);
        assertEquals(0xFF, crtc.readReg());
    }

    @Test
    public void readWriteRegistersReturnWrittenValue() {
        crtc.writeAddress(MC6845.START_ADDRESS_REG1);
        crtc.writeReg(0x12);
        crtc.writeAddress(MC6845.CURSOR_ADDRESS_REG2);
        crtc.writeReg(0xAB);

        crtc.writeAddress(MC6845.START_ADDRESS_REG1);
        assertEquals(0x12, crtc.readReg());
        crtc.writeAddress(MC6845.CURSOR_ADDRESS_REG2);
        assertEquals(0xAB, crtc.readReg());
    }

    @Test
    public void lightPenRegistersAreReadOnly() {
        crtc.writeAddress(MC6845.LIGHT_PEN_REG1);
        crtc.writeReg(0x55);
        assertEquals(0x00, crtc.readReg());
    }

    @Test
    public void resetClearsRegisters() {
        crtc.writeAddress(MC6845.START_ADDRESS_REG1);
        crtc.writeReg(0x34);
        crtc.reset();
        assertEquals(0x00, crtc.readReg());
    }
}
