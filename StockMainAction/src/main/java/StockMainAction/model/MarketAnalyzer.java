package StockMainAction.model;

import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedList;
import java.util.Iterator;
import java.util.List;

/**
 * 市場分析器 - 用於計算 SMA、波動性、平均成交量和加權平均價格
 */
public class MarketAnalyzer {

    private static final int TREND_HISTORY_PERIOD = 20;
    private static final int DEFAULT_PRICE_HISTORY_CAPACITY = 100;

    private final Deque<Double> recentPriceData = new LinkedList<>(); // 價格波動數據
    private final Deque<Double> recentTransactionPrices = new LinkedList<>(); // 交易價格數據
    private final Deque<Integer> recentVolumes = new LinkedList<>(); // 成交量數據
    private final int smaPeriod;  // SMA 的計算週期
    private final int priceHistoryCapacity;
    private double volatility = 0.0;

    // 用於計算加權平均價格
    private double sumPriceVolume = 0.0; // 累積價格 × 成交量
    private int sumVolume = 0;            // 累積成交量

    // 用於 RSI 計算
    private final int rsiPeriod = 14; // RSI 的計算週期
    private final Deque<Double> gainHistory = new LinkedList<>();
    private final Deque<Double> lossHistory = new LinkedList<>();
    private double averageGain = 0.0;
    private double averageLoss = 0.0;
    private boolean rsiInitialized = false;
    private Double previousClose = null;
    private Runnable gameplayMutationGuard = () -> { };
    private boolean gameplayMutationGuardBound;
    private Runnable restoreMutationGuard = () -> { };
    private boolean restoreMutationGuardBound;

    /**
     * 構造函數
     *
     * @param smaPeriod SMA 計算的週期
     */
    public MarketAnalyzer(int smaPeriod) {
        if (smaPeriod <= 0) {
            throw new IllegalArgumentException("smaPeriod must be positive");
        }
        this.smaPeriod = smaPeriod;
        this.priceHistoryCapacity = Math.max(smaPeriod, DEFAULT_PRICE_HISTORY_CAPACITY);
    }

    public synchronized void bindRestoreMutationGuard(Runnable guard) {
        if (restoreMutationGuardBound) {
            throw new IllegalStateException("market analyzer restore guard is already bound");
        }
        restoreMutationGuard = java.util.Objects.requireNonNull(guard, "guard");
        restoreMutationGuardBound = true;
    }

    public synchronized void bindGameplayMutationGuard(Runnable guard) {
        if (gameplayMutationGuardBound) {
            throw new IllegalStateException("market analyzer gameplay guard is already bound");
        }
        gameplayMutationGuard = java.util.Objects.requireNonNull(guard, "guard");
        gameplayMutationGuardBound = true;
    }

    /**
     * 添加交易數據並更新價格和成交量歷史
     *
     * @param price 成交價格
     * @param volume 成交量
     */
    public synchronized void addTransaction(double price, int volume) {
        gameplayMutationGuard.run();
        // 調試輸出
        //System.out.println("MarketAnalyzer - 添加交易數據 - 價格: " + price + ", 成交量: " + volume);

        // 更新交易價格歷史
        if (recentTransactionPrices.size() >= smaPeriod) {
            double removedPrice = recentTransactionPrices.poll();
            int removedVolume = recentVolumes.poll();
            sumPriceVolume -= removedPrice * removedVolume;
            sumVolume -= removedVolume;
        }
        recentTransactionPrices.add(price);
        recentVolumes.add(volume);
        sumPriceVolume += price * volume;
        sumVolume += volume;

        // 調試輸出當前累積數據
        //System.out.println("MarketAnalyzer - 累積價格*量: " + sumPriceVolume + ", 累積量: " + sumVolume);
    }

