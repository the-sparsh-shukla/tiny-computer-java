package computer;

import java.util.List;
import java.util.Map;

/** An assembled program: instructions, its initial memory image, and labels. */
public record Program(
        List<Instruction> instructions,
        Map<Integer, Integer> memoryImage,
        Map<String, Integer> labels,
        int memorySize) {
}
