package StockMainAction.model.agent;

import StockMainAction.model.account.AccountSnapshot;
import java.util.Collection;
import java.util.Objects;
import java.util.Optional;

/**
 * Shared, read-only post-settlement observation sequence for named actors.
 *
 * <p>The helper only invokes the runtime's settlement callback and records
 * snapshots already committed by the existing market pipeline. It does not
 * process orders, write accounting truth, create transactions, or change a
 * Goal outside the runtime contract.</p>
 */
public final class NamedAgentSettlementObserver {
    private NamedAgentSettlementObserver() { }

    public static Optional<GoalProgress> observe(
            NamedAgentRuntime runtime,
            AccountSnapshot settledAccount,
            double settledPrice,
            int tick,
            Collection<String> ownedOpenOrderIds) {
        Objects.requireNonNull(runtime, "runtime");
        Objects.requireNonNull(settledAccount, "settledAccount");
        Objects.requireNonNull(ownedOpenOrderIds, "ownedOpenOrderIds");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        Optional<GoalProgress> progress = runtime.onAfterSettlement(settledAccount, tick);
        runtime.recordAccountObservation(tick, settledPrice, settledAccount);
        runtime.recordOpenOrderIds(ownedOpenOrderIds, tick);
        return progress;
    }
}
