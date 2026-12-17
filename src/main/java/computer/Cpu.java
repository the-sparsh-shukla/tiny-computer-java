package computer;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * A tiny Harvard-architecture computer.
 *
 * <p>Instructions live separately from data memory. The machine has four registers, a
 * 256-word hardware stack, comparison flags, character and number output, and token input.</p>
 */
public final class Cpu {
    public static final int DEFAULT_MEMORY_SIZE = 4096;
    public static final int STACK_SIZE = 256;

    private final int[] registers = new int[Register.values().length];
    private final int[] memory;
    private final int[] stack = new int[STACK_SIZE];
    private final Supplier<String> inputSupplier;
    private final StringBuilder output = new StringBuilder();
    private final List<String> trace = new ArrayList<>();

    private List<Instruction> program = List.of();
    private int pc;
    private int stackPointer = STACK_SIZE;
    private int steps;
    private boolean halted;
    private boolean zero;
    private boolean negative;
    private boolean carry;
    private boolean tracing;
    private int maxSteps = 1_000_000;

    public Cpu() {
        this(DEFAULT_MEMORY_SIZE, () -> null);
    }

    public Cpu(Supplier<String> inputSupplier) {
        this(DEFAULT_MEMORY_SIZE, inputSupplier);
    }

    public Cpu(int memorySize, Supplier<String> inputSupplier) {
        if (memorySize <= 0) {
            throw new IllegalArgumentException("memory size must be positive");
        }
        this.memory = new int[memorySize];
        this.inputSupplier = inputSupplier == null ? () -> null : inputSupplier;
    }

    public void loadProgram(Program program) {
        Arrays.fill(registers, 0);
        Arrays.fill(memory, 0);
        Arrays.fill(stack, 0);
        output.setLength(0);
        trace.clear();
        this.program = List.copyOf(program.instructions());
        for (Map.Entry<Integer, Integer> entry : program.memoryImage().entrySet()) {
            writeMemory(entry.getKey(), entry.getValue());
        }
        pc = 0;
        stackPointer = STACK_SIZE;
        steps = 0;
        halted = false;
        zero = false;
        negative = false;
        carry = false;
    }

    public void loadSource(String source) {
        loadProgram(Assembler.parse(source));
    }

    /** Runs the loaded program until HLT or the configured step limit. */
    public void run() {
        while (!halted) {
            step();
        }
    }

    public void run(Program program) {
        loadProgram(program);
        run();
    }

    public void runSource(String source) {
        loadProgram(Assembler.parse(source));
        run();
    }

    /** Executes exactly one instruction. */
    public void step() {
        if (halted) {
            return;
        }
        if (steps >= maxSteps) {
            throw new ComputerException("step limit of " + maxSteps + " exceeded");
        }
        if (pc < 0 || pc >= program.size()) {
            throw new ComputerException("program counter went out of range: " + pc);
        }

        Instruction instruction = program.get(pc);
        int currentPc = pc;
        if (tracing) {
            trace.add(formatState(currentPc, instruction));
        }
        steps++;
        pc++;

        switch (instruction.opcode()) {
            case LOAD -> setRegister(requireRegister(instruction, 1), resolve(instruction.second()));
            case STORE -> {
                int address = operandAddress(instruction.first());
                int value = resolve(instruction.second());
                writeMemory(address, value);
            }
            case ADD -> arithmetic(instruction, registers[requireRegister(instruction, 1).ordinal()] + resolve(instruction.second()));
            case SUB -> arithmetic(instruction, registers[requireRegister(instruction, 1).ordinal()] - resolve(instruction.second()));
            case MUL -> arithmetic(instruction, registers[requireRegister(instruction, 1).ordinal()] * resolve(instruction.second()));
            case DIV -> {
                int divisor = resolve(instruction.second());
                if (divisor == 0) {
                    throw failure(instruction, "division by zero");
                }
                int register = requireRegister(instruction, 1).ordinal();
                arithmetic(instruction, registers[register] / divisor);
            }
            case MOD -> {
                int divisor = resolve(instruction.second());
                if (divisor == 0) {
                    throw failure(instruction, "modulo by zero");
                }
                int register = requireRegister(instruction, 1).ordinal();
                arithmetic(instruction, registers[register] % divisor);
            }
            case AND -> arithmetic(instruction, registers[requireRegister(instruction, 1).ordinal()] & resolve(instruction.second()));
            case OR -> arithmetic(instruction, registers[requireRegister(instruction, 1).ordinal()] | resolve(instruction.second()));
            case XOR -> arithmetic(instruction, registers[requireRegister(instruction, 1).ordinal()] ^ resolve(instruction.second()));
            case INC -> {
                Register register = requireRegister(instruction, 1);
                arithmetic(instruction, getRegister(register) + 1);
            }
            case DEC -> {
                Register register = requireRegister(instruction, 1);
                arithmetic(instruction, getRegister(register) - 1);
            }
            case CMP -> {
                int left = resolve(instruction.first());
                int right = resolve(instruction.second());
                zero = left == right;
                negative = left < right;
                carry = left < right;
            }
            case JMP -> pc = instruction.jumpTarget();
            case JZ -> {
                if (zero) {
                    pc = instruction.jumpTarget();
                }
            }
            case JNZ -> {
                if (!zero) {
                    pc = instruction.jumpTarget();
                }
            }
            case JLT -> {
                if (negative) {
                    pc = instruction.jumpTarget();
                }
            }
            case JLE -> {
                if (negative || zero) {
                    pc = instruction.jumpTarget();
                }
            }
            case JGT -> {
                if (!negative && !zero) {
                    pc = instruction.jumpTarget();
                }
            }
            case JGE -> {
                if (!negative) {
                    pc = instruction.jumpTarget();
                }
            }
            case PUSH -> push(resolve(instruction.first()), instruction);
            case POP -> setRegister(requireRegister(instruction, 1), pop(instruction));
            case CALL -> {
                push(pc, instruction);
                pc = instruction.jumpTarget();
            }
            case RET -> pc = pop(instruction);
            case OUT -> output.append((char) resolve(instruction.first()));
            case PRINT -> output.append(resolve(instruction.first())).append('\n');
            case IN -> {
                Register register = requireRegister(instruction, 1);
                String token = inputSupplier.get();
                if (token == null) {
                    throw failure(instruction, "input exhausted");
                }
                try {
                    setRegister(register, Integer.decode(token.trim()));
                } catch (NumberFormatException ex) {
                    throw failure(instruction, "invalid integer input: " + token);
                }
            }
            case NOP -> {
                // Deliberately do nothing.
            }
            case HLT -> halted = true;
        }
    }

