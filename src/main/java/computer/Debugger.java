package computer;

import java.io.PrintStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * An interactive, scriptable debugger for a Tiny Computer program.
 *
 * <p>Commands are read one line at a time from a supplier, so the same debugger can be
 * driven from a terminal or from a piped command script. Execution stops at the start,
 * after single-stepping, at breakpoints, on runtime errors, and at HLT. Program output
 * produced by OUT and PRINT is flushed as each execution segment finishes.</p>
 */
public final class Debugger {
    private static final int DEFAULT_LIST_RADIUS = 5;
    private static final int MAX_MEMORY_CELLS = 256;
    private static final int MAX_STACK_ENTRIES = 16;

    private final Program program;
    private final Cpu cpu;
    private final Supplier<String> commandSupplier;
    private final PrintStream out;
    private final Set<Integer> breakpoints = new TreeSet<>();
    private final Map<Integer, String> instructionLabelByPc = new HashMap<>();

    private boolean quit;
    private String lastAction;
    private String lastError;
    private int outputSeen;

    public Debugger(Program program, Supplier<String> commandSupplier, PrintStream out) {
        this(program, () -> null, commandSupplier, out);
    }

    public Debugger(
            Program program,
            Supplier<String> programInputSupplier,
            Supplier<String> commandSupplier,
            PrintStream out) {
        this.program = Objects.requireNonNull(program, "program");
        this.commandSupplier = Objects.requireNonNull(commandSupplier, "commandSupplier");
        this.out = Objects.requireNonNull(out, "out");
        this.cpu = new Cpu(program.memorySize(), programInputSupplier);
        this.cpu.loadProgram(program);
        indexInstructionLabels();
    }

    public Cpu cpu() {
        return cpu;
    }

    public boolean isHalted() {
        return cpu.isHalted();
    }

    public Optional<String> lastError() {
        return Optional.ofNullable(lastError);
    }

    public void run() {
        out.println("Tiny Computer debugger");
        out.println("Type 'help' for commands. Use 'continue' to run to a breakpoint or HLT.");
        printStopped("stopped");

        while (!quit) {
            out.print("(debug) ");
            out.flush();
            String rawCommand = safeReadCommand();
            if (rawCommand == null) {
                break;
            }
            String command = rawCommand.trim();
            if (command.isEmpty()) {
                command = lastAction;
                if (command == null || command.isEmpty()) {
                    continue;
                }
            }
            execute(command);
        }
        flushOutput();
        out.flush();
    }

    private void execute(String line) {
        String trimmed = line.trim();
        int split = firstWhitespace(trimmed);
        String command = (split < 0 ? trimmed : trimmed.substring(0, split)).toLowerCase(Locale.ROOT);
        String rest = split < 0 ? "" : trimmed.substring(split).trim();

        switch (command) {
            case "help", "h", "?" -> printHelp();
            case "list", "l" -> printList(rest);
            case "regs", "registers", "state", "r" -> printState();
            case "mem", "memory", "x", "examine" -> printMemory(rest);
            case "stack" -> printStack();
            case "step", "s", "n", "next" -> {
                lastAction = line;
                step(parsePositiveCount(rest, 1, "step count"));
            }
            case "continue", "c", "run" -> {
                lastAction = line;
                continueRun();
            }
            case "break", "b", "bp" -> addBreakpoint(rest);
            case "breakpoints" -> printBreakpoints();
            case "delete", "del", "clear" -> removeBreakpoint(rest);
            case "set" -> setValue(rest);
            case "reset", "restart" -> reset();
            case "quit", "q", "exit" -> {
                quit = true;
                out.println("Debugger session ended after " + cpu.getSteps() + " step(s).");
            }
            default -> out.println("Unknown command '" + command + "'. Type 'help' for commands.");
        }
    }

    private void step(int count) {
        if (cpu.isHalted()) {
            out.println("Program is already halted. Type 'reset' to start again.");
            printState();
            return;
        }
        for (int i = 0; i < count && !cpu.isHalted(); i++) {
            if (!executeOneInstruction()) {
                return;
            }
        }
        if (cpu.isHalted()) {
            printHalted();
        } else {
            printStopped("stepped " + count + (count == 1 ? " instruction" : " instructions"));
        }
    }

