package StockMainAction.model;

/**
 * Black Shark compatibility support. The implementation is inherited from
 * the common institutional runtime boundary; only the actor-facing reason is
 * retained for existing diagnostics and rollback tests.
 */
public final class BlackSharkRuntimeSupport extends InstitutionalRuntimeSupport {
    public BlackSharkRuntimeSupport(
            String actorAgentId, InstitutionalLegacyCadenceAdapter cadence) {
        super(actorAgentId, cadence, "Black Shark");
    }

    @Override
    public synchronized String noActiveGoalReason() {
        return "Black Shark candidate has no active Goal";
    }
}
