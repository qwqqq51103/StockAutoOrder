package StockMainAction.model.agent;

import StockMainAction.model.core.Trader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.HashMap;

/**
 * Resolves identity metadata without becoming a second market or account
 * source of truth.
 */
public final class ActorIdentityResolver {
    private static final ActorIdentityResolver EMPTY = new ActorIdentityResolver(List.of());

    private final Map<Trader, AgentIdentity> identitiesByTrader;
    private final Map<String, AgentIdentity> identitiesByAgentId;
    private final Map<String, AgentIdentity> identitiesByLegacyTraderId;
    private final Map<String, NamedAgentAdapter> adaptersByAgentId;
    private final List<NamedAgentAdapter> namedActors;

    public ActorIdentityResolver(Collection<NamedAgentAdapter> adapters) {
        Objects.requireNonNull(adapters, "adapters");
        IdentityHashMap<Trader, AgentIdentity> traderMap = new IdentityHashMap<>();
        Map<String, AgentIdentity> agentMap = new HashMap<>();
        Map<String, AgentIdentity> legacyMap = new HashMap<>();
        Map<String, NamedAgentAdapter> adapterMap = new HashMap<>();
        List<NamedAgentAdapter> copy = new ArrayList<>(adapters.size());

        for (NamedAgentAdapter adapter : adapters) {
            NamedAgentAdapter value = Objects.requireNonNull(adapter, "adapter");
            if (traderMap.put(value.getDelegate(), value.getIdentity()) != null) {
                throw new IllegalArgumentException("a Trader is bound to multiple identities: "
                        + value.getDelegate().getDisplayName());
            }
            if (agentMap.put(value.getAgentId(), value.getIdentity()) != null) {
                throw new IllegalArgumentException("duplicate agent ID: " + value.getAgentId());
            }
            if (legacyMap.put(value.getLegacyTraderId(), value.getIdentity()) != null) {
                throw new IllegalArgumentException("duplicate legacy trader ID: "
                        + value.getLegacyTraderId());
            }
            if (adapterMap.put(value.getAgentId(), value) != null) {
                throw new IllegalArgumentException("duplicate adapter agent ID: " + value.getAgentId());
            }
            copy.add(value);
        }

        this.identitiesByTrader = Collections.unmodifiableMap(new IdentityHashMap<>(traderMap));
        this.identitiesByAgentId = Map.copyOf(agentMap);
        this.identitiesByLegacyTraderId = Map.copyOf(legacyMap);
        this.adaptersByAgentId = Map.copyOf(adapterMap);
        this.namedActors = List.copyOf(copy);
    }

    public static ActorIdentityResolver empty() {
        return EMPTY;
    }

    public Optional<AgentIdentity> resolve(Trader trader) {
        return trader == null
                ? Optional.empty()
                : Optional.ofNullable(identitiesByTrader.get(trader));
    }

    public Optional<AgentIdentity> resolveAgentIdentity(Trader trader) {
        return resolve(trader);
    }

    public Optional<AgentIdentity> findByAgentId(String agentId) {
        return agentId == null ? Optional.empty() : Optional.ofNullable(identitiesByAgentId.get(agentId));
    }

    public Optional<AgentIdentity> findByLegacyTraderId(String legacyTraderId) {
        return legacyTraderId == null
                ? Optional.empty()
                : Optional.ofNullable(identitiesByLegacyTraderId.get(legacyTraderId));
    }

    public Optional<NamedAgentAdapter> findAdapter(String agentId) {
        return agentId == null ? Optional.empty() : Optional.ofNullable(adaptersByAgentId.get(agentId));
    }

    public List<NamedAgentAdapter> namedActors() {
        return namedActors;
    }

    public List<NamedAgentAdapter> getNamedActors() {
        return namedActors();
    }
}
