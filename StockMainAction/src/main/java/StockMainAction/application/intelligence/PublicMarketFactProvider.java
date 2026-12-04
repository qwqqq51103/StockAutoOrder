package StockMainAction.application.intelligence;

import StockMainAction.model.StockMarketModel;
import StockMainAction.model.core.StockSnapshot;
import StockMainAction.model.core.CareerCurrentQuoteDepthSource;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.model.intelligence.PublicMarketTradeFacts;
import StockMainAction.persistence.session.CareerPublicIntelligenceTickInputHistorySnapshot;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * Application-layer adapter that captures public facts from the authoritative
 * market after the caller has crossed the session boundary.
 *
 * <p>It never stores the model or any order/transaction object.  A provider
 * instance canonicalizes one detached frame per simulation tick.</p>
 */
public final class PublicMarketFactProvider {
    private static final int MAX_HISTORY = PublicMarketFactFrame.MAX_HISTORY;

    /** One bounded prior sample and the source identity that created it. */
    public record DepthSampleSource(PublicMarketFactFrame.DepthSample sample,
            CareerCurrentQuoteDepthSource source) {
        public DepthSampleSource {
            Objects.requireNonNull(sample, "sample");
            Objects.requireNonNull(source, "source");
        }
    }

    /** Detached quote-only value; deliberately excludes StockSnapshot volume. */
    public record QuoteSourceSnapshot(String name, long priceBits, long previousPriceBits) {
        public static QuoteSourceSnapshot from(StockSnapshot snapshot) {
            Objects.requireNonNull(snapshot, "snapshot");
            return new QuoteSourceSnapshot(snapshot.name(),
                    Double.doubleToRawLongBits(snapshot.price()),
                    Double.doubleToRawLongBits(snapshot.previousPrice()));
        }
    }

    /** Immutable raw provider cache copy; each sample remains paired with its source. */
    public record CareerOwnerState(List<DepthSampleSource> depthHistory,
            long cachedTick, PublicMarketFactFrame cachedFrame,
            CareerCurrentQuoteDepthSource cachedCurrentDepthSource,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                    cachedCurrentDepthReceipt,
            List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources,
            List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                    cachedPriorDepthReceipts,
            QuoteSourceSnapshot cachedQuoteSourceSnapshot,
            int cachedRawLastTradeVolume) {
        public CareerOwnerState(List<DepthSampleSource> depthHistory, long cachedTick,
                PublicMarketFactFrame cachedFrame,
                CareerCurrentQuoteDepthSource cachedCurrentDepthSource,
                CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                        cachedCurrentDepthReceipt,
                List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources,
                List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                        cachedPriorDepthReceipts) {
            this(depthHistory, cachedTick, cachedFrame, cachedCurrentDepthSource,
                    cachedCurrentDepthReceipt, cachedPriorDepthSources, cachedPriorDepthReceipts,
                    null, 0);
        }

        public CareerOwnerState(List<DepthSampleSource> depthHistory, long cachedTick,
                PublicMarketFactFrame cachedFrame,
                CareerCurrentQuoteDepthSource cachedCurrentDepthSource,
                CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                        cachedCurrentDepthReceipt,
                List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources,
                List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                        cachedPriorDepthReceipts,
                QuoteSourceSnapshot cachedQuoteSourceSnapshot) {
            this(depthHistory, cachedTick, cachedFrame, cachedCurrentDepthSource,
                    cachedCurrentDepthReceipt, cachedPriorDepthSources, cachedPriorDepthReceipts,
                    cachedQuoteSourceSnapshot, 0);
        }

        public CareerOwnerState {
            depthHistory = List.copyOf(Objects.requireNonNull(depthHistory, "depthHistory"));
            cachedPriorDepthSources = List.copyOf(Objects.requireNonNull(
                    cachedPriorDepthSources, "cachedPriorDepthSources"));
            cachedPriorDepthReceipts = List.copyOf(Objects.requireNonNull(
                    cachedPriorDepthReceipts, "cachedPriorDepthReceipts"));
            if (depthHistory.size() > MAX_HISTORY) {
                throw new IllegalArgumentException("depth history exceeds provider bound");
            }
            if (cachedPriorDepthSources.size() > MAX_HISTORY
                    || (!cachedPriorDepthReceipts.isEmpty()
                        && cachedPriorDepthReceipts.size() != cachedPriorDepthSources.size())) {
                throw new IllegalArgumentException("Career prior-depth cache state is invalid");
            }
        }
    }

