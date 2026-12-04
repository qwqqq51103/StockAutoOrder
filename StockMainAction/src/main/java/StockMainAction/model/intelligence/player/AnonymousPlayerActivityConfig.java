package StockMainAction.model.intelligence.player;

/** Tunable defaults for the first anonymous player activity observer. */
public record AnonymousPlayerActivityConfig(
        int windowTicks,
        int acceptedLimitWeight,
        int cancelledLimitWeight,
        int settledTradeWeight,
        int maximumEvidenceWeightPerTick,
        int hypothesisScoreThreshold,
        int hypothesisMinimumTicks,
        int hypothesisMinimumKinds,
        int candidatesPerSide,
        int maximumAttention,
        int maximumAttentionIncreasePerTick,
        int idleGraceTicks,
        int decayEveryIdleTicks,
        int attentionEffectThreshold) {

    public AnonymousPlayerActivityConfig {
        if (windowTicks <= 0 || windowTicks > 100_000
                || acceptedLimitWeight <= 0 || acceptedLimitWeight > 1_000
                || cancelledLimitWeight <= 0 || cancelledLimitWeight > 1_000
                || settledTradeWeight <= 0 || settledTradeWeight > 1_000
                || maximumEvidenceWeightPerTick <= 0 || maximumEvidenceWeightPerTick > 10_000
                || hypothesisScoreThreshold <= 0 || hypothesisScoreThreshold > 1_000_000
                || hypothesisMinimumTicks <= 0 || hypothesisMinimumKinds <= 0
                || hypothesisMinimumTicks > windowTicks || hypothesisMinimumKinds > 3
                || candidatesPerSide <= 0 || candidatesPerSide > 100
                || maximumAttention <= 0 || maximumAttention > 1_000_000
                || maximumAttentionIncreasePerTick <= 0
                || maximumAttentionIncreasePerTick > maximumAttention
                || idleGraceTicks < 0 || idleGraceTicks > 1_000_000
                || decayEveryIdleTicks <= 0 || decayEveryIdleTicks > 1_000_000
                || attentionEffectThreshold <= 0
                || attentionEffectThreshold > maximumAttention) {
            throw new IllegalArgumentException("invalid anonymous player activity configuration");
        }
    }

    public static AnonymousPlayerActivityConfig defaults() {
        return new AnonymousPlayerActivityConfig(
                32, 1, 1, 2, 4, 4, 2, 2, 4, 100, 4, 12, 12, 40);
    }
}
