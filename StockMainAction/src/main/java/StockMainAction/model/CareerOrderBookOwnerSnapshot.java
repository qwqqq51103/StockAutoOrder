package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.MatchingMode;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Detached E3B active OrderBook state; not a complete Career continuation. */
public final class CareerOrderBookOwnerSnapshot {
    static final String PRODUCER_KIND = "CAREER_ORDER_BOOK";
    static final String PRODUCER_INSTANCE = "CAREER_ORDER_BOOK";
    static final int REVISION = 1;

    public enum CapabilityState { PRESENT }

    /** One immutable active order copied from the live book under its engine lock. */
    public record WorkingOrder(
            String orderId,
            String participantInstanceId,
            OrderSide side,
            OrderType orderType,
            double price,
            int originalQuantity,
            int remainingQuantity,
            OrderStatus status,
            long sequence,
            long timestamp,
            long logicalPlacementTick,
            boolean simulation) {
        public WorkingOrder {
            if (orderId == null || orderId.isBlank()
                    || participantInstanceId == null || participantInstanceId.isBlank()) {
                throw new IllegalArgumentException("Career working-order identity is invalid");
            }
            Objects.requireNonNull(side, "side");
            Objects.requireNonNull(orderType, "orderType");
            Objects.requireNonNull(status, "status");
            if (!Double.isFinite(price) || price <= 0.0
                    || originalQuantity <= 0 || remainingQuantity <= 0
                    || remainingQuantity > originalQuantity || sequence <= 0
                    || logicalPlacementTick < 0) {
                throw new IllegalArgumentException("Career working-order state is invalid");
            }
            if (orderType != OrderType.LIMIT
                    || (status != OrderStatus.OPEN && status != OrderStatus.PARTIALLY_FILLED)) {
                throw new IllegalArgumentException("Career active order type/status is invalid");
            }
            if ((status == OrderStatus.OPEN && remainingQuantity != originalQuantity)
                    || (status == OrderStatus.PARTIALLY_FILLED
                            && remainingQuantity >= originalQuantity)) {
                throw new IllegalArgumentException(
                        "Career active order status does not match its remaining quantity");
            }
        }
    }

    /** A price level in source iteration order; order list preserves the original FIFO queue. */
    public record PriceLevel(double price, List<WorkingOrder> orders) {
        public PriceLevel {
            if (!Double.isFinite(price) || price <= 0.0) {
                throw new IllegalArgumentException("Career order-book price level is invalid");
            }
            orders = List.copyOf(Objects.requireNonNull(orders, "orders"));
            if (orders.isEmpty()) {
                throw new IllegalArgumentException("Career order-book cannot retain an empty level");
            }
        }
    }

    private final CareerId careerId;
    private final long generation;
    private final int day;
    private final CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long phaseEpoch;
    private final int simulationTick;
    private final MatchingMode matchingMode;
    private final double maxMarketSlippageRatio;
    private final long lastAllocatedOrderSequence;
    private final List<PriceLevel> buyLevels;
    private final List<PriceLevel> sellLevels;

    private CareerOrderBookOwnerSnapshot(
            GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity,
            MatchingMode matchingMode, double maxMarketSlippageRatio,
            long lastAllocatedOrderSequence, List<PriceLevel> buyLevels,
            List<PriceLevel> sellLevels, int simulationTick) {
        Objects.requireNonNull(identity, "identity");
        this.matchingMode = Objects.requireNonNull(matchingMode, "matchingMode");
        if (!Double.isFinite(maxMarketSlippageRatio)
                || maxMarketSlippageRatio < 0.0 || maxMarketSlippageRatio > 0.5
                || lastAllocatedOrderSequence < 0 || simulationTick < 0
                || identity.simulationTick() != simulationTick) {
            throw new IllegalArgumentException("Career OrderBook capture state is invalid");
        }
        this.maxMarketSlippageRatio = maxMarketSlippageRatio;
        this.lastAllocatedOrderSequence = lastAllocatedOrderSequence;
        this.buyLevels = List.copyOf(Objects.requireNonNull(buyLevels, "buyLevels"));
        this.sellLevels = List.copyOf(Objects.requireNonNull(sellLevels, "sellLevels"));
        this.careerId = identity.careerId();
        this.generation = identity.generation();
        this.day = identity.day();
        this.phase = identity.phase();
        this.tradingTicksCompleted = identity.tradingTicksCompleted();
        this.phaseEpoch = identity.phaseEpoch();
        this.simulationTick = simulationTick;
        validateBook(this.buyLevels, this.sellLevels, lastAllocatedOrderSequence, simulationTick);
    }

