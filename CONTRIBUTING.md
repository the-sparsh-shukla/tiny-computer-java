# Contributing

Thanks for stopping by. This project is intentionally small, dependency-free, and easy to read — please keep it that way.

## Before you start

- You need **Java 17 or newer** and `make`.
- No external dependencies are allowed in `src/main`. The tests must keep running with a plain JDK.

## Run everything locally

```bash
make test
make demo
```

`make test` must print `All 17 checks passed.` (or a higher count if you added tests). CI runs the same commands on Java 17 and Java 21.

## Making a change

1. Fork the repo and create a short branch name, such as `fix-trace-format` or `add-example-gcd`.
2. Keep the change focused. One pull request, one idea.
3. If you change assembler or CPU behaviour, add a test in `src/test/java/computer/TinyComputerTests.java` that covers it.
4. If you change the instruction set or a flag, update the README tables in the same pull request.
5. Run `make test` and `make demo`, then open the pull request with a short description of what changed and how you verified it.

## Good first contributions

- A new example program in `examples/` (for example GCD, a countdown timer, or a tiny string reverser), with its expected output noted in the README examples table.
- A clearer error message for a case that currently fails confusingly.
- A test that pins down edge-case behaviour, such as flag results after `CMP` or stack behaviour at the limit.

## Style

- Plain, readable Java. Prefer clear names over clever shortcuts.
- Match the existing code style in the file you are editing.
- Keep new user-facing text short and friendly.
