package StockMainAction.model;

import StockMainAction.model.core.OrderSide;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Internal revision-3 envelope retaining E3B.3 events and safe-release high-water evidence. */
public final class CareerPlayerLimitOrderContinuationOwnerSnapshot {
    public static final int REVISION = 3;

    public record ActiveOrder(String orderId, long orderBookSequence, long intentSequence,
            OrderSide side, double submittedPrice, double adjustedPrice, int originalQuantity) {
        public ActiveOrder {
            if (orderId == null || orderId.isBlank() || orderBookSequence <= 0
                    || intentSequence <= 0 || side == null
                    || !Double.isFinite(submittedPrice) || submittedPrice <= 0.0
                    || !Double.isFinite(adjustedPrice) || adjustedPrice <= 0.0
                    || originalQuantity <= 0) {
                throw new IllegalArgumentException("Career active player LIMIT metadata is invalid");
            }
        }
    }

    private final CareerPlayerLimitOrderOwnerSnapshot revision1Owner;
    private final List<ActiveOrder> activeOrders;
    private final long safeReleasedEventCount;
    private final long safeReleasedIntentCount;

    CareerPlayerLimitOrderContinuationOwnerSnapshot(
            CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity identity,
            CareerPlayerLimitOrderHistoryOwner.ContinuationSnapshot source) {
        Objects.requireNonNull(identity, "identity");
        Objects.requireNonNull(source, "source");
        this.revision1Owner = new CareerPlayerLimitOrderOwnerSnapshot(identity, source.owner());
        this.activeOrders = source.activeOrders().stream()
                .map(entry -> new ActiveOrder(entry.key().orderId(),
                        entry.key().orderBookSequence(), entry.intentSequence(), entry.side(),
                        entry.submittedPrice(), entry.adjustedPrice(), entry.originalQuantity()))
                .toList();
        this.safeReleasedEventCount = source.safeReleasedEventCount();
        this.safeReleasedIntentCount = source.safeReleasedIntentCount();
        Set<CareerPlayerLimitOrderHistoryOwner.OrderKey> keys = new HashSet<>();
        for (ActiveOrder active : activeOrders) {
            CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                    new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                            active.orderId(), active.orderBookSequence());
            if (!keys.add(key)) {
                throw new IllegalArgumentException("Career active player LIMIT key is duplicated");
            }
        }
        if (!hasValidSafeReleaseAccounting()) {
            throw new IllegalArgumentException(
                    "Career player LIMIT safe-release evidence is incomplete");
        }
    }

    public CareerPlayerLimitOrderOwnerSnapshot revision1Owner() { return revision1Owner; }
    public CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity captureIdentity() {
        return revision1Owner.captureIdentity();
    }
    public int revision() { return REVISION; }
    public List<ActiveOrder> activeOrders() { return activeOrders; }
    public long safeReleasedEventCount() { return safeReleasedEventCount; }
    public long safeReleasedIntentCount() { return safeReleasedIntentCount; }

    boolean hasValidSafeReleaseAccounting() {
        CareerPlayerLimitOrderOwnerSnapshot owner = revision1Owner;
        if (owner.coverageStatus() != CareerPlayerLimitOrderOwnerSnapshot.CoverageStatus.COMPLETE
                || owner.lastIntentSequence() < 0 || owner.lastEventSequence() < 0
                || safeReleasedEventCount < 0 || safeReleasedIntentCount < 0
                || safeReleasedIntentCount > safeReleasedEventCount) return false;
        long expectedEventHighWater;
        try {
            expectedEventHighWater = Math.addExact(
                    (long) owner.events().size(), safeReleasedEventCount);
        } catch (ArithmeticException overflow) {
            return false;
        }
        if (expectedEventHighWater != owner.lastEventSequence()) return false;

        Set<Long> publishedIntents = new HashSet<>();
        Map<CareerPlayerLimitOrderHistoryOwner.OrderKey,
                CareerPlayerLimitOrderOwnerSnapshot.Event> acceptedOrders = new HashMap<>();
        Map<CareerPlayerLimitOrderHistoryOwner.OrderKey, Integer> remainingByOrder =
                new HashMap<>();
        long previousEventSequence = 0L;
        for (CareerPlayerLimitOrderOwnerSnapshot.Event event : owner.events()) {
            if (event.eventSequence() <= previousEventSequence
                    || event.eventSequence() > owner.lastEventSequence()
                    || event.intentSequence() > owner.lastIntentSequence()
                    || event.eventSequence() < event.intentSequence()) return false;
            previousEventSequence = event.eventSequence();
            switch (event.kind()) {
                case REJECTED -> {
                    if (!publishedIntents.add(event.intentSequence())) return false;
                }
                case ACCEPTED -> {
                    if (!publishedIntents.add(event.intentSequence())) return false;
                    CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                            new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                                    event.orderId(), event.orderBookSequence());
                    if (acceptedOrders.put(key, event) != null
                            || remainingByOrder.put(key, event.originalQuantity()) != null) {
                        return false;
                    }
                }
                case FILL, CANCELLED -> {
                    CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                            new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                                    event.orderId(), event.orderBookSequence());
                    CareerPlayerLimitOrderOwnerSnapshot.Event accepted = acceptedOrders.get(key);
                    Integer before = remainingByOrder.get(key);
                    if (accepted == null || before == null
                            || accepted.intentSequence() != event.intentSequence()
                            || accepted.side() != event.side()
                            || Double.compare(accepted.submittedPrice(), event.submittedPrice()) != 0
                            || Double.compare(accepted.adjustedPrice(), event.adjustedPrice()) != 0
                            || accepted.originalQuantity() != event.originalQuantity()) return false;
                    if (event.kind() == CareerPlayerLimitOrderOwnerSnapshot.EventKind.FILL) {
                        int after = before - event.fillQuantity();
                        if (after < 0 || after != event.remainingQuantity()) return false;
                        if (after == 0) remainingByOrder.remove(key);
                        else remainingByOrder.put(key, after);
                    } else {
                        if (event.remainingQuantity() != before) return false;
                        remainingByOrder.remove(key);
                    }
                }
            }
        }
        try {
            if (Math.addExact((long) publishedIntents.size(), safeReleasedIntentCount)
                    != owner.lastIntentSequence()) return false;
        } catch (ArithmeticException overflow) {
            return false;
        }
        if (remainingByOrder.size() != activeOrders.size()) return false;
        for (ActiveOrder active : activeOrders) {
            CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                    new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                            active.orderId(), active.orderBookSequence());
            CareerPlayerLimitOrderOwnerSnapshot.Event accepted = acceptedOrders.get(key);
            if (!remainingByOrder.containsKey(key) || accepted == null
                    || accepted.intentSequence() != active.intentSequence()
                    || accepted.side() != active.side()
                    || Double.compare(accepted.submittedPrice(), active.submittedPrice()) != 0
                    || Double.compare(accepted.adjustedPrice(), active.adjustedPrice()) != 0
                    || accepted.originalQuantity() != active.originalQuantity()) return false;
        }
        return true;
    }
}