    /**
     * 添加價格波動數據並更新 SMA 和 RSI
     *
     * @param price 當前價格
     */
    public synchronized void addPrice(double price) {
        gameplayMutationGuard.run();
        // 調試輸出
        //System.out.println("MarketAnalyzer - 添加價格波動數據 - 價格: " + price);

        // 更新價格波動歷史
        if (recentPriceData.size() >= priceHistoryCapacity) {
            recentPriceData.poll();
        }
        recentPriceData.add(price);

        // RSI 計算（Wilder）
        if (previousClose != null) {
            double change = price - previousClose;
            double gain = Math.max(change, 0);
            double loss = Math.max(-change, 0);

            gainHistory.add(gain);
            lossHistory.add(loss);
            if (gainHistory.size() > rsiPeriod) gainHistory.poll();
            if (lossHistory.size() > rsiPeriod) lossHistory.poll();

            if (!rsiInitialized && gainHistory.size() == rsiPeriod && lossHistory.size() == rsiPeriod) {
                averageGain = gainHistory.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                averageLoss = lossHistory.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
                rsiInitialized = true;
            } else if (rsiInitialized) {
                averageGain = (averageGain * (rsiPeriod - 1) + gain) / rsiPeriod;
                averageLoss = (averageLoss * (rsiPeriod - 1) + loss) / rsiPeriod;
            }
        }
        previousClose = price;

        // 調試輸出當前價格數據
        //System.out.println("MarketAnalyzer - 更新後價格數據數量: " + recentPriceData.size());
    }

    /**
     * 計算簡單移動平均線 (SMA)
     *
     * @return SMA 值，如果數據不足則返回 NaN
     */
    public synchronized double calculateSMA() {
        if (recentPriceData.size() < smaPeriod) {
            //System.out.println("MarketAnalyzer - 計算 SMA: NaN (價格數據不足)");
            return Double.NaN;
        }
        double sma = averageOfRecentPrices(smaPeriod);
        // 調試輸出 SMA 計算結果
        //System.out.println("MarketAnalyzer - 計算 SMA: " + sma);
        return sma;
    }

    /**
     * 計算市場波動性
     *
     * @return 波動性值
     */
    public synchronized double calculateVolatility() {
        if (recentPriceData.size() < 2) {
            //System.out.println("MarketAnalyzer - 計算波動性: 0.0 (價格數據不足)");
            return 0.0;
        }
        // SMA 與波動性維持使用相同週期，額外歷史只供趨勢指標使用。
        List<Double> prices = recentPrices(Math.min(smaPeriod, recentPriceData.size()));
        double mean = prices.stream().mapToDouble(Double::doubleValue).average().orElse(0.0);
        double variance = 0.0;
        for (double price : prices) {
            variance += Math.pow(price - mean, 2);
        }
        variance /= prices.size();
        volatility = Math.sqrt(variance);
        //System.out.println("MarketAnalyzer - 計算波動性: " + volatility);
        return volatility;
    }

    /**
     * 計算最近平均成交量
     *
     * @return 最近平均成交量
     */
    public synchronized double getRecentAverageVolume() {
        if (recentVolumes.isEmpty()) {
            //System.out.println("MarketAnalyzer - 計算最近平均成交量: 0.0 (無成交量數據)");
            return 0.0;
        }
        double avgVolume = recentVolumes.stream().mapToInt(Integer::intValue).average().orElse(0.0);
//        System.out.println("MarketAnalyzer - 計算最近平均成交量: " + avgVolume);
        return avgVolume;
    }

    /**
     * 獲取 SMA 值
     *
     * @return SMA 值
     */
    public double getSMA() {
        return calculateSMA();
    }

    /**
     * 獲取波動性值
     *
     * @return 波動性值
     */
    public synchronized double getVolatility() {
        return volatility;
    }

    /**
     * 獲取 RSI 值
     *
     * @return RSI 值，如果數據不足則返回 NaN
     */
    public synchronized double getRSI() {
        if (!rsiInitialized) {
            //System.out.println("MarketAnalyzer - 計算 RSI: NaN (數據不足)");
            return Double.NaN;
        }
        if (averageLoss == 0) {
            return 100.0; // 無下跌
        }
        double rs = averageGain / averageLoss;
        double rsi = 100 - (100 / (1 + rs));
        //System.out.println("MarketAnalyzer - 計算 RSI: " + rsi);
        return rsi;
    }

