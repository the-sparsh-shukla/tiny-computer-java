package computer;

import java.util.List;
import java.util.Map;

/** An assembled program: instructions, its initial memory image, and labels. */
public record Program(
        List<Instruction> instructions,
        Map<Integer, Integer> memoryImage,
        Map<String, Integer> labels,
        int memorySize,
        Map<String, Integer> instructionLabels,
        Map<String, Integer> dataLabels) {

    /** Creates a program whose label maps are combined in {@code labels}. */
    public Program(
            List<Instruction> instructions,
            Map<Integer, Integer> memoryImage,
            Map<String, Integer> labels,
            int memorySize) {
        this(instructions, memoryImage, labels, memorySize, Map.of(), Map.of());
    }
}