    public record CaptureResult(PublicMarketFactFrame frame,
            CareerCurrentQuoteDepthSource currentDepthSource,
            List<CareerCurrentQuoteDepthSource> priorDepthSources,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
                    currentDepthReceipt,
            List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                    priorDepthReceipts) {
        public CaptureResult {
            Objects.requireNonNull(frame, "frame");
            priorDepthSources = List.copyOf(Objects.requireNonNull(
                    priorDepthSources, "priorDepthSources"));
            priorDepthReceipts = List.copyOf(Objects.requireNonNull(
                    priorDepthReceipts, "priorDepthReceipts"));
            if (priorDepthSources.size() != frame.orderBook().recentDepthSamples().size()
                    || (!priorDepthReceipts.isEmpty()
                        && priorDepthReceipts.size() != priorDepthSources.size())) {
                throw new IllegalArgumentException("Career prior-depth capture is misaligned");
            }
        }
    }

    /** Exact provider input paired with the frame for the trusted Career path. */
    record CareerCaptureResult(CaptureResult capture, StockSnapshot stockSnapshot,
            int rawLastTradeVolume) {
        CareerCaptureResult {
            Objects.requireNonNull(capture, "capture");
            Objects.requireNonNull(stockSnapshot, "stockSnapshot");
        }
    }

    private final Deque<DepthSampleSource> depthHistory = new ArrayDeque<>();
    private long cachedTick = -1;
    private PublicMarketFactFrame cachedFrame;
    private StockSnapshot cachedStockSnapshot;
    private int cachedRawLastTradeVolume;
    private CareerCurrentQuoteDepthSource cachedCurrentDepthSource;
    private CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
            cachedCurrentDepthReceipt;
    private List<CareerCurrentQuoteDepthSource> cachedPriorDepthSources = List.of();
    private List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
            cachedPriorDepthReceipts = List.of();

    public synchronized PublicMarketFactFrame capture(StockMarketModel model) {
        return capture(model, null).frame();
    }

    public synchronized CaptureResult capture(StockMarketModel model,
            Supplier<CareerCurrentQuoteDepthSource> currentDepthSourceCapture) {
        return captureForCareer(model, currentDepthSourceCapture).capture();
    }

