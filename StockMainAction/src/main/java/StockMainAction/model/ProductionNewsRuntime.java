package StockMainAction.model;

import StockMainAction.model.game.news.DeliveredNews;
import StockMainAction.model.game.news.NewsArchetype;
import StockMainAction.model.game.news.NewsClaimPolarity;
import StockMainAction.model.game.news.NewsDeliveryPlan;
import StockMainAction.model.game.news.NewsItem;
import StockMainAction.model.game.news.NewsRecipientId;
import StockMainAction.model.game.news.SandboxNewsAcceptance;
import StockMainAction.model.game.news.SandboxNewsEventCommand;
import StockMainAction.model.game.news.WorldEvent;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** Session-owned production Event/News state with bounded, atomic command acceptance. */
final class ProductionNewsRuntime {
    static final int MAX_COMMANDS = 512;
    static final int MAX_NEWS_ITEMS = 512;
    static final int MAX_WORLD_EVENTS = 512;
    static final int MAX_RECIPIENTS = 64;
    static final int MAX_DELIVERY_PLANS = 32_768;
    static final int MAX_PLANS_PER_RECIPIENT = 512;

    static final NewsRecipientId PLAYER = new NewsRecipientId("player");
    static final NewsRecipientId KEVIN = new NewsRecipientId("actor.kevin");
    static final NewsRecipientId BLACK_SHARK = new NewsRecipientId("actor.black_shark_capital");
    static final NewsRecipientId LIN_GUO_XIONG = new NewsRecipientId("actor.lin_guo_xiong");

    private static final List<NewsRecipientId> AUTHORIZED_RECIPIENTS = List.of(
            KEVIN,
            BLACK_SHARK,
            LIN_GUO_XIONG,
            PLAYER,
            new NewsRecipientId("actor.lao_wang"),
            new NewsRecipientId("actor.yongsheng_investment"),
            new NewsRecipientId("actor.alpha_trading"));

    private final StatefulNewsDeliveryRuntime deliveryRuntime =
            new StatefulNewsDeliveryRuntime(List.of());
    private final Map<String, AcceptedCommand> commandsById = new HashMap<>();
    private final Set<String> newsIds = new HashSet<>();
    private final Set<String> eventIds = new HashSet<>();
    private final List<WorldEvent> worldEvents = new ArrayList<>();
    private long nextSequence;

    ProductionNewsRuntime() {
        deliveryRuntime.advanceTo(0L);
    }

    synchronized SandboxNewsAcceptance accept(
            SandboxNewsEventCommand command, long publishTick) {
        Objects.requireNonNull(command, "command");
        if (publishTick < 0 || publishTick <= deliveryRuntime.lastAdvancedTick()) {
            throw new IllegalArgumentException("news command must target an open future tick");
        }

        AcceptedCommand previous = commandsById.get(command.commandId());
        if (previous != null) {
            if (previous.command().equals(command)) return previous.acceptance();
            throw new IllegalArgumentException("commandId was already accepted with another payload");
        }

        validateArchetype(command);
        if (commandsById.size() >= MAX_COMMANDS) {
            throw new IllegalStateException("news command capacity exceeded");
        }
        if (newsIds.size() >= MAX_NEWS_ITEMS) {
            throw new IllegalStateException("news item capacity exceeded");
        }
        if (newsIds.contains(command.newsId())) {
            throw new IllegalArgumentException("newsId must be unique in this session");
        }
        if (command.worldEvent().isPresent()) {
            String eventId = command.worldEvent().orElseThrow().eventId();
            if (worldEvents.size() >= MAX_WORLD_EVENTS) {
                throw new IllegalStateException("world-event capacity exceeded");
            }
            if (eventIds.contains(eventId)) {
                throw new IllegalArgumentException("eventId must be unique in this session");
            }
        }

        long sequence = nextSequence + 1L;
        NewsItem news = new NewsItem(command.newsId(), command.sourceClass().displayLabel(),
                command.claim(), command.statementType(), publishTick,
                command.archetype(), command.sourceClass(), command.claimPolarity());
        WorldEvent event = command.worldEvent().map(draft -> new WorldEvent(
                draft.eventId(), draft.kind(), publishTick, sequence,
                draft.truthDescription())).orElse(null);
        List<NewsDeliveryPlan> plans = createPlans(command, news, publishTick, sequence);
        if ((long) deliveryPlanCount() + plans.size() > MAX_DELIVERY_PLANS) {
            throw new IllegalStateException("news delivery-plan capacity exceeded");
        }

        Optional<String> eventId = event == null
                ? Optional.empty() : Optional.of(event.eventId());
        SandboxNewsAcceptance acceptance = new SandboxNewsAcceptance(
                command.commandId(), command.newsId(), eventId, publishTick, sequence);

        // The delivery runtime validates the full batch before mutating any queue or identity map.
        deliveryRuntime.enqueueBatch(plans, publishTick);
        if (event != null) {
            worldEvents.add(event);
            eventIds.add(event.eventId());
        }
        newsIds.add(command.newsId());
        commandsById.put(command.commandId(), new AcceptedCommand(command, acceptance));
        nextSequence = sequence;
        return acceptance;
    }

