JAVA_HOME ?= java
JAVAC ?= javac
JAVA ?= java
BUILD_DIR := out
MAIN_SOURCES := $(shell find src/main/java -name '*.java')
TEST_SOURCES := $(shell find src/test/java -name '*.java')

.PHONY: all compile test demo debug-demo clean

all: compile

compile:
	mkdir -p $(BUILD_DIR)
	$(JAVAC) -d $(BUILD_DIR) $(MAIN_SOURCES)

test: compile
	mkdir -p $(BUILD_DIR)
	$(JAVAC) -cp $(BUILD_DIR) -d $(BUILD_DIR) $(TEST_SOURCES)
	$(JAVA) -cp $(BUILD_DIR) computer.TinyComputerTests

demo: compile
	$(JAVA) -cp $(BUILD_DIR) computer.Main

debug-demo: compile
	printf '%s\n' 'break loop' 'continue' 'regs' 'step' 'mem 200 1' 'delete loop' 'continue' 'quit' | $(JAVA) -cp $(BUILD_DIR) computer.Main --debug examples/debug-countdown.tc

clean:
	rm -rf $(BUILD_DIR)