    // ====== 輔助：提供最近高低與最後價供技術線使用 ======
    public synchronized double getRecentHigh(int period) {
        if (recentPriceData.isEmpty()) return Double.NaN;
        int size = recentPriceData.size();
        int start = Math.max(0, size - period);
        double high = Double.NEGATIVE_INFINITY;
        int i = 0;
        for (Double p : recentPriceData) {
            if (i++ < start) continue;
            high = Math.max(high, p);
        }
        return high;
    }

    public synchronized double getRecentLow(int period) {
        if (recentPriceData.isEmpty()) return Double.NaN;
        int size = recentPriceData.size();
        int start = Math.max(0, size - period);
        double low = Double.POSITIVE_INFINITY;
        int i = 0;
        for (Double p : recentPriceData) {
            if (i++ < start) continue;
            low = Math.min(low, p);
        }
        return low;
    }

    public synchronized double getLastPrice() {
        return recentPriceData.isEmpty() ? Double.NaN : ((LinkedList<Double>) recentPriceData).getLast();
    }

    /**
     * 獲取加權平均價格（WAP）
     *
     * @return 加權平均價格，如果成交量為 0 則返回 NaN
     */
    public synchronized double getWeightedAveragePrice() {
        if (sumVolume == 0) {
            //System.out.println("MarketAnalyzer - 計算加權平均價格: NaN (成交量為 0)");
            return Double.NaN;
        }
        double wap = sumPriceVolume / sumVolume;
        //System.out.println("MarketAnalyzer - 計算加權平均價格: " + wap);
        return wap;
    }

    /**
     * 計算近期價格趨勢 返回一個介於-1到1之間的值，表示價格變化方向和強度 正值表示上漲趨勢，負值表示下跌趨勢，0表示無明顯趨勢
     *
     * @return 趨勢值，範圍: [-1, 1]
     */
    public synchronized double getRecentPriceTrend() {
        // 如果歷史價格數據不足，無法計算趨勢
        if (recentPriceData.size() < 2) {
            return 0.0;
        }

        // 取最近的價格數據來計算趨勢
        int windowSize = Math.min(TREND_HISTORY_PERIOD, recentPriceData.size() - 1); // 最多使用最近20個數據點

        // 取得窗口內的價格數據
        List<Double> recentPrices = new ArrayList<>(recentPriceData);
        // 只使用最近的 windowSize + 1 個數據點
        if (recentPrices.size() > windowSize + 1) {
            recentPrices = recentPrices.subList(recentPrices.size() - windowSize - 1, recentPrices.size());
        }

        // 計算簡單線性回歸的斜率
        // 首先計算x和y的平均值
        double sumX = 0;
        double sumY = 0;
        for (int i = 0; i < recentPrices.size(); i++) {
            sumX += i;
            sumY += recentPrices.get(i);
        }
        double avgX = sumX / recentPrices.size();
        double avgY = sumY / recentPrices.size();

        // 計算斜率: slope = Σ((x_i - avgX) * (y_i - avgY)) / Σ((x_i - avgX)^2)
        double numerator = 0;
        double denominator = 0;
        for (int i = 0; i < recentPrices.size(); i++) {
            double xDiff = i - avgX;
            double yDiff = recentPrices.get(i) - avgY;
            numerator += xDiff * yDiff;
            denominator += xDiff * xDiff;
        }

        // 防止除以零
        if (Math.abs(denominator) < 0.0001) {
            return 0.0;
        }

        // 計算斜率
        double slope = numerator / denominator;

        // 標準化斜率為-1到1之間的值
        // 使用最後一個價格的百分比變化來標準化
        double lastPrice = recentPrices.get(recentPrices.size() - 1);
        double normalizedSlope = slope * windowSize / lastPrice; // 標準化

        // 限制在 [-1, 1] 範圍內
        return Math.max(-1.0, Math.min(normalizedSlope, 1.0));
    }

