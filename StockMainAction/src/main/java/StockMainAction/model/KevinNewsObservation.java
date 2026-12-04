package StockMainAction.model;

import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsRecipientId;
import java.util.List;
import java.util.Objects;

/** Model-created capability carrying one recipient's already-delivered Kevin observation. */
public final class KevinNewsObservation {
    private final NewsRecipientId recipient;
    private final int tick;
    private final List<DeliveredNews> deliveredNews;

    KevinNewsObservation(NewsRecipientId recipient, int tick, List<DeliveredNews> deliveredNews) {
        this.recipient = Objects.requireNonNull(recipient, "recipient");
        if (!"actor.kevin".equals(recipient.value())) {
            throw new IllegalArgumentException("Kevin observation must be bound to actor.kevin");
        }
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        this.tick = tick;
        this.deliveredNews = List.copyOf(Objects.requireNonNull(deliveredNews, "deliveredNews"));
        if (this.deliveredNews.stream().anyMatch(news ->
                !recipient.equals(news.recipient()) || news.deliveredAtTick() > tick)) {
            throw new IllegalArgumentException("Kevin observation contains undelivered or foreign messages");
        }
    }

    public NewsRecipientId recipient() {
        return recipient;
    }

    public int tick() {
        return tick;
    }

    public List<DeliveredNews> deliveredNews() {
        return deliveredNews;
    }
}
