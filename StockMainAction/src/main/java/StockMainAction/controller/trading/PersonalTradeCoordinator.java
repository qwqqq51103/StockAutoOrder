package StockMainAction.controller.trading;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.ExecutionResult;
import StockMainAction.model.core.OrderSubmissionResult;
import StockMainAction.model.core.CareerTradeFailureMessages;
import StockMainAction.persistence.session.GameSessionRuntime;
import java.util.Objects;

/** Converts UI trade commands into stable, presentation-neutral outcomes. */
public final class PersonalTradeCoordinator {
    private final GameSessionRuntime sessionRuntime;

    public PersonalTradeCoordinator(StockMarketModel model) {
        this(new GameSessionRuntime(Objects.requireNonNull(model, "model")));
    }

    public PersonalTradeCoordinator(GameSessionRuntime sessionRuntime) {
        this.sessionRuntime = Objects.requireNonNull(sessionRuntime, "sessionRuntime");
    }

    public TradeOutcome marketBuy(int quantity) {
        boolean career = sessionRuntime.isCurrentSessionCareerInformationRestricted();
        return immediate(sessionRuntime.executeMarketBuyResult(quantity), career);
    }

    public TradeOutcome marketSell(int quantity) {
        boolean career = sessionRuntime.isCurrentSessionCareerInformationRestricted();
        return immediate(sessionRuntime.executeMarketSellResult(quantity), career);
    }

    public TradeOutcome limitBuy(int quantity, double price) {
        boolean career = sessionRuntime.isCurrentSessionCareerInformationRestricted();
        return submitted(quantity, price,
                sessionRuntime.executeLimitBuyResult(quantity, price), career);
    }

    public TradeOutcome limitSell(int quantity, double price) {
        boolean career = sessionRuntime.isCurrentSessionCareerInformationRestricted();
        return submitted(quantity, price,
                sessionRuntime.executeLimitSellResult(quantity, price), career);
    }

    private static TradeOutcome immediate(ExecutionResult result, boolean career) {
        TradeOutcomeStatus status = result.isFilled() ? TradeOutcomeStatus.FILLED
                : result.isPartiallyFilled() ? TradeOutcomeStatus.PARTIALLY_FILLED
                : TradeOutcomeStatus.REJECTED;
        if (career && status == TradeOutcomeStatus.REJECTED
                && CareerTradeFailureMessages.isInternalFailure(result.failureReason())) {
            status = TradeOutcomeStatus.FAILED;
        }
        return new TradeOutcome(status, result.requestedVolume(), result.filledVolume(),
                result.averagePrice(), result.totalValue(), null, result.failureReason());
    }

    private static TradeOutcome submitted(
            int quantity, double price, OrderSubmissionResult result, boolean career) {
        TradeOutcomeStatus status = result.accepted() ? TradeOutcomeStatus.SUBMITTED
                : career && CareerTradeFailureMessages.isInternalFailure(result.failureReason())
                        ? TradeOutcomeStatus.FAILED : TradeOutcomeStatus.REJECTED;
        return new TradeOutcome(status,
                quantity, 0, price, price * quantity, result.orderId(), result.failureReason());
    }
}