    synchronized CareerCaptureResult captureForCareer(StockMarketModel model,
            Supplier<CareerCurrentQuoteDepthSource> currentDepthSourceCapture) {
        Objects.requireNonNull(model, "model");
        long tick = model.getTimeStep();
        if (cachedFrame != null && cachedTick == tick) {
            if (cachedStockSnapshot == null) {
                throw new IllegalStateException("Career fact cache has no quote source snapshot");
            }
            return new CareerCaptureResult(new CaptureResult(cachedFrame, cachedCurrentDepthSource,
                    cachedPriorDepthSources, cachedCurrentDepthReceipt, cachedPriorDepthReceipts),
                    cachedStockSnapshot, cachedRawLastTradeVolume);
        }
        if (cachedFrame != null && tick < cachedTick) {
            reset();
        }

        CareerCurrentQuoteDepthSource currentDepthSource = currentDepthSourceCapture == null
                ? null : currentDepthSourceCapture.get();

        StockSnapshot stock = model.captureStockSnapshot();
        double currentPrice = positiveOr(stock.price(), 0.01);
        double previousPrice = positiveOr(stock.previousPrice(), currentPrice);
        PublicMarketTradeFacts tradeFacts = model.capturePublicMarketTradeFacts();
        List<PublicMarketTradeFacts.TradeSample> recentTrades = tradeFacts.trades();
        boolean tapeAvailable = tradeFacts.availability() == FactAvailability.AVAILABLE;

        List<Double> recentPrices = tapeAvailable
                ? recentPrices(recentTrades, currentPrice) : List.of();
        List<Integer> recentVolumes = tapeAvailable ? recentVolumes(recentTrades) : List.of();
        List<PublicMarketFactFrame.TradeFlowSample> tradeFlow = tapeAvailable
                ? tradeFlow(recentTrades) : List.of();

        PublicMarketOrderBookFacts depth = currentDepthSource != null
                && currentDepthSource.status() == CareerCurrentQuoteDepthSource.Status.EXACT
                        ? currentDepthSource.facts()
                        : model.capturePublicMarketOrderBookFacts();
        List<PublicMarketOrderBookFacts.Level> bids = depth.bids().levels();
        List<PublicMarketOrderBookFacts.Level> asks = depth.asks().levels();
        long bidDepth = depth.bids().visibleDepth();
        long askDepth = depth.asks().visibleDepth();
        List<PublicMarketFactFrame.DepthLevel> levels = new ArrayList<>();
        for (PublicMarketOrderBookFacts.Level line : bids) {
            levels.add(new PublicMarketFactFrame.DepthLevel(
                    PublicMarketFactFrame.DepthSide.BID, line.price(), line.remainingVolume()));
        }
        for (PublicMarketOrderBookFacts.Level line : asks) {
            levels.add(new PublicMarketFactFrame.DepthLevel(
                    PublicMarketFactFrame.DepthSide.ASK, line.price(), line.remainingVolume()));
        }

        List<PublicMarketFactFrame.DepthSample> priorDepth = depthHistory.stream()
                .map(DepthSampleSource::sample).toList();
        List<CareerCurrentQuoteDepthSource> priorDepthSources = depthHistory.stream()
                .map(DepthSampleSource::source).toList();
        PublicMarketFactFrame.OrderBookFacts bookFacts = new PublicMarketFactFrame.OrderBookFacts(
                depth.bids().bestPrice(), depth.asks().bestPrice(), depth.tickSize().value(),
                bidDepth, askDepth, levels, priorDepth,
                depth.bids().availability(), depth.asks().availability(),
                depth.tickSize().availability(),
                depth.bids().bestPriceVolume(), depth.asks().bestPriceVolume());

        String frameSymbol = stock.name();
        PublicMarketFactFrame.PriceFacts priceFacts =
                new PublicMarketFactFrame.PriceFacts(currentPrice, previousPrice, recentPrices);
        int rawLastTradeVolume = model.getLastTradeVolume();
        PublicMarketFactFrame.VolumeFacts volumeFacts = new PublicMarketFactFrame.VolumeFacts(
                Math.max(0, rawLastTradeVolume), recentVolumes);
        PublicMarketFactFrame frame = new PublicMarketFactFrame(
                tick,
                frameSymbol,
                priceFacts,
                volumeFacts,
                bookFacts,
                new PublicMarketFactFrame.TradeFlowFacts(
                        tradeFlow, tradeFacts.availability(), tradeFacts.coverage()),
                captureCandles(model),
                model.capturePublicMarketEventFacts());

        depthHistory.addLast(new DepthSampleSource(new PublicMarketFactFrame.DepthSample(
                bidDepth, askDepth, depth.bids().availability(), depth.asks().availability()),
                currentDepthSource == null ? CareerCurrentQuoteDepthSource.unknown()
                        : currentDepthSource));
        while (depthHistory.size() > MAX_HISTORY) depthHistory.removeFirst();
        cachedTick = tick;
        cachedFrame = frame;
        cachedStockSnapshot = stock;
        cachedRawLastTradeVolume = rawLastTradeVolume;
        cachedCurrentDepthSource = currentDepthSource;
        cachedCurrentDepthReceipt = null;
        cachedPriorDepthSources = List.copyOf(priorDepthSources);
        cachedPriorDepthReceipts = List.of();
        return new CareerCaptureResult(new CaptureResult(frame, currentDepthSource,
                cachedPriorDepthSources, null, List.of()), stock, rawLastTradeVolume);
    }

    public synchronized void reset() {
        depthHistory.clear();
        cachedTick = -1;
        cachedFrame = null;
        cachedStockSnapshot = null;
        cachedRawLastTradeVolume = 0;
        cachedCurrentDepthSource = null;
        cachedCurrentDepthReceipt = null;
        cachedPriorDepthSources = List.of();
        cachedPriorDepthReceipts = List.of();
    }

    /** Copies provider-owned cache only; does not capture facts or mutate depth history. */
    public synchronized CareerOwnerState captureCareerOwnerState() {
        return new CareerOwnerState(List.copyOf(depthHistory), cachedTick, cachedFrame,
                cachedCurrentDepthSource, cachedCurrentDepthReceipt,
                cachedPriorDepthSources, cachedPriorDepthReceipts,
                cachedStockSnapshot == null ? null : QuoteSourceSnapshot.from(cachedStockSnapshot),
                cachedRawLastTradeVolume);
    }

