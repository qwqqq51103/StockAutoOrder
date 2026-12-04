package StockMainAction.model;

import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsDeliveryContract;
import StockMainAction.model.game.news.NewsDeliveryPlan;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;

/** Package-private runtime for isolated event/news delivery scenes. */
final class StatefulNewsDeliveryRuntime {
    private static final Comparator<NewsDeliveryPlan> DELIVERY_ORDER =
            Comparator.comparingLong(NewsDeliveryPlan::deliverAtTick)
                    .thenComparingLong(NewsDeliveryPlan::sequence)
                    .thenComparing(plan -> plan.recipient().value());

    private final PriorityQueue<NewsDeliveryPlan> pendingPlans =
            new PriorityQueue<>(DELIVERY_ORDER);
    private final Map<OrderingKey, NewsDeliveryPlan> acceptedPlans = new HashMap<>();
    private final Map<NewsRecipientId, List<DeliveredNews>> deliveredByRecipient = new HashMap<>();
    private long lastAdvancedTick = -1L;
    private Long openSchedulerTick;

    StatefulNewsDeliveryRuntime(Collection<NewsDeliveryPlan> plans) {
        Objects.requireNonNull(plans, "plans");
        List<NewsDeliveryPlan> copy = List.copyOf(plans);
        // Reuse the canonical contract's ordering-key validation.
        new NewsDeliveryContract(copy);
        for (NewsDeliveryPlan plan : copy) {
            OrderingKey key = OrderingKey.from(plan);
            acceptedPlans.put(key, plan);
            pendingPlans.add(plan);
        }
    }

    /**
     * Enqueues a plan for a scheduler-owned logical tick.
     *
     * @return {@code true} when the plan was newly enqueued; {@code false} when
     *         the complete plan was already accepted under the same ordering key
     */
    synchronized boolean enqueue(NewsDeliveryPlan plan, long schedulerTick) {
        Objects.requireNonNull(plan, "plan");
        if (schedulerTick < 0) {
            throw new IllegalArgumentException("schedulerTick must not be negative");
        }

        OrderingKey key = OrderingKey.from(plan);
        NewsDeliveryPlan accepted = acceptedPlans.get(key);
        if (accepted != null) {
            if (accepted.equals(plan)) return false;
            throw new IllegalArgumentException("conflicting news delivery ordering key");
        }

        if (schedulerTick <= lastAdvancedTick) {
            throw new IllegalArgumentException("scheduler tick is already closed");
        }
        if (plan.deliverAtTick() < schedulerTick) {
            throw new IllegalArgumentException("delivery tick precedes scheduler tick");
        }
        if (openSchedulerTick != null && openSchedulerTick.longValue() != schedulerTick) {
            throw new IllegalArgumentException("another scheduler tick barrier is open");
        }

        if (openSchedulerTick == null) openSchedulerTick = schedulerTick;
        acceptedPlans.put(key, plan);
        pendingPlans.add(plan);
        return true;
    }

    /** Advances delivery once to a simulation-owned logical tick. */
    synchronized void advanceTo(long logicalTick) {
        if (logicalTick < 0) {
            throw new IllegalArgumentException("logicalTick must not be negative");
        }
        if (logicalTick < lastAdvancedTick) {
            throw new IllegalArgumentException("logical tick cannot move backwards");
        }
        if (logicalTick == lastAdvancedTick) return;
        if (openSchedulerTick != null && openSchedulerTick.longValue() != logicalTick) {
            throw new IllegalArgumentException("must close the open scheduler tick first");
        }

        while (!pendingPlans.isEmpty()) {
            NewsDeliveryPlan plan = pendingPlans.peek();
            if (plan.deliverAtTick() > logicalTick) break;
            pendingPlans.remove();
            NewsItem news = plan.news();
            DeliveredNews delivered = new DeliveredNews(plan.recipient(), news.newsId(),
                    news.sourceLabel(), news.claim(), news.statementType(),
                    plan.deliverAtTick(), plan.sequence(), news.archetype(),
                    news.sourceClass(), news.claimPolarity());
            deliveredByRecipient.computeIfAbsent(plan.recipient(), ignored -> new ArrayList<>())
                    .add(delivered);
        }
        lastAdvancedTick = logicalTick;
        if (openSchedulerTick != null) openSchedulerTick = null;
    }

