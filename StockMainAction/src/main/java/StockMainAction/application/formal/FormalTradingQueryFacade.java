package StockMainAction.application.formal;

import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerSimulationSpeed;
import StockMainAction.application.intelligence.PlayerPublicTransitionCursor;
import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.application.intelligence.CareerPublicIntelligenceResearchCursor;
import StockMainAction.application.intelligence.CareerPublicIntelligenceResearchPage;
import StockMainAction.application.intelligence.CareerNamedActorInferenceCandidateView;
import StockMainAction.application.research.PlayerResearchDiscardToken;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.persistence.session.GameSessionRuntime;
import StockMainAction.persistence.session.SessionGeneration;
import java.util.List;
import java.util.Optional;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Read-only application facade for the formal trading screen.  All fields are
 * captured under one GameSessionRuntime boundary and detached before the UI
 * receives them.
 */
public final class FormalTradingQueryFacade {
    private final GameSessionRuntime runtime;
    private final Supplier<FormalTradingWorkspaceView> previewWorkspaceSupplier;

    public FormalTradingQueryFacade(GameSessionRuntime runtime) {
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.previewWorkspaceSupplier = null;
    }

    private FormalTradingQueryFacade(Supplier<FormalTradingWorkspaceView> previewWorkspaceSupplier) {
        this.runtime = null;
        this.previewWorkspaceSupplier = Objects.requireNonNull(
                previewWorkspaceSupplier, "previewWorkspaceSupplier");
    }

    /**
     * Creates a detached, read-only facade for the Swing preview harness.
     *
     * <p>The supplier must return an immutable workspace projection.  This
     * path never reads a live market model and never starts a simulation loop;
     * the normal runtime constructor remains unchanged for production.</p>
     */
    public static FormalTradingQueryFacade preview(
            Supplier<FormalTradingWorkspaceView> previewWorkspaceSupplier) {
        return new FormalTradingQueryFacade(previewWorkspaceSupplier);
    }

    public FormalTradingViewSnapshot snapshot() {
        if (previewWorkspaceSupplier != null) {
            return previewWorkspace().trading();
        }
        return runtime.readFormalTradingSnapshot();
    }

    /** Reads the detached day/phase state for an expected live Career generation. */
    public CareerTradingDaySnapshot readCareerTradingDay(SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career day state is unavailable in preview mode");
        }
        return runtime.getCareerTradingDaySnapshot(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"));
    }

    /** Reads the committed Career end result, if the player has ended this Career. */
    public Optional<CareerCollapseOutcome> readCareerCollapseOutcome(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException("Career end result is unavailable in preview mode");
        }
        return runtime.readCareerCollapseOutcome(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"));
    }

    /** Reads the confirmed, ordered Career daily-close history for one generation. */
    public CareerDailyCloseSummaryHistoryView readCareerDailyCloseSummaries(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career close summaries are unavailable in preview mode");
        }
        return runtime.readCareerDailyCloseSummaries(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"));
    }

