package StockMainAction.controller;
import java.util.ArrayList;
import java.util.List;


/**
 * 技術指標計算器
 * 負責計算MACD、布林帶、KDJ等技術指標
 */
public class TechnicalIndicatorsCalculator {

    private static final int MAX_HISTORY_SIZE = 1000;
    private final DoubleRingBuffer priceHistory;
    private final DoubleRingBuffer highHistory;
    private final DoubleRingBuffer lowHistory;

    // MACD參數
    private int macdShortPeriod = 12;
    private int macdLongPeriod = 26;
    private int macdSignalPeriod = 9;
    private long validPriceSamples;
    private double shortEmaSeedSum;
    private double longEmaSeedSum;
    private double shortEma = Double.NaN;
    private double longEma = Double.NaN;
    private int macdSamples;
    private double signalEmaSeedSum;
    private double macdLine = Double.NaN;
    private double signalLine = Double.NaN;

    // 布林帶參數
    private int bollingerPeriod = 20;
    private double bollingerStdDevMultiplier = 2.0;

    // KDJ參數
    private int kdjPeriod = 9;
    private int kPeriod = 3;
    private int dPeriod = 3;

    public TechnicalIndicatorsCalculator() {
        this.priceHistory = new DoubleRingBuffer(MAX_HISTORY_SIZE);
        this.highHistory = new DoubleRingBuffer(MAX_HISTORY_SIZE);
        this.lowHistory = new DoubleRingBuffer(MAX_HISTORY_SIZE);
    }

    /**
     * 更新價格數據
     */
    public synchronized void updatePriceData(double price, double high, double low) {
        if (!Double.isFinite(price) || price <= 0) {
            return;
        }
        if (!Double.isFinite(high) || high <= 0) {
            high = price;
        }
        if (!Double.isFinite(low) || low <= 0) {
            low = price;
        }
        if (high < low) {
            double tmp = high;
            high = low;
            low = tmp;
        }
        priceHistory.add(price);
        highHistory.add(high);
        lowHistory.add(low);
        updateMacdState(price);

    }

    /**
     * 計算MACD指標
     *
     * @return [macdLine, signalLine, histogram] 或 null 如果數據不足
     */
    public synchronized double[] calculateMACD() {
        if (validPriceSamples < macdLongPeriod + macdSignalPeriod
                || !Double.isFinite(macdLine) || !Double.isFinite(signalLine)) {
            return null; // 數據不足
        }

        // 柱狀圖 = MACD線 - 信號線
        double histogram = macdLine - signalLine;

        if (!Double.isFinite(macdLine) || !Double.isFinite(signalLine) || !Double.isFinite(histogram)) {
            return null;
        }
        return new double[]{macdLine, signalLine, histogram};
    }

    /**
     * 計算布林帶指標
     *
     * @return [upperBand, middleBand, lowerBand] 或 null 如果數據不足
     */
    public synchronized double[] calculateBollingerBands() {
        if (priceHistory.size() < bollingerPeriod) {
            return null; // 數據不足
        }

        // 計算中軌（簡單移動平均）
        double middleBand = calculateSMA(priceHistory, bollingerPeriod);

        // 計算標準差
        double stdDev = calculateStandardDeviation(priceHistory, bollingerPeriod);

        // 上軌和下軌
        double upperBand = middleBand + (bollingerStdDevMultiplier * stdDev);
        double lowerBand = middleBand - (bollingerStdDevMultiplier * stdDev);

        return new double[]{upperBand, middleBand, lowerBand};
    }

    /**
     * 計算KDJ指標
     *
     * @return [kValue, dValue, jValue] 或 null 如果數據不足
     */
    public synchronized double[] calculateKDJ() {
        int n = Math.min(priceHistory.size(), Math.min(highHistory.size(), lowHistory.size()));
        if (n < kdjPeriod) {
            return null; // 數據不足
        }

        // 計算RSV (Raw Stochastic Value)
        double currentPrice = priceHistory.get(n - 1);
        double highestHigh = getHighestHigh(kdjPeriod);
        double lowestLow = getLowestLow(kdjPeriod);

        double rsv = 50.0; // 預設中性，避免極端值造成後續J失真
        if (highestHigh > 0 && lowestLow != Double.MAX_VALUE && highestHigh != lowestLow) {
            rsv = ((currentPrice - lowestLow) / (highestHigh - lowestLow)) * 100;
        }

        // 簡化版KDJ計算（實際應用中會使用更複雜的平滑算法）
        double kValue = rsv; // 簡化：K = RSV
        List<Double> kHist = getKHistory();
        // 若樣本不足，先用 K 當作 D，避免 0 造成 J 爆衝
        double dValue = (kHist.size() >= dPeriod) ? calculateSMA(kHist, dPeriod) : kValue;
        double jValue = 3 * kValue - 2 * dValue; // J = 3K - 2D

        return new double[]{kValue, dValue, jValue};
    }

    // ========== 輔助計算方法 ==========
    private void updateMacdState(double price) {
        validPriceSamples++;
        shortEma = updateEma(price, validPriceSamples, macdShortPeriod, true);
        longEma = updateEma(price, validPriceSamples, macdLongPeriod, false);

        if (!Double.isFinite(shortEma) || !Double.isFinite(longEma)) {
            return;
        }

        macdLine = shortEma - longEma;
        macdSamples++;
        if (macdSamples <= macdSignalPeriod) {
            signalEmaSeedSum += macdLine;
            if (macdSamples == macdSignalPeriod) {
                signalLine = signalEmaSeedSum / macdSignalPeriod;
            }
        } else {
            double multiplier = 2.0 / (macdSignalPeriod + 1);
            signalLine += (macdLine - signalLine) * multiplier;
        }
    }

