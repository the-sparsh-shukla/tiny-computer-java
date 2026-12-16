package computer;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Queue;

/** Dependency-free tests, runnable with a plain JDK. */
public final class TinyComputerTests {
    private static int checks;

    private TinyComputerTests() {
    }

    public static void main(String[] args) {
        run("arithmetic and printing", TinyComputerTests::testArithmetic);
        run("conditional loop", TinyComputerTests::testLoop);
        run("data memory and string output", TinyComputerTests::testDataAndOutput);
        run("indirect memory", TinyComputerTests::testIndirectMemory);
        run("recursive factorial with CALL and RET", TinyComputerTests::testFactorial);
        run("stack push and pop", TinyComputerTests::testStack);
        run("integer input", TinyComputerTests::testInput);
        run("trace", TinyComputerTests::testTrace);
        run("division by zero", TinyComputerTests::testDivisionByZero);
        run("unknown label", TinyComputerTests::testUnknownLabel);
        run("step limit", TinyComputerTests::testStepLimit);
        run("embedded demo", TinyComputerTests::testEmbeddedDemo);
        System.out.println("All " + checks + " checks passed.");
    }

    private static void testArithmetic() {
        Cpu cpu = run("""
                LOAD A, 20
                LOAD B, 6
                ADD A, B
                PRINT A
                SUB A, 4
                PRINT A
                MUL A, 3
                PRINT A
                DIV A, 9
                PRINT A
                MOD A, 5
                PRINT A
                HLT
                """);
        assertEquals("26\n22\n66\n7\n2\n", cpu.output(), "arithmetic output");
        assertEquals(2, cpu.getRegister(Register.A), "final A");
    }

    private static void testLoop() {
        Cpu cpu = run("""
                LOAD A, 1
                LOAD B, 0
                LOAD C, 11
                loop:
                    CMP A, C
                    JGE done
                    ADD B, A
                    INC A
                    JMP loop
                done:
                    PRINT B
                    HLT
                """);
        assertEquals("55\n", cpu.output(), "sum 1..10");
    }

    private static void testDataAndOutput() {
        Cpu cpu = run("""
                LOAD B, message
                loop:
                    LOAD A, [B]
                    CMP A, 0
                    JZ done
                    OUT A
                    INC B
                    JMP loop
                done:
                    HLT
                message: DB 72, 105, 33, 10, 0
                """);
        assertEquals("Hi!\n", cpu.output(), "data-backed output");
    }

    private static void testIndirectMemory() {
        Cpu cpu = run("""
                LOAD B, 200
                LOAD A, 77
                STORE [B], A
                LOAD A, 0
                LOAD C, [B]
                PRINT C
                HLT
                """);
        assertEquals("77\n", cpu.output(), "indirect load/store output");
        assertEquals(77, cpu.readMemory(200), "memory[200]");
    }

    private static void testFactorial() {
        Cpu cpu = run("""
                LOAD A, 5
                CALL factorial
                PRINT A
                HLT
                factorial:
                    CMP A, 1
                    JLE base
                    PUSH A
                    DEC A
                    CALL factorial
                    POP B
                    MUL A, B
                    RET
                base:
                    LOAD A, 1
                    RET
                """);
        assertEquals("120\n", cpu.output(), "recursive factorial");
    }

    private static void testStack() {
        Cpu cpu = run("""
                LOAD A, 41
                PUSH A
                LOAD A, 0
                POP B
                INC B
                PRINT B
                HLT
                """);
        assertEquals("42\n", cpu.output(), "stack output");
        assertEquals(Cpu.STACK_SIZE, cpu.getStackPointer(), "stack pointer restored");
    }

    private static void testInput() {
        Queue<String> tokens = new ArrayDeque<>(java.util.List.of("4", "8", "15", "0"));
        Cpu cpu = new Cpu(tokens::poll);
        cpu.runSource("""
                LOAD B, 0
                loop:
                    IN A
                    CMP A, 0
                    JZ done
                    ADD B, A
                    JMP loop
                done:
                    PRINT B
                    HLT
                """);
        assertEquals("27\n", cpu.output(), "input sum");
    }

    private static void testTrace() {
        Cpu cpu = new Cpu();
        cpu.setTracing(true);
        cpu.runSource("""
                LOAD A, 3
                INC A
                PRINT A
                HLT
                """);
        assertEquals("4\n", cpu.output(), "trace program output");
        assertTrue(cpu.trace().size() >= 4, "trace has entries");
        assertTrue(cpu.trace().get(0).contains("LOAD A, 3"), "first trace line");
    }

    private static void testDivisionByZero() {
        assertThrows(ComputerException.class, () -> run("""
                LOAD A, 1
                DIV A, 0
                HLT
                """), "division by zero");
    }

    private static void testUnknownLabel() {
        assertThrows(AssemblerException.class, () -> Assembler.parse("""
                JMP missing
                HLT
                """), "unknown label");
    }

    private static void testStepLimit() {
        Cpu cpu = new Cpu();
        cpu.setMaxSteps(10);
        assertThrows(ComputerException.class, () -> cpu.runSource("""
                loop:
                    JMP loop
                """), "step limit");
    }

    private static void testEmbeddedDemo() {
        Cpu cpu = new Cpu();
        cpu.runSource(Main.embeddedDemo());
        assertEquals("Hello from Tiny Computer!\n55\n", cpu.output(), "embedded demo");
    }

    private static Cpu run(String source) {
        Cpu cpu = new Cpu();
        cpu.runSource(source);
        return cpu;
    }

    private static void run(String name, Runnable test) {
        test.run();
        System.out.println("PASS " + name);
    }

    private static void assertEquals(Object expected, Object actual, String label) {
        checks++;
        if (!java.util.Objects.equals(expected, actual)) {
            throw new AssertionError(label + ": expected <" + expected + "> but got <" + actual + ">");
        }
    }

    private static void assertEquals(int expected, int actual, String label) {
        checks++;
        if (expected != actual) {
            throw new AssertionError(label + ": expected <" + expected + "> but got <" + actual + ">");
        }
    }

    private static void assertTrue(boolean condition, String label) {
        checks++;
        if (!condition) {
            throw new AssertionError(label);
        }
    }

    private static void assertThrows(
            Class<? extends Throwable> expectedType,
            Runnable action,
            String label) {
        checks++;
        try {
            action.run();
        } catch (Throwable actual) {
            if (expectedType.isInstance(actual)) {
                return;
            }
            throw new AssertionError(label + ": expected " + expectedType.getSimpleName()
                    + " but got " + actual.getClass().getSimpleName(), actual);
        }
        throw new AssertionError(label + ": expected " + expectedType.getSimpleName() + " but nothing was thrown");
    }
}
