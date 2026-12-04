package StockMainAction.model;

import StockMainAction.model.core.Transaction;
import StockMainAction.model.intelligence.PublicMarketTradeFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Model-owned projection from committed transactions to public scalar facts. */
final class PublicMarketTradeProjector {
    private PublicMarketTradeProjector() { }

    static PublicMarketTradeFacts project(List<Transaction> recentTransactions) {
        Objects.requireNonNull(recentTransactions, "recentTransactions");
        int start = Math.max(0, recentTransactions.size() - PublicMarketTradeFacts.LIMIT);
        List<PublicMarketTradeFacts.TradeSample> trades = new ArrayList<>(
                Math.min(PublicMarketTradeFacts.LIMIT, recentTransactions.size() - start));
        for (int index = start; index < recentTransactions.size(); index++) {
            Transaction transaction = Objects.requireNonNull(
                    recentTransactions.get(index), "transaction");
            trades.add(new PublicMarketTradeFacts.TradeSample(
                    transaction.getPrice(), transaction.getVolume(),
                    transaction.getActualVolume(), transaction.isBuyerInitiated()));
        }
        return new PublicMarketTradeFacts(trades);
    }

    static PublicMarketTradeFacts.TradeSample projectOne(Transaction transaction) {
        Objects.requireNonNull(transaction, "transaction");
        return new PublicMarketTradeFacts.TradeSample(
                transaction.getPrice(), transaction.getVolume(),
                transaction.getActualVolume(), transaction.isBuyerInitiated());
    }
}
