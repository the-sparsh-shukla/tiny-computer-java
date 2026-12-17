package computer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A small two-pass assembler for Tiny Computer assembly. */
public final class Assembler {
    private static final Pattern LABEL_PATTERN = Pattern.compile("^([A-Za-z_][A-Za-z0-9_]*)\\s*:\\s*(.*)$");

    private Assembler() {
    }

    public static Program parse(Path path) throws IOException {
        return parse(Files.readString(path));
    }

    public static Program parse(String source) {
        String[] rawLines = source.split("\\R", -1);
        Map<String, Integer> instructionLabels = new LinkedHashMap<>();
        Map<String, Integer> dataLabels = new LinkedHashMap<>();
        Map<Integer, Integer> memoryImage = new LinkedHashMap<>();
        List<Line> instructionLines = new ArrayList<>();
        int nextInstruction = 0;
        int nextDataAddress = 0;
        int memorySize = Cpu.DEFAULT_MEMORY_SIZE;

        for (int index = 0; index < rawLines.length; index++) {
            int lineNumber = index + 1;
            String line = stripComment(rawLines[index]).trim();
            if (line.isEmpty()) {
                continue;
            }

            String label = null;
            Matcher matcher = LABEL_PATTERN.matcher(line);
            if (matcher.matches()) {
                label = matcher.group(1);
                line = matcher.group(2).trim();
            }

            if (line.isEmpty()) {
                if (label != null) {
                    instructionLabels.put(label, nextInstruction);
                }
                continue;
            }

            String upperLine = line.toUpperCase(Locale.ROOT);
            if (upperLine.startsWith("MEMORY ")) {
                if (label != null) {
                    throw error(lineNumber, "MEMORY cannot have a label");
                }
                memorySize = parseImmediateQuietly(line.substring(6).trim(), lineNumber);
                if (memorySize <= 0) {
                    throw error(lineNumber, "MEMORY size must be positive");
                }
                continue;
            }

            if (isDirective(line, "DB")) {
                if (label != null) {
                    dataLabels.put(label, nextDataAddress);
                }
                String values = line.substring(2).trim();
                if (values.isEmpty()) {
                    throw error(lineNumber, "DB needs at least one value");
                }
                for (String token : splitOperands(values)) {
                    memoryImage.put(nextDataAddress++, parseImmediate(token.trim(), lineNumber));
                }
                continue;
            }

            if (label != null) {
                instructionLabels.put(label, nextInstruction);
            }
            instructionLines.add(new Line(lineNumber, line));
            nextInstruction++;
        }

        List<Instruction> instructions = new ArrayList<>();
        for (Line line : instructionLines) {
            instructions.add(assemble(line, dataLabels, instructionLabels));
        }

        Map<String, Integer> labels = new LinkedHashMap<>();
        labels.putAll(instructionLabels);
        labels.putAll(dataLabels);
        return new Program(
                List.copyOf(instructions),
                Map.copyOf(memoryImage),
                Map.copyOf(labels),
                memorySize,
                Map.copyOf(instructionLabels),
                Map.copyOf(dataLabels));
    }

