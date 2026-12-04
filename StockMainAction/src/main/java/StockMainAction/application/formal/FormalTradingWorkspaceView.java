package StockMainAction.application.formal;

import StockMainAction.application.intelligence.PlayerPublicTransitionHistoryView;
import StockMainAction.application.research.PlayerResearchWorkspaceView;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.Objects;

/**
 * One detached, generation-bound read of the formal trading workspace.
 *
 * <p>The intelligence projections are intentionally carried beside, rather
 * than inside, the trading snapshot.  This keeps the existing formal view
 * contract stable while allowing the UI to render all public information from
 * one query boundary and one simulation tick.</p>
 */
public record FormalTradingWorkspaceView(
        FormalTradingViewSnapshot trading,
        PublicMarketIntelligenceView marketIntelligence,
        ParticipantActivityView participantActivity,
        PlayerPublicTransitionHistoryView publicTransitionHistory,
        PlayerResearchWorkspaceView playerResearch) {

    /** Compatibility constructor for existing detached workspace fixtures. */
    public FormalTradingWorkspaceView(
            FormalTradingViewSnapshot trading,
            PublicMarketIntelligenceView marketIntelligence,
            ParticipantActivityView participantActivity) {
        this(trading, marketIntelligence, participantActivity,
                PlayerPublicTransitionHistoryView.empty(
                        trading.generation(), trading.tick()),
                new PlayerResearchWorkspaceView(trading.generation(), 0L, trading.tick(),
                        java.util.List.of(), java.util.List.of()));
    }

    /** Compatibility constructor for existing four-projection fixtures. */
    public FormalTradingWorkspaceView(
            FormalTradingViewSnapshot trading,
            PublicMarketIntelligenceView marketIntelligence,
            ParticipantActivityView participantActivity,
            PlayerPublicTransitionHistoryView publicTransitionHistory) {
        this(trading, marketIntelligence, participantActivity, publicTransitionHistory,
                new PlayerResearchWorkspaceView(trading.generation(), 0L, trading.tick(),
                        java.util.List.of(), java.util.List.of()));
    }

    public FormalTradingWorkspaceView {
        trading = Objects.requireNonNull(trading, "trading");
        marketIntelligence = Objects.requireNonNull(marketIntelligence, "marketIntelligence");
        participantActivity = Objects.requireNonNull(participantActivity, "participantActivity");
        publicTransitionHistory = Objects.requireNonNull(
                publicTransitionHistory, "publicTransitionHistory");
        playerResearch = Objects.requireNonNull(playerResearch, "playerResearch");
        if (marketIntelligence.sourceTick() != trading.tick()
                || participantActivity.sourceTick() != trading.tick()) {
            throw new IllegalArgumentException("workspace projections must share the trading tick");
        }
        if (!trading.session().symbol().equals(marketIntelligence.symbol())) {
            throw new IllegalArgumentException("workspace projections must share the trading symbol");
        }
        if (publicTransitionHistory.generation() != trading.generation()) {
            throw new IllegalArgumentException(
                    "workspace transition history must share the session generation");
        }
        if (playerResearch.generation() != trading.generation()
                || playerResearch.sourceTick() != trading.tick()) {
            throw new IllegalArgumentException(
                    "player research projection must share the session generation and tick");
        }
    }

    public long generation() {
        return trading.generation();
    }

    public int sourceTick() {
        return trading.tick();
    }

    /** Alias used by presentation callers that treat the fourth field as history. */
    public PlayerPublicTransitionHistoryView history() {
        return publicTransitionHistory;
    }
}
