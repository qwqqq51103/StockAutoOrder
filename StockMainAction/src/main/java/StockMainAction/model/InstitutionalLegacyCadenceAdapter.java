package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Stock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;

/**
 * Actor-scoped Institutional legacy cadence and maintenance boundary.
 *
 * <p>This deliberately does not implement the Kevin cadence contract. It
 * preserves the legacy cooldown decrement, stale-order random gate and price
 * distance rule without adding rejection backoff or generic cadence state.</p>
 */
public final class InstitutionalLegacyCadenceAdapter {
    private static final double STALE_CANCEL_GATE = .30;
    private static final double STALE_PRICE_DISTANCE = .012;

    private final InstitutionalTraderAI owner;
    private final OrderBook orderBook;
    private final Stock stock;
    private final Random random;
    private final Map<Long, Integer> firstSeenTicks = new HashMap<>();

    public InstitutionalLegacyCadenceAdapter(
            InstitutionalTraderAI owner, OrderBook orderBook, Stock stock, Random random) {
        this.owner = Objects.requireNonNull(owner, "owner");
        this.orderBook = Objects.requireNonNull(orderBook, "orderBook");
        this.stock = Objects.requireNonNull(stock, "stock");
        this.random = Objects.requireNonNull(random, "random");
    }

    public Gate beforeSourceEvaluation() {
        int tick = owner.currentTick();
        InstitutionalOpenOrderSnapshot beforeMaintenance = snapshotAt(tick);
        int cooldownBefore = owner.cooldownValue();
        if (owner.consumeCooldownForRuntime()) {
            return publish(new Gate(false, "LEGACY_COOLDOWN", cooldownBefore,
                    owner.cooldownValue(), false, 0, List.of(), snapshotAt(tick)));
        }
        if (stock.getPrice() <= 0.0) {
            return publish(new Gate(false, "INVALID_MARKET", cooldownBefore,
                    owner.cooldownValue(), false, 0, List.of(), snapshotAt(tick)));
        }

        double beforeRandom = random.nextDouble();
        if (beforeRandom > STALE_CANCEL_GATE) {
            return publish(new Gate(true, "SOURCE_ALLOWED", cooldownBefore,
                    owner.cooldownValue(), false, 0, List.of(), snapshotAt(tick)));
        }

        int cancelled = 0;
        double price = stock.getPrice();
        List<CancellationTrace> attempts = new ArrayList<>();
        for (Order order : java.util.List.copyOf(orderBook.getBuyOrders())) {
            if (isStaleOwned(order, price)) {
                boolean result = orderBook.cancelOrder(order.getId());
                if (result) cancelled++;
                attempts.add(new CancellationTrace(tick, order.getSequence(), order.getSide(),
                        order.getOrderType(), ageOf(order, tick), distance(order, price),
                        true, true, result, order.getVolume()));
            }
        }
        for (Order order : java.util.List.copyOf(orderBook.getSellOrders())) {
            if (isStaleOwned(order, price)) {
                boolean result = orderBook.cancelOrder(order.getId());
                if (result) cancelled++;
                attempts.add(new CancellationTrace(tick, order.getSequence(), order.getSide(),
                        order.getOrderType(), ageOf(order, tick), distance(order, price),
                        true, true, result, order.getVolume()));
            }
        }
        InstitutionalOpenOrderSnapshot afterMaintenance = snapshotAt(tick);
        List<CancellationTrace> completedAttempts = attempts.stream()
                .map(attempt -> attempt.withRemainingVolume(remainingVolume(
                        afterMaintenance, attempt.orderSequence())))
                .toList();
        return publish(new Gate(true, "SOURCE_ALLOWED", cooldownBefore,
                owner.cooldownValue(), true, cancelled, completedAttempts, afterMaintenance));
    }

    public InstitutionalOpenOrderSnapshot snapshot() {
        return snapshotAt(owner.currentTick());
    }

    List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge>
            snapshotFirstSeenTicksForCareerOwner(
                    StockMarketModel.CareerInstitutionalCoreDecisionCapturePermit permit) {
        Objects.requireNonNull(permit, "permit");
        if (!permit.authorizesCadenceRead(owner)) {
            throw new IllegalStateException(
                    "Career institutional cadence capture is not authorized");
        }
        return copyFirstSeenTicks();
    }

    List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge>
            snapshotFirstSeenTicksForCareerReadback() {
        return copyFirstSeenTicks();
    }

    private List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge> copyFirstSeenTicks() {
        List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge> entries =
                new ArrayList<>(firstSeenTicks.size());
        for (Map.Entry<Long, Integer> entry : firstSeenTicks.entrySet()) {
            Long sequence = entry.getKey();
            Integer firstSeenTick = entry.getValue();
            if (sequence == null || firstSeenTick == null
                    || sequence < 1L || firstSeenTick < 0) {
                throw new IllegalStateException(
                        "Career institutional cadence state is invalid");
            }
            entries.add(new CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge(
                    sequence, firstSeenTick));
        }
        entries.sort(java.util.Comparator.comparingLong(
                CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge::orderSequence));
        return List.copyOf(entries);
    }

