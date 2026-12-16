package computer;

/** Raised when Tiny Computer assembly source cannot be assembled. */
public final class AssemblerException extends RuntimeException {
    public AssemblerException(String message) {
        super(message);
    }
}
