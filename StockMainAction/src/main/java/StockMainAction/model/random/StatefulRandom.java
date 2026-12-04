package StockMainAction.model.random;

/**
 * Project-owned contract for a gameplay random stream whose continuation state
 * can be captured and restored without consuming another random draw.
 */
public interface StatefulRandom {
    String algorithmId();

    int algorithmVersion();

    RngStreamState captureState(String streamId);

    /** Validates a state without mutating this stream or consuming a draw. */
    void validateState(RngStreamState state);

    /** Restores a previously validated state without consuming a draw. */
    void restoreState(RngStreamState state);
}