    private void continueRun() {
        if (cpu.isHalted()) {
            out.println("Program is already halted. Type 'reset' to start again.");
            printState();
            return;
        }
        // If execution is already paused on a breakpoint, step over it once before
        // honouring that breakpoint again. This makes repeated 'continue' useful in loops.
        boolean skipBreakpointAtCurrentPc = breakpoints.contains(cpu.getProgramCounter());
        while (!cpu.isHalted()) {
            if (!skipBreakpointAtCurrentPc && breakpoints.contains(cpu.getProgramCounter())) {
                printStopped("breakpoint hit");
                return;
            }
            if (!executeOneInstruction()) {
                return;
            }
            skipBreakpointAtCurrentPc = false;
            if (!cpu.isHalted() && breakpoints.contains(cpu.getProgramCounter())) {
                printStopped("breakpoint hit");
                return;
            }
        }
        printHalted();
    }

    private boolean executeOneInstruction() {
        try {
            cpu.step();
            lastError = null;
            flushOutput();
            return true;
        } catch (ComputerException ex) {
            lastError = ex.getMessage();
            flushOutput();
            out.println("Stopped with error: " + ex.getMessage());
            printState();
            return false;
        }
    }

    private void reset() {
        cpu.loadProgram(program);
        outputSeen = 0;
        lastError = null;
        lastAction = null;
        out.println("Program reset.");
        printStopped("stopped");
    }

    private void printHelp() {
        out.println("""
                Debugger commands
                  help                 show this help
                  list [radius]        show instructions around the program counter
                  regs                 show registers, PC, SP, flags and step count
                  mem [address count]  show memory (all non-zero cells, or a range)
                  stack                show the top of the hardware stack
                  step [n]             execute one instruction (or n instructions)
                  continue             run until a breakpoint, HLT, or an error
                  break <target>       set a breakpoint by label, pc, or 'line N'
                  breakpoints          list breakpoints
                  delete [target]      remove one breakpoint, or all with no target
                  set A 42             set a register
                  set mem 200 77       set a memory cell
                  reset                reload the program from the beginning
                  quit                 leave the debugger
                Targets for 'break'/'delete': a label such as 'loop', an instruction
                address such as '4', or a source line such as 'line 12'. Pressing Enter
                on an empty line repeats the last step/continue command.
                """);
    }

    private void addBreakpoint(String rest) {
        if (rest.isBlank()) {
            addBreakpointAt(cpu.getProgramCounter());
            return;
        }
        try {
            addBreakpointAt(resolveTarget(rest));
        } catch (IllegalArgumentException ex) {
            out.println("Could not set breakpoint: " + ex.getMessage());
        }
    }

    private void addBreakpointAt(int pc) {
        boolean added = breakpoints.add(pc);
        out.println(
                (added ? "Breakpoint set" : "Breakpoint already set")
                        + " at pc " + pc
                        + " (line " + program.instructions().get(pc).line() + "): "
                        + program.instructions().get(pc).source()
                        + labelSuffix(pc));
    }

    private void removeBreakpoint(String rest) {
        if (rest.isBlank()) {
            int count = breakpoints.size();
            breakpoints.clear();
            out.println(count == 0 ? "No breakpoints to clear." : "Cleared " + count + " breakpoint(s).");
            return;
        }
        try {
            int pc = resolveTarget(rest);
            out.println(breakpoints.remove(pc)
                    ? "Breakpoint removed at pc " + pc + "."
                    : "No breakpoint at pc " + pc + ".");
        } catch (IllegalArgumentException ex) {
            out.println("Could not remove breakpoint: " + ex.getMessage());
        }
    }

    private void printBreakpoints() {
        if (breakpoints.isEmpty()) {
            out.println("No breakpoints.");
            return;
        }
        out.println("Breakpoints:");
        for (int pc : breakpoints) {
            Instruction instruction = program.instructions().get(pc);
            out.println("  pc " + pc + " (line " + instruction.line() + "): "
                    + instruction.source() + labelSuffix(pc));
        }
    }

