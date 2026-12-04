package StockMainAction.application.formal;

import StockMainAction.persistence.repository.SaveId;
import java.time.Instant;
import java.util.Objects;

/**
 * Player-facing, immutable save inventory projection.
 *
 * <p>The bounded {@link SaveId} is kept for command routing only.  Views must
 * render {@link #displayLabel()} rather than the internal identifier.</p>
 */
public record SaveGameSummary(
        SaveId saveId,
        String displayName,
        Instant savedAt,
        long tick,
        String symbol,
        String gameMode,
        double playerTotalAssets,
        Status status) {
    public SaveGameSummary {
        saveId = Objects.requireNonNull(saveId, "saveId");
        displayName = displayName == null ? "" : displayName.strip();
        symbol = symbol == null ? "" : symbol.strip();
        gameMode = gameMode == null ? "" : gameMode.strip();
        status = Objects.requireNonNull(status, "status");
        if (status == Status.AVAILABLE) {
            savedAt = Objects.requireNonNull(savedAt, "savedAt");
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        }
    }

    public boolean loadable() {
        return status == Status.AVAILABLE;
    }

    public String displayLabel() {
        return switch (status) {
            case AVAILABLE -> displayName.isBlank() ? "未命名存檔" : displayName;
            case UNREADABLE -> "無法讀取的存檔";
            case UNSUPPORTED -> "格式版本不支援";
        };
    }

    public static SaveGameSummary from(
            StockMainAction.persistence.service.GameSessionPersistenceService.SaveInventoryEntry entry) {
        Objects.requireNonNull(entry, "entry");
        return new SaveGameSummary(entry.saveId(), entry.displayName(), entry.savedAt(),
                entry.logicalTick(), entry.symbol(), entry.activeMode(),
                entry.playerTotalAssets(), switch (entry.status()) {
                    case AVAILABLE -> Status.AVAILABLE;
                    case UNREADABLE -> Status.UNREADABLE;
                    case UNSUPPORTED -> Status.UNSUPPORTED;
                });
    }

    public enum Status {
        AVAILABLE,
        UNREADABLE,
        UNSUPPORTED
    }
}
