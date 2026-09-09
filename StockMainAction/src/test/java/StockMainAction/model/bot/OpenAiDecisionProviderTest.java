package StockMainAction.model.bot;

import static org.junit.Assert.assertEquals;
import StockMainAction.model.core.OrderType;
import org.junit.Test;

public class OpenAiDecisionProviderTest {
    @Test
    public void parsesStructuredResponsesApiOutput() {
        String body = "{\"output\":[{\"content\":[{\"type\":\"output_text\",\"text\":"
                + "\"{\\\"action\\\":\\\"SELL\\\",\\\"orderType\\\":\\\"LIMIT\\\","
                + "\\\"quantityRatio\\\":0.07,\\\"priceOffsetTicks\\\":1,"
                + "\\\"confidence\\\":0.8,\\\"reason\\\":\\\"flow reversal\\\"}\"}]}]}";
        OpenAiDecisionProvider provider = new OpenAiDecisionProvider("test-key", "test-model");

        BotDecision decision = provider.parseDecision(body);

        assertEquals(BotDecision.Action.SELL, decision.action());
        assertEquals(OrderType.LIMIT, decision.orderType());
        assertEquals(0.07, decision.quantityRatio(), 0.0);
    }
}
