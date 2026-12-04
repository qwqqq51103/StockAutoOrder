package StockMainAction.model.game.news;

import java.util.Objects;

/** 來源提出的主張；不要求對應真實 WorldEvent。 */
public record NewsItem(
        String newsId,
        String sourceLabel,
        String claim,
        StatementType statementType,
        long authoredTick,
        NewsArchetype archetype,
        NewsSourceClass sourceClass,
        NewsClaimPolarity claimPolarity) {

    /** Backward-compatible constructor for the original delivery fixtures. */
    public NewsItem(String newsId, String sourceLabel, String claim,
            StatementType statementType, long authoredTick) {
        this(newsId, sourceLabel, claim, statementType, authoredTick,
                NewsArchetype.UNSPECIFIED, NewsSourceClass.UNCLASSIFIED,
                NewsClaimPolarity.NEUTRAL);
    }

    public NewsItem {
        newsId = requireText(newsId, "newsId");
        sourceLabel = requireText(sourceLabel, "sourceLabel");
        claim = requireText(claim, "claim");
        statementType = Objects.requireNonNull(statementType, "statementType");
        archetype = Objects.requireNonNull(archetype, "archetype");
        sourceClass = Objects.requireNonNull(sourceClass, "sourceClass");
        claimPolarity = Objects.requireNonNull(claimPolarity, "claimPolarity");
        if (authoredTick < 0) throw new IllegalArgumentException("authoredTick must not be negative");
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    /** 表示來源正在發布哪種聲明，不代表主張已被證實。 */
    public enum StatementType {
        REPORT,
        CONFIRMATION,
        CLARIFICATION
    }
}
