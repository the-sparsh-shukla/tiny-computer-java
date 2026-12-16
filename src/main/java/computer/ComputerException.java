package computer;

/** Raised when a Tiny Computer program fails while it is running. */
public final class ComputerException extends RuntimeException {
    public ComputerException(String message) {
        super(message);
    }
}
