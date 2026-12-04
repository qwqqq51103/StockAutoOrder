package StockMainAction.model;

import StockMainAction.model.CareerOrderBookOwnerSnapshot.WorkingOrder;
import StockMainAction.model.CareerPlayerLimitOrderContinuationOwnerSnapshot.ActiveOrder;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Detached common cut for committed trades, accounts, the active book, and player LIMIT history. */
public final class CareerLimitHistoryFourOwnerCaptureCut {
    private static final List<String> INCLUDED_OWNERS = List.of(
            "PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY",
            "CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER",
            "CAREER_ORDER_BOOK/CAREER_ORDER_BOOK",
            "PLAYER_LIMIT_ORDER/PLAYER_PRIMARY");

    private final CareerCommittedTradeOrderBookAccountCaptureCut threeOwnerCut;
    private final CareerPlayerLimitOrderContinuationOwnerSnapshot limitHistory;

    CareerLimitHistoryFourOwnerCaptureCut(
            CareerCommittedTradeOrderBookAccountCaptureCut threeOwnerCut,
            CareerPlayerLimitOrderContinuationOwnerSnapshot limitHistory) {
        this.threeOwnerCut = Objects.requireNonNull(threeOwnerCut, "threeOwnerCut");
        this.limitHistory = Objects.requireNonNull(limitHistory, "limitHistory");
        CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity tradeIdentity =
                threeOwnerCut.captureIdentity();
        CareerPlayerLimitOrderOwnerSnapshot.CaptureIdentity limitIdentity =
                limitHistory.captureIdentity();
        if (!tradeIdentity.careerId().equals(limitIdentity.careerId())
                || tradeIdentity.generation() != limitIdentity.generation()
                || tradeIdentity.origin()
                        != CareerCommittedPlayerTradeHistoryOwnerSnapshot.Origin.TRUSTED_FACTORY
                || limitIdentity.origin()
                        != CareerPlayerLimitOrderOwnerSnapshot.Origin.TRUSTED_FACTORY
                || tradeIdentity.day() != limitIdentity.day()
                || tradeIdentity.phase() != limitIdentity.phase()
                || tradeIdentity.tradingTicksCompleted()
                        != limitIdentity.tradingTicksCompleted()
                || tradeIdentity.phaseEpoch() != limitIdentity.phaseEpoch()
                || tradeIdentity.simulationTick() != limitIdentity.simulationTick()
                || !tradeIdentity.symbol().equals(limitIdentity.symbol())) {
            throw new IllegalArgumentException("Career four-owner capture stamps differ");
        }
        validateActiveOrders();
        validateLimitFills();
    }

    public CareerCommittedPlayerTradeHistoryOwnerSnapshot committedTrades() {
        return threeOwnerCut.committedTrades();
    }

    public CareerParticipantAccountOwnerSnapshot accounts() { return threeOwnerCut.accounts(); }

    public CareerOrderBookOwnerSnapshot orderBook() { return threeOwnerCut.orderBook(); }

    public CareerPlayerLimitOrderContinuationOwnerSnapshot limitHistory() { return limitHistory; }

    public CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity captureIdentity() {
        return threeOwnerCut.captureIdentity();
    }

    public List<String> includedOwners() { return INCLUDED_OWNERS; }

    public CareerCommittedTradeOrderBookAccountCaptureCut.ProductionContinuity
            productionContinuity() {
        return CareerCommittedTradeOrderBookAccountCaptureCut.ProductionContinuity.UNKNOWN_UNPROVEN;
    }

    public CareerCommittedTradeOrderBookAccountCaptureCut.ContinuationCoverage
            continuationCoverage() {
        return CareerCommittedTradeOrderBookAccountCaptureCut.ContinuationCoverage.INCOMPLETE;
    }

