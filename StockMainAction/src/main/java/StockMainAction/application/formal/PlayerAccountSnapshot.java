package StockMainAction.application.formal;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.account.PlayerAccountFacts;
import java.util.Objects;

/** Generation-bound detached snapshot of the current player's account only. */
public record PlayerAccountSnapshot(
        long generation,
        AccountSnapshot account,
        double averageCostPrice) {

    public PlayerAccountSnapshot {
        if (generation <= 0) throw new IllegalArgumentException("generation must be positive");
        account = Objects.requireNonNull(account, "account");
        if (!Double.isFinite(averageCostPrice) || averageCostPrice < 0) {
            throw new IllegalArgumentException("invalid player average cost");
        }
    }

    public static PlayerAccountSnapshot fromFacts(long generation, PlayerAccountFacts facts) {
        Objects.requireNonNull(facts, "facts");
        return new PlayerAccountSnapshot(
                generation, facts.account(), facts.averageCostPrice());
    }

    public FormalTradingViewSnapshot.PlayerAccount toView(double currentPrice) {
        if (!Double.isFinite(currentPrice) || currentPrice <= 0) {
            throw new IllegalArgumentException("currentPrice must be positive and finite");
        }
        long totalCashCents = account.totalCashCents();
        int totalStocks = account.totalStocks();
        double totalCash = centsToAmount(totalCashCents);
        return new FormalTradingViewSnapshot.PlayerAccount(
                centsToAmount(account.availableCashCents()),
                centsToAmount(account.frozenCashCents()),
                totalCash,
                account.availableStocks(),
                account.frozenStocks(),
                totalStocks,
                totalCash + totalStocks * currentPrice,
                averageCostPrice);
    }

    private static double centsToAmount(long cents) {
        return cents / 100.0;
    }
}
