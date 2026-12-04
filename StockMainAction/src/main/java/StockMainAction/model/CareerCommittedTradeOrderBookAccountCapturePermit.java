package StockMainAction.model;

import StockMainAction.model.core.OrderBook;
import java.util.Objects;

/** Fixed-purpose one-use composition of E3B.36A and E3B.5 child permits. */
public final class CareerCommittedTradeOrderBookAccountCapturePermit {
    private final StockMarketModel model;
    private final OrderBook book;
    private final CareerCommittedPlayerTradeHistoryCapturePermit tradePermit;
    private final CareerParticipantAccountCapturePermit accountPermit;
    private final StockMarketModel.CareerPlayerLimitOrderCapturePermit limitPermit;
    private final CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity;
    private final Thread issuingThread;
    private boolean active = true;
    private boolean consumed;

    CareerCommittedTradeOrderBookAccountCapturePermit(StockMarketModel model, OrderBook book,
            CareerCommittedPlayerTradeHistoryCapturePermit tradePermit,
            CareerParticipantAccountCapturePermit accountPermit,
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity) {
        this(model, book, tradePermit, accountPermit, null, identity);
    }

    CareerCommittedTradeOrderBookAccountCapturePermit(StockMarketModel model, OrderBook book,
            CareerCommittedPlayerTradeHistoryCapturePermit tradePermit,
            CareerParticipantAccountCapturePermit accountPermit,
            StockMarketModel.CareerPlayerLimitOrderCapturePermit limitPermit,
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity) {
        this.model = Objects.requireNonNull(model, "model");
        this.book = Objects.requireNonNull(book, "book");
        this.tradePermit = Objects.requireNonNull(tradePermit, "tradePermit");
        this.accountPermit = Objects.requireNonNull(accountPermit, "accountPermit");
        this.limitPermit = limitPermit;
        this.identity = Objects.requireNonNull(identity, "identity");
        this.issuingThread = Thread.currentThread();
        if (!tradePermit.isBoundTo(model, book) || !accountPermit.isBoundTo(model, book)
                || (limitPermit != null && !limitPermit.isBoundTo(model))) {
            throw new IllegalArgumentException("Career composite child permits are not co-bound");
        }
    }

    public CareerCommittedTradeOrderBookAccountCaptureCut captureUnderEngineLock(
            OrderBook candidate) {
        if (limitPermit != null) {
            throw new IllegalStateException("Four-owner capture requires its typed route");
        }
        consume(candidate);
        CareerCommittedPlayerTradeHistoryOwnerSnapshot tradeSnapshot =
                tradePermit.captureUnderEngineLock(candidate);
        CareerOrderBookAccountCaptureCut accountAndBook =
                accountPermit.captureOrderBookAccountCutUnderEngineLock(candidate);
        return new CareerCommittedTradeOrderBookAccountCaptureCut(
                identity, tradeSnapshot, accountAndBook);
    }

    public CareerLimitHistoryFourOwnerCaptureCut captureFourOwnerUnderEngineLock(
            OrderBook candidate) {
        if (limitPermit == null) {
            throw new IllegalStateException("Four-owner capture permit is missing LIMIT authority");
        }
        consume(candidate);
        CareerCommittedPlayerTradeHistoryOwnerSnapshot tradeSnapshot =
                tradePermit.captureUnderEngineLock(candidate);
        CareerPlayerLimitOrderContinuationOwnerSnapshot limitSnapshot =
                limitPermit.consumeForContinuationSnapshot(candidate);
        CareerOrderBookAccountCaptureCut accountAndBook =
                accountPermit.captureOrderBookAccountCutUnderEngineLock(candidate);
        CareerCommittedTradeOrderBookAccountCaptureCut threeOwnerCut =
                new CareerCommittedTradeOrderBookAccountCaptureCut(
                        identity, tradeSnapshot, accountAndBook);
        return new CareerLimitHistoryFourOwnerCaptureCut(threeOwnerCut, limitSnapshot);
    }

    boolean isBoundTo(StockMarketModel candidateModel, OrderBook candidateBook) {
        return model == candidateModel && book == candidateBook
                && tradePermit.isBoundTo(candidateModel, candidateBook)
                && accountPermit.isBoundTo(candidateModel, candidateBook)
                && (limitPermit == null || limitPermit.isBoundTo(candidateModel));
    }

    void assertModelStamp(
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity candidateIdentity) {
        synchronized (this) {
            if (!active || !consumed || candidateIdentity != identity
                    || Thread.currentThread() != issuingThread) {
                throw new IllegalStateException("Career composite capture stamp is stale");
            }
        }
        tradePermit.assertModelStamp(candidateIdentity);
        if (limitPermit != null) limitPermit.assertModelStamp();
    }

    void revoke() {
        synchronized (this) { active = false; }
        tradePermit.revoke();
        accountPermit.revoke();
        if (limitPermit != null) limitPermit.revoke();
    }

    private void consume(OrderBook candidate) {
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career composite capture permit is inactive or used");
            }
            consumed = true;
        }
        if (candidate != book || Thread.currentThread() != issuingThread
                || !isBoundTo(model, candidate)
                || !candidate.isCareerCommittedPlayerTradeHistoryCaptureEngineLockHeldByCurrentThread(
                        tradePermit)
                || !candidate.isCareerParticipantAccountCaptureEngineLockHeldByCurrentThread(
                        accountPermit)
                || (limitPermit != null
                        && !candidate.isCareerPlayerLimitOrderCaptureEngineLockHeldByCurrentThread(
                                limitPermit))) {
            throw new IllegalStateException("Career composite capture requires its bound engine lock");
        }
    }
}
