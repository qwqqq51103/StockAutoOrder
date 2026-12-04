package StockMainAction.model.agent.policy;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsClaimPolarity;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/** Applies bounded recipient-local News confidence evidence to Kevin's existing tactic. */
public final class KevinNewsInterpretation {
    private static final int FULL_STRENGTH_TICKS = 24;
    private static final int INTERPRETATION_TICKS = 48;

    private KevinNewsInterpretation() { }

    public static BotDecision apply(BotDecision original, List<DeliveredNews> deliveredNews,
            int currentTick) {
        Objects.requireNonNull(original, "original");
        List<DeliveredNews> evidence = List.copyOf(
                Objects.requireNonNull(deliveredNews, "deliveredNews"));
        if (currentTick < 0) throw new IllegalArgumentException("currentTick must not be negative");
        if (original.action() == BotDecision.Action.HOLD || evidence.isEmpty()) return original;

        double confidence = original.confidence();
        List<DeliveredNews> ordered = evidence.stream()
                .sorted(Comparator.comparingLong(DeliveredNews::deliveredAtTick)
                        .thenComparingLong(DeliveredNews::sequence))
                .toList();
        for (DeliveredNews news : ordered) {
            long age = (long) currentTick - news.deliveredAtTick();
            if (age < 0 || age >= INTERPRETATION_TICKS) continue;
            NewsClaimPolarity polarity = news.claimPolarity();
            if (polarity == NewsClaimPolarity.NEUTRAL) continue;
            double freshness = age < FULL_STRENGTH_TICKS
                    ? 1.0 : (INTERPRETATION_TICKS - age) / 24.0;
            double newsConfidence = sourcePrior(news.sourceClass()) * freshness;
            if (newsConfidence <= 0.0) continue;

            boolean matching = original.action() == BotDecision.Action.BUY
                    ? polarity == NewsClaimPolarity.BULLISH
                    : polarity == NewsClaimPolarity.BEARISH;
            confidence = matching
                    ? 1.0 - (1.0 - confidence) * (1.0 - newsConfidence)
                    : confidence * (1.0 - newsConfidence);
        }
        return new BotDecision(original.action(), original.orderType(), original.quantityRatio(),
                original.priceOffsetTicks(), confidence, original.reason(),
                original.riskDisposition());
    }

    private static double sourcePrior(
            StockMainAction.model.game.news.NewsSourceClass sourceClass) {
        return NewsSourcePrior.forClass(sourceClass);
    }
}
