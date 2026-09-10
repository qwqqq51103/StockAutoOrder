package StockMainAction.model.core;

import StockMainAction.model.user.UserAccount;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.SignalAction;
import StockMainAction.model.strategy.StrategyExecutionResult;
import StockMainAction.model.strategy.StrategyPipeline;
import StockMainAction.model.strategy.TradingSignal;

/**
 * Trader 接口，定義所有交易者的共同行為
 */
public interface Trader {
    /**
     * 獲取交易者的帳戶
     * @return UserAccount 實例
     */
    UserAccount getAccount();

    /**
     * 獲取交易者的類型
     * @return 交易者類型的字串表示
     */
    String getTraderType();

    /** Human-readable identity, separate from the stable strategy/accounting category. */
    default String getDisplayName() { return displayType(getTraderType()); }

    static String displayType(String type) {
        if (type == null || type.isBlank()) return "未記錄身分（舊資料）";
        return switch (type) {
            case "PERSONAL" -> "用戶";
            case "MAIN_FORCE" -> "主力";
            case "FOREIGN" -> "外資（未記錄編號）";
            case "INVESTMENT_TRUST" -> "投信（未記錄編號）";
            case "DEALER" -> "自營商（未記錄編號）";
            case "RETAIL_INVESTOR" -> "散戶（未記錄編號）";
            case "MarketBehavior", "MARKET_BEHAVIOR" -> "做市商（未記錄編號）";
            default -> type;
        };
    }

    /**
     * 更新交易者在交易後的帳戶狀態
     * @param type 交易類型（"buy" 或 "sell"）
     * @param volume 交易量
     * @param price 交易價格（每股價格）
     */
    void updateAfterTransaction(String type, int volume, double price);

    /**
     * 市價買賣更新交易者在交易後的帳戶狀態
     * @param type 交易類型（"buy" 或 "sell"）
     * @param transactionVolume 交易量
     * @param transactionPrice 交易價格（每股價格）
     */
    void updateAverageCostPrice(String buy, int transactionVolume, double transactionPrice);

    default StrategyExecutionResult executeIntent(OrderBook orderBook, OrderIntent intent) {
        SignalAction action = intent.side() == OrderSide.BUY ? SignalAction.BUY : SignalAction.SELL;
        return StrategyPipeline.standard().execute(
                new TradingSignal(action, 1.0, intent.reason()), intent, this, orderBook);
    }
}
