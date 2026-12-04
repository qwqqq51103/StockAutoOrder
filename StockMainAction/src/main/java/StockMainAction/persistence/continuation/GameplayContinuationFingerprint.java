package StockMainAction.persistence.continuation;

import StockMainAction.model.StockMarketModel;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.snapshot.GameSessionSnapshotFingerprint;
import java.util.Objects;

/**
 * Canonical gameplay-only continuation identity.
 *
 * <p>It includes the snapshot's market, order, accounting, RNG, event,
 * actor, Goal, Belief, Risk, analyzer, candle, and pending T+1 state while
 * excluding snapshot metadata, session generation, object identity, and
 * capture-relative wall-clock age.</p>
 */
public final class GameplayContinuationFingerprint {
    private GameplayContinuationFingerprint() {
    }

    public static String fromSnapshot(GameSessionSnapshot snapshot) {
        return GameSessionSnapshotFingerprint.continuationFingerprint(
                Objects.requireNonNull(snapshot, "snapshot"));
    }

    public static String fromModel(StockMarketModel model) {
        return fromSnapshot(Objects.requireNonNull(model, "model").captureSnapshot());
    }
}