    /** Reads player-owned LIMIT lifecycle events for one confirmed closed Career day. */
    public CareerPlayerLimitOrderHistoryView readCareerPlayerLimitOrderHistory(
            SessionGeneration expectedGeneration, int day) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career player limit-order history is unavailable in preview mode");
        }
        return runtime.readCareerPlayerLimitOrderHistory(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"), day);
    }

    /** Reads cancellable Career LIMIT facts with opaque identities for research attachment. */
    public GameSessionRuntime.CareerPlayerLimitCancellationEvidencePage
            readCareerPlayerLimitCancellationEvidence(
                    SessionGeneration expectedGeneration, int day) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career player cancellation evidence is unavailable in preview mode");
        }
        return runtime.readCareerPlayerLimitCancellationEvidence(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"), day);
    }

    /** Reads root-owned Career pacing for the expected live session generation. */
    public CareerSimulationSpeed readCareerSimulationSpeed(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career simulation speed is unavailable in preview mode");
        }
        return runtime.getCareerSimulationSpeed(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"));
    }

    /**
     * Reads the current player's share of each visible book level. This is a
     * private, generation-bound measurement; it is not NPC-visible attribution.
     * The two book sides are copied separately under their respective engine
     * locks, so this method does not promise a cross-side atomic snapshot.
     */
    public PlayerOrderBookExposureSnapshot playerOrderBookExposure(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "player order-book exposure requires a live session runtime");
        }
        Objects.requireNonNull(expectedGeneration, "expectedGeneration");
        return runtime.readPlayerOrderBookExposure(expectedGeneration);
    }

    /** Reads only the current player's active working orders for a live generation. */
    public PlayerWorkingOrdersSnapshot playerWorkingOrders(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "player working orders require a live session runtime");
        }
        Objects.requireNonNull(expectedGeneration, "expectedGeneration");
        return runtime.readPlayerWorkingOrders(expectedGeneration);
    }

    /** Reads only the current player's recent trade history for a live generation. */
    public PlayerTradeHistorySnapshot playerTradeHistory(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "player trade history requires a live session runtime");
        }
        Objects.requireNonNull(expectedGeneration, "expectedGeneration");
        return runtime.readPlayerTradeHistory(expectedGeneration);
    }

    /** Reads one newest-first page of confirmed player trades in the active Career generation. */
    public GameSessionRuntime.CareerPlayerTradeHistoryPage readCareerPlayerTradeHistoryPage(
            SessionGeneration expectedGeneration,
            GameSessionRuntime.CareerPlayerTradeHistoryPage.Cursor cursor) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career player trade history is unavailable in preview mode");
        }
        Objects.requireNonNull(expectedGeneration, "expectedGeneration");
        return runtime.readCareerPlayerTradeHistoryPage(expectedGeneration, cursor);
    }

    /** Reads the first newest-first page of confirmed player trades in the active Career. */
    public GameSessionRuntime.CareerPlayerTradeHistoryPage readCareerPlayerTradeHistoryPage(
            SessionGeneration expectedGeneration) {
        return readCareerPlayerTradeHistoryPage(expectedGeneration, null);
    }

    /**
     * Captures the formal trading snapshot and both public intelligence levels
     * under the same live-session boundary.  The returned value is detached;
     * Swing never receives a StockMarketModel or an intelligence runtime.
     */
    public FormalTradingWorkspaceView readWorkspace() {
        return readWorkspace(null);
    }

    /**
     * Captures the workspace and the next journal batch under one runtime
     * boundary.  A null cursor means the first read of the current generation.
     */
    public FormalTradingWorkspaceView readWorkspace(PlayerPublicTransitionCursor cursor) {
        if (previewWorkspaceSupplier != null) {
            return previewWorkspace();
        }
        return runtime.readFormalTradingWorkspace(cursor);
    }

    /**
     * Returns the detached public market intelligence projection.  Capture is
     * supplied by the simulation-owned journal; this method does not create a
     * timer, scheduler, or second simulation loop.
     */
    public PublicMarketIntelligenceView readMarketIntelligence() {
        if (previewWorkspaceSupplier != null) {
            return previewWorkspace().marketIntelligence();
        }
        return runtime.readPublicMarketIntelligence();
    }

    /**
     * Returns anonymous L2 activity derived from the same generation-bound L1
     * public market view.  It does not create another market capture loop.
     */
    public ParticipantActivityView readParticipantActivity() {
        if (previewWorkspaceSupplier != null) {
            return previewWorkspace().participantActivity();
        }
        return runtime.readParticipantActivity();
    }

    /** Reads only News already delivered to the authenticated player recipient. */
    public List<DeliveredNews> readPlayerNews() {
        if (previewWorkspaceSupplier != null) return List.of();
        return runtime.readPlayerNews();
    }

    /** Reads public transition history without evaluating or mutating state. */
    public PlayerPublicTransitionHistoryView readPublicTransitions(
            PlayerPublicTransitionCursor cursor) {
        if (previewWorkspaceSupplier != null) {
            return previewWorkspace().publicTransitionHistory();
        }
        return runtime.readPublicTransitions(cursor);
    }

    /** Reads a Career-only page of confirmed, archived public research sources. */
    public CareerPublicIntelligenceResearchPage readCareerPublicResearchPage(
            SessionGeneration generation, CareerPublicIntelligenceResearchCursor cursor) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career public-research archive is unavailable in preview mode");
        }
        return runtime.readCareerPublicResearchPage(generation, cursor);
    }

    public CareerPublicIntelligenceResearchPage readCareerPublicResearchPage(
            SessionGeneration generation) {
        return readCareerPublicResearchPage(generation, null);
    }

    /** Reads the detached anonymous public-evidence candidate for one fresh Career generation. */
    public CareerNamedActorInferenceCandidateView readCareerNamedActorInferenceCandidate(
            SessionGeneration expectedGeneration) {
        if (previewWorkspaceSupplier != null) {
            throw new IllegalStateException(
                    "Career named-actor inference is unavailable in preview mode");
        }
        return runtime.readCareerNamedActorInferenceCandidate(
                Objects.requireNonNull(expectedGeneration, "expectedGeneration"));
    }

    /** Captures the generation/revision a load or close confirmation must approve. */
    public PlayerResearchDiscardToken researchDiscardToken() {
        if (previewWorkspaceSupplier != null) {
            var preview = previewWorkspace();
            return new PlayerResearchDiscardToken(preview.generation(),
                    preview.playerResearch().revision(), preview.playerResearch().hasResearch());
        }
        return runtime.researchDiscardToken();
    }

    private FormalTradingWorkspaceView previewWorkspace() {
        return Objects.requireNonNull(
                previewWorkspaceSupplier.get(), "previewWorkspaceSupplier returned null");
    }

}
