package emulator.tvc;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.util.HashSet;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Runs a CP/M .COM Z80 instruction exerciser (ZEXDOC or ZEXALL) on the emulated CPU.
 *
 * The exerciser binary is not part of this repository; obtain zexdoc.com from
 * https://github.com/agn453/ZEXALL and pass its path as the argument.
 *
 * Only the CP/M services the exerciser uses are emulated: the warm boot vector
 * at 0x0000 ends the run, and BDOS calls 2 (print char) and 9 (print '$'-terminated
 * string) reached through 0x0005 are handled.
 *
 * An opcode the emulator rejects is counted as a failure and stepped over, so the
 * whole suite still runs and every group gets reported.
 *
 * Usage: java emulator.tvc.Z80Exerciser path/to/zexdoc.com
 * Exit status is 0 when the exerciser completes with no ERROR group and no rejected opcode.
 */
public class Z80Exerciser {

    private static final int LOAD_ADDR = 0x0100;
    private static final int WARM_BOOT_ADDR = 0x0000;
    private static final int BDOS_ENTRY_ADDR = 0x0005;
    private static final int BDOS_PRINT_CHAR = 2;
    private static final int BDOS_PRINT_STRING = 9;

    private final StringBuilder line = new StringBuilder();
    private final PrintStream report = System.out;
    private final PrintStream discard = new PrintStream(new OutputStream() {
        public void write(int b) {
        }
    });
    private final Set<Integer> reportedOpcodes = new HashSet<Integer>();
    private int errorLines = 0;
    private int rejectedOpcodes = 0;

    public static void main(String[] args) throws IOException {
        if (args.length != 1) {
            System.err.println("usage: java emulator.tvc.Z80Exerciser <path to zexdoc.com>");
            System.exit(2);
        }
        Z80Exerciser exerciser = new Z80Exerciser();
        System.exit(exerciser.run(args[0]) ? 0 : 1);
    }

    /**
     * Runs the whole exerciser, stepping over rejected opcodes.
     *
     * @return true if the exerciser ran to the warm boot vector with no ERROR lines
     *         and no rejected opcodes.
     */
    public boolean run(String comFile) throws IOException {
        // Trace output goes through java.util.logging, which would otherwise write to tvc.log.
        // Silence it for the run.
        System.setOut(discard);
        try {
            return execute(comFile);
        } finally {
            System.setOut(report);
        }
    }

    private boolean execute(String comFile) throws IOException {
        Memory memory = new Memory();
        // Trace output goes through java.util.logging; turn the root logger off so the run stays quiet.
        Logger.getLogger("").setLevel(Level.OFF);
        memory.PAGES[0] = memory.U0;
        memory.PAGES[1] = memory.U1;
        memory.PAGES[2] = memory.U2;
        memory.PAGES[3] = memory.U3;

        load(comFile, memory);

        Port port = new Port(new Keyboard(), memory, null, null);
        Z80 cpu = new Z80(memory, port);
        cpu.reset();
        cpu.PC.r = LOAD_ADDR;

        while (cpu.PC.r != WARM_BOOT_ADDR) {
            if (cpu.PC.r == BDOS_ENTRY_ADDR) {
                bdosCall(cpu, memory);
                continue;
            }
            if (!cpu.run()) {
                // Count the rejected opcode as a failure, then step over it so the
                // remaining groups still run and get reported.
                flushLine();
                int pc = cpu.PC.r;
                int op1 = memory.getByte(pc);
                int op2 = memory.getByte(pc + 1);
                rejectedOpcodes++;
                if (reportedOpcodes.add((op1 << 8) | op2)) {
                    report.println(String.format("ILLEGAL OPCODE at 0x%04X: %02X %02X (further occurrences not listed)",
                            pc, op1, op2));
                }
                cpu.PC.r = (pc + instructionLength(memory, pc)) & 0xFFFF;
            }
        }
        flushLine();
        int failures = errorLines + rejectedOpcodes;
        report.println(failures == 0 ? "All groups passed."
                : failures + " failure(s): " + errorLines + " ERROR group(s), "
                + rejectedOpcodes + " rejected opcode(s).");
        return failures == 0;
    }

    /**
     * Length in bytes of the Z80 instruction at addr, including the undocumented
     * IX/IY register forms. Only used to step over an opcode the emulator rejects.
     */
    static int instructionLength(Memory memory, int addr) {
        int op = memory.getByte(addr);
        if (op == 0xCB) {
            return 2;
        }
        if (op == 0xED) {
            return edLength(memory.getByte(addr + 1));
        }
        if (op == 0xDD || op == 0xFD) {
            int next = memory.getByte(addr + 1);
            if (next == 0xDD || next == 0xFD || next == 0xED) {
                // A repeated prefix is ignored, so the length is that of the following instruction.
                return 1 + instructionLength(memory, addr + 1);
            }
            if (next == 0xCB) {
                return 4;
            }
            int len = 1 + baseLength(next);
            boolean usesHL = (next >= 0x40 && next <= 0xBF && next != 0x76 && (next & 7) == 6)
                    || next == 0x34 || next == 0x35 || next == 0x36;
            return usesHL ? len + 1 : len;
        }
        return baseLength(op);
    }

    private static int edLength(int op) {
        switch (op) {
            case 0x43: case 0x4B: case 0x53: case 0x5B:
            case 0x63: case 0x6B: case 0x73: case 0x7B:
                return 4;
            default:
                return 2;
        }
    }

    private static int baseLength(int op) {
        switch (op) {
            case 0x01: case 0x11: case 0x21: case 0x31:
            case 0x22: case 0x2A: case 0x32: case 0x3A:
            case 0xC3: case 0xCD:
                return 3;
            default:
                break;
        }
        if ((op & 0xC7) == 0xC2 || (op & 0xC7) == 0xC4) {
            return 3;   // JP cc,nn and CALL cc,nn
        }
        if ((op & 0xC7) == 0x06 || (op & 0xC7) == 0xC6) {
            return 2;   // LD r,n and ALU A,n
        }
        if (op == 0x10 || op == 0x18 || (op & 0xE7) == 0x20 || op == 0xD3 || op == 0xDB) {
            return 2;   // DJNZ, JR, JR cc, OUT (n),A, IN A,(n)
        }
        return 1;
    }

    private void load(String comFile, Memory memory) throws IOException {
        InputStream in = new FileInputStream(comFile);
        try {
            int addr = LOAD_ADDR;
            int b;
            while ((b = in.read()) != -1) {
                memory.setByte(addr++, b);
            }
        } finally {
            in.close();
        }
    }

    /**
     * Emulates a return from the BDOS entry point after handling the requested service.
     */
    private void bdosCall(Z80 cpu, Memory memory) {
        int function = cpu.C.r;
        if (function == BDOS_PRINT_CHAR) {
            emit((char) cpu.E.r);
        } else if (function == BDOS_PRINT_STRING) {
            int addr = cpu.DE.get();
            int c;
            while ((c = memory.getByte(addr++)) != '$') {
                emit((char) c);
            }
        }
        // Return to the caller: pop the return address pushed by CALL 0005.
        cpu.PC.r = memory.getWord(cpu.SP.r);
        cpu.SP.r = (cpu.SP.r + 2) & 0xFFFF;
    }

    private void emit(char c) {
        if (c == '\n') {
            flushLine();
        } else if (c != '\r') {
            line.append(c);
        }
    }

    private void flushLine() {
        if (line.length() == 0) {
            return;
        }
        String text = line.toString();
        if (text.indexOf("ERROR") >= 0) {
            errorLines++;
        }
        report.println(text);
        line.setLength(0);
    }
}
