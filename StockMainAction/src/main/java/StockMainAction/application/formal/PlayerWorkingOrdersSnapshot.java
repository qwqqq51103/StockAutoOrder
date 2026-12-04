package StockMainAction.application.formal;

import StockMainAction.model.intelligence.PlayerWorkingOrdersFacts;
import java.util.List;
import java.util.Objects;

/** Generation-bound, detached snapshot of only the current player's working orders. */
public record PlayerWorkingOrdersSnapshot(
        long generation,
        List<FormalTradingViewSnapshot.WorkingOrder> workingOrders) {

    public PlayerWorkingOrdersSnapshot {
        if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        workingOrders = List.copyOf(Objects.requireNonNull(workingOrders, "workingOrders"));
        for (FormalTradingViewSnapshot.WorkingOrder order : workingOrders) {
            Objects.requireNonNull(order, "working order");
        }
    }

    public static PlayerWorkingOrdersSnapshot fromFacts(
            long generation, PlayerWorkingOrdersFacts facts) {
        Objects.requireNonNull(facts, "facts");
        return new PlayerWorkingOrdersSnapshot(generation,
                facts.workingOrders().stream()
                        .map(PlayerWorkingOrdersSnapshot::fromFact)
                        .toList());
    }

    private static FormalTradingViewSnapshot.WorkingOrder fromFact(
            PlayerWorkingOrdersFacts.WorkingOrder order) {
        return new FormalTradingViewSnapshot.WorkingOrder(
                order.orderId(), order.side(), order.orderType(), order.status(),
                order.price(), order.originalVolume(), order.remainingVolume(),
                order.sequence(), order.timestamp(), order.placementTick());
    }
}
