package StockMainAction.model.game.news;

import java.util.Objects;

/** 內部待送資料；contract 不會回傳此型別。 */
public record NewsDeliveryPlan(
        NewsRecipientId recipient,
        NewsItem news,
        long deliverAtTick,
        long sequence) {

    public NewsDeliveryPlan {
        recipient = Objects.requireNonNull(recipient, "recipient");
        news = Objects.requireNonNull(news, "news");
        if (deliverAtTick < news.authoredTick() || sequence <= 0) {
            throw new IllegalArgumentException("news delivery ordering values are invalid");
        }
    }
}
