package StockMainAction.model;

import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsRecipientId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Model-created capability carrying only Black Shark's delivered News history. */
public final class BlackSharkNewsObservation {
    private static final String BLACK_SHARK = "actor.black_shark_capital";
    private static final int MAX_DELIVERED_NEWS = 512;

    private final NewsRecipientId recipient;
    private final int tick;
    private final List<DeliveredNews> deliveredNews;

    BlackSharkNewsObservation(
            NewsRecipientId recipient, int tick, List<DeliveredNews> deliveredNews) {
        this.recipient = Objects.requireNonNull(recipient, "recipient");
        if (!BLACK_SHARK.equals(recipient.value())) {
            throw new IllegalArgumentException("Black Shark observation has wrong recipient");
        }
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        this.tick = tick;
        this.deliveredNews = List.copyOf(Objects.requireNonNull(deliveredNews, "deliveredNews"));
        if (this.deliveredNews.size() > MAX_DELIVERED_NEWS) {
            throw new IllegalArgumentException("Black Shark News history exceeds session capacity");
        }
        Set<String> ids = new HashSet<>();
        for (DeliveredNews news : this.deliveredNews) {
            if (!recipient.equals(news.recipient()) || news.deliveredAtTick() > tick) {
                throw new IllegalArgumentException(
                        "Black Shark observation contains undelivered or foreign messages");
            }
            if (!ids.add(news.newsId())) {
                throw new IllegalArgumentException("Black Shark observation repeats a newsId");
            }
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
