package StockMainAction.model;

import java.util.Objects;

/** Package bridge for the fixed, package-private Career owner codecs. */
public final class CareerContinuationOwnerCodecBridge {
    private CareerContinuationOwnerCodecBridge() { }

    public static byte[] encode(Object snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot instanceof CareerCommittedPlayerTradeHistoryOwnerSnapshot value) {
            return CareerCommittedPlayerTradeHistoryOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerParticipantAccountOwnerSnapshot value) {
            return CareerParticipantAccountOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerOrderBookOwnerSnapshot value) {
            return CareerOrderBookOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerPlayerLimitOrderContinuationOwnerSnapshot value) {
            return CareerPlayerLimitOrderContinuationBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerRngOwnerSnapshot value) {
            return CareerRngOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerEventNewsPolicyOwnerSnapshot value) {
            return CareerEventNewsPolicyOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerPublicMarketActivityOwnerSnapshot value) {
            return CareerPublicMarketActivityOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerMarketAnalyticsOwnerSnapshot value) {
            return CareerMarketAnalyticsOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerStockQuoteOwnerSnapshot value) {
            return CareerStockQuoteOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerIdentityDayOwnerSnapshot value) {
            return CareerIdentityDayOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerActorOrderAgeOwnerSnapshot value) {
            return CareerActorOrderAgeOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerMainForceDecisionOwnerSnapshot value) {
            return CareerMainForceDecisionOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerMarketMakerDecisionOwnerSnapshot value) {
            return CareerMarketMakerDecisionOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerNoiseTraderDecisionOwnerSnapshot value) {
            return CareerNoiseTraderDecisionOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerInstitutionalCoreOwnerSnapshot value) {
            return CareerInstitutionalCoreOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerNamedAgentRuntimeOwnerSnapshot value) {
            return CareerNamedAgentRuntimeOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerBlackSharkBeliefOwnerSnapshot value) {
            return CareerBlackSharkBeliefOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerLaoWangBeliefOwnerSnapshot value) {
            return CareerLaoWangBeliefOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerLaoWangSupportOwnerSnapshot value) {
            return CareerLaoWangSupportOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerNamedInstitutionalTacticalOwnerSnapshot value) {
            return CareerNamedInstitutionalTacticalOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerKevinCadenceSupportOwnerSnapshot value) {
            return CareerKevinCadenceSupportOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerKevinStrategyModeOwnerSnapshot value) {
            return CareerKevinStrategyModeOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerRetailCoreOwnerSnapshot value) {
            return CareerRetailCoreOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerPersonalAIOwnerSnapshot value) {
            return CareerPersonalAIOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerRetailStrategyConfigOwnerSnapshot value) {
            return CareerRetailStrategyConfigOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerRetailBotStrategyOwnerSnapshot value) {
            return CareerRetailBotStrategyOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerTransactionHistoryOwnerSnapshot value) {
            return CareerTransactionHistoryOwnerBinaryCodec.encode(value);
        }
        throw new IllegalArgumentException(
                "Unsupported Career continuation owner snapshot: "
                        + snapshot.getClass().getName());
    }

    public static Object decode(int slot, byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        return switch (slot) {
            case 4 -> CareerCommittedPlayerTradeHistoryOwnerBinaryCodec.decode(encoded);
            case 5 -> CareerParticipantAccountOwnerBinaryCodec.decode(encoded);
            case 6 -> CareerOrderBookOwnerBinaryCodec.decode(encoded);
            case 7 -> CareerPlayerLimitOrderContinuationBinaryCodec.decode(encoded);
            case 11 -> CareerRngOwnerBinaryCodec.decode(encoded);
            case 12 -> CareerEventNewsPolicyOwnerBinaryCodec.decode(encoded);
            case 13 -> CareerPublicMarketActivityOwnerBinaryCodec.decode(encoded);
            case 14 -> CareerMarketAnalyticsOwnerBinaryCodec.decode(encoded);
            case 15 -> CareerStockQuoteOwnerBinaryCodec.decode(encoded);
            case 16 -> CareerIdentityDayOwnerBinaryCodec.decode(encoded);
            case 18 -> CareerActorOrderAgeOwnerBinaryCodec.decode(encoded);
            case 19 -> CareerMainForceDecisionOwnerBinaryCodec.decode(encoded);
            case 20 -> CareerMarketMakerDecisionOwnerBinaryCodec.decode(encoded);
            case 21 -> CareerNoiseTraderDecisionOwnerBinaryCodec.decode(encoded);
            case 22 -> CareerInstitutionalCoreOwnerBinaryCodec.decode(encoded);
            case 23 -> CareerNamedAgentRuntimeOwnerBinaryCodec.decode(encoded);
            case 24 -> CareerBlackSharkBeliefOwnerBinaryCodec.decode(encoded);
            case 25 -> CareerLaoWangBeliefOwnerBinaryCodec.decode(encoded);
            case 26 -> CareerLaoWangSupportOwnerBinaryCodec.decode(encoded);
            case 27 -> CareerNamedInstitutionalTacticalOwnerBinaryCodec.decode(encoded);
            case 28 -> CareerKevinCadenceSupportOwnerBinaryCodec.decode(encoded);
            case 29 -> CareerKevinStrategyModeOwnerBinaryCodec.decode(encoded);
            case 32 -> CareerRetailCoreOwnerBinaryCodec.decode(encoded);
            case 33 -> CareerPersonalAIOwnerBinaryCodec.decode(encoded);
            case 34 -> CareerRetailStrategyConfigOwnerBinaryCodec.decode(encoded);
            case 35 -> CareerRetailBotStrategyOwnerBinaryCodec.decode(encoded);
            case 36 -> CareerTransactionHistoryOwnerBinaryCodec.decode(encoded);
            default -> throw new IllegalArgumentException(
                    "Unsupported Career model owner slot: " + slot);
        };
    }
}
