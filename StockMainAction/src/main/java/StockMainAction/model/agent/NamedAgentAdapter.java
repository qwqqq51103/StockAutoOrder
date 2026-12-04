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
    private volatile Runnable delegateAliasGuard = () -> { };
    private boolean delegateAliasGuardBound;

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

    /** Binds a Career boundary before the session is published to callers. */
    public synchronized void bindDelegateAliasGuard(Runnable guard) {
        if (delegateAliasGuardBound) {
            throw new IllegalStateException("named actor delegate guard is already bound");
        }
        delegateAliasGuard = Objects.requireNonNull(guard, "guard");
        delegateAliasGuardBound = true;
    }

    public Trader getDelegate() {
        delegateAliasGuard.run();
        return delegate;
    }

    /** Returns the exact account owned by the delegated Trader. */
    public UserAccount getAccount() {
        delegateAliasGuard.run();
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
