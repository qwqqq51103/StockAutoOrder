package StockMainAction.model;

import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.Trader;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.user.UserAccount;
import StockMainAction.util.logging.MarketLogger;
import java.util.List;
import java.util.Random;
import StockMainAction.model.random.DeterministicRandom;

/**
 * 噪音交易者（遊玩用）
 * - 目標：用小額市價/侵略性限價「主動吃單」，增加成交量與價格跳動
 * - 不改變台股撮合規則，只是增加市場參與者與主動性
 */
public class NoiseTraderAI implements Trader {
    private static MarketLogger generalMarketLogger() {
        return MarketLogger.getInstance();
    }

    private void logOptionalFailure(Exception ex) {
        String message = "噪音策略選配訊號降級：" + ex.getMessage();
        StockMarketModel owner = model;
        if (owner != null) owner.markCareerNpcDecisionCaptureInDoubt();
        if (owner == null) {
            generalMarketLogger().debugThrottled(
                    message, "STRATEGY_FALLBACK", "noise", 60_000);
            return;
        }
        owner.recordNoiseTraderAIMarketLog(
                this, message, "STRATEGY_FALLBACK", "noise", 60_000);
    }

    private final String traderId;
    private final OrderBook orderBook;
    private final Stock stock;
    private final StockMarketModel model;
    private final UserAccount account;
    private final Random random;

    // 簡單節流：避免每個 tick 都下單
    private int cooldownTicks = 0;

    // [ADAPT] 由 MainView 噪音統計推送的多/空命中率（B:+10根）
    private volatile StockMarketModel.NoiseSignalQuality noiseQuality;
    private volatile boolean adaptiveEnabled = true;
    private volatile StockMarketModel.NoiseAdaptiveConfig adaptiveConfig;

    // [ADAPT] 參數上限/下限
    private volatile NoiseTradingConfig tradingConfig = NoiseTradingConfig.defaults();
    public void setTradingConfig(NoiseTradingConfig config) {
        assertCareerDecisionMutationAdmitted();
        tradingConfig = java.util.Objects.requireNonNull(config);
    }

    boolean isBoundToNoiseTraderDiagnosticOwner(StockMarketModel candidate) {
        return candidate != null && model == candidate;
    }

    public NoiseTraderAI(double initialCash, int initialStocks, String traderId,
                         StockMarketModel model, OrderBook orderBook, Stock stock) {
        this(initialCash, initialStocks, traderId, model, orderBook, stock, new DeterministicRandom());
    }

    public NoiseTraderAI(double initialCash, int initialStocks, String traderId,
                         StockMarketModel model, OrderBook orderBook, Stock stock, Random random) {
        this.traderId = (traderId == null ? "NoiseTrader" : traderId);
        this.orderBook = orderBook;
        this.stock = stock;
        this.model = model;
        this.account = new UserAccount(initialCash, initialStocks);
        this.random = java.util.Objects.requireNonNull(random, "random");
    }

    // 由模型每 tick 注入最新命中率
    public void setNoiseSignalQuality(StockMarketModel.NoiseSignalQuality q) {
        assertCareerDecisionMutationAdmitted();
        this.noiseQuality = q;
    }

    public void setNoiseAdaptiveConfig(StockMarketModel.NoiseAdaptiveConfig cfg) {
        if (cfg == null) return;
        assertCareerDecisionMutationAdmitted();
        this.adaptiveConfig = cfg;
    }

    public void setAdaptiveEnabled(boolean enabled) {
        assertCareerDecisionMutationAdmitted();
        this.adaptiveEnabled = enabled;
    }

    @Override
    public UserAccount getAccount() {
        return account;
    }

    @Override
    public String getTraderType() {
        // 讓 UI / log 能看到不同噪音交易者
        return traderId;
    }

    /** Read-only logical cooldown state for the Phase 2F.2A capture seam. */
    public int getCooldownTicksForSnapshot() { return Math.max(0, cooldownTicks); }

