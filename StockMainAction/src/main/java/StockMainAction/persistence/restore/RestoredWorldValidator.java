package StockMainAction.persistence.restore;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.DetachedSchema2RecaptureVerifier;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Trader;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;
import StockMainAction.persistence.diagnostic.SnapshotStructuralDiff;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Cross-domain proof for a detached reconstructed world.
 *
 * <p>This validator observes the new graph only.  It does not advance the
 * market, submit an order, settle a trade, allocate a sequence, or repair a
 * mismatch.  The capture/recapture fingerprint is the canonical DTO-level
 * proof; the identity checks below protect the stronger runtime invariant that
 * every reconstructed actor uses one existing account object and every
 * working order points back to one of those accounts.</p>
 */
public final class RestoredWorldValidator {
    /** Explicit opt-in for bounded diagnostics; normal production errors stay concise. */
    public static final String STRUCTURAL_DIFF_PROPERTY =
            "stock.persistence.restore.structuralDiff";

    private RestoredWorldValidator() { }

    public static Result validate(StockMarketModel restored,
            GameSessionSnapshot source) {
        Objects.requireNonNull(restored, "restored");
        Objects.requireNonNull(source, "source");
        if (source.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.UNSUPPORTED_SCHEMA,
                    "public restored-world validation supports schema 1 only");
        }
        try {
            validateActorAccountGraph(restored);
            validateWorkingOrderAccountGraph(restored);
            GameSessionSnapshot roundTrip = restored.captureSnapshot();
            GameSessionSnapshotValidator.validate(roundTrip);
            String sourceFingerprint = source.semanticFingerprint();
            String restoredFingerprint = roundTrip.semanticFingerprint();
            if (!sourceFingerprint.equals(restoredFingerprint)) {
                String diagnostic = "";
                if (Boolean.getBoolean(STRUCTURAL_DIFF_PROPERTY)) {
                    diagnostic = "; structuralDiff=" + SnapshotStructuralDiff.format(
                            SnapshotStructuralDiff.compare(source, roundTrip, 20));
                }
                throw new SnapshotRestoreException(
                        SnapshotRestoreException.Code.CROSS_DOMAIN_MISMATCH,
                        "capture/restore/recapture fingerprint mismatch; source="
                                + sourceFingerprint + ", restored=" + restoredFingerprint + diagnostic);
            }
            return new Result(roundTrip, restoredFingerprint);
        } catch (SnapshotRestoreException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(
                    SnapshotRestoreException.Code.CROSS_DOMAIN_MISMATCH,
                    "restored world could not be validated: " + message(exception), exception);
        }
    }

    /** Fixed validation-only path; schema-2 recapture data never escapes this method. */
    static void validateSchema2(StockMarketModel restored, GameSessionSnapshot source) {
        Objects.requireNonNull(restored, "restored");
        Objects.requireNonNull(source, "source");
        if (source.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.UNSUPPORTED_SCHEMA,
                    "schema 2 is required for validation-only restored-world checks");
        }
        try {
            validateActorAccountGraph(restored);
            validateWorkingOrderAccountGraph(restored);
            DetachedSchema2RecaptureVerifier.verify(restored, source);
        } catch (SnapshotRestoreException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(
                    SnapshotRestoreException.Code.CROSS_DOMAIN_MISMATCH,
                    "detached schema-2 world validation failed");
        }
    }

    private static void validateActorAccountGraph(StockMarketModel model) {
        List<Trader> actors = new ArrayList<>();
        actors.add(model.getMainForce());
        actors.addAll(model.getMarketMakers());
        actors.addAll(model.getNoiseTraders());
        actors.addAll(model.getInstitutionalInvestors());
        actors.addAll(model.getRetailInvestors());
        actors.add(model.getUserInvestor());

        IdentityHashMap<Trader, String> seenActors = new IdentityHashMap<>();
        IdentityHashMap<UserAccount, String> seenAccounts = new IdentityHashMap<>();
        for (Trader actor : actors) {
            if (actor == null || actor.getAccount() == null) {
                throw new IllegalStateException("detached actor/account graph contains null");
            }
            String actorLabel = actor.getTraderType();
            if (seenActors.put(actor, actorLabel) != null) {
                throw new IllegalStateException("detached graph contains duplicate actor object");
            }
            String previousOwner = seenAccounts.put(actor.getAccount(), actorLabel);
            if (previousOwner != null) {
                throw new IllegalStateException(
                        "detached graph contains a shared account object: " + actorLabel);
            }
        }
    }

    private static void validateWorkingOrderAccountGraph(StockMarketModel model) {
        IdentityHashMap<UserAccount, Boolean> accounts = new IdentityHashMap<>();
        List<Trader> actors = new ArrayList<>();
        actors.add(model.getMainForce());
        actors.addAll(model.getMarketMakers());
        actors.addAll(model.getNoiseTraders());
        actors.addAll(model.getInstitutionalInvestors());
        actors.addAll(model.getRetailInvestors());
        actors.add(model.getUserInvestor());
        for (Trader actor : actors) accounts.put(actor.getAccount(), Boolean.TRUE);

        List<Order> working = new ArrayList<>(model.getOrderBook().getBuyOrders());
        working.addAll(model.getOrderBook().getSellOrders());
        for (Order order : working) {
            if (order.getTrader() == null || order.getTraderAccount() == null
                    || !accounts.containsKey(order.getTraderAccount())
                    || order.getTrader().getAccount() != order.getTraderAccount()) {
                throw new IllegalStateException(
                        "working order is not bound to a detached actor account: " + order.getId());
            }
        }
    }

    private static String message(RuntimeException exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    public record Result(GameSessionSnapshot restoredSnapshot,
            String restoredFingerprint) {
        public Result {
            Objects.requireNonNull(restoredSnapshot, "restoredSnapshot");
            Objects.requireNonNull(restoredFingerprint, "restoredFingerprint");
        }
    }
}
