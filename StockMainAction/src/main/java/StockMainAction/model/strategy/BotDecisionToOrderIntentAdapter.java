package StockMainAction.model.strategy;

import StockMainAction.model.bot.BotDecision;
import StockMainAction.model.bot.BotRiskManager;
import StockMainAction.model.bot.MarketSnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderType;
import java.util.Optional;

/**
 * Pure conversion from a legacy BotDecision to the existing canonical
 * NEW-ORDER record. It never selects a Goal, classifies tactical compatibility,
 * or touches the account, stock, or matching engine. The caller owns the
 * Goal/risk decision boundary; this adapter only converts an already-approved
 * decision into an intent.
 */
public final class BotDecisionToOrderIntentAdapter {
    public Optional<OrderIntent> adapt(BotDecision decision, ExecutionContext context) {
        if (decision == null || context == null) return Optional.empty();
        if (decision.action() == BotDecision.Action.HOLD || decision.confidence() < 0.20) {
            return Optional.empty();
        }

        MarketSnapshot snapshot = context.marketSnapshot();
        OrderSide side = decision.action() == BotDecision.Action.BUY
                ? OrderSide.BUY : OrderSide.SELL;
        int quantity = resolveQuantity(decision, context, side);
        if (quantity <= 0) return Optional.empty();

        if (decision.orderType() == OrderType.MARKET) {
            return Optional.of(OrderIntent.market(side, quantity,
                    "elite AI: " + decision.reason()));
        }

        double reference = side == OrderSide.BUY && snapshot.bestBid() > 0.0
                ? snapshot.bestBid()
                : side == OrderSide.SELL && snapshot.bestAsk() > 0.0
                        ? snapshot.bestAsk() : snapshot.price();
        double tick = context.tickSizeProvider().tickSize(reference);
        if (!Double.isFinite(tick) || tick <= 0.0) return Optional.empty();
        double rawPrice = Math.max(0.01, reference + decision.priceOffsetTicks() * tick);
        double price = context.priceNormalizer().normalize(rawPrice);
        if (!Double.isFinite(price) || price <= 0.0) return Optional.empty();
        return Optional.of(decision.orderType() == OrderType.FOK
                ? OrderIntent.fok(side, quantity, price, "elite AI: " + decision.reason())
                : OrderIntent.limit(side, quantity, price, "elite AI: " + decision.reason()));
    }

    private int resolveQuantity(BotDecision decision, ExecutionContext context, OrderSide side) {
        var account = context.accountSnapshot();
        MarketSnapshot snapshot = context.marketSnapshot();
        if (side == OrderSide.BUY) {
            double availableFunds = Math.max(0.0, account.availableCashCents() / 100.0);
            double price = Math.max(0.01, snapshot.price());
            long byFunds = boundedLong(Math.floor(availableFunds * decision.quantityRatio() / price));
            return Math.min(toInt(byFunds), maxBotBuyQuantityWithinHardLimit(decision, context));
        }

        long byStocks = boundedLong(Math.floor(
                Math.max(0, account.availableStocks()) * decision.quantityRatio()));
        int quantity = toInt(byStocks);
        if (decision.quantityRatio() > 0.0 && account.availableStocks() > 0) {
            quantity = Math.max(1, quantity);
        }
        return quantity;
    }

    /** Mirrors the existing RetailInvestorAI hard position guard using read-only context values. */
    private int maxBotBuyQuantityWithinHardLimit(
            BotDecision decision, ExecutionContext context) {
        MarketSnapshot snapshot = context.marketSnapshot();
        double markPrice = Math.max(0.01, Math.max(snapshot.price(), snapshot.bestAsk()));
        if (decision.orderType() == OrderType.MARKET) {
            markPrice *= 1.0 + context.maxMarketSlippageRatio();
        } else {
            double reference = snapshot.bestBid() > 0.0 ? snapshot.bestBid() : snapshot.price();
            double tick = context.tickSizeProvider().tickSize(reference);
            if (!Double.isFinite(tick) || tick <= 0.0) return 0;
            double limitPrice = context.priceNormalizer().normalize(Math.max(0.01,
                    reference + decision.priceOffsetTicks() * tick));
            if (!Double.isFinite(limitPrice) || limitPrice <= 0.0) return 0;
            markPrice = Math.max(markPrice, limitPrice);
        }

        var account = context.accountSnapshot();
        double equity = account.totalCashCents() / 100.0
                + account.totalStocks() * markPrice;
        if (!Double.isFinite(equity) || equity <= 0.0) return 0;
        long pendingBuyStocks = context.pendingOwnBuyStocks();
        double projectedPositionRatio = (account.totalStocks() + pendingBuyStocks)
                * markPrice / Math.max(0.01, equity);
        if (projectedPositionRatio >= BotRiskManager.SOFT_POSITION_LIMIT_RATIO) return 0;
        long maxPositionStocks = boundedLong(Math.floor(
                equity * BotRiskManager.HARD_POSITION_LIMIT_RATIO / markPrice));
        long remaining = maxPositionStocks - account.totalStocks() - pendingBuyStocks;
        return remaining <= 0 ? 0 : toInt(remaining);
    }

    private static long boundedLong(double value) {
        if (!Double.isFinite(value) || value <= 0.0) return 0L;
        return Math.min(Integer.MAX_VALUE, (long) value);
    }

    private static int toInt(long value) {
        return (int) Math.min(Integer.MAX_VALUE, Math.max(0L, value));
    }
}