    private double updateEma(double price, long sampleCount, int period, boolean shortPeriod) {
        if (sampleCount <= period) {
            if (shortPeriod) {
                shortEmaSeedSum += price;
                return sampleCount == period ? shortEmaSeedSum / period : Double.NaN;
            }
            longEmaSeedSum += price;
            return sampleCount == period ? longEmaSeedSum / period : Double.NaN;
        }

        double current = shortPeriod ? shortEma : longEma;
        double multiplier = 2.0 / (period + 1);
        return current + (price - current) * multiplier;
    }

    /**
     * 計算簡單移動平均（SMA）
     */
    private double calculateSMA(DoubleRingBuffer data, int period) {
        if (data.size() < period) {
            return 0;
        }

        double sum = 0;
        for (int i = data.size() - period; i < data.size(); i++) {
            sum += data.get(i);
        }

        return sum / period;
    }

    private double calculateSMA(List<Double> data, int period) {
        if (data.size() < period) return 0.0;
        double sum = 0.0;
        for (int i = data.size() - period; i < data.size(); i++) sum += data.get(i);
        return sum / period;
    }

    /**
     * 計算標準差
     */
    private double calculateStandardDeviation(DoubleRingBuffer data, int period) {
        if (data.size() < period) {
            return 0;
        }

        double mean = calculateSMA(data, period);
        double sumSquaredDiff = 0;

        for (int i = data.size() - period; i < data.size(); i++) {
            double diff = data.get(i) - mean;
            sumSquaredDiff += diff * diff;
        }

        return Math.sqrt(sumSquaredDiff / period);
    }

    /**
     * 獲取指定期間內的最高價
     */
    private double getHighestHigh(int period) {
        if (highHistory.size() < period) {
            return 0;
        }

        double highest = highHistory.get(highHistory.size() - period);
        for (int i = highHistory.size() - period + 1; i < highHistory.size(); i++) {
            highest = Math.max(highest, highHistory.get(i));
        }

        return highest;
    }

    /**
     * 獲取指定期間內的最低價
     */
    private double getLowestLow(int period) {
        if (lowHistory.size() < period) {
            return Double.MAX_VALUE;
        }

        double lowest = lowHistory.get(lowHistory.size() - period);
        for (int i = lowHistory.size() - period + 1; i < lowHistory.size(); i++) {
            lowest = Math.min(lowest, lowHistory.get(i));
        }

        return lowest;
    }

    /**
     * 獲取K值歷史數據（簡化版）
     */
    private List<Double> getKHistory() {
        // 簡化實作：返回最近幾個RSV值
        List<Double> kHistory = new ArrayList<>();
        int n = Math.min(priceHistory.size(), Math.min(highHistory.size(), lowHistory.size()));
        if (n <= 0) return kHistory;

        for (int i = Math.max(0, n - dPeriod); i < n; i++) {
            if (i >= kdjPeriod - 1) {
                // 計算該點的RSV
                double price = priceHistory.get(i);
                double high = getHighestHighAt(i, kdjPeriod);
                double low = getLowestLowAt(i, kdjPeriod);

                double rsv = 0;
                if (high != low) {
                    rsv = ((price - low) / (high - low)) * 100;
                }
                kHistory.add(rsv);
            }
        }

        return kHistory;
    }

    private double getHighestHighAt(int index, int period) {
        if (highHistory.isEmpty()) return 0.0;
        int safeIndex = Math.min(index, highHistory.size() - 1);
        int start = Math.max(0, safeIndex - period + 1);
        double highest = highHistory.get(start);
        for (int i = start + 1; i <= safeIndex; i++) {
            highest = Math.max(highest, highHistory.get(i));
        }
        return highest;
    }

    private double getLowestLowAt(int index, int period) {
        if (lowHistory.isEmpty()) return Double.MAX_VALUE;
        int safeIndex = Math.min(index, lowHistory.size() - 1);
        int start = Math.max(0, safeIndex - period + 1);
        double lowest = lowHistory.get(start);
        for (int i = start + 1; i <= safeIndex; i++) {
            lowest = Math.min(lowest, lowHistory.get(i));
        }
        return lowest;
    }

    /** 固定容量環形緩衝，新樣本以 O(1) 覆寫最舊值。 */
    private static final class DoubleRingBuffer {
        private final double[] values;
        private int start;
        private int size;

        private DoubleRingBuffer(int capacity) {
            if (capacity <= 0) throw new IllegalArgumentException("capacity must be positive");
            values = new double[capacity];
        }

        private void add(double value) {
            if (size < values.length) {
                values[(start + size) % values.length] = value;
                size++;
            } else {
                values[start] = value;
                start = (start + 1) % values.length;
            }
        }

        private double get(int index) {
            if (index < 0 || index >= size) throw new IndexOutOfBoundsException(index);
            return values[(start + index) % values.length];
        }

        private int size() { return size; }
        private boolean isEmpty() { return size == 0; }
    }
}
