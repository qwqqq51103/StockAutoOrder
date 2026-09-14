package StockMainAction.model.agent;

import StockMainAction.model.InstitutionalTraderAI;
import StockMainAction.model.MainForceStrategyWithOrderBook;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.core.Trader;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;

/**
 * Binds registry descriptors to the legacy objects that StockMarketModel has
 * already created.
 */
public final class ImportantActorBinder {
    private ImportantActorBinder() {
    }

    public static List<NamedAgentAdapter> bind(
            ImportantActorRegistry registry,
            MainForceStrategyWithOrderBook mainForce,
            List<MarketBehavior> marketMakers,
            List<InstitutionalTraderAI> institutionalInvestors,
            List<RetailInvestorAI> retailInvestors) {
        Objects.requireNonNull(registry, "registry");
        Objects.requireNonNull(marketMakers, "marketMakers");
        Objects.requireNonNull(institutionalInvestors, "institutionalInvestors");
        Objects.requireNonNull(retailInvestors, "retailInvestors");

        IdentityHashMap<Trader, Boolean> claimed = new IdentityHashMap<>();
        List<NamedAgentAdapter> result = new ArrayList<>(registry.descriptors().size());
        for (ImportantActorRegistry.Descriptor descriptor : registry.descriptors()) {
            Trader delegate = resolve(
                    descriptor.binding(),
                    mainForce,
                    marketMakers,
                    institutionalInvestors,
                    retailInvestors);
            if (delegate == null) {
                throw new IllegalStateException("unable to resolve legacy binding: "
                        + descriptor.binding().legacyTraderId());
            }
            if (!descriptor.identity().legacyTraderType().equals(delegate.getTraderType())) {
                throw new IllegalStateException("legacy type mismatch for "
                        + descriptor.identity().agentId() + ": expected "
                        + descriptor.identity().legacyTraderType() + ", actual "
                        + delegate.getTraderType());
            }
            if (claimed.put(delegate, Boolean.TRUE) != null) {
                throw new IllegalStateException("legacy Trader is bound more than once: "
                        + delegate.getDisplayName());
            }
            result.add(new NamedAgentAdapter(descriptor.identity(), delegate));
        }
        return List.copyOf(result);
    }

    private static Trader resolve(
            LegacyActorBinding binding,
            MainForceStrategyWithOrderBook mainForce,
            List<MarketBehavior> marketMakers,
            List<InstitutionalTraderAI> institutionalInvestors,
            List<RetailInvestorAI> retailInvestors) {
        return switch (binding.kind()) {
            case MAIN_FORCE -> mainForce;
            case MARKET_MAKER -> resolveMarketMaker(binding, marketMakers);
            case INSTITUTIONAL -> resolveInstitutional(binding, institutionalInvestors);
            case RETAIL -> resolveRetail(binding, retailInvestors);
        };
    }

    private static Trader resolveMarketMaker(
            LegacyActorBinding binding,
            List<MarketBehavior> marketMakers) {
        int index = binding.ordinal() - 1;
        if (index < 0 || index >= marketMakers.size()) {
            return null;
        }
        return marketMakers.get(index);
    }

    private static Trader resolveInstitutional(
            LegacyActorBinding binding,
            List<InstitutionalTraderAI> institutionalInvestors) {
        int seen = 0;
        for (InstitutionalTraderAI investor : institutionalInvestors) {
            if (investor != null && binding.legacyTraderType().equals(investor.getTraderType())) {
                seen++;
                if (seen == binding.ordinal()) {
                    return investor;
                }
            }
        }
        return null;
    }

    private static Trader resolveRetail(
            LegacyActorBinding binding,
            List<RetailInvestorAI> retailInvestors) {
        RetailInvestorAI found = null;
        for (RetailInvestorAI investor : retailInvestors) {
            if (investor != null && binding.legacyTraderId().equals(investor.getTraderID())) {
                if (found != null) {
                    throw new IllegalStateException("duplicate retail legacy ID: "
                            + binding.legacyTraderId());
                }
                found = investor;
            }
        }
        return found;
    }
}