    /** Rebuilds a detached provider from its exact raw Career cache. */
    static PublicMarketFactProvider restoreCareerOwnerState(CareerOwnerState restored) {
        Objects.requireNonNull(restored, "restored");
        if (restored.cachedTick() < -1L || restored.cachedRawLastTradeVolume() < 0
                || restored.cachedFrame() != null
                        && restored.cachedFrame().tick() != restored.cachedTick()) {
            throw new IllegalArgumentException("Career fact-provider cache is invalid");
        }
        PublicMarketFactProvider target = new PublicMarketFactProvider();
        target.depthHistory.addAll(restored.depthHistory());
        target.cachedTick = restored.cachedTick();
        target.cachedFrame = restored.cachedFrame();
        QuoteSourceSnapshot quote = restored.cachedQuoteSourceSnapshot();
        target.cachedStockSnapshot = quote == null ? null : new StockSnapshot(quote.name(),
                Double.longBitsToDouble(quote.priceBits()),
                Double.longBitsToDouble(quote.previousPriceBits()), 0);
        target.cachedRawLastTradeVolume = restored.cachedRawLastTradeVolume();
        target.cachedCurrentDepthSource = restored.cachedCurrentDepthSource();
        target.cachedCurrentDepthReceipt = restored.cachedCurrentDepthReceipt();
        target.cachedPriorDepthSources = restored.cachedPriorDepthSources();
        target.cachedPriorDepthReceipts = restored.cachedPriorDepthReceipts();
        if ((target.cachedFrame == null) != (target.cachedStockSnapshot == null)) {
            throw new IllegalArgumentException("Career fact-provider quote cache is incomplete");
        }
        return target;
    }

    /** Binds confirmed 36I source receipts to the exact cached frame instance. */
    public synchronized void bindCachedDepthReceipts(PublicMarketFactFrame frame,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt currentReceipt,
            List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt>
                    priorReceipts) {
        Objects.requireNonNull(frame, "frame");
        Objects.requireNonNull(currentReceipt, "currentReceipt");
        List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt> receipts =
                List.copyOf(Objects.requireNonNull(priorReceipts, "priorReceipts"));
        if (cachedFrame != frame || cachedTick != frame.tick()
                || receipts.size() != cachedPriorDepthSources.size()
                || (cachedCurrentDepthReceipt != null
                    && !cachedCurrentDepthReceipt.equals(currentReceipt))
                || (!cachedPriorDepthReceipts.isEmpty()
                    && !cachedPriorDepthReceipts.equals(receipts))) {
            throw new IllegalStateException("Career fact cache cannot bind this source receipt");
        }
        cachedCurrentDepthReceipt = currentReceipt;
        cachedPriorDepthReceipts = receipts;
    }

    private static List<Double> recentPrices(
            List<PublicMarketTradeFacts.TradeSample> history, double currentPrice) {
        List<Double> values = new ArrayList<>();
        int start = Math.max(0, history.size() - MAX_HISTORY);
        for (int index = start; index < history.size(); index++) {
            PublicMarketTradeFacts.TradeSample trade = history.get(index);
            if (!Double.isFinite(trade.price()) || trade.price() <= 0) continue;
            values.add(trade.price());
        }
        if (values.isEmpty() || Double.compare(values.get(values.size() - 1), currentPrice) != 0) {
            values.add(currentPrice);
        }
        return bounded(values);
    }

    private static List<Integer> recentVolumes(
            List<PublicMarketTradeFacts.TradeSample> history) {
        List<Integer> values = new ArrayList<>();
        int start = Math.max(0, history.size() - MAX_HISTORY);
        for (int index = start; index < history.size(); index++) {
            int volume = committedVolume(history.get(index));
            if (volume > 0) values.add(volume);
        }
        return List.copyOf(values);
    }

    private static List<PublicMarketFactFrame.TradeFlowSample> tradeFlow(
            List<PublicMarketTradeFacts.TradeSample> history) {
        List<PublicMarketFactFrame.TradeFlowSample> values = new ArrayList<>();
        int start = Math.max(0, history.size() - MAX_HISTORY);
        for (int index = start; index < history.size(); index++) {
            PublicMarketTradeFacts.TradeSample trade = history.get(index);
            int volume = committedVolume(trade);
            if (volume > 0) {
                values.add(new PublicMarketFactFrame.TradeFlowSample(
                        trade.buyerInitiated(), volume));
            }
        }
        return List.copyOf(values);
    }

    private static int committedVolume(PublicMarketTradeFacts.TradeSample trade) {
        int actual = trade.actualVolume();
        return actual > 0 ? actual : Math.max(0, trade.volume());
    }

    private static List<PublicMarketFactFrame.CandleFacts> captureCandles(StockMarketModel model) {
        return model.capturePublicMarketCandleFacts();
    }

    private static List<Double> bounded(List<Double> values) {
        int start = Math.max(0, values.size() - MAX_HISTORY);
        return List.copyOf(values.subList(start, values.size()));
    }

    private static double positiveOr(double value, double fallback) {
        return Double.isFinite(value) && value > 0 ? value : fallback;
    }

}

