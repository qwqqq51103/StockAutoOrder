// === 2. 個人統計管理器 ===
// 位置: controller/PersonalStatisticsManager.java
package StockMainAction.controller;

import StockMainAction.model.PersonalAI;
import StockMainAction.model.account.PlayerAccountFacts;
import StockMainAction.model.core.PersonalStatistics;
import StockMainAction.model.user.UserAccount;
import StockMainAction.util.logging.MarketLogger;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * 個人統計管理器 - 負責統計數據的業務邏輯
 */
public class PersonalStatisticsManager {

    private static final int CAREER_DIAGNOSTIC_CAPACITY = 256;

    private static final class GeneralLoggerHolder {
        private static final MarketLogger INSTANCE = MarketLogger.getInstance();
    }

    private PersonalStatistics statistics;
    private final boolean careerPlayerFactsRoute;
    private final Object careerDiagnosticLock = new Object();
    private final Deque<String> careerDiagnosticCodes = new ArrayDeque<>();
    private boolean careerDiagnosticsComplete = true;
    private volatile boolean tradeStatisticsIncomplete;
    private volatile BooleanSupplier tradeFeedMayBeIncomplete = () -> false;

    /**
     * 建構函數（修正版）
     *
     * @param userAccount 用戶帳戶引用
     * @param personalAI 個人AI引用（可為null）
     * @param initialCash 初始資金
     */
    public PersonalStatisticsManager(UserAccount userAccount, PersonalAI personalAI, double initialCash) {
        this(new PersonalStatistics(userAccount, personalAI, initialCash), initialCash, false);
    }

    private PersonalStatisticsManager(
            PersonalStatistics statistics, double initialCash, boolean careerPlayerFactsRoute) {
        this.statistics = Objects.requireNonNull(statistics, "statistics");
        this.careerPlayerFactsRoute = careerPlayerFactsRoute;
        logInfo("個人統計管理器初始化，初始資金: " + initialCash, "STATS_MANAGER");
    }

    /** Creates a manager whose live account reads are detached player facts. */
    public static PersonalStatisticsManager fromPlayerAccountFacts(
            Supplier<PlayerAccountFacts> playerAccountFactsSupplier, double initialCash) {
        return new PersonalStatisticsManager(
                PersonalStatistics.fromPlayerAccountFacts(
                        playerAccountFactsSupplier, initialCash),
                initialCash, true);
    }

    void bindTradeFeedStatus(BooleanSupplier mayBeIncomplete) {
        tradeFeedMayBeIncomplete = Objects.requireNonNull(mayBeIncomplete, "mayBeIncomplete");
    }

    void markTradeStatisticsIncomplete() {
        tradeStatisticsIncomplete = true;
    }

    /** Conservative status for consumers; false does not promise durable delivery. */
    public boolean hasIncompleteTradeStatistics() {
        return tradeStatisticsIncomplete || tradeFeedMayBeIncomplete.getAsBoolean();
    }

    private void logInfo(String generalMessage, String category) {
        if (!careerPlayerFactsRoute) {
            GeneralLoggerHolder.INSTANCE.info(generalMessage, category);
        }
    }

    private void logError(String generalMessage, String category, String careerDiagnosticCode) {
        if (!careerPlayerFactsRoute) {
            GeneralLoggerHolder.INSTANCE.error(generalMessage, category);
            return;
        }
        appendCareerDiagnostic(careerDiagnosticCode);
    }

    private void appendCareerDiagnostic(String diagnosticCode) {
        synchronized (careerDiagnosticLock) {
            if (diagnosticCode == null || diagnosticCode.isBlank()
                    || diagnosticCode.length() > 64
                    || careerDiagnosticCodes.size() >= CAREER_DIAGNOSTIC_CAPACITY) {
                careerDiagnosticsComplete = false;
                return;
            }
            try {
                careerDiagnosticCodes.addLast(diagnosticCode);
            } catch (RuntimeException ignored) {
                careerDiagnosticsComplete = false;
            }
        }
    }

    /**
     * 簡化建構函數（當PersonalAI為null時使用）
     *
     * @param userAccount 用戶帳戶引用
     * @param initialCash 初始資金
     */
    public PersonalStatisticsManager(UserAccount userAccount, double initialCash) {
        this(userAccount, null, initialCash);
    }

