package StockMainAction.model.core;

/** Fixed player-facing messages for Career trade outcomes. */
public final class CareerTradeFailureMessages {
    public static final String INTERNAL_FAILURE = "交易處理發生異常，請先核對成交與委託狀態。";
    public static final String COMMITTED_TRADE_FAILURE =
            "已有成交提交，但後續交易處理狀態未能確認，交易已暫停；請先核對成交與委託狀態。";
    public static final String FROZEN_RETRY =
            "交易已暫停；本次交易命令未執行，請核對成交與委託狀態。";
    public static final String CANCELLATION_RESULT_UNKNOWN =
            "無法確認撤單結果，請重新整理並核對委託狀態。";

    private CareerTradeFailureMessages() { }

    /** Maps only fixed reasons emitted by explicit OrderBook business branches. */
    public static String fromKnownOrderBookReason(String reason) {
        if (reason == null) return null;
        return switch (reason) {
            case "invalid adjusted price" -> "委託價格無效";
            case "insufficient funds" -> "可用資金不足";
            case "insufficient stocks" -> "可用持股不足";
            case "insufficient eligible liquidity" -> "符合委託價格的可成交量不足，FOK 未成交";
            case "slippage limit reached" -> "價格已超出可接受範圍";
            case "insufficient sell liquidity" -> "目前賣方流動性不足";
            case "insufficient buy liquidity" -> "目前買方流動性不足";
            default -> INTERNAL_FAILURE;
        };
    }

    /** Projects a returned Career result reason without changing its fill facts. */
    public static String projectPlayerResultReason(String reason) {
        if (reason == null) return null;
        return switch (reason) {
            case "委託價格無效", "可用資金不足", "可用持股不足",
                    "符合委託價格的可成交量不足，FOK 未成交", "價格已超出可接受範圍",
                    "目前賣方流動性不足", "目前買方流動性不足", INTERNAL_FAILURE -> reason;
            default -> fromKnownOrderBookReason(reason);
        };
    }

    public static boolean isInternalFailure(String message) {
        return INTERNAL_FAILURE.equals(message);
    }

    public static String forCommittedFailure(
            CommittedTradePublicationException.FailureKind failureKind) {
        return switch (failureKind) {
            case PUBLICATION_FAILURE, POST_COMMIT_ENGINE_FAILURE, COMMITTED_TRADE_FAILURE ->
                    COMMITTED_TRADE_FAILURE;
            case FROZEN_RETRY -> FROZEN_RETRY;
        };
    }

    public static CommittedTradePublicationException.FailureKind publicFailureKind(
            CommittedTradePublicationException.FailureKind failureKind) {
        return failureKind == CommittedTradePublicationException.FailureKind.FROZEN_RETRY
                ? CommittedTradePublicationException.FailureKind.FROZEN_RETRY
                : CommittedTradePublicationException.FailureKind.COMMITTED_TRADE_FAILURE;
    }
}
