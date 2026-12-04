package StockMainAction.model.random;

import java.util.List;
import java.util.Objects;

/** Pure-data snapshot of the registered gameplay RNG streams. */
public record RngSnapshot(int formatVersion, List<RngStreamState> streams) {
    public RngSnapshot {
        if (formatVersion <= 0) {
            throw new IllegalArgumentException("formatVersion must be positive");
        }
        streams = List.copyOf(Objects.requireNonNull(streams, "streams"));
    }

    public List<String> streamIds() {
        return streams.stream().map(RngStreamState::streamId).toList();
    }
}