    CareerNoiseTraderDecisionOwnerSnapshot.DecisionState
            captureCareerDecisionStateForOwner(
                    StockMarketModel.CareerNoiseTraderDecisionCapturePermit permit) {
        java.util.Objects.requireNonNull(permit, "permit").consumeFor(this);
        return careerDecisionStateForOwner();
    }

    final boolean matchesCareerDecisionStateForOwner(
            CareerNoiseTraderDecisionOwnerSnapshot.DecisionState expected) {
        return careerDecisionStateForOwner().equals(
                java.util.Objects.requireNonNull(expected, "expected"));
    }

    private CareerNoiseTraderDecisionOwnerSnapshot.DecisionState careerDecisionStateForOwner() {
        StockMarketModel.NoiseSignalQuality quality = noiseQuality;
        StockMarketModel.NoiseAdaptiveConfig adaptive = adaptiveConfig;
        NoiseTradingConfig trading = tradingConfig;
        return new CareerNoiseTraderDecisionOwnerSnapshot.DecisionState(
                traderId, cooldownTicks, adaptiveEnabled,
                copyNoiseSignalQuality(quality), copyNoiseAdaptiveConfig(adaptive),
                copyNoiseTradingConfig(trading));
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality
            copyNoiseSignalQuality(StockMarketModel.NoiseSignalQuality source) {
        if (source == null) {
            return null;
        }
        return new CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality(
                source.longHitRate01, source.shortHitRate01, source.sampleN,
                source.updatedAtMs, source.enabled);
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig
            copyNoiseAdaptiveConfig(StockMarketModel.NoiseAdaptiveConfig source) {
        if (source == null) {
            return null;
        }
        return new CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig(
                source.enabled, source.sampleMin, source.followHi, source.followLo,
                source.biasWeight, source.maxChaseTicks, source.marketProbMin,
                source.marketProbMax, source.cancelProbBase, source.cancelProbSlope,
                source.replaceThBase, source.replaceThSlope);
    }

    private static CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig
            copyNoiseTradingConfig(NoiseTradingConfig source) {
        if (source == null) {
            return null;
        }
        return new CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig(
                source.enabled(), source.cooldownMin(), source.cooldownMax(),
                source.volumeMin(), source.volumeMax(), source.buyProbability(),
                source.marketProbability(), source.cancelProbability(),
                source.cancelDeviation());
    }

    /** Restore-only logical cadence state. */
    public void restoreContinuationState(int restoredCooldownTicks) {
        if (model != null) model.assertRestoreMutationAllowed();
        if (restoredCooldownTicks < 0) {
            throw new IllegalArgumentException("noise cooldown must not be negative");
        }
        cooldownTicks = restoredCooldownTicks;
    }

    final void validateCareerDecisionStateForRestore(
            CareerNoiseTraderDecisionOwnerSnapshot.DecisionState restored,
            String expectedTraderId, long restoreClockMillis) {
        if (model == null || !model.isCareerSession() || restored == null
                || !expectedTraderId.equals(traderId)
                || !traderId.equals(restored.traderId())
                || restored.cooldownTicks() < 0
                || restored.tradingConfig() == null) {
            throw new IllegalArgumentException("invalid Career NoiseTrader decision state");
        }
        restoreNoiseQuality(restored.noiseQuality(), restoreClockMillis);
        restoreAdaptiveConfig(restored.adaptiveConfig());
        restoreTradingConfig(restored.tradingConfig());
    }

    final void restoreCareerDecisionStateForOwner(
            CareerNoiseTraderDecisionOwnerSnapshot.DecisionState restored,
            String expectedTraderId, long restoreClockMillis) {
        validateCareerDecisionStateForRestore(restored, expectedTraderId, restoreClockMillis);
        model.assertRestoreMutationAllowed();
        cooldownTicks = restored.cooldownTicks();
        adaptiveEnabled = restored.adaptiveEnabled();
        noiseQuality = restoreNoiseQuality(restored.noiseQuality(), restoreClockMillis);
        adaptiveConfig = restoreAdaptiveConfig(restored.adaptiveConfig());
        tradingConfig = restoreTradingConfig(restored.tradingConfig());
    }

    static StockMarketModel.NoiseSignalQuality restoreNoiseQuality(
            CareerNoiseTraderDecisionOwnerSnapshot.SignalQuality source,
            long restoreClockMillis) {
        if (source == null) return null;
        if (!Double.isFinite(source.longHitRate01()) || source.longHitRate01() < 0
                || source.longHitRate01() > 1
                || !Double.isFinite(source.shortHitRate01()) || source.shortHitRate01() < 0
                || source.shortHitRate01() > 1 || source.sampleN() < 0
                || source.updatedAtMs() > restoreClockMillis) {
            throw new IllegalArgumentException("invalid Career NoiseTrader signal quality");
        }
        return new StockMarketModel.NoiseSignalQuality(source.longHitRate01(),
                source.shortHitRate01(), source.sampleN(), source.updatedAtMs(), source.enabled());
    }

    static StockMarketModel.NoiseAdaptiveConfig restoreAdaptiveConfig(
            CareerNoiseTraderDecisionOwnerSnapshot.AdaptiveConfig source) {
        if (source == null) return null;
        if (source.sampleMin() < 0 || !inRange(source.followHi(), 0, 1)
                || !inRange(source.followLo(), 0, 1) || source.followLo() > source.followHi()
                || !inRange(source.biasWeight(), 0, 1) || source.maxChaseTicks() < 0
                || source.maxChaseTicks() > 10 || !inRange(source.marketProbMin(), 0, 1)
                || !inRange(source.marketProbMax(), 0, 1)
                || source.marketProbMin() > source.marketProbMax()
                || !inRange(source.cancelProbBase(), 0, 1)
                || !inRange(source.cancelProbSlope(), 0, 5)
                || !inRange(source.replaceThBase(), 0, 0.1)
                || !inRange(source.replaceThSlope(), 0, 0.2)) {
            throw new IllegalArgumentException("invalid Career NoiseTrader adaptive config");
        }
        return new StockMarketModel.NoiseAdaptiveConfig(source.enabled(), source.sampleMin(),
                source.followHi(), source.followLo(), source.biasWeight(), source.maxChaseTicks(),
                source.marketProbMin(), source.marketProbMax(), source.cancelProbBase(),
                source.cancelProbSlope(), source.replaceThBase(), source.replaceThSlope());
    }

    static NoiseTradingConfig restoreTradingConfig(
            CareerNoiseTraderDecisionOwnerSnapshot.TradingConfig source) {
        if (source == null || source.cooldownMin() < 1 || source.cooldownMax() < source.cooldownMin()
                || source.cooldownMax() > 500 || source.volumeMin() < 1
                || source.volumeMax() < source.volumeMin() || source.volumeMax() > 100000
                || !inRange(source.buyProbability(), 0, 1)
                || !inRange(source.marketProbability(), 0, 1)
                || !inRange(source.cancelProbability(), 0, 1)
                || !inRange(source.cancelDeviation(), 0.0001, 0.50)) {
            throw new IllegalArgumentException("invalid Career NoiseTrader trading config");
        }
        return new NoiseTradingConfig(source.enabled(), source.cooldownMin(),
                source.cooldownMax(), source.volumeMin(), source.volumeMax(),
                source.buyProbability(), source.marketProbability(),
                source.cancelProbability(), source.cancelDeviation());
    }

    private static boolean inRange(double value, double minimum, double maximum) {
        return Double.isFinite(value) && value >= minimum && value <= maximum;
    }

    @Override
    public void updateAfterTransaction(String type, int volume, double price) {
        if ("buy".equals(type)) {
            // 帳務已由撮合引擎原子結算。
        } else if ("sell".equals(type)) {
            // 帳務已由撮合引擎原子結算。
        }
    }

    @Override
    public void updateAverageCostPrice(String type, int volume, double price) {
        double amount = price * volume;
        if ("buy".equals(type)) {
            // 市價買：直接扣款+入庫（市價單不走 freeze）
            if (account.getAvailableFunds() >= amount) {
            }
        } else if ("sell".equals(type)) {
            // 市價賣：直接扣庫存+入帳
            if (account.getStockInventory() >= volume) {
            }
        }
    }

    /**
     * 每個 tick 呼叫一次，隨機做小額主動交易
     */
    public void makeDecision() {
        assertCareerDecisionMutationAdmitted();
        if (orderBook == null || stock == null) return;
        NoiseTradingConfig baseline = tradingConfig;
        if (!baseline.enabled()) return;
        var event = model == null ? StockMainAction.model.game.MarketEventDefinition.Effect.none()
                : model.getEventEffect(StockMainAction.model.game.MarketEventDefinition.Role.NOISE, getDisplayName());
        var impact = event.impact();
        if (event.active() && (impact.activity() == 0 || impact.volumeMultiplier() == 0)) return;
        cooldownTicks = Math.min(cooldownTicks, baseline.cooldownMax());
        if (cooldownTicks > 0) {
            cooldownTicks--;
            return;
        }

        double last = stock.getPrice();
        if (last <= 0) return;

        // 取得買一/賣一
        double bestBid = 0.0;
        double bestAsk = 0.0;
        List<Order> topBuys = orderBook.getTopBuyOrders(1);
        List<Order> topSells = orderBook.getTopSellOrders(1);
        if (!topBuys.isEmpty() && topBuys.get(0) != null) bestBid = topBuys.get(0).getPrice();
        if (!topSells.isEmpty() && topSells.get(0) != null) bestAsk = topSells.get(0).getPrice();

        // 沒有對手盤就不做主動吃單
        if (bestBid <= 0 && bestAsk <= 0) {
            cooldownTicks = 2;
            return;
        }

        // [BASELINE] 保底撤單：不論是否啟用自適應，只要掛單離 mid 太遠就偶爾撤掉幾張，避免長時間堆積
        try {
            if (random.nextDouble() < baseline.cancelProbability()) {
                cancelFarOrdersBaseline(bestBid, bestAsk, baseline.cancelDeviation());
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }

        // 小額：10~200 股
        // --- 自適應：根據多/空命中率調整頻率/單量/順逆勢/追價/撤單 ---
        StockMarketModel.NoiseSignalQuality q = noiseQuality;
        StockMarketModel.NoiseAdaptiveConfig cfg = adaptiveConfig != null ? adaptiveConfig : StockMarketModel.NoiseAdaptiveConfig.defaults();
        boolean useAdaptive = adaptiveEnabled && cfg.enabled && q != null && q.enabled;
        double longHit = useAdaptive ? q.longHitRate01 : 0.5;
        double shortHit = useAdaptive ? q.shortHitRate01 : 0.5;
        double avgHit = (longHit + shortHit) / 2.0;

        // 決定順勢或逆勢：命中率高→順勢；命中率低→逆勢；中間→隨機
        boolean followTrend;
        if (!useAdaptive) followTrend = random.nextBoolean();
        else if (avgHit >= cfg.followHi) followTrend = true;
        else if (avgHit <= cfg.followLo) followTrend = false;
        else followTrend = random.nextBoolean();

        // 偏向哪一邊：用多/空命中率差做 bias
        double bias = Math.max(-1.0, Math.min(1.0, (longHit - shortHit))); // >0 偏多
        double buyProb = baseline.buyProbability() + (followTrend ? bias : -bias) * cfg.biasWeight;
        if (event.active()) buyProb += impact.direction() * 0.5;
        buyProb = Math.max(0, Math.min(1, buyProb));
        boolean buySide = random.nextDouble() < buyProb;

        // 下單頻率（冷卻）：命中率高→更頻繁；命中率低→更保守
        double freqFactor = useAdaptive ? Math.max(0.7, Math.min(1.6, 0.7 + avgHit)) : 1.0;
        if (event.active()) freqFactor *= impact.activity();
        int cdMin = Math.max(1, (int) Math.round(baseline.cooldownMin() / freqFactor));
        int cdMax = Math.max(cdMin, (int) Math.round(baseline.cooldownMax() / freqFactor));

        // 單量：命中率高→放大；命中率低→縮小
        double volScale = useAdaptive ? Math.max(0.6, Math.min(2.0, 0.5 + 1.5 * avgHit)) : 1.0;
        if (event.active()) volScale *= impact.volumeMultiplier();
        int vol = baseline.volumeMin() + random.nextInt(baseline.volumeMax() - baseline.volumeMin() + 1);
        vol = (int) Math.max(1, Math.round(vol * volScale));
        if (buySide && bestAsk > 0) {
            vol = Math.min(vol, (int)Math.floor(account.getAvailableFunds() / bestAsk));
        } else if (!buySide) {
            vol = Math.min(vol, account.getStockInventory());
        }
        if (vol <= 0) {
            cooldownTicks = Math.max(1, cdMax);
            return;
        }

        // 追價幅度：順勢且命中率高才追價（以 tick 為單位）
        int chaseTicks = 0;
        if (useAdaptive && followTrend && avgHit > cfg.followHi) {
            double span = Math.max(0.05, 1.0 - cfg.followHi);
            double t = (avgHit - cfg.followHi) / span;
            chaseTicks = (int) Math.round(Math.min(cfg.maxChaseTicks, Math.max(0.0, t * cfg.maxChaseTicks)));
        }

        // 市價/限價比例：順勢且命中率高→更多市價吃單；逆勢或命中率低→更多限價掛單（需要撤單）
        double marketProb = useAdaptive
                ? baseline.marketProbability() + (followTrend ? 0.6 : -0.3) * (avgHit - 0.5)
                : baseline.marketProbability();
        marketProb = useAdaptive ? Math.max(cfg.marketProbMin, Math.min(cfg.marketProbMax, marketProb))
                : marketProb;
        boolean useMarket = random.nextDouble() < marketProb;
        if (event.active()) useMarket |= random.nextDouble() < impact.aggression();

        // 撤單：命中率低→更常撤（避免掛著變成倉位累積）
        if (useAdaptive && avgHit < 0.5) {
            tryCancelSomeOrders(cfg, avgHit, bestBid, bestAsk);
        }

        if (buySide) {
            if (bestAsk <= 0) {
                cooldownTicks = 1;
                return;
            }
            double estCost = bestAsk * vol;
            if (account.getAvailableFunds() < estCost) {
                cooldownTicks = Math.max(2, cdMax);
                return;
            }
            if (useMarket) {
                executeIntent(orderBook, OrderIntent.market(OrderSide.BUY, vol, "noise market buy"));
            } else {
                // 限價：順勢→侵略（bestAsk+追價tick）；逆勢→保守（bestBid 附近）
                double px = followTrend ? (bestAsk + chaseTicks * orderBook.getTickSize(bestAsk)) : bestBid;
                px = orderBook.adjustPriceToUnit(px);
                if (!Double.isFinite(px) || px <= 0.0) {
                    cooldownTicks = 1;
                    return;
                }
                executeIntent(orderBook, OrderIntent.limit(OrderSide.BUY, vol, px, "noise limit buy"));
            }
        } else {
            if (bestBid <= 0) {
                cooldownTicks = 1;
                return;
            }
            if (account.getStockInventory() < vol) {
                cooldownTicks = Math.max(2, cdMax);
                return;
            }
            if (useMarket) {
                executeIntent(orderBook, OrderIntent.market(OrderSide.SELL, vol, "noise market sell"));
            } else {
                // 限價：順勢→侵略（bestBid-追價tick）；逆勢→保守（bestAsk 附近）
                double px = followTrend ? (bestBid - chaseTicks * orderBook.getTickSize(bestBid)) : bestAsk;
                px = orderBook.adjustPriceToUnit(px);
                if (!Double.isFinite(px) || px <= 0.0) {
                    cooldownTicks = 1;
                    return;
                }
                executeIntent(orderBook, OrderIntent.limit(OrderSide.SELL, vol, px, "noise limit sell"));
            }
        }

        // 下一次下單延遲 1~3 tick
        cooldownTicks = cdMin + random.nextInt(Math.max(1, cdMax - cdMin + 1));
    }

    private void assertCareerDecisionMutationAdmitted() {
        if (model != null && model.isCareerSession()) {
            model.assertCareerOrderAdmissionAllowed(
                    StockMarketModel.CareerOrderMutation.PROCESS_ORDERS, null, this);
        }
    }

    // [ADAPT] 撤單策略：命中率越低，撤單越積極（只撤自己的掛單）
    private void tryCancelSomeOrders(StockMarketModel.NoiseAdaptiveConfig cfg, double avgHit, double bestBid, double bestAsk) {
        try {
            // 撤單機率：avgHit=0.5→0.15，avgHit=0.3→0.35
            double cancelProb = Math.max(0.0, Math.min(0.95, cfg.cancelProbBase + (0.5 - avgHit) * cfg.cancelProbSlope));
            if (random.nextDouble() > cancelProb) return;

            double mid = (bestBid > 0 && bestAsk > 0) ? (bestBid + bestAsk) / 2.0 : stock.getPrice();
            if (mid <= 0) return;
            double replaceThreshold = cfg.replaceThBase + (0.5 - avgHit) * cfg.replaceThSlope; // 命中越低，越容易撤

            // 撤 1~3 張
            int toCancel = 1 + random.nextInt(3);
            List<Order> myBuys = orderBook.getBuyOrdersByTraderType(getTraderType());
            List<Order> mySells = orderBook.getSellOrdersByTraderType(getTraderType());

            for (Order ob : myBuys) {
                if (toCancel <= 0) break;
                if (ob == null) continue;
                double diff = (mid - ob.getPrice()) / mid;
                if (diff > replaceThreshold) {
                    if (orderBook.cancelOrder(ob.getId())) toCancel--;
                }
            }
            for (Order os : mySells) {
                if (toCancel <= 0) break;
                if (os == null) continue;
                double diff = (os.getPrice() - mid) / mid;
                if (diff > replaceThreshold) {
                    if (orderBook.cancelOrder(os.getId())) toCancel--;
                }
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }
    }

    // 保底撤單策略：只撤自己的掛單（避免 traderType 比對/多交易者共用 type 時抓錯單）
    private void cancelFarOrdersBaseline(double bestBid, double bestAsk, double deviation) {
        try {
            double mid = (bestBid > 0 && bestAsk > 0 && bestBid <= bestAsk)
                    ? (bestBid + bestAsk) / 2.0
                    : stock.getPrice();
            if (mid <= 0) return;

            // 硬門檻：離 mid 超過 1.5% 就算太遠（可再視需求參數化）
            double th = deviation;
            int toCancel = 2;

            List<Order> buys = orderBook.getBuyOrders();
            for (int i = buys.size() - 1; i >= 0 && toCancel > 0; i--) {
                Order o = buys.get(i);
                if (o == null || o.getTrader() != this) continue;
                double px = o.getPrice();
                if (px <= 0) continue;
                double diff = (mid - px) / mid;
                if (diff > th) {
                    if (orderBook.cancelOrder(o.getId())) toCancel--;
                }
            }

            List<Order> sells = orderBook.getSellOrders();
            for (int i = sells.size() - 1; i >= 0 && toCancel > 0; i--) {
                Order o = sells.get(i);
                if (o == null || o.getTrader() != this) continue;
                double px = o.getPrice();
                if (px <= 0) continue;
                double diff = (px - mid) / mid;
                if (diff > th) {
                    if (orderBook.cancelOrder(o.getId())) toCancel--;
                }
            }
        } catch (Exception ignore) { logOptionalFailure(ignore); }
    }
}

