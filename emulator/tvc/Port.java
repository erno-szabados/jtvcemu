package emulator.tvc;

import java.util.logging.Logger;
/*
 * Created on Jul 17, 2003
 */

/**
 * @author gah
 *
 */
public class Port {
    public static final int PORT_MAX = 256;
    public int port_out[], port_in[];
    public static final boolean tracePort = false;
    Memory memory;
    Screen screen;
    Sound  soundctrl;
    Keyboard keyboard;
    public Debugger debugger;
    /** Cassette inserted in the tape deck, or null when none is inserted. */
    public volatile TapeInput tape;
    /** Recording of the tape-out signal, or null when not recording. Only the emulator thread changes it. */
    public volatile TapeOutput tapeOut;
    /** CPU whose T-state counter times the tape signal. */
    public Z80 cpu;
    /** Destination of the characters sent to the printer port. */
    public final Printer printer = new Printer();
    /** Character latched by the last write to port 01h. */
    private int printerData;
    /** Printer strobe (bit 7 of port 06h). Idle high; a low-to-high edge sends printerData. */
    private boolean printerStrobe = true;
    private boolean motor1On;
    private boolean motor2On;
    /** Set by the Play button and cleared by Stop or Eject. Playback runs only while latched and a motor is on. */
    private boolean tapeLatched;
    private static final Logger LOG = Logger.getLogger(Port.class.getName());

    public boolean isMotor1On() {
        return motor1On;
    }

    public boolean isMotor2On() {
        return motor2On;
    }

    private boolean motorOn() {
        return motor1On || motor2On;
    }

    /** Starts tape playback if the Play button is latched and a motor is running. */
    public void startTape() {
        if (tapeLatched && motorOn()) {
            runTape();
        }
    }

    /** Latches Play: playback starts when a motor runs, and stops when the motors stop. */
    public void playTape() {
        tapeLatched = true;
        startTape();
    }

    /** Releases Play and pauses tape playback, keeping the position. */
    public void stopTape() {
        tapeLatched = false;
        pauseTape();
    }

    /** Pauses playback, keeping the position. The Play latch is left alone, so a motor restart resumes it. */
    private void pauseTape() {
        if (tape != null && cpu != null) {
            tape.pause(cpu.t);
        }
    }

    /** Moves the tape position by the given number of T-states, clamped to the tape. */
    public void skipTape(long deltaT) {
        if (tape != null && cpu != null) {
            tape.seek(cpu.t, deltaT);
        }
    }

    private void runTape() {
        if (tape != null && cpu != null) {
            tape.start(cpu.t);
        }
    }

    public Port(Keyboard keyboard, Memory memory, Screen screen, Sound soundctrl) {
        this.keyboard = keyboard;
        this.memory = memory;
        this.screen = screen;
        this.soundctrl = soundctrl;

        port_out = new int[PORT_MAX];
        port_in  = new int[PORT_MAX];
        port_in[0x5a] = 0xff; // peripheral card id 0xff --> all slots empty
        port_in[0x5e] = 0xff; // peripheral card id 0xff --> all slots empty
    }

