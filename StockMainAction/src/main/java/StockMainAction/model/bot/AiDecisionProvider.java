package StockMainAction.model.bot;

import java.util.concurrent.CompletableFuture;

@FunctionalInterface
public interface AiDecisionProvider extends AutoCloseable {
    CompletableFuture<BotDecision> request(String botId, MarketSnapshot snapshot);
    @Override default void close() { }
}