    /**
     * 另一種實現: 使用移動平均線計算趨勢 當短期均線在長期均線之上時為上漲趨勢，反之為下跌趨勢
     *
     * @return 趨勢值，範圍: [-1, 1]
     */
    public synchronized double getTrendUsingMA() {
        if (recentPriceData.size() < TREND_HISTORY_PERIOD) {
            return 0.0; // 數據不足以計算
        }

        // 計算5日和20日移動平均線
        double shortMA = calculateSMA(5); // 短期均線
        double longMA = calculateSMA(TREND_HISTORY_PERIOD); // 長期均線

        if (shortMA == 0 || longMA == 0) {
            return 0.0; // 均線計算失敗
        }

        // 計算均線差異的百分比
        double diff = (shortMA - longMA) / longMA;

        // 標準化到 [-1, 1] 範圍
        // 通常 ±5% 的差異已經很明顯了
        double normalizedDiff = diff * 20; // 5% 差異將轉換為 ±1

        // 限制在 [-1, 1] 範圍內
        return Math.max(-1.0, Math.min(normalizedDiff, 1.0));
    }

    /**
     * 計算指定期間的簡單移動平均線
     *
     * @param period 期間長度
     * @return 移動平均線值
     */
    public synchronized double calculateSMA(int period) {
        if (period <= 0) {
            throw new IllegalArgumentException("period must be positive");
        }
        if (recentPriceData.size() < period) {
            return 0.0; // 數據不足
        }
        return averageOfRecentPrices(period);
    }

    private List<Double> recentPrices(int period) {
        List<Double> prices = new ArrayList<>(recentPriceData);
        return prices.subList(prices.size() - period, prices.size());
    }

    private double averageOfRecentPrices(int period) {
        return recentPrices(period).stream().mapToDouble(Double::doubleValue).average().orElse(Double.NaN);
    }

    /**
     * Captures the bounded continuation state without evaluating a derived
     * indicator.  In particular, this method deliberately does not call
     * {@link #calculateVolatility()}, because that method updates the cached
     * volatility value as part of the legacy calculation path.
     */
    public synchronized State captureState() {
        return new State(
                smaPeriod,
                priceHistoryCapacity,
                List.copyOf(recentPriceData),
                List.copyOf(recentTransactionPrices),
                List.copyOf(recentVolumes),
                volatility,
                sumPriceVolume,
                sumVolume,
                rsiPeriod,
                List.copyOf(gainHistory),
                List.copyOf(lossHistory),
                averageGain,
                averageLoss,
                rsiInitialized,
                previousClose);
    }

    /** Restore-only continuation seam; it does not warm up or recalculate indicators. */
    public synchronized void restoreState(State state) {
        validateStateForRestore(state);
        recentPriceData.clear();
        recentPriceData.addAll(state.recentPriceData());
        recentTransactionPrices.clear();
        recentTransactionPrices.addAll(state.recentTransactionPrices());
        recentVolumes.clear();
        recentVolumes.addAll(state.recentVolumes());
        gainHistory.clear();
        gainHistory.addAll(state.gainHistory());
        lossHistory.clear();
        lossHistory.addAll(state.lossHistory());
        volatility = state.volatility();
        sumPriceVolume = state.sumPriceVolume();
        sumVolume = state.sumVolume();
        averageGain = state.averageGain();
        averageLoss = state.averageLoss();
        rsiInitialized = state.rsiInitialized();
        previousClose = state.previousClose();
    }