    void validateFirstSeenTicksForCareerRestore(
            List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge> entries,
            int restoreTick) {
        Objects.requireNonNull(entries, "entries");
        if (restoreTick < 0) {
            throw new IllegalArgumentException("Career institutional restore tick is invalid");
        }
        Map<Long, Integer> restored = new HashMap<>();
        for (CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge entry : entries) {
            if (entry == null || entry.orderSequence() < 1L || entry.firstSeenTick() < 0
                    || entry.firstSeenTick() > restoreTick
                    || restored.putIfAbsent(entry.orderSequence(), entry.firstSeenTick()) != null) {
                throw new IllegalArgumentException(
                        "Career institutional cadence restore state is invalid");
            }
        }
    }

    void restoreFirstSeenTicksForCareerOwner(
            List<CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge> entries,
            int restoreTick) {
        validateFirstSeenTicksForCareerRestore(entries, restoreTick);
        Map<Long, Integer> restored = new HashMap<>();
        for (CareerInstitutionalCoreOwnerSnapshot.FirstSeenOrderAge entry : entries) {
            restored.put(entry.orderSequence(), entry.firstSeenTick());
        }
        firstSeenTicks.clear();
        firstSeenTicks.putAll(restored);
    }

    private InstitutionalOpenOrderSnapshot snapshotAt(int tick) {
        InstitutionalOpenOrderSnapshot snapshot = InstitutionalOpenOrderSnapshot.ownedBy(orderBook, owner);
        java.util.Set<Long> activeSequences = new HashSet<>();
        for (InstitutionalOpenOrderSnapshot.OwnedOrder order : snapshot.allOrders()) {
            activeSequences.add(order.sequence());
            firstSeenTicks.putIfAbsent(order.sequence(), tick);
        }
        firstSeenTicks.keySet().removeIf(sequence -> !activeSequences.contains(sequence));
        return snapshot;
    }

    private Gate publish(Gate gate) {
        owner.recordCadenceGate(gate);
        return gate;
    }

    private int ageOf(Order order, int tick) {
        return Math.max(0, tick - firstSeenTicks.getOrDefault(order.getSequence(), tick));
    }

    private static double distance(Order order, double price) {
        return Math.abs(order.getPrice() - price) / price;
    }

    private static int remainingVolume(
            InstitutionalOpenOrderSnapshot snapshot, long sequence) {
        return snapshot.allOrders().stream()
                .filter(order -> order.sequence() == sequence)
                .mapToInt(InstitutionalOpenOrderSnapshot.OwnedOrder::remainingVolume)
                .findFirst().orElse(0);
    }

    private boolean isStaleOwned(Order order, double price) {
        return order.getTrader() == owner
                && Math.abs(order.getPrice() - price) / price > STALE_PRICE_DISTANCE;
    }

    public record Gate(
            boolean sourceAllowed,
            String reasonCode,
            int cooldownBefore,
            int cooldownAfterEntry,
            boolean cancellationGateOpened,
            int cancelledOrderCount,
            List<CancellationTrace> cancellationAttempts,
            InstitutionalOpenOrderSnapshot ownedOrdersAfterMaintenance) {
        public Gate {
            reasonCode = reasonCode == null ? "" : reasonCode;
            if (cooldownBefore < -1 || cooldownAfterEntry < -1 || cancelledOrderCount < 0) {
                throw new IllegalArgumentException("invalid institutional cadence evidence");
            }
            cancellationAttempts = cancellationAttempts == null
                    ? List.of() : List.copyOf(cancellationAttempts);
            ownedOrdersAfterMaintenance = Objects.requireNonNull(
                    ownedOrdersAfterMaintenance, "ownedOrdersAfterMaintenance");
        }

        /** One actor-owned random gate draw occurs only when source is reached. */
        public int randomDrawCount() {
            return "SOURCE_ALLOWED".equals(reasonCode) ? 1 : 0;
        }
    }

    /** Read-only stale-order cancellation evidence; it has no effect on cadence. */
    public record CancellationTrace(
            int tick,
            long orderSequence,
            OrderSide side,
            OrderType orderType,
            int ageTicks,
            double priceDistance,
            boolean eligible,
            boolean cancellationGateOpened,
            boolean cancelResult,
            int remainingVolume) {
        public CancellationTrace {
            if (tick < 0 || orderSequence < 0 || ageTicks < 0 || remainingVolume < 0
                    || side == null || orderType == null
                    || !Double.isFinite(priceDistance) || priceDistance < 0) {
                throw new IllegalArgumentException("invalid institutional cancellation evidence");
            }
        }

        CancellationTrace withRemainingVolume(int value) {
            return new CancellationTrace(tick, orderSequence, side, orderType, ageTicks,
                    priceDistance, eligible, cancellationGateOpened, cancelResult,
                    Math.max(0, value));
        }
    }
}
