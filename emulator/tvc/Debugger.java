package emulator.tvc;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Breakpoints on Z80 program counter values and on port writes.
 *
 * Configured with system properties, hex values separated by commas:
 *   -Dtvc.break=12a6,0x1234   stop before executing these addresses
 *   -Dtvc.portbreak=06,05     stop after writing these ports
 *   -Dtvc.portbreak=06&3c     stop after a write to port 06 that sets any of the bits in 3c
 *
 * When a breakpoint is hit, the CPU state is written to the log and emulation stops.
 */
public class Debugger {
    private final Set<Integer> pcBreaks = new HashSet<Integer>();
    private final Map<Integer, Integer> portBreaks = new HashMap<Integer, Integer>();
    private final Log log = Log.getInstance();
    private String portHitReason;

    public Debugger() {
        parse(System.getProperty("tvc.break"), pcBreaks);
        parsePorts(System.getProperty("tvc.portbreak"));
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
        return pcBreaks.contains(pc);
    }

    public void onPortWrite(int port, int value) {
        Integer mask = portBreaks.get(port);
        if (portHitReason == null && mask != null && (value & mask) != 0) {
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
        log.write("DEBUGGER STOP: " + reason);
        log.write("PC= 0x" + hex(pc, 4));
        z80.registerTrace();
        StringBuilder bytes = new StringBuilder("Bytes at PC: ");
        for (int i = 0; i < 16; i++) {
            bytes.append(hex(memory.getByte((pc + i) & 0xffff), 2)).append(' ');
        }
        log.write(bytes.toString());
    }

    private static String hex(int value, int digits) {
        String s = Integer.toHexString(value);
        while (s.length() < digits) {
            s = "0" + s;
        }
        return s;
    }
}
