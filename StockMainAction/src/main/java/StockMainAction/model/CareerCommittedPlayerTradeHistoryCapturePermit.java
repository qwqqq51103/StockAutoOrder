package StockMainAction.model;

import StockMainAction.model.core.OrderBook;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.Objects;

/** One-use model-to-book authority for copying the E3B.2 committed-trade owner. */
public final class CareerCommittedPlayerTradeHistoryCapturePermit {
    private final StockMarketModel model;
    private final OrderBook orderBook;
    private final CareerCommittedPlayerTradeHistoryOwner owner;
    private final GameSessionRuntime.CareerCommittedPlayerTradeHistoryOwnerCapturePermit rootPermit;
    private final CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity;
    private final int simulationTick;
    private final Thread issuingThread;
    private boolean active = true;
    private boolean consumed;

    CareerCommittedPlayerTradeHistoryCapturePermit(StockMarketModel model, OrderBook orderBook,
            CareerCommittedPlayerTradeHistoryOwner owner,
            GameSessionRuntime.CareerCommittedPlayerTradeHistoryOwnerCapturePermit rootPermit,
            CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity,
            int simulationTick) {
        this.model = Objects.requireNonNull(model, "model");
        this.orderBook = Objects.requireNonNull(orderBook, "orderBook");
        this.owner = Objects.requireNonNull(owner, "owner");
        this.rootPermit = Objects.requireNonNull(rootPermit, "rootPermit");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.simulationTick = simulationTick;
        this.issuingThread = Thread.currentThread();
        if (simulationTick != identity.simulationTick()) {
            throw new IllegalArgumentException("Career player-trade permit tick is mismatched");
        }
    }

    CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity identity() {
        assertActive();
        return identity;
    }

    public CareerCommittedPlayerTradeHistoryOwnerSnapshot captureUnderEngineLock(OrderBook candidate) {
        consume(candidate);
        return model.captureCareerCommittedPlayerTradeHistoryOwnerWhileEngineLocked(this);
    }

    void assertOwnerSnapshotCaptureAllowed(OrderBook candidate) {
        assertActive();
        if (candidate != orderBook || Thread.currentThread() != issuingThread
                || !candidate.isCareerCommittedPlayerTradeHistoryCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException("Career player-trade capture requires its engine lock");
        }
        model.assertCareerCommittedPlayerTradeHistoryCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, identity);
    }

    public boolean isBoundTo(StockMarketModel candidate, OrderBook candidateBook) {
        return candidate == model && candidateBook == orderBook;
    }

    boolean isBoundToOwner(CareerCommittedPlayerTradeHistoryOwner candidate) {
        return candidate == owner;
    }

    boolean matchesModelStamp(StockMainAction.model.game.CareerTradingDaySnapshot dayState,
            int currentSimulationTick, String currentSymbol) {
        return dayState != null
                && identity.day() == dayState.day()
                && identity.phase() == dayState.phase()
                && identity.tradingTicksCompleted() == dayState.tradingTicksCompleted()
                && identity.phaseEpoch() == dayState.phaseEpoch()
                && identity.simulationTick() == currentSimulationTick
                && identity.symbol().equals(currentSymbol);
    }

    void assertModelStamp(CareerCommittedPlayerTradeHistoryOwnerSnapshot.CaptureIdentity candidate) {
        assertActive();
        if (candidate != identity || Thread.currentThread() != issuingThread) {
            throw new IllegalStateException("Career player-trade capture stamp is stale");
        }
        model.assertCareerCommittedPlayerTradeHistoryCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, identity);
    }

    public void revoke() {
        synchronized (this) { active = false; }
    }

    private void consume(OrderBook candidate) {
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career player-trade capture permit is inactive or used");
            }
            consumed = true;
        }
        assertOwnerSnapshotCaptureAllowed(candidate);
    }

    private void assertActive() {
        synchronized (this) {
            if (!active || !consumed) {
                throw new IllegalStateException("Career player-trade capture permit is inactive");
            }
        }
    }
}
