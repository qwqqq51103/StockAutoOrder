package StockMainAction.model;

import java.util.List;
import java.util.Objects;

/** Detached common cut for exactly the committed-trade, participant-account, and active-book owners. */
public final class CareerCommittedTradeOrderBookAccountCaptureCut {
    public enum ProductionContinuity { UNKNOWN_UNPROVEN }
    public enum ContinuationCoverage { INCOMPLETE }

    private static final List<String> INCLUDED_OWNERS = List.of(
            "PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY",
            "CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER",
            "CAREER_ORDER_BOOK/CAREER_ORDER_BOOK");

    private final CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity captureIdentity;
    private final CareerCommittedPlayerTradeHistoryOwnerSnapshot committedTrades;
    private final CareerOrderBookAccountCaptureCut accountAndOrderBook;

    CareerCommittedTradeOrderBookAccountCaptureCut(
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity captureIdentity,
            CareerCommittedPlayerTradeHistoryOwnerSnapshot committedTrades,
            CareerOrderBookAccountCaptureCut accountAndOrderBook) {
        this.captureIdentity = Objects.requireNonNull(captureIdentity, "captureIdentity");
        this.committedTrades = Objects.requireNonNull(committedTrades, "committedTrades");
        this.accountAndOrderBook = Objects.requireNonNull(accountAndOrderBook, "accountAndOrderBook");
        if (!captureIdentity.equals(committedTrades.captureIdentity())
                || !captureIdentity.careerId().equals(accountAndOrderBook.accounts().careerId())
                || captureIdentity.generation() != accountAndOrderBook.accounts().generation()
                || captureIdentity.day() != accountAndOrderBook.accounts().day()
                || captureIdentity.phase() != accountAndOrderBook.accounts().phase()
                || captureIdentity.tradingTicksCompleted()
                        != accountAndOrderBook.accounts().tradingTicksCompleted()
                || captureIdentity.phaseEpoch() != accountAndOrderBook.accounts().phaseEpoch()
                || captureIdentity.simulationTick() != accountAndOrderBook.accounts().simulationTick()
                || !captureIdentity.careerId().equals(accountAndOrderBook.orderBook().careerId())
                || captureIdentity.generation() != accountAndOrderBook.orderBook().generation()
                || captureIdentity.day() != accountAndOrderBook.orderBook().day()
                || captureIdentity.phase() != accountAndOrderBook.orderBook().phase()
                || captureIdentity.tradingTicksCompleted()
                        != accountAndOrderBook.orderBook().tradingTicksCompleted()
                || captureIdentity.phaseEpoch() != accountAndOrderBook.orderBook().phaseEpoch()
                || captureIdentity.simulationTick() != accountAndOrderBook.orderBook().simulationTick()) {
            throw new IllegalArgumentException("Career three-owner capture stamps differ");
        }
    }

    public CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity captureIdentity() {
        return captureIdentity;
    }

    public CareerCommittedPlayerTradeHistoryOwnerSnapshot committedTrades() {
        return committedTrades;
    }

    public CareerParticipantAccountOwnerSnapshot accounts() {
        return accountAndOrderBook.accounts();
    }

    public CareerOrderBookOwnerSnapshot orderBook() {
        return accountAndOrderBook.orderBook();
    }

    public List<String> includedOwners() { return INCLUDED_OWNERS; }
    public ProductionContinuity productionContinuity() {
        return ProductionContinuity.UNKNOWN_UNPROVEN;
    }
    public ContinuationCoverage continuationCoverage() {
        return ContinuationCoverage.INCOMPLETE;
    }
}
