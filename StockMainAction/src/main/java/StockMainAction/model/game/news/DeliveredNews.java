package StockMainAction.model.game.news;

import java.util.Objects;

/** 已到送達 tick、且僅供指定收件者取得的不可變消息投影。 */
public record DeliveredNews(
        NewsRecipientId recipient,
        String newsId,
        String sourceLabel,
        String claim,
        NewsItem.StatementType statementType,
        long deliveredAtTick,
        long sequence,
        NewsArchetype archetype,
        NewsSourceClass sourceClass,
        NewsClaimPolarity claimPolarity) {

    /** Backward-compatible constructor for the original delivery fixtures. */
    public DeliveredNews(NewsRecipientId recipient, String newsId, String sourceLabel,
            String claim, NewsItem.StatementType statementType, long deliveredAtTick,
            long sequence) {
        this(recipient, newsId, sourceLabel, claim, statementType, deliveredAtTick, sequence,
                NewsArchetype.UNSPECIFIED, NewsSourceClass.UNCLASSIFIED,
                NewsClaimPolarity.NEUTRAL);
    }

    public DeliveredNews {
        recipient = Objects.requireNonNull(recipient, "recipient");
        newsId = requireText(newsId, "newsId");
        sourceLabel = requireText(sourceLabel, "sourceLabel");
        claim = requireText(claim, "claim");
        statementType = Objects.requireNonNull(statementType, "statementType");
        archetype = Objects.requireNonNull(archetype, "archetype");
        sourceClass = Objects.requireNonNull(sourceClass, "sourceClass");
        claimPolarity = Objects.requireNonNull(claimPolarity, "claimPolarity");
        if (deliveredAtTick < 0 || sequence <= 0) {
            throw new IllegalArgumentException("delivered-news ordering values are invalid");
        }
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).trim();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
