package computer;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.Scanner;
import java.util.function.Supplier;

/** Command-line entry point for the Tiny Computer. */
public final class Main {
    private static final String EMBEDDED_DEMO = """
            ; Print a message from data memory, then print 1 + 2 + ... + 10.
            LOAD B, message
            print_loop:
                LOAD A, [B]
                CMP A, 0
                JZ print_done
                OUT A
                INC B
                JMP print_loop
            print_done:
                LOAD A, 1
                LOAD B, 0
                LOAD C, 11
            sum_loop:
                CMP A, C
                JGE sum_done
                ADD B, A
                INC A
                JMP sum_loop
            sum_done:
                PRINT B
                HLT
            message: DB 72, 101, 108, 108, 111, 32, 102, 114, 111, 109, 32, 84, 105, 110, 121, 32, 67, 111, 109, 112, 117, 116, 101, 114, 33, 10, 0
            """;

    private Main() {
    }

    public static void main(String[] args) {
        boolean trace = false;
        boolean debug = false;
        boolean dumpMemory = false;
        String file = null;
        int maxSteps = 1_000_000;

        for (int i = 0; i < args.length; i++) {
            String arg = args[i];
            switch (arg) {
                case "--trace" -> trace = true;
                case "--debug" -> debug = true;
                case "--dump" -> dumpMemory = true;
                case "--help", "-h" -> {
                    printHelp();
                    return;
                }
                case "--steps" -> {
                    if (i + 1 >= args.length) {
                        fail("--steps needs a number");
                        return;
                    }
                    try {
                        maxSteps = Integer.parseInt(args[++i]);
                    } catch (NumberFormatException ex) {
                        fail("--steps needs a whole number");
                        return;
                    }
                }
                default -> {
                    if (arg.startsWith("--")) {
                        fail("unknown option: " + arg);
                        return;
                    }
                    if (file != null) {
                        fail("only one program file can be given");
                        return;
                    }
                    file = arg;
                }
            }
        }

        Scanner scanner = new Scanner(System.in);
        Supplier<String> input = () -> scanner.hasNext() ? scanner.next() : null;
        Cpu cpu = new Cpu(input);
        cpu.setTracing(trace);
        cpu.setMaxSteps(maxSteps);

        try {
            Program program;
            if (file == null) {
                program = Assembler.parse(EMBEDDED_DEMO);
            } else {
                program = Assembler.parse(Path.of(file));
            }
            if (debug) {
                runDebugger(program);
                return;
            }
            cpu.loadProgram(program);
            cpu.run();
        } catch (AssemblerException | ComputerException ex) {
            System.err.println("Error: " + ex.getMessage());
            System.exit(2);
            return;
        } catch (IOException ex) {
            System.err.println("Error: " + ex.getMessage());
            System.exit(2);
            return;
        }

        System.out.print(cpu.output());

        if (trace) {
            System.err.println("--- trace ---");
            cpu.trace().forEach(System.err::println);
        }
        if (dumpMemory) {
            System.err.println("--- memory ---");
            int[] memory = cpu.memorySnapshot();
            boolean printedAny = false;
            for (int address = 0; address < memory.length; address++) {
                if (memory[address] != 0) {
                    System.err.printf("[%d] = %d%n", address, memory[address]);
                    printedAny = true;
                }
            }
            if (!printedAny) {
                System.err.println("(all zero)");
            }
        }
        if (trace || dumpMemory) {
            System.err.println("steps: " + cpu.getSteps());
        }
    }

    private static void runDebugger(Program program) {
        BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
        Deque<String> programInputTokens = new ArrayDeque<>();
        Supplier<String> programInput = () -> {
            while (programInputTokens.isEmpty()) {
                System.out.print("\n(input) ");
                System.out.flush();
                String line = readLineOrNull(reader);
                if (line == null) {
                    return null;
                }
                for (String token : line.trim().split("\\s+")) {
                    if (!token.isEmpty()) {
                        programInputTokens.add(token);
                    }
                }
            }
            return programInputTokens.poll();
        };
        Supplier<String> commands = () -> readLineOrNull(reader);
        Debugger debugger = new Debugger(program, programInput, commands, System.out);
        debugger.run();
        debugger.lastError().ifPresent(message -> {
            System.err.println("Error: " + message);
            System.exit(2);
        });
    }

    private static String readLineOrNull(BufferedReader reader) {
        try {
            return reader.readLine();
        } catch (IOException ex) {
            return null;
        }
    }

    private static void printHelp() {
        System.out.println("""
                Tiny Computer in Java

                Usage:
                  java computer.Main [options] [program.tc]

                With no file, runs the built-in demo.
                IN reads whitespace-separated integer tokens from standard input.

                Options:
                  --trace       print each executed instruction to stderr
                  --debug       open the interactive step-through debugger
                  --dump        print non-zero memory after the run to stderr
                  --steps N     stop after N instructions (default 1000000)
                  --help        show this help
                """);
    }

    private static void fail(String message) {
        System.err.println("Error: " + message);
        System.err.println("Run with --help for usage.");
        System.exit(2);
    }

    static String embeddedDemo() {
        return EMBEDDED_DEMO;
    }

    static String describeArgs(String[] args) {
        return Arrays.toString(args);
    }
}
