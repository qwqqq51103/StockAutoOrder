package StockMainAction.application.research;

import StockMainAction.model.core.OrderSide;
import java.util.Objects;

/** One bounded, currently visible player fill that can be attached to a hypothesis. */
public record PlayerResearchTradeEvidenceOption(
        long generation,
        String transactionId,
        String symbol,
        OrderSide playerSide,
        double price,
        int volume,
        long simulationTick,
        String counterpartyLabel,
        PlayerTradeCounterpartyLabelStatus counterpartyLabelStatus) {
    public static final int MAX_COUNTERPARTY_LABEL_CODE_POINTS = 120;
    private static final String UNKNOWN_LABEL = "未記錄身分";
    private static final String LEGACY_UNKNOWN_LABEL = "未記錄身分（舊資料）";

    public PlayerResearchTradeEvidenceOption {
        if (generation < 1 || !Double.isFinite(price) || price <= 0 || volume <= 0
                || simulationTick < 0) {
            throw new IllegalArgumentException("invalid player trade evidence source");
        }
        transactionId = requiredPreservingValue(transactionId, "transactionId");
        symbol = required(symbol, "symbol");
        playerSide = Objects.requireNonNull(playerSide, "playerSide");
        counterpartyLabel = required(counterpartyLabel, "counterpartyLabel");
        if (codePoints(counterpartyLabel) > MAX_COUNTERPARTY_LABEL_CODE_POINTS) {
            throw new IllegalArgumentException("counterparty label exceeds its bound");
        }
        counterpartyLabelStatus = Objects.requireNonNull(
                counterpartyLabelStatus, "counterpartyLabelStatus");
        validateLabelStatus(counterpartyLabel, counterpartyLabelStatus);
    }

    /** Copies and bounds a raw display label without treating it as identity evidence. */
    public static PlayerResearchTradeEvidenceOption capture(
            long generation, String transactionId, String symbol, OrderSide playerSide,
            double price, int volume, long simulationTick, String rawCounterpartyLabel) {
        BoundedLabel label = boundLabel(rawCounterpartyLabel);
        return new PlayerResearchTradeEvidenceOption(generation, transactionId, symbol,
                playerSide, price, volume, simulationTick, label.value(), label.status());
    }

    static BoundedLabel boundLabel(String rawValue) {
        String label = rawValue == null ? "" : rawValue.strip();
        if (label.isEmpty() || UNKNOWN_LABEL.equals(label) || LEGACY_UNKNOWN_LABEL.equals(label)) {
            return new BoundedLabel(UNKNOWN_LABEL, PlayerTradeCounterpartyLabelStatus.UNKNOWN);
        }
        int length = codePoints(label);
        if (length > MAX_COUNTERPARTY_LABEL_CODE_POINTS) {
            int end = label.offsetByCodePoints(0, MAX_COUNTERPARTY_LABEL_CODE_POINTS);
            return new BoundedLabel(label.substring(0, end).stripTrailing(),
                    PlayerTradeCounterpartyLabelStatus.UNVERIFIED_TRUNCATED);
        }
        return new BoundedLabel(label, PlayerTradeCounterpartyLabelStatus.UNVERIFIED);
    }

    static int codePoints(String value) {
        return value.codePointCount(0, value.length());
    }

    static void validateLabelStatus(String label, PlayerTradeCounterpartyLabelStatus status) {
        if (status == PlayerTradeCounterpartyLabelStatus.UNKNOWN) {
            if (!UNKNOWN_LABEL.equals(label)) {
                throw new IllegalArgumentException("unknown counterparty label must use its fallback");
            }
        } else if (status == PlayerTradeCounterpartyLabelStatus.UNVERIFIED
                && (UNKNOWN_LABEL.equals(label) || LEGACY_UNKNOWN_LABEL.equals(label))) {
            throw new IllegalArgumentException("fallback counterparty labels must be unknown");
        }
        if (status == PlayerTradeCounterpartyLabelStatus.UNVERIFIED_TRUNCATED
                && codePoints(label) > MAX_COUNTERPARTY_LABEL_CODE_POINTS) {
            throw new IllegalArgumentException("truncated counterparty label exceeds its bound");
        }
    }

    private static String required(String value, String name) {
        String result = Objects.requireNonNull(value, name).strip();
        if (result.isEmpty()) throw new IllegalArgumentException(name + " must not be blank");
        return result;
    }

    private static String requiredPreservingValue(String value, String name) {
        String result = Objects.requireNonNull(value, name);
        if (result.isBlank()) throw new IllegalArgumentException(name + " must not be blank");
        return result;
    }

    record BoundedLabel(String value, PlayerTradeCounterpartyLabelStatus status) { }
}