    /**
     * Write data to specified port.
     *
     * @param num
     * @param p
     */
    public void setPort(int num, int p) {
        if (tracePort) {
            LOG.fine("Port write: " + toHexString(num, 2) + " <== 0x" + toHexString(p, 2));
        }
        if (debugger != null) {
            debugger.onPortWrite(num, p);
        }
        switch (num) {
            case 0x00:
                // Border control
                screen.setBorderRegister(p);
                break;
            case 0x02:
                // Write paging register
                memory.setPages(p);
                break;
            case 0x03:
                // Keyboard row and if card selector
                port_out[num] = p;
                break;
            case 0x04:
                // Sound control
                soundctrl.setPitchLow(p);
                break;
            case 0x05:
                // Sound control
                soundctrl.setPitchHigh(p);
                // Tape motors (bits 6-7): playback runs while either motor is on and resumes from its position
                boolean wasOn = motorOn();
                motor1On = (p & 0x40) != 0;
                motor2On = (p & 0x80) != 0;
                boolean on = motorOn();
                if (on && !wasOn) {
                    startTape();
                } else if (!on && wasOn) {
                    pauseTape();
                }
                if (tapeOut != null && cpu != null && on != wasOn) {
                    tapeOut.setMotor(cpu.t, on);
                }
                break;
            case 0x01:
                // Printer data
                printerData = p & 0xff;
                port_out[num] = p;
                break;
            case 0x06:
                // Write screen mode register
                screen.setModeRegister(p & 0x3);
                // Write sound amplitude
                soundctrl.setAmp(p);
                // Printer strobe: the character is sent on the rising edge of bit 7
                boolean strobe = (p & 0x80) != 0;
                if (strobe && !printerStrobe) {
                    printer.print(printerData);
                }
                printerStrobe = strobe;
                // The other functions are not implemented
                break;
            case 0x07:
                // acknowledge interrupt (cursor and sound sources)
                screen.clearCursorInt();
                soundctrl.clearIntPending();
                break;
            case 0x50:
            case 0x51:
            case 0x52:
            case 0x53:
            case 0x54:
            case 0x55:
            case 0x56:
            case 0x57:
                // tape output: each write flips the output level
                if (tapeOut != null && cpu != null) {
                    tapeOut.toggle(cpu.t);
                }
                break;
            // palette registers (with shadow/undecoded adresses)
            case 0x60:
            case 0x61:
            case 0x62:
            case 0x63:
            case 0x64:
            case 0x65:
            case 0x66:
            case 0x67:
            case 0x68:
            case 0x69:
            case 0x6A:
            case 0x6B:
            case 0x6C:
            case 0x6D:
            case 0x6E:
            case 0x6F:
                // write value to port
                screen.setPaletteRegister(num & 0x03, p);
                break;
            case 0x70:
            case 0x72:
            case 0x74:
            case 0x76:
            case 0x78:
            case 0x7A:
            case 0x7C:
            case 0x7E:
                screen.getMc6845().writeAddress(p);
                break;
            case 0x71:
            case 0x73:
            case 0x75:
            case 0x77:
            case 0x79:
            case 0x7B:
            case 0x7D:
            case 0x7F:
                screen.getMc6845().writeReg(p);
                break;
            default:
                port_out[num] = p;
                break;
        }
    }

    /**
     * Read data from specified port.
     *
     * @param num
     * @return
     */
    public int getPort(int num) {
        int result = 0;

        switch (num) {
            case 0x58:
            case 0x5C:
                // Return the kbd matrix row that the CPU scans.
                result = keyboard.getMatrixAt(port_out[0x03] & 0x0f);
                break;
            case 0x59:
            case 0x5D:
                // Bit 4 is the shared cursor/sound interrupt status (0 = active). The ROM's IT
                // handler tests only this single bit to decide whether to run its combined
                // cursor/sound service routine, so it must reflect either source, not cursor alone.
                boolean cursorOrSoundInt = (screen.getCursorInt() == 0) || soundctrl.isIntPending();
                result = (cursorOrSoundInt ? 0x00 : 0x10) | screen.getColorKillEnable();
                result = result | 0x0f;  // no interface card interrupt
                result = result | 0x80;  // printer ACK: always ready
                if (tape != null && cpu != null && tape.levelAt(cpu.t)) {
                    result |= 0x20;  // tape in
                }
                break;
            case 0x5A:
            case 0x5E:
                // peripheral card id
                result = port_in[0x5A];
                break;
            case 0x5B:
            case 0x5F:
                // reset/reload sound oscillator
                soundctrl.resetOscillator();
                break;
            case 0x70:
            case 0x72:
            case 0x74:
            case 0x76:
            case 0x78:
            case 0x7A:
            case 0x7C:
            case 0x7E:
                result = screen.getMc6845().readAddress();
                break;
            case 0x71:
            case 0x73:
            case 0x75:
            case 0x77:
            case 0x79:
            case 0x7B:
            case 0x7D:
            case 0x7F:
                result = screen.getMc6845().readReg();
                break;
            default:
                result = 0x0FF;
                break;
        }

        if (tracePort) {
            LOG.fine("Port read:  " + toHexString(num, 2) + " ==> 0x" + toHexString(result, 2));
        }

        return result;
    }

    /**
     * Helper to dump hex strings.
     *
     * @param pValue
     * @param pLen
     * @return
     */
    private String toHexString( int pValue, int pLen) {

        String s = "0000000" + Integer.toHexString( pValue);
        return s.substring( s.length()- pLen);
    }
}
