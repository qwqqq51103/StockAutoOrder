package StockMainAction.application.research;

import StockMainAction.model.core.OrderSide;
import java.util.Objects;

/** Detached immutable copy of one current-session player trade record. */
public record PlayerResearchTradeEvidenceSnapshot(
        long sourceGeneration,
        String transactionId,
        String symbol,
        OrderSide playerSide,
        double price,
        int volume,
        long simulationTick,
        String counterpartyLabel,
        PlayerTradeCounterpartyLabelStatus counterpartyLabelStatus) {
    public PlayerResearchTradeEvidenceSnapshot {
        if (sourceGeneration < 1 || !Double.isFinite(price) || price <= 0 || volume <= 0
                || simulationTick < 0) {
            throw new IllegalArgumentException("invalid player trade evidence snapshot");
        }
        transactionId = Objects.requireNonNull(transactionId, "transactionId");
        if (transactionId.isBlank()) throw new IllegalArgumentException("transactionId is required");
        symbol = required(symbol, "symbol");
        playerSide = Objects.requireNonNull(playerSide, "playerSide");
        counterpartyLabel = required(counterpartyLabel, "counterpartyLabel");
        if (PlayerResearchTradeEvidenceOption.codePoints(counterpartyLabel)
                > PlayerResearchTradeEvidenceOption.MAX_COUNTERPARTY_LABEL_CODE_POINTS) {
            throw new IllegalArgumentException("counterparty label exceeds its bound");
        }
        counterpartyLabelStatus = Objects.requireNonNull(
                counterpartyLabelStatus, "counterpartyLabelStatus");
        PlayerResearchTradeEvidenceOption.validateLabelStatus(
                counterpartyLabel, counterpartyLabelStatus);
    }

    public static PlayerResearchTradeEvidenceSnapshot from(
            PlayerResearchTradeEvidenceOption option) {
        Objects.requireNonNull(option, "option");
        return new PlayerResearchTradeEvidenceSnapshot(option.generation(), option.transactionId(),
                option.symbol(), option.playerSide(), option.price(), option.volume(),
                option.simulationTick(), option.counterpartyLabel(),
                option.counterpartyLabelStatus());
    }

    private static String required(String value, String name) {
        String result = Objects.requireNonNull(value, name).strip();
        if (result.isEmpty()) throw new IllegalArgumentException(name + " must not be blank");
        return result;
    }
}
