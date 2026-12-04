package StockMainAction.model;

import StockMainAction.model.core.OrderBook;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.Objects;

/** One-use model/book authority for a trusted Career public activity owner copy. */
public final class CareerPublicMarketActivityCapturePermit {
    private final StockMarketModel model;
    private final OrderBook book;
    private final GameSessionRuntime.CareerPublicMarketActivityCapturePermit rootPermit;
    private final GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity identity;
    private final CareerTradingDaySnapshot dayState;
    private final int simulationTick;
    private final Thread issuingThread;
    private boolean active = true;
    private boolean consumed;

    CareerPublicMarketActivityCapturePermit(StockMarketModel model, OrderBook book,
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit rootPermit,
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity identity,
            CareerTradingDaySnapshot dayState, int simulationTick) {
        this.model = Objects.requireNonNull(model, "model");
        this.book = Objects.requireNonNull(book, "book");
        this.rootPermit = Objects.requireNonNull(rootPermit, "rootPermit");
        this.identity = Objects.requireNonNull(identity, "identity");
        this.dayState = Objects.requireNonNull(dayState, "dayState");
        this.simulationTick = simulationTick;
        this.issuingThread = Thread.currentThread();
        if (!matchesStamp(dayState, simulationTick)) {
            throw new IllegalStateException("Career activity owner capture stamp is invalid");
        }
    }

    /** Called only by the bound OrderBook while its engine lock is held. */
    public CareerPublicMarketActivityOwnerSnapshot captureUnderEngineLock(OrderBook candidate) {
        assertBoundEngineLock(candidate);
        model.assertCareerPublicMarketActivityCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career activity owner permit is inactive or used");
            }
            consumed = true;
        }
        return candidate.captureCareerPublicMarketActivityOwnerSnapshot(this, identity);
    }

    /** Captures the separate append-only install-after history owner. */
    public StockMainAction.model.core.CareerOrderBookPublicActivityHistorySnapshot
            captureHistoryUnderEngineLock(OrderBook candidate) {
        assertBoundEngineLock(candidate);
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career activity owner permit is inactive or used");
            }
            consumed = true;
        }
        return candidate.captureCareerPublicActivityHistorySnapshot(this, identity);
    }

    /** Captures the separate append-only post-mutation quote/depth history owner. */
    public StockMainAction.model.core.CareerOrderBookQuoteDepthHistorySnapshot
            captureQuoteDepthHistoryUnderEngineLock(OrderBook candidate) {
        assertBoundEngineLock(candidate);
        synchronized (this) {
            if (!active || consumed) {
                throw new IllegalStateException("Career activity owner permit is inactive or used");
            }
            consumed = true;
        }
        return candidate.captureCareerQuoteDepthHistorySnapshot(this, identity);
    }

    /** Local permit check for the history copy; root/model stamp checks ran before engine lock. */
    public void assertHistorySnapshotCaptureAllowed(OrderBook candidate,
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity
                    candidateIdentity) {
        synchronized (this) {
            if (!active || !consumed) {
                throw new IllegalStateException("Career activity owner permit is inactive");
            }
        }
        assertBoundEngineLock(candidate);
        if (!identity.equals(candidateIdentity)) {
            throw new IllegalStateException(
                    "Career activity owner identity differs from its permit");
        }
    }

    /** Validates the exact route before copying journal state into the detached DTO. */
    public void assertOwnerSnapshotCaptureAllowed(OrderBook candidate,
            GameSessionRuntime.CareerPublicMarketActivityCapturePermit.CaptureIdentity
                    candidateIdentity) {
        synchronized (this) {
            if (!active || !consumed) {
                throw new IllegalStateException("Career activity owner permit is inactive");
            }
        }
        assertBoundEngineLock(candidate);
        model.assertCareerPublicMarketActivityCapturePermitBoundary(this);
        rootPermit.assertConsumedActiveFor(model, dayState, simulationTick);
        if (!identity.equals(candidateIdentity)) {
            throw new IllegalStateException("Career activity owner identity differs from its permit");
        }
    }

    private void assertBoundEngineLock(OrderBook candidate) {
        if (Thread.currentThread() != issuingThread || candidate != book
                || !book.isCareerPublicMarketActivityCaptureEngineLockHeldByCurrentThread(this)) {
            throw new IllegalStateException("Career activity owner capture requires its bound engine lock");
        }
    }

    public boolean isBoundTo(StockMarketModel candidateModel, OrderBook candidateBook) {
        return model == candidateModel && book == candidateBook;
    }

    public CareerTradingDaySnapshot dayState() { return dayState; }
    public int simulationTick() { return simulationTick; }

    boolean matchesStamp(CareerTradingDaySnapshot candidateDay, int candidateTick) {
        return dayState.equals(candidateDay) && simulationTick == candidateTick
                && identity.day() == candidateDay.day()
                && identity.phase() == candidateDay.phase()
                && identity.tradingTicksCompleted() == candidateDay.tradingTicksCompleted()
                && identity.phaseEpoch() == candidateDay.phaseEpoch()
                && identity.simulationTick() == candidateTick;
    }

    void revoke() {
        synchronized (this) { active = false; }
    }
}
