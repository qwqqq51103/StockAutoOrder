package StockMainAction.model;

import java.util.Objects;

/** Immutable projection of the existing institutional type configuration. */
public record InstitutionalProfile(
        String code,
        int baseCooldown,
        double maxPosition,
        double minCashRatio,
        double maxCashRatio,
        double trendWeight,
        double meanWeight,
        double patternWeight,
        int maxQuantity) {

    public InstitutionalProfile {
        code = Objects.requireNonNull(code, "code");
        if (code.isBlank() || baseCooldown <= 0 || maxPosition <= 0
                || minCashRatio < 0 || maxCashRatio < minCashRatio
                || maxQuantity <= 0) {
            throw new IllegalArgumentException("invalid institutional profile");
        }
    }

    public static InstitutionalProfile from(InstitutionalTraderAI.Type type) {
        Objects.requireNonNull(type, "type");
        return new InstitutionalProfile(
                type.code(), type.baseCooldown(), type.maxPosition(),
                type.minCashRatio(), type.maxCashRatio(), type.trendWeight(),
                type.meanWeight(), type.patternWeight(), type.maxQuantity());
    }
}