    private void validateActiveOrders() {
        Map<CareerPlayerLimitOrderHistoryOwner.OrderKey, WorkingOrder> bookOrders = new HashMap<>();
        addBookOrders(bookOrders, orderBook().buyLevels());
        addBookOrders(bookOrders, orderBook().sellLevels());

        Map<CareerPlayerLimitOrderHistoryOwner.OrderKey,
                CareerPlayerLimitOrderOwnerSnapshot.Event> acceptedByOrder = new HashMap<>();
        for (CareerPlayerLimitOrderOwnerSnapshot.Event event
                : limitHistory.revision1Owner().events()) {
            if (event.kind() == CareerPlayerLimitOrderOwnerSnapshot.EventKind.ACCEPTED) {
                CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                        new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                                event.orderId(), event.orderBookSequence());
                if (acceptedByOrder.put(key, event) != null) {
                    throw new IllegalArgumentException(
                            "Career player LIMIT history repeats an accepted book key");
                }
            }
        }

        if (bookOrders.size() < limitHistory.activeOrders().size()) {
            throw new IllegalArgumentException("Career active player LIMIT keys differ from the book");
        }
        String playerId = CareerParticipantAccountOwnerSnapshot.ParticipantRole.PLAYER
                .participantId(1);
        for (ActiveOrder active : limitHistory.activeOrders()) {
            CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                    new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                            active.orderId(), active.orderBookSequence());
            WorkingOrder order = bookOrders.get(key);
            CareerPlayerLimitOrderOwnerSnapshot.Event accepted = acceptedByOrder.get(key);
            if (order == null || order.side() != active.side()
                    || order.orderType() != OrderType.LIMIT
                    || !playerId.equals(order.participantInstanceId())
                    || Double.compare(order.price(), active.adjustedPrice()) != 0
                    || order.originalQuantity() != active.originalQuantity()
                    || accepted == null
                    || accepted.intentSequence() != active.intentSequence()
                    || accepted.side() != active.side()
                    || Double.compare(accepted.submittedPrice(), active.submittedPrice()) != 0
                    || Double.compare(accepted.adjustedPrice(), active.adjustedPrice()) != 0
                    || accepted.originalQuantity() != active.originalQuantity()) {
                throw new IllegalArgumentException(
                        "Career active player LIMIT metadata differs from book or ACCEPTED history");
            }
        }
        if (bookOrders.values().stream().filter(order -> playerId.equals(
                order.participantInstanceId())).count() != limitHistory.activeOrders().size()) {
            throw new IllegalArgumentException("Career active player LIMIT set is incomplete");
        }
    }

    private static void addBookOrders(Map<CareerPlayerLimitOrderHistoryOwner.OrderKey,
            WorkingOrder> target, List<CareerOrderBookOwnerSnapshot.PriceLevel> levels) {
        for (CareerOrderBookOwnerSnapshot.PriceLevel level : levels) {
            for (WorkingOrder order : level.orders()) {
                CareerPlayerLimitOrderHistoryOwner.OrderKey key =
                        new CareerPlayerLimitOrderHistoryOwner.OrderKey(
                                order.orderId(), order.sequence());
                if (target.put(key, order) != null) {
                    throw new IllegalArgumentException("Career OrderBook repeats an active key");
                }
            }
        }
    }

    private void validateLimitFills() {
        Map<Long, CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry> trades = new HashMap<>();
        for (CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry trade : committedTrades().entries()) {
            if (trades.put(trade.producerSequence(), trade) != null) {
                throw new IllegalArgumentException("Career committed trade sequence is duplicated");
            }
        }
        for (CareerPlayerLimitOrderOwnerSnapshot.Event event
                : limitHistory.revision1Owner().events()) {
            if (event.kind() != CareerPlayerLimitOrderOwnerSnapshot.EventKind.FILL) continue;
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.Entry trade =
                    trades.get(event.tradeProducerSequence());
            boolean matchingPlayerSide = trade != null && switch (event.side()) {
                case BUY -> trade.playerBuyer();
                case SELL -> trade.playerSeller();
            };
            if (trade == null || !captureIdentity().symbol().equals(trade.symbol())
                    || event.fillQuantity() != trade.quantity() || !matchingPlayerSide) {
                throw new IllegalArgumentException(
                        "Career player LIMIT fill differs from its committed trade");
            }
        }
    }
}
