package StockMainAction.model.random;

import java.util.Objects;

/** Pure-data continuation state for one gameplay RNG stream. */
public record RngStreamState(
        String streamId,
        String algorithmId,
        int algorithmVersion,
        long state,
        boolean gaussianCached,
        double gaussianNext,
        long drawCount) {

    public static final long MAX_LCG_STATE = (1L << 48) - 1;

    public RngStreamState {
        streamId = requireNonBlank(streamId, "streamId");
        algorithmId = requireNonBlank(algorithmId, "algorithmId");
        if (algorithmVersion <= 0) {
            throw new IllegalArgumentException("algorithmVersion must be positive");
        }
        if (state < 0 || state > MAX_LCG_STATE) {
            throw new IllegalArgumentException("state is outside the 48-bit LCG range");
        }
        if (drawCount < 0) {
            throw new IllegalArgumentException("drawCount must not be negative");
        }
        if (!Double.isFinite(gaussianNext)) {
            throw new IllegalArgumentException("gaussianNext must be finite");
        }
        if (!gaussianCached) {
            gaussianNext = 0.0d;
        }
    }

    private static String requireNonBlank(String value, String field) {
        Objects.requireNonNull(value, field);
        if (value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank");
        }
        return value;
    }
}
