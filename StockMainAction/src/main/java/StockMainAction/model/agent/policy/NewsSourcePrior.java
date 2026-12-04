package StockMainAction.model.agent.policy;

import StockMainAction.model.game.news.NewsSourceClass;
import java.util.Objects;

/** Adopted D.2 source priors shared by recipient-specific News interpreters. */
final class NewsSourcePrior {
    private NewsSourcePrior() { }

    static double forClass(NewsSourceClass sourceClass) {
        return switch (Objects.requireNonNull(sourceClass, "sourceClass")) {
            case OFFICIAL_COMPANY_ANNOUNCEMENT -> 0.98;
            case CREDIBLE_MEDIA_OR_RESEARCH -> 0.80;
            case MARKET_RUMOR -> 0.50;
            case PERSONAL_SPECULATION -> 0.30;
            case UNCLASSIFIED -> 0.0;
        };
    }
}
