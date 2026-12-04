package StockMainAction.model.agent;

import StockMainAction.model.StockMarketModel;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Version-controlled descriptors for the six important market actors.
 *
 * <p>The registry owns identity metadata and compatibility bindings only. It
 * never constructs a Trader, account, order or market state.</p>
 */
public final class ImportantActorRegistry {
    public record Descriptor(AgentIdentity identity, LegacyActorBinding binding) {
        public Descriptor {
            identity = Objects.requireNonNull(identity, "identity");
            binding = Objects.requireNonNull(binding, "binding");
            if (!identity.importantActor()) {
                throw new IllegalArgumentException("important actor descriptors must be marked important");
            }
            if (!identity.legacyTraderId().equals(binding.legacyTraderId())) {
                throw new IllegalArgumentException("identity and binding legacy IDs must match");
            }
            if (!identity.legacyTraderType().equals(binding.legacyTraderType())) {
                throw new IllegalArgumentException("identity and binding legacy types must match");
            }
        }
    }

    private final List<Descriptor> descriptors;

    public ImportantActorRegistry(List<Descriptor> descriptors) {
        Objects.requireNonNull(descriptors, "descriptors");
        List<Descriptor> copy = new ArrayList<>(descriptors.size());
        Set<String> agentIds = new HashSet<>();
        Set<String> displayNames = new HashSet<>();
        Set<LegacyActorBinding> bindings = new HashSet<>();
        for (Descriptor descriptor : descriptors) {
            Descriptor value = Objects.requireNonNull(descriptor, "descriptor");
            if (!agentIds.add(value.identity().agentId())) {
                throw new IllegalArgumentException("duplicate agent ID: " + value.identity().agentId());
            }
            if (!displayNames.add(value.identity().displayName())) {
                throw new IllegalArgumentException("duplicate display name: " + value.identity().displayName());
            }
            if (!bindings.add(value.binding())) {
                throw new IllegalArgumentException("duplicate legacy binding: "
                        + value.binding().legacyTraderId());
            }
            copy.add(value);
        }
        if (copy.size() != 6) {
            throw new IllegalArgumentException("Phase 1 registry must contain exactly six important actors");
        }
        this.descriptors = List.copyOf(copy);
    }

    /**
     * Retained for source and binary linkage only. Canonical identities require
     * an active model-construction capability and are never available without
     * a session owner.
     */
    @Deprecated
    public static ImportantActorRegistry defaults() {
        throw new IllegalStateException(
                "Canonical actor registry creation requires model bootstrap capability");
    }

    /** Called only while a StockMarketModel consumes its private bootstrap capability. */
    public static ImportantActorRegistry createDefaultsForModelBootstrap(
            StockMarketModel model,
            StockMarketModel.ImportantActorRegistryBootstrapCapability capability) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(capability, "capability").consumeFor(model);
        return new ImportantActorRegistry(List.of(
                descriptor(
                        "actor.lin_guo_xiong",
                        "林國雄",
                        "LOCAL_CAPITAL",
                        LegacyActorBinding.mainForce(),
                        "本地大型資金、具階段性操作的主力"),
                descriptor(
                        "actor.black_shark_capital",
                        "Black Shark Capital",
                        "INSTITUTIONAL_FOREIGN",
                        LegacyActorBinding.institutional("FOREIGN", 1),
                        "外部大型資金、趨勢與持倉影響"),
                descriptor(
                        "actor.yongsheng_investment",
                        "永盛投資",
                        "INSTITUTIONAL_TRUST",
                        LegacyActorBinding.institutional("INVESTMENT_TRUST", 1),
                        "中期機構配置、偏均值與資產配置"),
                descriptor(
                        "actor.alpha_trading",
                        "Alpha Trading",
                        "MARKET_MAKER",
                        LegacyActorBinding.marketMaker(1),
                        "短線交易、雙邊報價與流動性供給"),
                descriptor(
                        "actor.kevin",
                        "Kevin",
                        "RETAIL_BREAKOUT",
                        LegacyActorBinding.retail(4),
                        "積極追價、突破型散戶"),
                descriptor(
                        "actor.lao_wang",
                        "老王",
                        "RETAIL_CONTRARIAN",
                        LegacyActorBinding.retail(3),
                        "逆勢低接、反向判斷型散戶")
        ));
    }

    public List<Descriptor> descriptors() {
        return descriptors;
    }

    public List<Descriptor> getDescriptors() {
        return descriptors();
    }

    public java.util.Optional<Descriptor> findByAgentId(String agentId) {
        if (agentId == null) {
            return java.util.Optional.empty();
        }
        return descriptors.stream()
                .filter(descriptor -> descriptor.identity().agentId().equals(agentId))
                .findFirst();
    }

    public java.util.Optional<Descriptor> findByLegacyTraderId(String legacyTraderId) {
        if (legacyTraderId == null) {
            return java.util.Optional.empty();
        }
        return descriptors.stream()
                .filter(descriptor -> descriptor.binding().legacyTraderId().equals(legacyTraderId))
                .findFirst();
    }

    private static Descriptor descriptor(
            String agentId,
            String displayName,
            String category,
            LegacyActorBinding binding,
            String description) {
        return new Descriptor(new AgentIdentity(
                agentId,
                displayName,
                category,
                binding.legacyTraderId(),
                binding.legacyTraderType(),
                true,
                description), binding);
    }
}
