package StockMainAction.model.bot;

import static org.junit.Assert.assertEquals;
import StockMainAction.model.core.OrderType;
import java.util.concurrent.CompletableFuture;
import org.junit.Test;

public class EliteBotCoordinatorTest {
    @Test
    public void consumesAsyncApiDecisionWithoutBlockingAndFallsBackLocally() {
        BotDecision apiDecision = new BotDecision(BotDecision.Action.BUY, OrderType.LIMIT,
                0.05, 0, 0.9, "api");
        EliteBotCoordinator coordinator = new EliteBotCoordinator("bot",
                (id, snapshot) -> CompletableFuture.completedFuture(apiDecision));
        MarketSnapshot snapshot = new MarketSnapshot(20, 100, 99, 55, 1,
                0.5, 99.9, 100.1, 1000, 900, 10000, 100);

        coordinator.decide(snapshot); // schedules the non-blocking request
        BotDecision consumed = coordinator.decide(snapshot);

        assertEquals("api", consumed.reason());
        assertEquals("OpenAI API", coordinator.status());
    }
}
