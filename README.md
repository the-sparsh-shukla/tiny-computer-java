# Tiny Computer in Java

[![CI](https://github.com/the-sparsh-shukla/tiny-computer-java/actions/workflows/ci.yml/badge.svg)](https://github.com/the-sparsh-shukla/tiny-computer-java/actions/workflows/ci.yml)

A complete miniature computer written in Java: a two-pass assembler, a CPU with registers, flags, memory and a hardware stack, character/number output, input, tracing, and runnable programs — with no external dependencies.

It is small enough to read in one sitting, but it is a real machine: write assembly, assemble it, and watch the registers change instruction by instruction.

## Quick start

Requires Java 17 or newer.

```bash
make test
make demo
```

Run a program:

```bash
make compile
java -cp out computer.Main examples/factorial.tc
java -cp out computer.Main examples/fizzbuzz.tc
echo "4 8 15 0" | java -cp out computer.Main examples/sum-input.tc
```

Useful flags:

```bash
java -cp out computer.Main --trace examples/fizzbuzz.tc
java -cp out computer.Main --dump examples/factorial.tc
java -cp out computer.Main --steps 500 examples/factorial.tc
```

## What's inside

- **Assembler** — labels, comments, decimal/hex/character literals, data directives, and two-pass label resolution.
- **CPU** — registers `A`, `B`, `C`, `D`, program counter, stack pointer, and zero/negative/carry flags.
- **Memory** — 4096 cells by default, direct and register-indirect addressing, and byte-string data with `DB`.
- **Control flow** — jumps, conditional branches, `CALL`/`RET`, and a 256-word hardware stack.
- **I/O** — `OUT` prints a character, `PRINT` prints an integer, and `IN` reads integer tokens.
- **Debugging** — `--trace` shows every executed instruction with register and flag state; `--dump` shows non-zero memory afterwards.
- **Safety** — division by zero, stack overflow/underflow, invalid addresses, unknown labels, and runaway programs all fail with a line-numbered error.

## Example: string from memory

```asm
LOAD B, message

print_loop:
    LOAD A, [B]
    CMP A, 0
    JZ done
    OUT A
    INC B
    JMP print_loop

done:
    HLT

message: DB 72, 101, 108, 108, 111, 33, 10, 0
```

## Example: recursive factorial

```asm
LOAD A, 8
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
```

## Instruction set

| Instruction | Meaning |
|---|---|
| `LOAD reg, value` | Load an immediate, register, or memory value into a register |
| `STORE [address], reg` | Store a register into memory |
| `ADD` / `SUB` / `MUL` / `DIV` / `MOD` | Arithmetic on the first register |
| `AND` / `OR` / `XOR` | Bitwise operations on the first register |
| `INC` / `DEC` | Increment or decrement a register |
| `CMP reg, value` | Compare and set flags |
| `JMP` / `JZ` / `JNZ` / `JLT` / `JLE` / `JGT` / `JGE` | Jump to a label |
| `PUSH value` / `POP reg` | Use the hardware stack |
| `CALL label` / `RET` | Call and return from a subroutine |
| `OUT reg` | Print one character |
| `PRINT value` | Print one integer followed by a newline |
| `IN reg` | Read one integer token from input |
| `NOP` / `HLT` | Do nothing / halt the machine |

Operands may be registers (`A`), immediates (`42`, `0x2A`, `'A'`), direct memory (`[message]`), or register-indirect memory (`[B]`).

Optional directives:

```asm
MEMORY 4096          ; set data-memory size
message: DB 72, 105  ; store bytes starting at the next free data address
```

## Project structure

```text
src/main/java/computer/
  Main.java       command-line runner and built-in demo
  Assembler.java  two-pass assembler
  Cpu.java        registers, flags, memory, stack, I/O, and execution
  Instruction.java / Operand.java / Register.java / Program.java
src/test/java/computer/
  TinyComputerTests.java
examples/
  hello.tc  factorial.tc  fizzbuzz.tc  sum-input.tc
.github/workflows/ci.yml
```

Run the tests directly:

```bash
make test
```

## License

MIT — see [LICENSE](LICENSE).
