package StockMainAction.model;

import StockMainAction.model.core.Transaction;
import StockMainAction.model.intelligence.PlayerTradeHistoryFacts;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** Keeps raw transaction and player identity references inside the model boundary. */
final class PlayerTradeHistoryProjector {
    private PlayerTradeHistoryProjector() { }

    static PlayerTradeHistoryFacts project(List<Transaction> history, PersonalAI player) {
        Objects.requireNonNull(history, "history");
        Objects.requireNonNull(player, "player");
        List<PlayerTradeHistoryFacts.Entry> result =
                new ArrayList<>(PlayerTradeHistoryFacts.LIMIT);
        for (int index = history.size() - 1;
                index >= 0 && result.size() < PlayerTradeHistoryFacts.LIMIT; index--) {
            Transaction transaction = history.get(index);
            if (transaction == null) continue;
            boolean liveBuyerIsPlayer = transaction.getBuyer() == player;
            boolean liveSellerIsPlayer = transaction.getSeller() == player;
            boolean restoredBuyerIsPlayer = "PERSONAL".equals(transaction.getRestoredBuyerId());
            boolean restoredSellerIsPlayer = "PERSONAL".equals(transaction.getRestoredSellerId());
            boolean projectionBuyer = liveBuyerIsPlayer || restoredBuyerIsPlayer;
            boolean projectionSeller = liveSellerIsPlayer || restoredSellerIsPlayer;
            int volume = transaction.isMarketOrder() && transaction.getActualVolume() > 0
                    ? transaction.getActualVolume() : transaction.getVolume();
            if ((projectionBuyer || projectionSeller) && volume > 0) {
                result.add(new PlayerTradeHistoryFacts.Entry(
                        transaction.getId(), projectionBuyer, projectionSeller,
                        liveBuyerIsPlayer, liveSellerIsPlayer,
                        transaction.getRestoredBuyerId() != null
                                || transaction.getRestoredSellerId() != null,
                        transaction.getPrice(), volume, transaction.getTimestamp(),
                        transaction.getSimulationTick(), transaction.getBuyerName(),
                        transaction.getSellerName()));
            }
        }
        return new PlayerTradeHistoryFacts(result);
    }

    /**
     * Removes counterparty display labels while Career's typed label policy is pending.
     * The trade itself remains available to the current player; an unknown label is safer
     * than publishing a live participant's real display name without an approved policy.
     */
    static PlayerTradeHistoryFacts withoutCounterpartyNames(PlayerTradeHistoryFacts facts) {
        Objects.requireNonNull(facts, "facts");
        return new PlayerTradeHistoryFacts(facts.entries().stream()
                .map(entry -> new PlayerTradeHistoryFacts.Entry(
                        entry.transactionId(), entry.projectionBuyer(), entry.projectionSeller(),
                        entry.liveBuyerIsPlayer(), entry.liveSellerIsPlayer(), entry.restored(),
                        entry.price(), entry.volume(), entry.timestamp(), entry.simulationTick(),
                        null, null))
                .collect(Collectors.toList()));
    }
}
