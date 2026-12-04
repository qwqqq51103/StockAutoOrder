package StockMainAction.model.bot;

import StockMainAction.model.random.StatefulRandom;

/** Deterministic local strategy using the same regime, risk and execution stack without learning. */
public final class RegimeAwareBotStrategy implements BotStrategy {
    private final AdaptiveBotStrategy delegate;

    public RegimeAwareBotStrategy(BotPersonality personality) {
        delegate = new AdaptiveBotStrategy(personality, false);
    }

    public RegimeAwareBotStrategy(BotPersonality personality, int botIndex) {
        delegate = new AdaptiveBotStrategy(personality, false,
                0x51A7E000L + Math.max(0, botIndex) * 104_729L);
    }

    @Override
    public BotDecision decide(MarketSnapshot snapshot) { return delegate.decide(snapshot); }
    @Override
    public BotDecision decide(MarketSnapshot snapshot, boolean aggressiveOpportunity) {
        return delegate.decide(snapshot, aggressiveOpportunity);
    }
    @Override
    public void configure(RetailBotConfig config) { delegate.configure(config); }
    public String status() { return delegate.status(); }
    public StatefulRandom gameplayRandom() { return delegate.gameplayRandom(); }
    @Override public BotStrategyContinuationState captureContinuationState() {
        return delegate.captureContinuationState();
    }
    /** Detached raw copy for the owning model's Career continuation boundary. */
    public AdaptiveBotStrategyOwnerState captureOwnerState() {
        if (getClass() != RegimeAwareBotStrategy.class
                || delegate.getClass() != AdaptiveBotStrategy.class) {
            throw new IllegalStateException("retail bot strategy owner type differs from revision 1");
        }
        return delegate.captureOwnerState();
    }
    /** Identity-only check for the owning model's fixed roster validation. */
    public boolean sharesDelegateWith(RegimeAwareBotStrategy other) {
        return other != null && delegate == other.delegate;
    }
    @Override public void restoreContinuationState(BotStrategyContinuationState state) {
        delegate.restoreContinuationState(state);
    }

    /** Restores one complete fixed-roster strategy owner through the Career restore capability. */
    public synchronized void restoreCareerOwnerState(
            StockMainAction.model.CareerRetailBotStrategyOwnerSnapshot snapshot,
            StockMainAction.model.StockMarketModel
                    .CareerRetailBotStrategyCoordinatorRestorePermit permit,
            int ordinal, AdaptiveBotStrategyOwnerState ownerState) {
        java.util.Objects.requireNonNull(permit, "permit").consumeFor(
                this, snapshot, ordinal);
        delegate.restoreCareerOwnerState(ownerState);
        if (!delegate.captureOwnerState().equals(ownerState)) {
            throw new IllegalStateException(
                    "Career retail bot-strategy detached readback failed");
        }
    }
    @Override public void bindRestoreMutationGuard(Runnable guard) {
        delegate.bindRestoreMutationGuard(guard);
    }
    @Override public void configureEvent(StockMainAction.model.game.MarketEventDefinition.Effect effect) { delegate.configureEvent(effect); }
    @Override
    public boolean canTakeOpportunity(MarketSnapshot snapshot) { return delegate.canTakeOpportunity(snapshot); }

    @Override
    public void configureCooldownCommitMode(CooldownCommitMode mode) {
        delegate.configureCooldownCommitMode(mode);
    }

    @Override
    public int suggestedTradeCooldownTicks() {
        return delegate.suggestedTradeCooldownTicks();
    }

    @Override
    public int committedCooldownUntilTick() {
        return delegate.committedCooldownUntilTick();
    }
}
