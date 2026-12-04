package StockMainAction.model;

import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Fixed-purpose detached schema-2 recapture check. It deliberately returns no
 * snapshot or capability and accepts no caller-supplied capture operation.
 */
public final class DetachedSchema2RecaptureVerifier {
    private DetachedSchema2RecaptureVerifier() { }

    public static void verify(StockMarketModel detached, GameSessionSnapshot source) {
        Objects.requireNonNull(detached, "detached");
        Objects.requireNonNull(source, "source");
        if (source.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            throw new IllegalArgumentException("schema-2 source snapshot is required");
        }
        try {
            GameSessionSnapshot recaptured = detached.captureDetachedSnapshotForValidationOnly();
            GameSessionSnapshotValidator.validate(source);
            GameSessionSnapshotValidator.validate(recaptured);
            if (recaptured.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2
                    || !source.semanticFingerprint().equals(recaptured.semanticFingerprint())
                    || !sameDiagnosticSubmissionId(source, recaptured)
                    || !sameWorkingOrderIds(source, recaptured)
                    || !sameTransactionIds(source, recaptured)
                    || !sameActorOrderTrackingIds(source, recaptured)) {
                throw new IllegalStateException("detached schema-2 recapture did not match source");
            }
        } catch (RuntimeException exception) {
            throw new IllegalStateException("detached schema-2 recapture validation failed");
        }
    }

    private static boolean sameDiagnosticSubmissionId(
            GameSessionSnapshot left, GameSessionSnapshot right) {
        return Objects.equals(diagnosticSubmissionId(left), diagnosticSubmissionId(right));
    }

    private static String diagnosticSubmissionId(GameSessionSnapshot snapshot) {
        LaoWangRuntime.ContinuationState state = snapshot.laoWangDepthV2Continuation().state();
        var execution = state.supportState().snapshot().lastExecution();
        if (execution == null || execution.result() == null || execution.result().submission() == null) {
            return null;
        }
        return execution.result().submission().orderId();
    }

    private static boolean sameWorkingOrderIds(
            GameSessionSnapshot left, GameSessionSnapshot right) {
        Map<Long, String> leftIds = orderIdsBySequence(left);
        Map<Long, String> rightIds = orderIdsBySequence(right);
        return leftIds.equals(rightIds);
    }

    private static Map<Long, String> orderIdsBySequence(GameSessionSnapshot snapshot) {
        Map<Long, String> ids = new TreeMap<>();
        snapshot.orderBook().workingOrders().forEach(order -> ids.put(order.sequence(), order.orderId()));
        return ids;
    }

    private static boolean sameTransactionIds(
            GameSessionSnapshot left, GameSessionSnapshot right) {
        return left.transactionJournal().records().stream()
                        .map(GameSessionSnapshot.TransactionRecordSnapshot::transactionId).toList()
                .equals(right.transactionJournal().records().stream()
                        .map(GameSessionSnapshot.TransactionRecordSnapshot::transactionId).toList());
    }

    private static boolean sameActorOrderTrackingIds(
            GameSessionSnapshot left, GameSessionSnapshot right) {
        Map<String, GameSessionSnapshot.ActorRuntimeSnapshot> rightByActor = right.actorRuntimes().stream()
                .collect(java.util.stream.Collectors.toMap(
                        GameSessionSnapshot.ActorRuntimeSnapshot::actorId, item -> item));
        for (GameSessionSnapshot.ActorRuntimeSnapshot actor : left.actorRuntimes()) {
            GameSessionSnapshot.ActorRuntimeSnapshot other = rightByActor.get(actor.actorId());
            if (other == null
                    || !actor.continuation().trackedOrderAgesMillis()
                            .equals(other.continuation().trackedOrderAgesMillis())
                    || !actor.continuation().managedOrderPlacementTicks()
                            .equals(other.continuation().managedOrderPlacementTicks())) {
                return false;
            }
        }
        return rightByActor.size() == left.actorRuntimes().size();
    }
}