    private int resolveTarget(String rest) {
        String target = rest.trim();
        if (target.isEmpty()) {
            throw new IllegalArgumentException("a label, pc, or 'line N' is required");
        }

        String lower = target.toLowerCase(Locale.ROOT);
        if (lower.startsWith("line:") || lower.startsWith("line ")) {
            String number = lower.startsWith("line:") ? target.substring(5).trim() : target.substring(5).trim();
            int line = parseWholeNumber(number, "source line");
            List<Integer> matches = new ArrayList<>();
            for (int i = 0; i < program.instructions().size(); i++) {
                if (program.instructions().get(i).line() == line) {
                    matches.add(i);
                }
            }
            if (matches.isEmpty()) {
                throw new IllegalArgumentException("no instruction on source line " + line);
            }
            return matches.get(0);
        }

        if (looksLikeNumber(target)) {
            int pc = parseWholeNumber(target, "instruction address");
            if (pc < 0 || pc >= program.instructions().size()) {
                throw new IllegalArgumentException("instruction address out of range: " + pc);
            }
            return pc;
        }

        Map<String, Integer> labels = program.instructionLabels().isEmpty()
                ? program.labels()
                : program.instructionLabels();
        Integer exact = labels.get(target);
        if (exact != null && exact >= 0 && exact < program.instructions().size()) {
            return exact;
        }
        for (Map.Entry<String, Integer> entry : labels.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(target)
                    && entry.getValue() >= 0
                    && entry.getValue() < program.instructions().size()) {
                return entry.getValue();
            }
        }
        throw new IllegalArgumentException("unknown instruction label '" + target + "'");
    }

    private void printList(String rest) {
        int radius = rest.isBlank() ? DEFAULT_LIST_RADIUS : parsePositiveCount(rest, DEFAULT_LIST_RADIUS, "list radius");
        if (program.instructions().isEmpty()) {
            out.println("(empty program)");
            return;
        }
        int center = Math.min(cpu.getProgramCounter(), program.instructions().size() - 1);
        int from = Math.max(0, center - radius);
        int to = Math.min(program.instructions().size() - 1, center + radius);
        for (int pc = from; pc <= to; pc++) {
            Instruction instruction = program.instructions().get(pc);
            String marker = pc == cpu.getProgramCounter() && !cpu.isHalted() ? "=>" : "  ";
            String breakpoint = breakpoints.contains(pc) ? "*" : " ";
            out.printf("%s%s %04d line %3d: %s%s%n",
                    marker, breakpoint, pc, instruction.line(), instruction.source(), labelSuffix(pc));
        }
    }

    private void printState() {
        int[] regs = cpu.registersSnapshot();
        out.printf("A=%d B=%d C=%d D=%d PC=%d SP=%d FLAGS[Z=%b N=%b C=%b] steps=%d%n",
                regs[0], regs[1], regs[2], regs[3],
                cpu.getProgramCounter(), cpu.getStackPointer(),
                cpu.isZero(), cpu.isNegative(), cpu.hasCarry(), cpu.getSteps());
    }

    private void printStopped(String reason) {
        flushOutput();
        int pc = cpu.getProgramCounter();
        if (pc >= 0 && pc < program.instructions().size()) {
            Instruction instruction = program.instructions().get(pc);
            out.println(reason + " at pc " + pc + " (line " + instruction.line() + "): "
                    + instruction.source() + labelSuffix(pc));
        } else if (cpu.isHalted()) {
            out.println(reason + ": program halted at pc " + pc);
        } else {
            out.println(reason + " at pc " + pc);
        }
        printState();
    }

    private void printHalted() {
        flushOutput();
        out.println("Halted after " + cpu.getSteps() + " step(s).");
        printState();
    }

    private void printMemory(String rest) {
        int[] memory = cpu.memorySnapshot();
        String[] parts = rest.isBlank() ? new String[0] : rest.trim().split("\\s+");
        try {
            if (parts.length == 0) {
                printNonZeroMemory(memory);
                return;
            }
            int address = parseWholeNumber(parts[0], "memory address");
            int count = parts.length >= 2 ? parseWholeNumber(parts[1], "memory count") : 1;
            if (address < 0 || address >= memory.length) {
                throw new IllegalArgumentException("memory address out of range: " + address);
            }
            if (count <= 0) {
                throw new IllegalArgumentException("memory count must be positive");
            }
            if (count > MAX_MEMORY_CELLS) {
                out.println("(showing first " + MAX_MEMORY_CELLS + " cells)");
                count = MAX_MEMORY_CELLS;
            }
            int end = Math.min(memory.length, address + count);
            for (int i = 0; i < end - address; i++) {
                int cell = address + i;
                out.printf("[%04d] = %d (0x%04X)%n", cell, memory[cell], memory[cell]);
            }
        } catch (IllegalArgumentException ex) {
            out.println("Could not show memory: " + ex.getMessage());
            out.println("Usage: mem [address [count]]");
        }
    }

    private void printNonZeroMemory(int[] memory) {
        int printed = 0;
        for (int address = 0; address < memory.length; address++) {
            if (memory[address] != 0) {
                out.printf("[%04d] = %d (0x%04X)%n", address, memory[address], memory[address]);
                printed++;
                if (printed >= MAX_MEMORY_CELLS) {
                    out.println("(more non-zero cells omitted; use 'mem ADDRESS COUNT')");
                    break;
                }
            }
        }
        if (printed == 0) {
            out.println("(all memory is zero)");
        }
    }

    private void printStack() {
        int[] stack = cpu.stackSnapshot();
        int sp = cpu.getStackPointer();
        if (sp >= stack.length) {
            out.println("Stack is empty (SP=" + sp + ").");
            return;
        }
        out.println("Stack (top first, SP=" + sp + "):");
        int end = Math.min(stack.length, sp + MAX_STACK_ENTRIES);
        for (int index = sp; index < end; index++) {
            String top = index == sp ? " <- top" : "";
            out.printf("  stack[%d] = %d%s%n", index, stack[index], top);
        }
    }

    private void setValue(String rest) {
        String[] parts = rest.isBlank() ? new String[0] : rest.trim().split("\\s+");
        List<String> cleaned = new ArrayList<>();
        for (String part : parts) {
            if (!part.equals("=")) {
                cleaned.add(part);
            }
        }
        try {
            if (cleaned.size() == 2) {
                Register register = parseRegister(cleaned.get(0));
                int value = parseWholeNumber(cleaned.get(1), "register value");
                cpu.setRegister(register, value);
                out.println("Set " + register.name() + " = " + value + ".");
                printState();
                return;
            }
            if (cleaned.size() == 3 && cleaned.get(0).equalsIgnoreCase("mem")) {
                int address = parseWholeNumber(cleaned.get(1), "memory address");
                int value = parseWholeNumber(cleaned.get(2), "memory value");
                cpu.writeMemory(address, value);
                out.println("Set mem[" + address + "] = " + value + ".");
                printState();
                return;
            }
            out.println("Usage: set A 42  |  set mem 200 77");
        } catch (IllegalArgumentException ex) {
            out.println("Could not set value: " + ex.getMessage());
        } catch (ComputerException ex) {
            out.println("Could not set value: " + ex.getMessage());
        }
    }

    private Register parseRegister(String token) {
        try {
            return Register.valueOf(token.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("unknown register '" + token + "' (use A, B, C or D)");
        }
    }

    private int parsePositiveCount(String rest, int fallback, String label) {
        if (rest == null || rest.isBlank()) {
            return fallback;
        }
        try {
            int value = parseWholeNumber(rest.trim().split("\\s+")[0], label);
            if (value <= 0) {
                out.println("Invalid " + label + " '" + rest + "': must be positive; using " + fallback + ".");
                return fallback;
            }
            return value;
        } catch (IllegalArgumentException ex) {
            out.println("Invalid " + label + " '" + rest + "': " + ex.getMessage() + "; using " + fallback + ".");
            return fallback;
        }
    }

    private int parseWholeNumber(String token, String label) {
        try {
            return Integer.decode(token.trim());
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("invalid " + label + ": '" + token + "'");
        }
    }

    private boolean looksLikeNumber(String token) {
        String value = token.trim();
        return value.matches("[+-]?(0[xX][0-9a-fA-F]+|[0-9]+)");
    }

    private void flushOutput() {
        String output = cpu.output();
        if (output.length() > outputSeen) {
            out.print(output.substring(outputSeen));
            out.flush();
        }
        outputSeen = output.length();
    }

    private String safeReadCommand() {
        try {
            return commandSupplier.get();
        } catch (RuntimeException ex) {
            return null;
        }
    }

    private void indexInstructionLabels() {
        Map<String, Integer> labels = program.instructionLabels().isEmpty()
                ? program.labels()
                : program.instructionLabels();
        for (Map.Entry<String, Integer> entry : labels.entrySet()) {
            int pc = entry.getValue();
            if (pc >= 0 && pc < program.instructions().size()) {
                instructionLabelByPc.putIfAbsent(pc, entry.getKey());
            }
        }
    }

    private String labelSuffix(int pc) {
        String label = instructionLabelByPc.get(pc);
        return label == null ? "" : "  ; label: " + label;
    }

    private int firstWhitespace(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }
}