    /** Constructs revision 1 only from a live book while its bound joint-capture permit is active. */
    public static CareerOrderBookOwnerSnapshot captureFromBook(
            OrderBook candidate, CareerParticipantAccountCapturePermit permit,
            GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity,
            MatchingMode matchingMode, double maxMarketSlippageRatio,
            long lastAllocatedOrderSequence, List<PriceLevel> buyLevels,
            List<PriceLevel> sellLevels, int simulationTick) {
        Objects.requireNonNull(permit, "permit").assertOrderBookCaptureAllowed(
                Objects.requireNonNull(candidate, "candidate"));
        return new CareerOrderBookOwnerSnapshot(identity, matchingMode, maxMarketSlippageRatio,
                lastAllocatedOrderSequence, buyLevels, sellLevels, simulationTick);
    }

    static CareerOrderBookOwnerSnapshot fromDecodedState(CareerId careerId, long generation,
            int day, CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch,
            int simulationTick, MatchingMode matchingMode, double maxMarketSlippageRatio,
            long lastAllocatedOrderSequence, List<PriceLevel> buyLevels,
            List<PriceLevel> sellLevels) {
        GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit.CaptureIdentity identity =
                new GameSessionRuntime.CareerParticipantAccountOwnerCapturePermit
                        .CaptureIdentity(careerId, generation, day, phase,
                                tradingTicksCompleted, phaseEpoch, simulationTick);
        return new CareerOrderBookOwnerSnapshot(identity, matchingMode,
                maxMarketSlippageRatio, lastAllocatedOrderSequence,
                buyLevels, sellLevels, simulationTick);
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return PRODUCER_KIND; }
    public String producerInstance() { return PRODUCER_INSTANCE; }
    public int revision() { return REVISION; }
    public CapabilityState capability() { return CapabilityState.PRESENT; }
    public long generation() { return generation; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int tradingTicksCompleted() { return tradingTicksCompleted; }
    public long phaseEpoch() { return phaseEpoch; }
    public int simulationTick() { return simulationTick; }
    public MatchingMode matchingMode() { return matchingMode; }
    public double maxMarketSlippageRatio() { return maxMarketSlippageRatio; }
    public long lastAllocatedOrderSequence() { return lastAllocatedOrderSequence; }
    public List<PriceLevel> buyLevels() { return buyLevels; }
    public List<PriceLevel> sellLevels() { return sellLevels; }

    /** Validates order reservations against accounts captured in the same exclusive cut. */
    void assertReservationsMatch(CareerParticipantAccountOwnerSnapshot accounts) {
        Objects.requireNonNull(accounts, "accounts");
        if (!hasSameCaptureStamp(accounts)) {
            throw new IllegalStateException("Career OrderBook/account capture stamps differ");
        }
        Map<String, long[]> expected = new HashMap<>();
        for (CareerParticipantAccountOwnerSnapshot.ParticipantAccount account
                : accounts.participantAccounts()) {
            expected.put(account.participantInstanceId(), new long[2]);
        }
        accumulateReservations(buyLevels, expected);
        accumulateReservations(sellLevels, expected);
        for (CareerParticipantAccountOwnerSnapshot.ParticipantAccount account
                : accounts.participantAccounts()) {
            long[] reservations = expected.get(account.participantInstanceId());
            AccountSnapshot state = account.accountState();
            if (reservations == null || reservations[0] != state.frozenCashCents()
                    || reservations[1] != state.frozenStocks()) {
                throw new IllegalStateException(
                        "Career working-order reservations differ from account frozen assets");
            }
        }
    }

    private boolean hasSameCaptureStamp(CareerParticipantAccountOwnerSnapshot accounts) {
        return careerId.equals(accounts.careerId()) && generation == accounts.generation()
                && day == accounts.day() && phase == accounts.phase()
                && tradingTicksCompleted == accounts.tradingTicksCompleted()
                && phaseEpoch == accounts.phaseEpoch()
                && simulationTick == accounts.simulationTick();
    }

    private static void accumulateReservations(List<PriceLevel> levels, Map<String, long[]> totals) {
        for (PriceLevel level : levels) {
            for (WorkingOrder order : level.orders()) {
                long[] owner = totals.get(order.participantInstanceId());
                if (owner == null) {
                    throw new IllegalStateException("Career order participant is not in the roster");
                }
                if (order.side() == OrderSide.BUY) {
                    owner[0] = Math.addExact(owner[0], reservedCashCents(order));
                } else {
                    owner[1] = Math.addExact(owner[1], order.remainingQuantity());
                }
            }
        }
    }

    private static long reservedCashCents(WorkingOrder order) {
        BigDecimal priceCents = BigDecimal.valueOf(order.price()).movePointRight(2);
        long centsPerShare;
        long exactReservation;
        try {
            centsPerShare = priceCents.longValueExact();
            exactReservation = Math.multiplyExact(
                    centsPerShare, (long) order.remainingQuantity());
        } catch (ArithmeticException invalid) {
            throw new IllegalStateException(
                    "Career working-order reservation amount is invalid", invalid);
        }
        double ledgerAmount = order.price() * order.remainingQuantity();
        if (!Double.isFinite(ledgerAmount) || ledgerAmount <= 0.0) {
            throw new IllegalStateException("Career working-order reservation amount is invalid");
        }
        long ledgerReservation;
        try {
            ledgerReservation = BigDecimal.valueOf(ledgerAmount).setScale(2, RoundingMode.HALF_UP)
                    .movePointRight(2).longValueExact();
        } catch (ArithmeticException invalid) {
            throw new IllegalStateException(
                    "Career working-order ledger reservation amount is invalid", invalid);
        }
        if (exactReservation != ledgerReservation) {
            throw new IllegalStateException(
                    "Career working-order price does not reproduce its ledger reservation");
        }
        return exactReservation;
    }

    private static void validateBook(List<PriceLevel> buys, List<PriceLevel> sells,
            long highWater, int simulationTick) {
        Set<String> ids = new HashSet<>();
        Set<Long> sequences = new HashSet<>();
        validateSide(buys, OrderSide.BUY, true, ids, sequences, highWater, simulationTick);
        validateSide(sells, OrderSide.SELL, false, ids, sequences, highWater, simulationTick);
    }

    private static void validateSide(List<PriceLevel> levels, OrderSide side, boolean descending,
            Set<String> ids, Set<Long> sequences, long highWater, int simulationTick) {
        double previousPrice = 0.0;
        long previousSequence = 0L;
        boolean firstLevel = true;
        for (PriceLevel level : levels) {
            if (!firstLevel && (descending
                    ? Double.compare(previousPrice, level.price()) <= 0
                    : Double.compare(previousPrice, level.price()) >= 0)) {
                throw new IllegalStateException("Career price levels are not in source priority order");
            }
            firstLevel = false;
            previousPrice = level.price();
            previousSequence = 0L;
            for (WorkingOrder order : level.orders()) {
                if (order.side() != side || Double.compare(order.price(), level.price()) != 0
                        || order.logicalPlacementTick() > simulationTick
                        || order.sequence() > highWater
                        || order.sequence() <= previousSequence
                        || !ids.add(order.orderId()) || !sequences.add(order.sequence())) {
                    throw new IllegalStateException("Career working-order queue is inconsistent");
                }
                previousSequence = order.sequence();
            }
        }
    }
}