    synchronized void advanceTo(long logicalTick) {
        deliveryRuntime.advanceTo(logicalTick);
    }

    synchronized List<DeliveredNews> deliveredTo(NewsRecipientId recipient) {
        return deliveryRuntime.deliveredTo(recipient);
    }

    synchronized KevinNewsObservation kevinObservation(int tick) {
        return new KevinNewsObservation(KEVIN, tick, deliveryRuntime.deliveredTo(KEVIN));
    }

    synchronized BlackSharkNewsObservation blackSharkObservation(int tick) {
        return new BlackSharkNewsObservation(
                BLACK_SHARK, tick, deliveryRuntime.deliveredTo(BLACK_SHARK));
    }

    synchronized List<WorldEvent> worldEventsForSandbox() {
        return List.copyOf(worldEvents);
    }

    static NewsRecipientId playerRecipient() {
        return PLAYER;
    }

    static NewsRecipientId kevinRecipient() {
        return KEVIN;
    }

    private int deliveryPlanCount() {
        return commandsById.size() == 0 ? 0 : commandsById.values().stream()
                .mapToInt(accepted -> accepted.planCount())
                .sum();
    }

    private List<NewsDeliveryPlan> createPlans(
            SandboxNewsEventCommand command, NewsItem news, long publishTick, long sequence) {
        List<NewsDeliveryPlan> plans = new ArrayList<>(AUTHORIZED_RECIPIENTS.size());
        if (command.statementType() == NewsItem.StatementType.REPORT) {
            plans.add(new NewsDeliveryPlan(KEVIN, news, publishTick, sequence));
            plans.add(new NewsDeliveryPlan(BLACK_SHARK, news, publishTick + 4L, sequence));
            plans.add(new NewsDeliveryPlan(LIN_GUO_XIONG, news, publishTick + 8L, sequence));
            plans.add(new NewsDeliveryPlan(PLAYER, news, publishTick + 12L, sequence));
            for (NewsRecipientId recipient : AUTHORIZED_RECIPIENTS) {
                if (!recipient.equals(KEVIN) && !recipient.equals(BLACK_SHARK)
                        && !recipient.equals(LIN_GUO_XIONG) && !recipient.equals(PLAYER)) {
                    plans.add(new NewsDeliveryPlan(recipient, news, publishTick + 16L, sequence));
                }
            }
        } else {
            for (NewsRecipientId recipient : AUTHORIZED_RECIPIENTS) {
                plans.add(new NewsDeliveryPlan(recipient, news, publishTick, sequence));
            }
        }
        if (plans.size() > MAX_DELIVERY_PLANS) {
            throw new IllegalStateException("news delivery-plan capacity exceeded");
        }
        return List.copyOf(plans);
    }

    private static void validateArchetype(SandboxNewsEventCommand command) {
        if (command.sourceClass() == StockMainAction.model.game.news.NewsSourceClass.UNCLASSIFIED) {
            throw new IllegalArgumentException("production News commands require an adopted source class");
        }
        NewsArchetype archetype = command.archetype();
        NewsClaimPolarity polarity = command.claimPolarity();
        NewsItem.StatementType statementType = command.statementType();
        boolean hasEvent = command.worldEvent().isPresent();
        switch (archetype) {
            case CONFIRMED_POSITIVE_FUNDAMENTAL -> {
                if (polarity != NewsClaimPolarity.BULLISH
                        || statementType != NewsItem.StatementType.CONFIRMATION || !hasEvent) {
                    throw new IllegalArgumentException("positive fundamental news requires bullish confirmation and a WorldEvent");
                }
            }
            case CONFIRMED_NEGATIVE_FUNDAMENTAL -> {
                if (polarity != NewsClaimPolarity.BEARISH
                        || statementType != NewsItem.StatementType.CONFIRMATION || !hasEvent) {
                    throw new IllegalArgumentException("negative fundamental news requires bearish confirmation and a WorldEvent");
                }
            }
            case MARKET_RUMOR -> {
                if (statementType != NewsItem.StatementType.REPORT) {
                    throw new IllegalArgumentException("market rumors require REPORT statement type");
                }
            }
            case LIQUIDITY_SQUEEZE -> {
                if (polarity != NewsClaimPolarity.NEUTRAL || !hasEvent) {
                    throw new IllegalArgumentException("liquidity-squeeze news requires neutral polarity and a WorldEvent");
                }
            }
            case UNSPECIFIED -> throw new IllegalArgumentException(
                    "production News commands require one of the four adopted archetypes");
        }
    }

    private record AcceptedCommand(
            SandboxNewsEventCommand command,
            SandboxNewsAcceptance acceptance) {
        private int planCount() {
            return command.statementType() == NewsItem.StatementType.REPORT
                    ? AUTHORIZED_RECIPIENTS.size() : AUTHORIZED_RECIPIENTS.size();
        }
    }
}
