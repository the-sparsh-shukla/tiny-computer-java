package computer;

/** One operand in a Tiny Computer instruction. */
public final class Operand {
    public enum Kind {
        IMMEDIATE,
        REGISTER,
        MEMORY,
        INDIRECT
    }

    private final Kind kind;
    private final int value;
    private final Register register;

    private Operand(Kind kind, int value, Register register) {
        this.kind = kind;
        this.value = value;
        this.register = register;
    }

    public static Operand immediate(int value) {
        return new Operand(Kind.IMMEDIATE, value, null);
    }

    public static Operand register(Register register) {
        return new Operand(Kind.REGISTER, 0, register);
    }

    public static Operand memory(int address) {
        return new Operand(Kind.MEMORY, address, null);
    }

    public static Operand indirect(Register register) {
        return new Operand(Kind.INDIRECT, 0, register);
    }

    public Kind kind() {
        return kind;
    }

    public int value() {
        return value;
    }

    public Register register() {
        return register;
    }

    int resolve(Cpu cpu) {
        return switch (kind) {
            case IMMEDIATE -> value;
            case REGISTER -> cpu.getRegister(register);
            case MEMORY -> cpu.readMemory(value);
            case INDIRECT -> cpu.readMemory(cpu.getRegister(register));
        };
    }

    @Override
    public String toString() {
        return switch (kind) {
            case IMMEDIATE -> Integer.toString(value);
            case REGISTER -> register.name();
            case MEMORY -> "[" + value + "]";
            case INDIRECT -> "[" + register.name() + "]";
        };
    }
}
