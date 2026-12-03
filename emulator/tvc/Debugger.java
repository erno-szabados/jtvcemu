package emulator.tvc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Breakpoints on Z80 program counter values and on port writes.
 *
 * Configured with system properties, hex values separated by commas:
 *   -Dtvc.break=12a6,0x1234   stop before executing these addresses
 *   -Dtvc.portbreak=06,05     stop after writing these ports
 *   -Dtvc.breakdelay=10       arm breakpoints only 10 seconds after startup
 *
 * When a breakpoint is hit, the CPU state is written to the log and emulation stops.
 */
public class Debugger {
    private final Set<Integer> pcBreaks = new HashSet<Integer>();
    private final Map<Integer, Integer> portBreaks = new HashMap<Integer, Integer>();
    private static final Logger LOG = Logger.getLogger(Debugger.class.getName());
    private final long armTime;
    private String portHitReason;

    public Debugger() {
        parse(System.getProperty("tvc.break"), pcBreaks);
        parsePorts(System.getProperty("tvc.portbreak"));
        long delayMs = Long.parseLong(System.getProperty("tvc.breakdelay", "0")) * 1000L;
        armTime = System.currentTimeMillis() + delayMs;
    }

    private boolean armed() {
        return System.currentTimeMillis() >= armTime;
    }

    private static void parse(String list, Set<Integer> out) {
        if (list == null) {
            return;
        }
        for (String item : list.split(",")) {
            String value = item.trim();
            if (value.length() > 0) {
                out.add(parseHex(value));
            }
        }
    }

    private void parsePorts(String list) {
        if (list == null) {
            return;
        }
        for (String item : list.split(",")) {
            String value = item.trim();
            if (value.length() == 0) {
                continue;
            }
            int amp = value.indexOf('&');
            if (amp < 0) {
                portBreaks.put(parseHex(value), 0xff);
            } else {
                portBreaks.put(parseHex(value.substring(0, amp)), parseHex(value.substring(amp + 1)));
            }
        }
    }

    private static int parseHex(String value) {
        if (value.startsWith("0x") || value.startsWith("0X")) {
            value = value.substring(2);
        }
        return Integer.parseInt(value, 16);
    }

    public boolean isPCBreakpoint(int pc) {
        return pcBreaks.contains(pc) && armed();
    }

    public void onPortWrite(int port, int value) {
        Integer mask = portBreaks.get(port);
        if (portHitReason == null && mask != null && (value & mask) != 0 && armed()) {
            portHitReason = "port write " + hex(port, 2) + " <== 0x" + hex(value, 2);
        }
    }

    public boolean hasPortHit() {
        return portHitReason != null;
    }

    public String getPortHitReason() {
        return portHitReason;
    }

    public void dump(String reason, Z80 z80, Memory memory) {
        int pc = z80.PC.r;
        LOG.info("DEBUGGER STOP: " + reason);
        LOG.info("PC= 0x" + hex(pc, 4));
        z80.registerTrace();
        StringBuilder bytes = new StringBuilder("Bytes at PC: ");
        for (int i = 0; i < 16; i++) {
            bytes.append(hex(memory.getByte((pc + i) & 0xffff), 2)).append(' ');
        }
        LOG.info(bytes.toString());
        StringBuilder stack = new StringBuilder("Stack at SP: ");
        int sp = z80.SP.r;
        for (int i = 0; i < 24; i++) {
            int addr = (sp + i * 2) & 0xffff;
            int word = memory.getByte(addr) | (memory.getByte((addr + 1) & 0xffff) << 8);
            stack.append(hex(word, 4)).append(' ');
        }
        LOG.info(stack.toString());
    }

    private static String hex(int value, int digits) {
        String s = Integer.toHexString(value);
        while (s.length() < digits) {
            s = "0" + s;
        }
        return s;
    }
}