    private static Instruction assemble(
            Line line,
            Map<String, Integer> dataLabels,
            Map<String, Integer> instructionLabels) {
        String text = line.text();
        int firstSpace = firstWhitespace(text);
        String opcodeText = firstSpace < 0 ? text : text.substring(0, firstSpace);
        String rest = firstSpace < 0 ? "" : text.substring(firstSpace).trim();
        Instruction.Opcode opcode;
        try {
            opcode = Instruction.Opcode.valueOf(opcodeText.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            if (opcodeText.equalsIgnoreCase("MOV")) {
                opcode = Instruction.Opcode.LOAD;
            } else {
                throw error(line.line(), "unknown opcode: " + opcodeText);
            }
        }

        List<String> operands = rest.isEmpty() ? List.of() : splitOperands(rest);
        return switch (opcode) {
            case LOAD -> {
                requireOperandCount(line, operands, 2);
                yield new Instruction(
                        opcode,
                        requireRegisterOperand(line, operands.get(0)),
                        parseOperand(operands.get(1), line, dataLabels),
                        0,
                        text,
                        line.line());
            }
            case STORE -> {
                requireOperandCount(line, operands, 2);
                Operand destination = parseOperand(operands.get(0), line, dataLabels);
                Operand second = parseOperand(operands.get(1), line, dataLabels);
                if (destination.kind() == Operand.Kind.REGISTER && isMemoryOperand(second)) {
                    yield new Instruction(opcode, second, destination, 0, text, line.line());
                }
                if (!isMemoryOperand(destination) || second.kind() != Operand.Kind.REGISTER) {
                    throw error(line.line(), "STORE syntax is STORE [address], register");
                }
                yield new Instruction(opcode, destination, second, 0, text, line.line());
            }
            case ADD, SUB, MUL, DIV, MOD, AND, OR, XOR, CMP -> {
                requireOperandCount(line, operands, 2);
                yield new Instruction(
                        opcode,
                        requireRegisterOperand(line, operands.get(0)),
                        parseOperand(operands.get(1), line, dataLabels),
                        0,
                        text,
                        line.line());
            }
            case INC, DEC, POP, IN -> {
                requireOperandCount(line, operands, 1);
                yield new Instruction(
                        opcode,
                        requireRegisterOperand(line, operands.get(0)),
                        null,
                        0,
                        text,
                        line.line());
            }
            case PUSH, OUT, PRINT -> {
                requireOperandCount(line, operands, 1);
                yield new Instruction(
                        opcode,
                        parseOperand(operands.get(0), line, dataLabels),
                        null,
                        0,
                        text,
                        line.line());
            }
            case JMP, JZ, JNZ, JLT, JLE, JGT, JGE, CALL -> {
                requireOperandCount(line, operands, 1);
                yield new Instruction(
                        opcode,
                        null,
                        null,
                        parseJumpTarget(operands.get(0), line, instructionLabels),
                        text,
                        line.line());
            }
            case RET, NOP, HLT -> {
                requireOperandCount(line, operands, 0);
                yield new Instruction(opcode, null, null, 0, text, line.line());
            }
        };
    }

    private static Operand parseOperand(String token, Line line, Map<String, Integer> dataLabels) {
        String value = token.trim();
        if (value.isEmpty()) {
            throw error(line.line(), "empty operand");
        }

        Register register = registerOrNull(value);
        if (register != null) {
            return Operand.register(register);
        }

        if (value.startsWith("[") && value.endsWith("]")) {
            String inside = value.substring(1, value.length() - 1).trim();
            Register indirect = registerOrNull(inside);
            if (indirect != null) {
                return Operand.indirect(indirect);
            }
            Integer address = dataLabels.get(inside);
            if (address == null) {
                try {
                    address = parseImmediate(inside, line.line());
                } catch (AssemblerException ex) {
                    throw error(line.line(), "unknown data label: " + inside);
                }
            }
            return Operand.memory(address);
        }

        Integer dataAddress = dataLabels.get(value);
        if (dataAddress != null) {
            return Operand.immediate(dataAddress);
        }

        return Operand.immediate(parseImmediate(value, line.line()));
    }

    private static int parseJumpTarget(
            String token,
            Line line,
            Map<String, Integer> instructionLabels) {
        String target = token.trim();
        Integer address = instructionLabels.get(target);
        if (address != null) {
            return address;
        }
        try {
            return parseImmediate(target, line.line());
        } catch (AssemblerException ex) {
            throw error(line.line(), "unknown label: " + target);
        }
    }

    private static Operand requireRegisterOperand(Line line, String token) {
        Register register = registerOrNull(token.trim());
        if (register == null) {
            throw error(line.line(), "expected a register (A, B, C or D): " + token);
        }
        return Operand.register(register);
    }

    private static Register registerOrNull(String token) {
        return switch (token.trim().toUpperCase(Locale.ROOT)) {
            case "A" -> Register.A;
            case "B" -> Register.B;
            case "C" -> Register.C;
            case "D" -> Register.D;
            default -> null;
        };
    }

    private static boolean isMemoryOperand(Operand operand) {
        return operand.kind() == Operand.Kind.MEMORY || operand.kind() == Operand.Kind.INDIRECT;
    }

    private static void requireOperandCount(Line line, List<String> operands, int expected) {
        if (operands.size() != expected) {
            throw error(
                    line.line(),
                    "expected " + expected + " operand(s) but found " + operands.size());
        }
    }

    private static int parseImmediateQuietly(String token, int lineNumber) {
        return parseImmediate(token, lineNumber);
    }

    private static int parseImmediate(String token, int lineNumber) {
        String value = token.trim();
        if (value.length() >= 3 && value.startsWith("'") && value.endsWith("'")) {
            String inside = value.substring(1, value.length() - 1);
            return switch (inside) {
                case "\\n" -> '\n';
                case "\\t" -> '\t';
                case "\\r" -> '\r';
                case "\\\\" -> '\\';
                case "\\'" -> '\'';
                default -> {
                    if (inside.length() != 1) {
                        throw error(lineNumber, "character literal must contain one character: " + token);
                    }
                    yield inside.charAt(0);
                }
            };
        }
        try {
            return Integer.decode(value);
        } catch (NumberFormatException ex) {
            throw error(lineNumber, "invalid number: " + token);
        }
    }

    private static List<String> splitOperands(String text) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inCharacter = false;
        int bracketDepth = 0;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\'' && (i == 0 || text.charAt(i - 1) != '\\')) {
                inCharacter = !inCharacter;
            }
            if (!inCharacter && ch == '[') {
                bracketDepth++;
            } else if (!inCharacter && ch == ']' && bracketDepth > 0) {
                bracketDepth--;
            }
            if (!inCharacter && bracketDepth == 0 && ch == ',') {
                result.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (!current.toString().trim().isEmpty()) {
            result.add(current.toString().trim());
        }
        return result;
    }

    private static String stripComment(String line) {
        boolean inCharacter = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '\'' && (i == 0 || line.charAt(i - 1) != '\\')) {
                inCharacter = !inCharacter;
            }
            if (!inCharacter && ch == ';') {
                return line.substring(0, i);
            }
        }
        return line;
    }

    private static boolean isDirective(String line, String directive) {
        if (line.length() < directive.length()) {
            return false;
        }
        if (!line.regionMatches(true, 0, directive, 0, directive.length())) {
            return false;
        }
        return line.length() == directive.length()
                || Character.isWhitespace(line.charAt(directive.length()));
    }

    private static int firstWhitespace(String text) {
        for (int i = 0; i < text.length(); i++) {
            if (Character.isWhitespace(text.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static AssemblerException error(int line, String message) {
        return new AssemblerException("line " + line + ": " + message);
    }

    private record Line(int line, String text) {
    }
}
