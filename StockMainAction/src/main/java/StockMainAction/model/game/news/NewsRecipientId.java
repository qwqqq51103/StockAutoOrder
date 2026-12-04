package StockMainAction.model.game.news;

import java.util.Objects;

/** Delivery contract 使用的穩定收件者識別。 */
public record NewsRecipientId(String value) {
    public NewsRecipientId {
        value = Objects.requireNonNull(value, "value").trim();
        if (value.isEmpty()) throw new IllegalArgumentException("recipient id must not be blank");
    }
}
