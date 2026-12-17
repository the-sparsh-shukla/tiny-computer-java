![Tiny Computer in Java — a complete miniature computer in pure Java](docs/assets/banner.png)

# Tiny Computer in Java

[![CI](https://github.com/the-sparsh-shukla/tiny-computer-java/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/the-sparsh-shukla/tiny-computer-java/actions/workflows/ci.yml?query=branch%3Amain)
[![Java](https://img.shields.io/badge/Java-17%2B-orange?style=for-the-badge&logo=openjdk&logoColor=white)](https://adoptium.net/)
[![Tests](https://img.shields.io/badge/tests-33%20passing-brightgreen?style=for-the-badge)](src/test/java/computer/TinyComputerTests.java)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow?style=for-the-badge)](LICENSE)
[![Dependencies](https://img.shields.io/badge/dependencies-none-blue?style=for-the-badge)](#)

**A complete miniature computer in a single dependency-free Java project — write assembly, assemble it, and watch the CPU run it instruction by instruction.**

[Quick start](#quick-start) · [Examples](#examples) · [Debugger](#debugger) · [How it works](#how-it-works) · [Instruction set](#instruction-set) · [Project structure](#project-structure)

![Terminal demo showing the built-in demo, factorial, FizzBuzz, input summing, and the test suite](docs/assets/terminal.png)

*Real output: `make demo`, the bundled examples, and `make test`.*

## Quick start

Requires **Java 17 or newer**. Nothing else to install, download, or configure.

```bash
git clone https://github.com/the-sparsh-shukla/tiny-computer-java.git
cd tiny-computer-java

make demo
```

That prints a message stored in the tiny computer's own memory:

```text
Hello from Tiny Computer!
55
```

Now run the examples yourself:

```bash
make compile

java -cp out computer.Main examples/hello.tc
java -cp out computer.Main examples/factorial.tc
java -cp out computer.Main examples/fizzbuzz.tc
echo "4 8 15 0" | java -cp out computer.Main examples/sum-input.tc
make debug-demo
```

And verify everything still works in one command:

```bash
make test
# All 33 checks passed.
```

## What you get

| Area | What is inside |
| --- | --- |
| **Assembler** | Two-pass assembly with labels, comments, decimal / hex / character literals, and `DB` data bytes |
| **CPU** | Registers `A` `B` `C` `D`, program counter, stack pointer, and zero / negative / carry flags |
| **Memory** | 4096 cells by default (`MEMORY n` to resize), direct and register-indirect addressing |
| **Stack and calls** | A 256-word hardware stack with `PUSH` / `POP`, plus `CALL` / `RET` subroutines |
| **Input and output** | `OUT` prints a character, `PRINT` prints an integer, `IN` reads integer tokens |
| **Debugging** | Interactive `--debug` REPL with breakpoints, stepping, and live register / memory / stack inspection; `--trace` and `--dump` remain for quick runs |
| **Safety** | Division by zero, stack overflow / underflow, bad addresses, unknown labels, and runaway programs fail with a line-numbered error |

Small enough to read in one sitting. Real enough to write loops, recursion, string printing, and input-driven programs.

## Examples

| Program | It shows off | Output |
| --- | --- | --- |
| [`hello.tc`](examples/hello.tc) | Strings stored in memory, printed character by character | `Hello!` |
| [`factorial.tc`](examples/factorial.tc) | Recursion with `CALL`, `RET`, and the hardware stack | `40320` |
| [`fizzbuzz.tc`](examples/fizzbuzz.tc) | Loops, branches, subroutines, and formatted output | `1 2 Fizz 4 Buzz ... FizzBuzz 15` |
| [`sum-input.tc`](examples/sum-input.tc) | Reading integers with `IN` until `0` | `27` for input `4 8 15 0` |
| [`debug-countdown.tc`](examples/debug-countdown.tc) | Counting down while storing each value at memory `200` — built for the debugger below | `5 4 3 2 1` |

### Hello, from memory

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

### Recursive factorial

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

Output: `40320`

### FizzBuzz output

```text
1
2
Fizz
4
Buzz
Fizz
7
8
Fizz
Buzz
11
Fizz
13
14
FizzBuzz 15
```

The full program lives in [`examples/fizzbuzz.tc`](examples/fizzbuzz.tc).

## How it works

![Architecture: .tc program to Assembler to Program to CPU, connected to Memory, Stack, and I/O](docs/assets/architecture.png)

1. **Assemble.** The two-pass assembler reads your `.tc` file, resolves every label (`print_loop:`, `done:`, `message:`), and lays out `DB` bytes in data memory.
2. **Load.** Instructions and data land in a `Program`. Code and data stay separate, just like a real machine.
3. **Execute.** The CPU fetches one instruction at a time, updates registers / flags / the stack / memory, and follows jumps and calls.
4. **Inspect.** Add `--trace` to watch registers and flags change after every instruction, or open `--debug` to pause the machine and inspect it yourself:

```text
0004  OUT A                        A=72 B=0 C=0 D=0 SP=256 FLAGS[Z=false N=false C=false]
0005  INC B                        A=72 B=0 C=0 D=0 SP=256 FLAGS[Z=false N=false C=false]
```


## Step through it in the debugger

Run any program under the interactive debugger with `--debug`. It starts paused at the first instruction, stops at breakpoints and errors, and flushes program output live:

```bash
make debug-demo
# …or type the commands yourself:
printf '%s\n' 'break loop' continue regs step 'mem 200 1' 'delete loop' continue quit \
  | java -cp out computer.Main --debug examples/debug-countdown.tc
```

A short session looks like this:

```text
(debug) Breakpoint set at pc 2 (line 7): STORE [D], A  ; label: loop
(debug) breakpoint hit at pc 2 (line 7): STORE [D], A  ; label: loop
A=5 B=0 C=0 D=200 PC=2 SP=256 FLAGS[Z=false N=false C=false] steps=2
(debug) stepped 1 instruction at pc 3 (line 8): PRINT A
A=5 B=0 C=0 D=200 PC=3 SP=256 FLAGS[Z=false N=false C=false] steps=3
(debug) [0200] = 5 (0x0005)
```

| Command | What it does |
| --- | --- |
| `step [n]` / `s` | Execute one instruction (or `n`) |
| `continue` / `c` | Run until a breakpoint, `HLT`, or an error; at a breakpoint it steps over it once first |
| `break <label\|pc\|line N>` | Set a breakpoint by instruction label, address, or source line (no target = current PC) |
| `delete [target]` | Remove one breakpoint, or all of them |
| `regs` | Registers, PC, SP, flags, and step count |
| `mem [address count]` | One cell, a range, or all non-zero memory |
| `stack` | Top of the hardware stack |
| `list [radius]`, `set A 42`, `set mem 200 77` | Nearby instructions, and poke a register or memory cell |
| `reset`, `quit` | Restart the program, or leave; blank Enter repeats the last step/continue |

When a debugged program reaches `IN`, the debugger prompts with `(input)` for that program's integer token, then returns to `(debug)`.

### Command-line flags

| Flag | What it does |
| --- | --- |
| `--debug` | Open the interactive step-through debugger (see above) |
| `--trace` | Print every executed instruction with register and flag state to stderr |
| `--dump` | Print all non-zero memory cells after the run |
| `--steps N` | Stop after `N` instructions (default `1000000`) |
| `--help` | Show usage |

## Instruction set

| Instruction | Meaning |
| --- | --- |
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
tiny-computer-java/
|-- docs/
|   |-- index.html                 project landing page
|   `-- assets/
|       |-- banner.png             hero image above
|       |-- terminal.png           real terminal output
|       `-- architecture.png       how execution works
|-- examples/
|   |-- hello.tc                   print a string from memory
|   |-- factorial.tc               recursion and the stack
|   |-- fizzbuzz.tc                loops and subroutines
|   `-- sum-input.tc               reading input with IN
|-- src/
|   |-- main/java/computer/
|   |   |-- Main.java              command-line runner and built-in demo
|   |   |-- Assembler.java         two-pass assembler
|   |   |-- Cpu.java               registers, flags, memory, stack, I/O
|   |   |-- Debugger.java          interactive step-through debugger REPL
|   |   `-- Instruction.java / Operand.java / Register.java / Program.java
|   `-- test/java/computer/
|       `-- TinyComputerTests.java 33 checks, no test framework needed
|-- .github/workflows/ci.yml       tests on Java 17 and 21
|-- Makefile
|-- CONTRIBUTING.md
`-- LICENSE
```

## Contributing

Issues and pull requests are welcome. Please run `make test` and `make demo` before opening a pull request — see [CONTRIBUTING.md](CONTRIBUTING.md) for the short version.

## License

MIT — see [LICENSE](LICENSE).

---

Built by [Sparsh Shukla](https://github.com/the-sparsh-shukla) · Pure Java 17 · Zero dependencies