    public int getRegister(Register register) {
        return registers[register.ordinal()];
    }

    public void setRegister(Register register, int value) {
        registers[register.ordinal()] = value;
    }

    public int readMemory(int address) {
        checkAddress(address);
        return memory[address];
    }

    public void writeMemory(int address, int value) {
        checkAddress(address);
        memory[address] = value;
    }

    public int[] registersSnapshot() {
        return registers.clone();
    }

    public int[] memorySnapshot() {
        return memory.clone();
    }

    public int[] stackSnapshot() {
        return stack.clone();
    }

    public String output() {
        return output.toString();
    }

    public List<String> trace() {
        return Collections.unmodifiableList(trace);
    }

    public void setTracing(boolean tracing) {
        this.tracing = tracing;
    }

    public boolean isTracing() {
        return tracing;
    }

    public void setMaxSteps(int maxSteps) {
        if (maxSteps <= 0) {
            throw new IllegalArgumentException("max steps must be positive");
        }
        this.maxSteps = maxSteps;
    }

    public int getMaxSteps() {
        return maxSteps;
    }

    public int getProgramCounter() {
        return pc;
    }

    public int getStackPointer() {
        return stackPointer;
    }

    public int getSteps() {
        return steps;
    }

    public boolean isHalted() {
        return halted;
    }

    public boolean isZero() {
        return zero;
    }

    public boolean isNegative() {
        return negative;
    }

    public boolean hasCarry() {
        return carry;
    }

    int resolve(Operand operand) {
        if (operand == null) {
            throw new ComputerException("missing operand");
        }
        return operand.resolve(this);
    }

    private int resolve(Operand operand, Instruction instruction) {
        try {
            return resolve(operand);
        } catch (ComputerException ex) {
            throw failure(instruction, ex.getMessage());
        }
    }

    private int operandAddress(Operand operand) {
        if (operand == null) {
            throw new ComputerException("missing memory operand");
        }
        return switch (operand.kind()) {
            case MEMORY -> operand.value();
            case INDIRECT -> getRegister(operand.register());
            default -> throw new ComputerException("operand is not a memory address: " + operand);
        };
    }

    private void arithmetic(Instruction instruction, int result) {
        Register register = requireRegister(instruction, 1);
        setRegister(register, result);
        zero = result == 0;
        negative = result < 0;
        carry = false;
    }

    private void push(int value, Instruction instruction) {
        if (stackPointer == 0) {
            throw failure(instruction, "stack overflow");
        }
        stack[--stackPointer] = value;
    }

    private int pop(Instruction instruction) {
        if (stackPointer >= STACK_SIZE) {
            throw failure(instruction, "stack underflow");
        }
        return stack[stackPointer++];
    }

    private Register requireRegister(Instruction instruction, int operandNumber) {
        Operand operand = operandNumber == 1 ? instruction.first() : instruction.second();
        if (operand == null || operand.kind() != Operand.Kind.REGISTER) {
            throw failure(instruction, "operand " + operandNumber + " must be a register");
        }
        return operand.register();
    }

    private void checkAddress(int address) {
        if (address < 0 || address >= memory.length) {
            throw new ComputerException("memory address out of range: " + address);
        }
    }

    private ComputerException failure(Instruction instruction, String message) {
        return new ComputerException(message + " (line " + instruction.line() + ": " + instruction.source() + ")");
    }

    private String formatState(int currentPc, Instruction instruction) {
        return String.format(
                "%04d  %-28s A=%d B=%d C=%d D=%d SP=%d FLAGS[Z=%b N=%b C=%b]",
                currentPc,
                instruction.source(),
                registers[0],
                registers[1],
                registers[2],
                registers[3],
                stackPointer,
                zero,
                negative,
                carry);
    }
}