    /** Returns only the immutable messages already delivered to this recipient. */
    synchronized List<DeliveredNews> deliveredTo(NewsRecipientId recipient) {
        Objects.requireNonNull(recipient, "recipient");
        return List.copyOf(deliveredByRecipient.getOrDefault(recipient, List.of()));
    }

    synchronized long lastAdvancedTick() {
        return lastAdvancedTick;
    }

    /**
     * Atomically enqueues a production batch after validating every ordering
     * identity and capacity. D.1 fixtures keep using the original single-plan
     * seam; this bounded batch path is owned by the production news runtime.
     */
    synchronized void enqueueBatch(Collection<NewsDeliveryPlan> plans, long schedulerTick) {
        Objects.requireNonNull(plans, "plans");
        List<NewsDeliveryPlan> batch = List.copyOf(plans);
        if (batch.isEmpty()) throw new IllegalArgumentException("news batch must not be empty");
        if (schedulerTick < 0) throw new IllegalArgumentException("schedulerTick must not be negative");
        if (schedulerTick <= lastAdvancedTick) {
            throw new IllegalArgumentException("scheduler tick is already closed");
        }
        if (openSchedulerTick != null && openSchedulerTick.longValue() != schedulerTick) {
            throw new IllegalArgumentException("another scheduler tick barrier is open");
        }

        Map<OrderingKey, NewsDeliveryPlan> batchKeys = new HashMap<>();
        Map<NewsRecipientId, Integer> addedByRecipient = new HashMap<>();
        for (NewsDeliveryPlan plan : batch) {
            Objects.requireNonNull(plan, "plan");
            if (plan.deliverAtTick() < schedulerTick) {
                throw new IllegalArgumentException("delivery tick precedes scheduler tick");
            }
            OrderingKey key = OrderingKey.from(plan);
            if (acceptedPlans.containsKey(key) || batchKeys.putIfAbsent(key, plan) != null) {
                throw new IllegalArgumentException("duplicate news delivery ordering key");
            }
            addedByRecipient.merge(plan.recipient(), 1, Integer::sum);
        }
        if ((long) acceptedPlans.size() + batch.size() > ProductionNewsRuntime.MAX_DELIVERY_PLANS) {
            throw new IllegalStateException("news delivery-plan capacity exceeded");
        }
        if ((long) deliveredByRecipient.size() + addedByRecipient.keySet().stream()
                .filter(recipient -> !deliveredByRecipient.containsKey(recipient)).count()
                > ProductionNewsRuntime.MAX_RECIPIENTS) {
            throw new IllegalStateException("news recipient capacity exceeded");
        }
        for (Map.Entry<NewsRecipientId, Integer> addition : addedByRecipient.entrySet()) {
            long currentCount = acceptedPlans.keySet().stream()
                    .filter(key -> key.recipient().equals(addition.getKey())).count();
            if (currentCount + addition.getValue() > ProductionNewsRuntime.MAX_PLANS_PER_RECIPIENT) {
                throw new IllegalStateException("recipient news history capacity exceeded");
            }
        }

        if (openSchedulerTick == null) openSchedulerTick = schedulerTick;
        for (NewsDeliveryPlan plan : batch) {
            acceptedPlans.put(OrderingKey.from(plan), plan);
            pendingPlans.add(plan);
        }
    }

    private record OrderingKey(NewsRecipientId recipient, long deliverAtTick, long sequence) {
        private static OrderingKey from(NewsDeliveryPlan plan) {
            return new OrderingKey(plan.recipient(), plan.deliverAtTick(), plan.sequence());
        }
    }
}
