package StockMainAction.model.agent;

import StockMainAction.model.core.Trader;
import StockMainAction.model.user.UserAccount;
import java.util.Objects;

/**
 * Identity facade over an already-created legacy Trader.
 *
 * <p>This class intentionally does not implement Trader. Orders must continue
 * to carry the original Trader object so the existing account and matching
 * callbacks remain the single source of truth.</p>
 */
public final class NamedAgentAdapter {
    private final AgentIdentity identity;
    private final Trader delegate;

    public NamedAgentAdapter(AgentIdentity identity, Trader delegate) {
        this.identity = Objects.requireNonNull(identity, "identity");
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        if (delegate.getAccount() == null) {
            throw new IllegalArgumentException("delegate must expose an account");
        }
        if (!identity.legacyTraderType().equals(delegate.getTraderType())) {
            throw new IllegalArgumentException("delegate trader type does not match identity: "
                    + identity.agentId());
        }
    }

    public AgentIdentity getIdentity() {
        return identity;
    }

    public Trader getDelegate() {
        return delegate;
    }

    /** Returns the exact account owned by the delegated Trader. */
    public UserAccount getAccount() {
        return delegate.getAccount();
    }

    public String getAgentId() {
        return identity.agentId();
    }

    public String getDisplayName() {
        return identity.displayName();
    }

    public String getLegacyTraderId() {
        return identity.legacyTraderId();
    }

    public String getLegacyTraderType() {
        return identity.legacyTraderType();
    }

    public boolean isImportantActor() {
        return identity.importantActor();
    }
}
