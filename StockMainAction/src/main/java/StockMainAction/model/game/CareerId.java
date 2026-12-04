package StockMainAction.model.game;

import java.util.Objects;
import java.util.UUID;

/** Stable identity for one Career, independent of a live session generation. */
public record CareerId(UUID value) {
    public CareerId {
        Objects.requireNonNull(value, "value");
    }

    /** Creates an identity without consuming the deterministic gameplay random stream. */
    public static CareerId newCareer() {
        return new CareerId(UUID.randomUUID());
    }
}
