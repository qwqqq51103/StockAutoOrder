package StockMainAction.application.formal;

import StockMainAction.model.core.OrderSide;
import StockMainAction.model.intelligence.PlayerTradeHistoryFacts;
import java.util.List;
import java.util.Objects;

/** Generation-bound, detached view of the current player's recent trades. */
public record PlayerTradeHistorySnapshot(
        long generation,
        List<FormalTradingViewSnapshot.TradeView> trades) {

    public PlayerTradeHistorySnapshot {
        if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        trades = List.copyOf(Objects.requireNonNull(trades, "trades"));
        for (FormalTradingViewSnapshot.TradeView trade : trades) {
            Objects.requireNonNull(trade, "trade");
        }
        if (trades.size() > PlayerTradeHistoryFacts.LIMIT) {
            throw new IllegalArgumentException("player trade history exceeds its bound");
        }
    }

    public static PlayerTradeHistorySnapshot fromFacts(
            long generation, PlayerTradeHistoryFacts facts) {
        Objects.requireNonNull(facts, "facts");
        return new PlayerTradeHistorySnapshot(generation,
                facts.entries().stream().map(entry -> {
                    String counterparty = entry.projectionBuyer()
                            ? entry.sellerName() : entry.buyerName();
                    return new FormalTradingViewSnapshot.TradeView(
                            entry.transactionId(),
                            entry.projectionBuyer() ? OrderSide.BUY : OrderSide.SELL,
                            entry.price(), entry.volume(), Math.max(0L, entry.timestamp()),
                            entry.simulationTick(), counterparty);
                }).toList());
    }
}
