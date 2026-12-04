package StockMainAction.model.account;

import java.util.Objects;

/** Detached account facts for the model-owned player only. */
public record PlayerAccountFacts(
        AccountSnapshot account,
        double averageCostPrice) {

    public PlayerAccountFacts {
        account = Objects.requireNonNull(account, "account");
        if (!Double.isFinite(averageCostPrice) || averageCostPrice < 0) {
            throw new IllegalArgumentException("invalid player average cost");
        }
    }
}
