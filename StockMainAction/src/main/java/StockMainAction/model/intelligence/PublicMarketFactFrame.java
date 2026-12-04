package StockMainAction.model.intelligence;

import java.util.List;
import java.util.Objects;

/**
 * Immutable, player-safe public market facts captured at one simulation tick.
 *
 * <p>This type intentionally contains only scalar values and immutable
 * summaries.  It never contains an Order, Trader, account, actor cognition,
 * transaction object, or live market aggregate.</p>
 */
public record PublicMarketFactFrame(
        long tick,
        String symbol,
        PriceFacts price,
        VolumeFacts volume,
        OrderBookFacts orderBook,
        TradeFlowFacts tradeFlow,
        List<CandleFacts> candles,
        PublicEventFacts events) {

    public static final int MAX_HISTORY = 64;

    public PublicMarketFactFrame {
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        symbol = symbol == null ? "" : symbol.strip();
        price = Objects.requireNonNull(price, "price");
        volume = Objects.requireNonNull(volume, "volume");
        orderBook = Objects.requireNonNull(orderBook, "orderBook");
        tradeFlow = Objects.requireNonNull(tradeFlow, "tradeFlow");
        candles = copyBounded(candles, MAX_HISTORY, "candles");
        events = Objects.requireNonNull(events, "events");
    }

    private static <T> List<T> copyBounded(List<T> source, int max, String name) {
        if (source == null) return List.of();
        if (source.size() > max) {
            throw new IllegalArgumentException(name + " exceeds bounded history");
        }
        return List.copyOf(source);
    }

    public record PriceFacts(
            double currentPrice,
            double previousPrice,
            List<Double> recentPrices) {
        public PriceFacts {
            requirePositiveFinite(currentPrice, "currentPrice");
            requirePositiveFinite(previousPrice, "previousPrice");
            recentPrices = copyFinite(recentPrices, MAX_HISTORY, "recentPrices");
        }

        private static List<Double> copyFinite(List<Double> source, int max, String name) {
            if (source == null) return List.of();
            if (source.size() > max) {
                throw new IllegalArgumentException(name + " exceeds bounded history");
            }
            for (Double value : source) {
                if (value == null || !Double.isFinite(value) || value <= 0) {
                    throw new IllegalArgumentException(name + " contains invalid price");
                }
            }
            return List.copyOf(source);
        }

        private static void requirePositiveFinite(double value, String name) {
            if (!Double.isFinite(value) || value <= 0) {
                throw new IllegalArgumentException(name + " must be positive and finite");
            }
        }
    }

    public record VolumeFacts(int lastTradeVolume, List<Integer> recentVolumes) {
        public VolumeFacts {
            if (lastTradeVolume < 0) {
                throw new IllegalArgumentException("lastTradeVolume must not be negative");
            }
            if (recentVolumes == null) {
                recentVolumes = List.of();
            } else {
                if (recentVolumes.size() > MAX_HISTORY) {
                    throw new IllegalArgumentException("recentVolumes exceeds bounded history");
                }
                for (Integer volume : recentVolumes) {
                    if (volume == null || volume < 0) {
                        throw new IllegalArgumentException("recentVolumes contains invalid volume");
                    }
                }
                recentVolumes = List.copyOf(recentVolumes);
            }
        }
    }

    public record OrderBookFacts(
            double bestBid,
            double bestAsk,
            double tickSize,
            long bidDepth,
            long askDepth,
            List<DepthLevel> levels,
            List<DepthSample> recentDepthSamples,
            FactAvailability bidAvailability,
            FactAvailability askAvailability,
            FactAvailability tickSizeAvailability,
            long bestBidVolume,
            long bestAskVolume) {
        public OrderBookFacts(
                double bestBid, double bestAsk, double tickSize,
                long bidDepth, long askDepth, List<DepthLevel> levels,
                List<DepthSample> recentDepthSamples) {
            this(bestBid, bestAsk, tickSize, bidDepth, askDepth, levels, recentDepthSamples,
                    FactAvailability.AVAILABLE, FactAvailability.AVAILABLE,
                    FactAvailability.AVAILABLE,
                    bestVolume(levels, DepthSide.BID, bestBid),
                    bestVolume(levels, DepthSide.ASK, bestAsk));
        }

        public OrderBookFacts {
            bidAvailability = Objects.requireNonNull(bidAvailability, "bidAvailability");
            askAvailability = Objects.requireNonNull(askAvailability, "askAvailability");
            tickSizeAvailability = Objects.requireNonNull(tickSizeAvailability, "tickSizeAvailability");
            if (!Double.isFinite(bestBid) || bestBid < 0
                    || !Double.isFinite(bestAsk) || bestAsk < 0) {
                throw new IllegalArgumentException("invalid order book prices");
            }
            if (bidDepth < 0 || askDepth < 0 || bestBidVolume < 0 || bestAskVolume < 0) {
                throw new IllegalArgumentException("order book depth must not be negative");
            }
            if (tickSizeAvailability == FactAvailability.AVAILABLE
                    ? !Double.isFinite(tickSize) || tickSize <= 0
                    : Double.compare(tickSize, 0.0) != 0) {
                throw new IllegalArgumentException("tick size does not match its availability");
            }
            levels = levels == null ? List.of() : List.copyOf(levels);
            if (levels.size() > 10) {
                throw new IllegalArgumentException("order book levels exceed five-level sides");
            }
            validateSide(bidAvailability, bestBid, bestBidVolume, bidDepth, levels, DepthSide.BID);
            validateSide(askAvailability, bestAsk, bestAskVolume, askDepth, levels, DepthSide.ASK);
            recentDepthSamples = recentDepthSamples == null ? List.of() : List.copyOf(recentDepthSamples);
            if (recentDepthSamples.size() > MAX_HISTORY) {
                throw new IllegalArgumentException("recentDepthSamples exceeds bounded history");
            }
        }

        private static long bestVolume(List<DepthLevel> levels, DepthSide side, double price) {
            if (levels == null || price <= 0) return 0;
            return levels.stream().filter(level -> level.side() == side
                    && Double.compare(level.price(), price) == 0)
                    .mapToLong(DepthLevel::volume).findFirst().orElse(0);
        }

        private static void validateSide(FactAvailability availability, double bestPrice,
                long bestVolume, long visibleDepth, List<DepthLevel> levels, DepthSide side) {
            List<DepthLevel> sideLevels = levels.stream()
                    .filter(level -> level.side() == side).toList();
            if (availability == FactAvailability.UNAVAILABLE) {
                if (bestPrice != 0 || bestVolume != 0 || visibleDepth != 0 || !sideLevels.isEmpty()) {
                    throw new IllegalArgumentException("unavailable order book side exposes partial values");
                }
                return;
            }
            long calculatedDepth = 0;
            for (DepthLevel level : sideLevels) {
                calculatedDepth = Math.addExact(calculatedDepth, level.volume());
            }
            if (calculatedDepth != visibleDepth
                    || (sideLevels.isEmpty()
                            ? bestPrice != 0 || bestVolume != 0
                            : Double.compare(bestPrice, sideLevels.get(0).price()) != 0
                                || bestVolume != sideLevels.get(0).volume())) {
                throw new IllegalArgumentException("available order book side does not match its levels");
            }
        }
    }

    public enum DepthSide {
        BID,
        ASK
    }

    public record DepthLevel(DepthSide side, double price, long volume) {
        public DepthLevel {
            side = Objects.requireNonNull(side, "side");
            if (!Double.isFinite(price) || price <= 0 || volume <= 0) {
                throw new IllegalArgumentException("invalid depth level");
            }
        }
    }

    public record DepthSample(
            long bidDepth,
            long askDepth,
            FactAvailability bidAvailability,
            FactAvailability askAvailability) {
        public DepthSample(long bidDepth, long askDepth) {
            this(bidDepth, askDepth, FactAvailability.AVAILABLE, FactAvailability.AVAILABLE);
        }

        public DepthSample {
            bidAvailability = Objects.requireNonNull(bidAvailability, "bidAvailability");
            askAvailability = Objects.requireNonNull(askAvailability, "askAvailability");
            if (bidDepth < 0 || askDepth < 0
                    || (bidAvailability == FactAvailability.UNAVAILABLE && bidDepth != 0)
                    || (askAvailability == FactAvailability.UNAVAILABLE && askDepth != 0)) {
                throw new IllegalArgumentException("depth sample must not be negative");
            }
        }

        public boolean bothSidesAvailable() {
            return bidAvailability == FactAvailability.AVAILABLE
                    && askAvailability == FactAvailability.AVAILABLE;
        }

        public double totalDepthAsDouble() {
            if (!bothSidesAvailable()) {
                throw new IllegalStateException("unavailable side has no total depth");
            }
            return (double) bidDepth + (double) askDepth;
        }
    }

    public record TradeFlowFacts(
            List<TradeFlowSample> committedSamples,
            FactAvailability availability,
            FactCoverage coverage) {
        public TradeFlowFacts(List<TradeFlowSample> committedSamples) {
            this(committedSamples, FactAvailability.AVAILABLE, FactCoverage.RECENT_BOUNDED_WINDOW_ONLY);
        }

        public TradeFlowFacts {
            committedSamples = committedSamples == null ? List.of() : List.copyOf(committedSamples);
            availability = Objects.requireNonNull(availability, "availability");
            coverage = Objects.requireNonNull(coverage, "coverage");
            if (committedSamples.size() > MAX_HISTORY) {
                throw new IllegalArgumentException("committedSamples exceeds bounded history");
            }
            if (availability == FactAvailability.AVAILABLE
                    ? coverage != FactCoverage.RECENT_BOUNDED_WINDOW_ONLY
                    : !committedSamples.isEmpty() || coverage != FactCoverage.UNAVAILABLE) {
                throw new IllegalArgumentException("trade sample coverage does not match availability");
            }
        }
    }

    public enum FactCoverage {
        RECENT_BOUNDED_WINDOW_ONLY,
        UNAVAILABLE
    }

    public record TradeFlowSample(boolean buyerInitiated, int volume) {
        public TradeFlowSample {
            if (volume <= 0) throw new IllegalArgumentException("trade flow volume must be positive");
        }
    }

    public record CandleFacts(
            int bucket,
            double open,
            double high,
            double low,
            double close,
            long volume,
            boolean closed) {
        public CandleFacts {
            if (bucket < 0 || volume < 0
                    || !Double.isFinite(open) || open <= 0
                    || !Double.isFinite(high) || high <= 0
                    || !Double.isFinite(low) || low <= 0
                    || !Double.isFinite(close) || close <= 0) {
                throw new IllegalArgumentException("invalid candle facts");
            }
            if (high < low) throw new IllegalArgumentException("candle high below low");
        }
    }

    public record PublicEventFacts(
            String activeId,
            String activeTitle,
            String activeDescription,
            List<String> recentHistory,
            FactAvailability availability,
            boolean hasActiveEvent,
            int activeTick,
            int activePhase) {
        public PublicEventFacts(String activeId, String activeTitle,
                String activeDescription, List<String> recentHistory) {
            this(activeId, activeTitle, activeDescription, recentHistory,
                    FactAvailability.AVAILABLE,
                    activeId != null && !activeId.isBlank(), 0, 0);
        }

        public PublicEventFacts {
            activeId = normalize(activeId);
            activeTitle = normalize(activeTitle);
            activeDescription = normalize(activeDescription);
            recentHistory = recentHistory == null ? List.of() : List.copyOf(recentHistory);
            availability = Objects.requireNonNull(availability, "availability");
            if (activeTick < 0 || activePhase < 0) {
                throw new IllegalArgumentException("invalid active event ordering");
            }
            if (recentHistory.size() > 12) {
                throw new IllegalArgumentException("recentHistory exceeds bounded public event history");
            }
            if (availability == FactAvailability.UNAVAILABLE
                    ? hasActiveEvent || !activeId.isEmpty() || !activeTitle.isEmpty()
                        || !activeDescription.isEmpty() || !recentHistory.isEmpty()
                        || activeTick != 0 || activePhase != 0
                    : hasActiveEvent
                        ? activeId.isEmpty() || activeTitle.isEmpty()
                        : !activeId.isEmpty() || !activeTitle.isEmpty()
                            || !activeDescription.isEmpty() || activeTick != 0 || activePhase != 0) {
                throw new IllegalArgumentException("public event facts do not match availability");
            }
        }

        public static PublicEventFacts unavailable() {
            return new PublicEventFacts("", "", "", List.of(),
                    FactAvailability.UNAVAILABLE, false, 0, 0);
        }

        private static String normalize(String value) {
            return value == null ? "" : value.strip();
        }
    }
}

