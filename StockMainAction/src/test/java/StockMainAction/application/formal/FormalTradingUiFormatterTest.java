package StockMainAction.application.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.persistence.session.SessionGeneration;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import org.junit.Test;

/** Player-facing formatting and private-error suppression evidence. */
public class FormalTradingUiFormatterTest {
    @Test
    public void formatsMarketValuesWithTaiwanTradingConventions() {
        assertEquals("10.25", FormalTradingUiFormatter.price(10.25));
        assertEquals("NT$9,842,500", FormalTradingUiFormatter.money(9842500));
        assertEquals("NT$10,000,075", FormalTradingUiFormatter.money(10000074.7));
        assertEquals("NT$193", FormalTradingUiFormatter.money(192.5));
        assertEquals("+NT$75", FormalTradingUiFormatter.signedMoney(74.7));
        assertEquals("-NT$75", FormalTradingUiFormatter.signedMoney(-74.7));
        assertEquals("NT$0", FormalTradingUiFormatter.signedMoney(0));
        assertEquals("+2.35%", FormalTradingUiFormatter.percent(2.35));
        assertEquals("-1.50", FormalTradingUiFormatter.signedPrice(-1.5));
        assertEquals("12,000 股", FormalTradingUiFormatter.shares(12000));
        assertEquals("買進", FormalTradingUiFormatter.side(OrderSide.BUY));
        assertEquals("賣出", FormalTradingUiFormatter.side(OrderSide.SELL));
        assertEquals("市價", FormalTradingUiFormatter.orderType(OrderType.MARKET));
        assertEquals("已成交", FormalTradingUiFormatter.orderStatus(OrderStatus.FILLED));
        assertEquals("NT$1,025", FormalTradingUiFormatter.orderEstimate(10.25, 100, true));
        assertEquals("NT$1,025（非保證成交價）",
                FormalTradingUiFormatter.orderEstimate(10.25, 100, false));
    }

    @Test
    public void translatesTypedReasonsAndDoesNotExposeExceptionDetails() {
        FormalCommandResult<Void> failed = new FormalCommandResult<>(
                FormalCommandStatus.FAILED, new SessionGeneration(1), null, "INVALID_PRICE");
        assertTrue(FormalTradingUiFormatter.commandFeedback(failed).contains("價格格式不正確"));

        FormalCommandResult<Void> internalFailure = new FormalCommandResult<>(
                FormalCommandStatus.FAILED, new SessionGeneration(1), null,
                "java.lang.IllegalStateException: internal state");
        String feedback = FormalTradingUiFormatter.commandFeedback(internalFailure);
        assertTrue(feedback.contains("操作失敗"));
        assertFalse(feedback.contains("IllegalStateException"));
        assertFalse(feedback.contains("java.lang"));
    }
}
