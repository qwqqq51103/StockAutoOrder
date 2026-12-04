package StockMainAction.persistence.restore;

import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.random.RngStreamState;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Restore-boundary validation which runs before a detached StockMarketModel is
 * constructed.  It is intentionally DTO-only and never repairs input.
 */
public final class GameSessionSnapshotPreValidator {
    public static final String CORE_FOUNDATION_RULESET = "CORE_FOUNDATION_V1";
    public static final int CURRENT_JOURNAL_CAPACITY = 1_000;

    private GameSessionSnapshotPreValidator() { }

    public static void validate(GameSessionSnapshot snapshot) {
        validate(snapshot, false);
    }

    static void validateForValidationOnly(GameSessionSnapshot snapshot) {
        validate(snapshot, true);
    }

    private static void validate(GameSessionSnapshot snapshot, boolean validationOnly) {
        if (snapshot == null) fail(SnapshotRestoreException.Code.INVALID_SNAPSHOT,
                "snapshot is null");
        try {
            GameSessionSnapshotValidator.validate(snapshot);
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_SNAPSHOT,
                    "snapshot DTO validation failed: " + message(exception), exception);
        }
        if (snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION
                && !(validationOnly
                        && snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2)) {
            fail(SnapshotRestoreException.Code.UNSUPPORTED_SCHEMA,
                    "unsupported snapshot schema: " + snapshot.schemaVersion());
        }
        if (!CORE_FOUNDATION_RULESET.equals(snapshot.session().rulesetReference())) {
            fail(SnapshotRestoreException.Code.RULESET_MISMATCH,
                    "unsupported ruleset: " + snapshot.session().rulesetReference());
        }
        if (snapshot.session().tick() > Integer.MAX_VALUE) {
            fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                    "snapshot tick exceeds runtime integer range");
        }
        if (snapshot.session().seedReference() < 0) {
            fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                    "detached restore requires a seeded deterministic session");
        }
        if (!"台積電".equals(snapshot.world().symbol())) {
            fail(SnapshotRestoreException.Code.RULESET_MISMATCH,
                    "unsupported stock symbol: " + snapshot.world().symbol());
        }
        if (snapshot.transactionJournal().capacity() != CURRENT_JOURNAL_CAPACITY) {
            fail(SnapshotRestoreException.Code.RULESET_MISMATCH,
                    "journal capacity does not match frozen runtime contract");
        }
        // Phase 2F.2A currently captures the total inventory as a derived
        // conservative placeholder because no independent market-capacity
        // owner exists.  Do not invent a second authority at restore time.
        if (snapshot.world().marketCapacity() != snapshot.world().marketInventory()) {
            fail(SnapshotRestoreException.Code.RULESET_MISMATCH,
                    "marketCapacity is not the current derived inventory contract");
        }
        validateRngShape(snapshot);
        validatePendingQueues(snapshot);
        validateModeShapes(snapshot, validationOnly);
    }

    private static void validateRngShape(GameSessionSnapshot snapshot) {
        if (snapshot.rng().formatVersion() != 1) {
            fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                    "unsupported RNG snapshot format: " + snapshot.rng().formatVersion());
        }
        Set<String> ids = new HashSet<>();
        for (GameSessionSnapshot.RngStreamSnapshot stream : snapshot.rng().streams()) {
            if (!ids.add(stream.streamId())) {
                fail(SnapshotRestoreException.Code.RNG_MISMATCH,
                        "duplicate RNG stream: " + stream.streamId());
            }
            // Constructing the frozen state here performs the same bounded
            // algorithm/state validation without mutating any runtime stream.
            try {
                new RngStreamState(stream.streamId(), stream.algorithmId(),
                        stream.algorithmVersion(), stream.state(), stream.gaussianCached(),
                        stream.gaussianNext(), stream.drawCount());
            } catch (RuntimeException exception) {
                throw new SnapshotRestoreException(SnapshotRestoreException.Code.RNG_MISMATCH,
                        "invalid RNG stream " + stream.streamId() + ": " + message(exception),
                        exception);
            }
        }
    }

    private static void validatePendingQueues(GameSessionSnapshot snapshot) {
        List<GameSessionSnapshot.PendingObservationSnapshot> root =
                canonicalPending(snapshot.pendingObservations());
        List<GameSessionSnapshot.PendingObservationSnapshot> nested = new ArrayList<>();
        for (GameSessionSnapshot.GoalBeliefRiskSnapshot actor : snapshot.goalBeliefRisk()) {
            for (GameSessionSnapshot.PendingObservationSnapshot item
                    : actor.beliefRuntime().currentTickQueue()) {
                nested.add(item);
            }
            for (GameSessionSnapshot.PendingObservationSnapshot item
                    : actor.beliefRuntime().nextTickQueue()) {
                nested.add(item);
            }
        }
        if (!root.equals(canonicalPending(nested))) {
            fail(SnapshotRestoreException.Code.INVALID_BELIEF,
                    "root pending observations differ from actor belief queues");
        }
        for (GameSessionSnapshot.PendingObservationSnapshot pending : root) {
            if (pending.deliveryTick() <= pending.sourceTick()) {
                fail(SnapshotRestoreException.Code.INVALID_BELIEF,
                        "pending observation must be delivered after its source tick");
            }
        }
    }

    private static List<GameSessionSnapshot.PendingObservationSnapshot> canonicalPending(
            List<GameSessionSnapshot.PendingObservationSnapshot> source) {
        return source.stream().sorted(java.util.Comparator
                .comparing(GameSessionSnapshot.PendingObservationSnapshot::actorId)
                .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::deliveryTick)
                .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::sourceTick)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::sourceIdentity)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::semantic)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::kind)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::side)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::orderType)
                .thenComparingDouble(GameSessionSnapshot.PendingObservationSnapshot::price)
                .thenComparingInt(GameSessionSnapshot.PendingObservationSnapshot::quantity)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::accepted))
                .toList();
    }

    private static void validateModeShapes(GameSessionSnapshot snapshot, boolean validationOnly) {
        snapshot.actorRuntimes().forEach(actor -> {
            boolean depthV2 = containsDepthV2Mode(actor.activeMode());
            if (depthV2 && (!validationOnly
                    || snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2
                    || !"actor.lao_wang".equals(actor.actorId()))) {
                fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                        "GOAL_AWARE_DEPTH_V2 snapshots are not supported");
            }
        });
        snapshot.goalBeliefRisk().forEach(actor -> {
            boolean depthV2 = containsDepthV2Mode(actor.activeMode());
            if (depthV2 && (!validationOnly
                    || snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2
                    || !"actor.lao_wang".equals(actor.actorId()))) {
                fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                        "GOAL_AWARE_DEPTH_V2 snapshots are not supported");
            }
            String mode = actor.beliefRuntime().activeMode().toUpperCase(Locale.ROOT);
            String requestedMode = actor.beliefRuntime().requestedMode().toUpperCase(Locale.ROOT);
            if ((isDepthV2Mode(mode) || isDepthV2Mode(requestedMode))
                    && (!validationOnly
                            || snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2
                            || !"actor.lao_wang".equals(actor.actorId()))) {
                fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                        "GOAL_AWARE_DEPTH_V2 snapshots are not supported");
            }
            try {
                BeliefRuntimeMode.valueOf(mode);
            } catch (IllegalArgumentException exception) {
                // Black Shark has its own enum but the names are intentionally
                // identical.  The restore coordinator validates the actor
                // specific enum later; this only rejects unknown vocabulary.
                if (!Set.of("BELIEF_OFF", "OBSERVE_ONLY", "GOAL_SHADOW", "GOAL_AWARE",
                        "GOAL_AWARE_DEPTH_V2")
                        .contains(mode)) {
                    throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_BELIEF,
                            "unknown belief mode: " + mode, exception);
                }
            }
        });
    }

    private static boolean containsDepthV2Mode(String value) {
        return java.util.Arrays.stream(value.toUpperCase(Locale.ROOT).split("\\|", -1))
                .anyMatch(GameSessionSnapshotPreValidator::isDepthV2Mode);
    }

    private static boolean isDepthV2Mode(String value) {
        return "GOAL_AWARE_DEPTH_V2".equals(value);
    }

    private static void fail(SnapshotRestoreException.Code code, String message) {
        throw new SnapshotRestoreException(code, message);
    }

    private static String message(RuntimeException exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }
}
