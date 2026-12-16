package computer;

/** One assembled instruction plus the source text it came from. */
public final class Instruction {
    public enum Opcode {
        LOAD,
        STORE,
        ADD,
        SUB,
        MUL,
        DIV,
        MOD,
        AND,
        OR,
        XOR,
        INC,
        DEC,
        CMP,
        JMP,
        JZ,
        JNZ,
        JLT,
        JLE,
        JGT,
        JGE,
        PUSH,
        POP,
        CALL,
        RET,
        OUT,
        PRINT,
        IN,
        NOP,
        HLT
    }

    private final Opcode opcode;
    private final Operand first;
    private final Operand second;
    private final int jumpTarget;
    private final String source;
    private final int line;

    public Instruction(
            Opcode opcode,
            Operand first,
            Operand second,
            int jumpTarget,
            String source,
            int line) {
        this.opcode = opcode;
        this.first = first;
        this.second = second;
        this.jumpTarget = jumpTarget;
        this.source = source;
        this.line = line;
    }

    public Opcode opcode() {
        return opcode;
    }

    public Operand first() {
        return first;
    }

    public Operand second() {
        return second;
    }

    public int jumpTarget() {
        return jumpTarget;
    }

    public String source() {
        return source;
    }

    public int line() {
        return line;
    }

    @Override
    public String toString() {
        return source;
    }
}