    /** Checks a detached analyzer state against this target without mutating it. */
    public synchronized void validateStateForRestore(State state) {
        restoreMutationGuard.run();
        if (state == null || state.smaPeriod() != smaPeriod
                || state.priceHistoryCapacity() != priceHistoryCapacity
                || state.rsiPeriod() != rsiPeriod) {
            throw new IllegalArgumentException("market analyzer configuration does not match");
        }
        if (state.sumVolume() < 0 || !Double.isFinite(state.volatility())
                || !Double.isFinite(state.sumPriceVolume())
                || !Double.isFinite(state.averageGain())
                || !Double.isFinite(state.averageLoss())
                || state.previousClose() != null && (!Double.isFinite(state.previousClose())
                        || state.previousClose() <= 0)
                || state.volatility() < 0 || state.sumVolume() > 0 && state.sumPriceVolume() < 0
                || state.averageGain() < 0 || state.averageLoss() < 0) {
            throw new IllegalArgumentException("invalid market analyzer state");
        }
        if (state.recentPriceData().size() > priceHistoryCapacity
                || state.recentTransactionPrices().size() > smaPeriod
                || state.recentVolumes().size() > smaPeriod
                || state.gainHistory().size() > rsiPeriod
                || state.lossHistory().size() > rsiPeriod
                || state.recentVolumes().stream().anyMatch(volume -> volume < 0)
                || state.recentPriceData().stream().anyMatch(price -> price <= 0)
                || state.recentTransactionPrices().stream().anyMatch(price -> price <= 0)
                || state.gainHistory().stream().anyMatch(value -> value < 0)
                || state.lossHistory().stream().anyMatch(value -> value < 0)) {
            throw new IllegalArgumentException("market analyzer history exceeds its bounds");
        }
        validateFinite(state.recentPriceData(), "recent price data");
        validateFinite(state.recentTransactionPrices(), "recent transaction prices");
        validateFinite(state.gainHistory(), "gain history");
        validateFinite(state.lossHistory(), "loss history");
        if (state.recentTransactionPrices().size() != state.recentVolumes().size()) {
            throw new IllegalArgumentException("transaction price and volume history differ");
        }
        if (state.gainHistory().size() != state.lossHistory().size()
                || state.rsiInitialized() != (state.gainHistory().size() == rsiPeriod)
                || state.previousClose() == null
                        != state.recentPriceData().isEmpty()
                || state.previousClose() != null
                        && Double.compare(state.previousClose(), state.recentPriceData().get(
                                state.recentPriceData().size() - 1)) != 0) {
            throw new IllegalArgumentException("market analyzer history state is inconsistent");
        }
        long expectedVolume = 0;
        double expectedPriceVolume = 0;
        for (int volume : state.recentVolumes()) {
            expectedVolume = Math.addExact(expectedVolume, volume);
        }
        for (int index = 0; index < state.recentVolumes().size(); index++) {
            expectedPriceVolume += state.recentTransactionPrices().get(index)
                    * state.recentVolumes().get(index);
        }
        double priceVolumeTolerance = Math.max(1.0, Math.abs(expectedPriceVolume)) * 1e-9;
        if (expectedVolume != state.sumVolume() || !Double.isFinite(expectedPriceVolume)
                || state.sumVolume() > 0
                        && Math.abs(expectedPriceVolume - state.sumPriceVolume())
                                > priceVolumeTolerance) {
            throw new IllegalArgumentException("market analyzer volume aggregate is inconsistent");
        }
    }

    private static void validateFinite(List<? extends Number> values, String field) {
        if (values == null) throw new IllegalArgumentException(field + " is null");
        for (Number value : values) {
            if (value == null || !Double.isFinite(value.doubleValue())) {
                throw new IllegalArgumentException(field + " contains a non-finite value");
            }
        }
    }

    /** Immutable, bounded market-analyzer continuation data. */
    public record State(
            int smaPeriod,
            int priceHistoryCapacity,
            List<Double> recentPriceData,
            List<Double> recentTransactionPrices,
            List<Integer> recentVolumes,
            double volatility,
            double sumPriceVolume,
            int sumVolume,
            int rsiPeriod,
            List<Double> gainHistory,
            List<Double> lossHistory,
            double averageGain,
            double averageLoss,
            boolean rsiInitialized,
            Double previousClose) {
        public State {
            recentPriceData = List.copyOf(recentPriceData);
            recentTransactionPrices = List.copyOf(recentTransactionPrices);
            recentVolumes = List.copyOf(recentVolumes);
            gainHistory = List.copyOf(gainHistory);
            lossHistory = List.copyOf(lossHistory);
        }
    }
}
