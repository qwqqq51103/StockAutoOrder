package StockMainAction.model.game.news;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** 將待送資料依收件者及 logical tick 轉成 deterministic 消息投影。 */
public final class NewsDeliveryContract {
    private static final Comparator<DeliveredNews> DELIVERY_ORDER =
            Comparator.comparingLong(DeliveredNews::deliveredAtTick)
                    .thenComparingLong(DeliveredNews::sequence);

    private final List<NewsDeliveryPlan> plans;

    public NewsDeliveryContract(Collection<NewsDeliveryPlan> plans) {
        Objects.requireNonNull(plans, "plans");
        List<NewsDeliveryPlan> copy = List.copyOf(plans);
        Set<OrderingKey> orderingKeys = new HashSet<>();
        for (NewsDeliveryPlan plan : copy) {
            Objects.requireNonNull(plan, "plan");
            OrderingKey key = new OrderingKey(
                    plan.recipient(), plan.deliverAtTick(), plan.sequence());
            if (!orderingKeys.add(key)) {
                throw new IllegalArgumentException("duplicate recipient delivery ordering key");
            }
        }
        this.plans = copy;
    }

    public List<DeliveredNews> deliveredTo(NewsRecipientId recipient, long currentTick) {
        Objects.requireNonNull(recipient, "recipient");
        if (currentTick < 0) throw new IllegalArgumentException("currentTick must not be negative");

        List<DeliveredNews> delivered = new ArrayList<>();
        for (NewsDeliveryPlan plan : plans) {
            if (!plan.recipient().equals(recipient) || plan.deliverAtTick() > currentTick) continue;
            NewsItem news = plan.news();
            delivered.add(new DeliveredNews(recipient, news.newsId(), news.sourceLabel(),
                    news.claim(), news.statementType(), plan.deliverAtTick(), plan.sequence(),
                    news.archetype(), news.sourceClass(), news.claimPolarity()));
        }
        delivered.sort(DELIVERY_ORDER);
        return List.copyOf(delivered);
    }

    private record OrderingKey(NewsRecipientId recipient, long tick, long sequence) { }
}
