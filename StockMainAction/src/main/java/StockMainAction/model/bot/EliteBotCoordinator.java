package StockMainAction.model.bot;

import StockMainAction.model.random.StatefulRandom;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;

/** Keeps network work away from the simulation thread and always has a local fallback. */
public final class EliteBotCoordinator {
    private static final int API_INTERVAL_TICKS = 20;
    private static final int DECISION_TTL_TICKS = 40;
    private static final long API_MIN_INTERVAL_NANOS = 15_000_000_000L;
    private final String botId;
    private final AdaptiveBotStrategy fallback;
    private final AiDecisionProvider api;
    private final AtomicReference<TimedDecision> ready = new AtomicReference<>();
    private volatile CompletableFuture<BotDecision> pending;
    private volatile int nextApiTick;
    private volatile long nextApiAtNanos;
    private volatile String status;
    private volatile StockMainAction.model.game.MarketEventDefinition.Effect eventEffect = StockMainAction.model.game.MarketEventDefinition.Effect.none();
    private volatile long eventEpoch;
    public void configureEvent(StockMainAction.model.game.MarketEventDefinition.Effect effect) {
        if (!eventEffect.equals(effect)) { eventEpoch++; ready.set(null); }
        eventEffect = effect;
        fallback.configureEvent(effect);
    }

    public EliteBotCoordinator(String botId, AiDecisionProvider api) {
        this(botId, api, BotPersonality.BALANCED);
    }

    public EliteBotCoordinator(String botId, AiDecisionProvider api, BotPersonality personality) {
        this.botId = botId;
        this.api = api;
        this.fallback = new AdaptiveBotStrategy(personality, true,
                0xE11E0000L ^ (botId == null ? 0 : botId.hashCode()));
        this.status = api == null ? "本機自適應" : "API 待命";
    }

    public BotDecision decide(MarketSnapshot snapshot) {
        return decide(snapshot, false);
    }

    public BotDecision decide(MarketSnapshot snapshot, boolean aggressiveOpportunity) {
        if (eventEffect.active()) {
            ready.set(null);
            BotDecision local = fallback.decide(snapshot, false);
            status = "事件反應（本機風控）：" + fallback.status();
            return local;
        }
        TimedDecision apiDecision = ready.getAndSet(null);
        if (apiDecision != null && snapshot.tick() - apiDecision.tick <= DECISION_TTL_TICKS) {
            status = "OpenAI API";
            return apiDecision.decision;
        }
        requestIfDue(snapshot);
        BotDecision decision = fallback.decide(snapshot, aggressiveOpportunity);
        if (api == null) status = "本機自適應：" + fallback.status();
        return decision;
    }

    private void requestIfDue(MarketSnapshot snapshot) {
        long now = System.nanoTime();
        if (api == null || snapshot.tick() < nextApiTick || now < nextApiAtNanos || pending != null) return;
        nextApiTick = snapshot.tick() + API_INTERVAL_TICKS;
        nextApiAtNanos = now + API_MIN_INTERVAL_NANOS;
        CompletableFuture<BotDecision> future = api.request(botId, snapshot);
        long requestEpoch = eventEpoch;
        pending = future;
        future.whenComplete((decision, failure) -> {
            if (requestEpoch != eventEpoch) {
                pending = null;
                return;
            }
            if (failure == null && decision != null) {
                ready.set(new TimedDecision(snapshot.tick(), decision));
                status = "API 決策已更新";
            } else {
                status = "API 降級：本機自適應";
            }
            pending = null;
        });
    }

    public String status() { return status; }
    public StatefulRandom gameplayRandom() { return fallback.gameplayRandom(); }
    /** Restore-only continuation seam for the locally owned fallback strategy. */
    public BotStrategy fallbackStrategyForSnapshot() { return fallback; }
    public void configure(RetailBotConfig config) { fallback.configure(config); }
    public boolean canTakeOpportunity(MarketSnapshot snapshot) {
        return !eventEffect.active() && ready.get() == null && fallback.canTakeOpportunity(snapshot);
    }
    private record TimedDecision(int tick, BotDecision decision) { }
}