    /**
     * 記錄買入交易
     */
    public void recordBuyTrade(int quantity, double price, double currentPrice) {
        tryRecordBuyTrade(quantity, price, currentPrice);
    }

    boolean tryRecordBuyTrade(int quantity, double price, double currentPrice) {
        try {
            statistics.addTradeRecord("買入", quantity, price);
            statistics.updateCurrentPrice(currentPrice);
            logInfo(String.format("記錄買入交易: %d股 @ %.2f", quantity, price), "TRADE_RECORD");
            return true;
        } catch (Exception e) {
            tradeStatisticsIncomplete = true;
            logError("記錄買入交易失敗: " + e.getMessage(),
                    "TRADE_RECORD", "PLAYER_BUY_STATISTICS_FAILED");
            return false;
        }
    }

    /**
     * 記錄賣出交易
     */
    public void recordSellTrade(int quantity, double price, double currentPrice) {
        tryRecordSellTrade(quantity, price, currentPrice);
    }

    boolean tryRecordSellTrade(int quantity, double price, double currentPrice) {
        try {
            statistics.addTradeRecord("賣出", quantity, price);
            statistics.updateCurrentPrice(currentPrice);
            logInfo(String.format("記錄賣出交易: %d股 @ %.2f", quantity, price), "TRADE_RECORD");
            return true;
        } catch (Exception e) {
            tradeStatisticsIncomplete = true;
            logError("記錄賣出交易失敗: " + e.getMessage(),
                    "TRADE_RECORD", "PLAYER_SELL_STATISTICS_FAILED");
            return false;
        }
    }

    /**
     * 更新當前市價（用於計算未實現損益）
     */
    public void updateCurrentPrice(double currentPrice) {
        try {
            statistics.updateCurrentPrice(currentPrice);
        } catch (Exception e) {
            logError("更新投資組合價值失敗: " + e.getMessage(),
                    "PORTFOLIO_UPDATE", "PORTFOLIO_UPDATE_FAILED");
        }
    }

    /**
     * 獲取統計摘要文本
     */
    public String getStatsSummaryText() {
        try {
            StringBuilder summary = new StringBuilder();
            summary.append("=== 個人交易統計 ===\n");
            summary.append(String.format("總損益: %.2f (%.2f%%)\n",
                    statistics.getTotalProfitLoss(), statistics.getReturnRate()));
            summary.append(String.format("  已實現損益: %.2f\n", statistics.getTotalProfitLoss() - statistics.getUnrealizedProfitLoss()));
            summary.append(String.format("  未實現損益: %.2f\n", statistics.getUnrealizedProfitLoss()));
            summary.append(String.format("今日損益: %.2f\n", statistics.getTodayProfitLoss()));
            summary.append(String.format("投資組合價值: %.2f\n", statistics.getCurrentPortfolioValue()));
            summary.append(String.format("交易次數: %d (勝率: %.1f%%)\n",
                    statistics.getTotalTrades(), statistics.getWinRate()));
            summary.append(String.format("最大回撤: %.2f%%\n", statistics.getMaxDrawdown()));
            summary.append(String.format("平均每筆損益: %.2f\n", statistics.getAvgProfitPerTrade()));
            return summary.toString();
        } catch (Exception e) {
            logError("生成統計摘要失敗: " + e.getMessage(),
                    "STATS_SUMMARY", "STATS_SUMMARY_FAILED");
            return careerPlayerFactsRoute
                    ? "統計摘要目前無法取得"
                    : "統計摘要生成失敗，請檢查日誌";
        }
    }

    /**
     * 重置統計數據
     */
    public void resetStatistics() {
        try {
            statistics.reset();
            logInfo("重置個人統計數據", "STATS_RESET");
        } catch (Exception e) {
            logError("重置統計數據失敗: " + e.getMessage(),
                    "STATS_RESET", "STATS_RESET_FAILED");
        }
    }

    /**
     * 獲取統計對象
     */
    public PersonalStatistics getStatistics() {
        return statistics;
    }
}
