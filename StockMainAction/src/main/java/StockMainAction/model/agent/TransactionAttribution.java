package StockMainAction.model.agent;

import StockMainAction.model.core.Transaction;
import java.util.Objects;
import java.util.Optional;

/**
 * Runtime-only named participant attribution for a committed transaction.
 *
 * <p>Legacy Transaction fields remain unchanged. Empty optionals represent
 * background or legacy-only participants.</p>
 */
public final class TransactionAttribution {
    private final String transactionId;
    private final Optional<String> buyerAgentId;
    private final Optional<String> sellerAgentId;

    public TransactionAttribution(
            String transactionId,
            Optional<String> buyerAgentId,
            Optional<String> sellerAgentId) {
        this.transactionId = Objects.requireNonNull(transactionId, "transactionId");
        this.buyerAgentId = normalize(buyerAgentId);
        this.sellerAgentId = normalize(sellerAgentId);
    }

    public static TransactionAttribution from(
            Transaction transaction,
            ActorIdentityResolver resolver) {
        Objects.requireNonNull(transaction, "transaction");
        Objects.requireNonNull(resolver, "resolver");
        return new TransactionAttribution(
                transaction.getId() == null ? "" : transaction.getId(),
                resolver.resolve(transaction.getBuyer()).map(AgentIdentity::agentId),
                resolver.resolve(transaction.getSeller()).map(AgentIdentity::agentId));
    }

    public String getTransactionId() {
        return transactionId;
    }

    public Optional<String> getBuyerAgentId() {
        return buyerAgentId;
    }

    public Optional<String> getSellerAgentId() {
        return sellerAgentId;
    }

    public Optional<String> buyerAgentId() {
        return buyerAgentId;
    }

    public Optional<String> sellerAgentId() {
        return sellerAgentId;
    }

    public boolean hasNamedParticipant() {
        return buyerAgentId.isPresent() || sellerAgentId.isPresent();
    }

    private static Optional<String> normalize(Optional<String> value) {
        if (value == null || value.isEmpty()) {
            return Optional.empty();
        }
        String normalized = value.get().trim();
        return normalized.isEmpty() ? Optional.empty() : Optional.of(normalized);
    }
}
