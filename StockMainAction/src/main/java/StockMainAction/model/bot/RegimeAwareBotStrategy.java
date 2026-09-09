package StockMainAction.model.bot;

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
}
