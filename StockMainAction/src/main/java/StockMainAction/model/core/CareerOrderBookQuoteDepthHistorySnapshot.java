package StockMainAction.model.core;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.util.qch1.Qch1AllocationBudget;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.RandomAccess;
import java.util.Set;

/** Detached post-install Career OrderBook quote/depth history. */
public final class CareerOrderBookQuoteDepthHistorySnapshot implements AutoCloseable {
    public static final int REVISION = 6;

    public enum Coverage { POST_INSTALL_PREFIX }
    public enum FailureState { COMPLETE }
    public enum OperationKind { BASELINE, ORDER_ACCEPTANCE, ORDER_CANCELLATION, TRADE_SETTLEMENT, MIXED }

    public record TopOrderDepth(double price, int remainingVolume) {
        public TopOrderDepth {
            if (!Double.isFinite(price) || price <= 0.0 || remainingVolume <= 0) {
                throw new IllegalArgumentException("Career top-order depth is invalid");
            }
        }
    }

    /** Ordered first-five order inputs used by the shared retail market frame. */
    public record RetailQuoteDepth(List<TopOrderDepth> bids, List<TopOrderDepth> asks) {
        public RetailQuoteDepth {
            bids = List.copyOf(Objects.requireNonNull(bids, "bids"));
            asks = List.copyOf(Objects.requireNonNull(asks, "asks"));
            if (bids.size() > 5 || asks.size() > 5) {
                throw new IllegalArgumentException("Career retail quote depth exceeds top five");
            }
        }

        public double bestBid() { return bids.isEmpty() ? 0.0 : bids.get(0).price(); }
        public double bestAsk() { return asks.isEmpty() ? 0.0 : asks.get(0).price(); }

        /** Retains the legacy stream's Java int overflow behavior. */
        public int bidVolume() {
            int total = 0;
            for (TopOrderDepth order : bids) total += order.remainingVolume();
            return total;
        }

        /** Retains the legacy stream's Java int overflow behavior. */
        public int askVolume() {
            int total = 0;
            for (TopOrderDepth order : asks) total += order.remainingVolume();
            return total;
        }
    }

    public record QuoteDepthRecord(long sequence, CareerPublicActivityLifecycleStamp lifecycleStamp,
            OperationKind operationKind, long firstActivitySequence, long lastActivitySequence,
            List<PublicMarketActivityEvent.Kind> activityKinds,
            double quotePrice, PublicMarketOrderBookFacts facts,
            RetailQuoteDepth retailQuoteDepth) {
        public QuoteDepthRecord {
            lifecycleStamp = Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
            operationKind = Objects.requireNonNull(operationKind, "operationKind");
            activityKinds = activityKinds == null ? List.of() : List.copyOf(activityKinds);
            facts = Objects.requireNonNull(facts, "facts");
            retailQuoteDepth = Objects.requireNonNull(retailQuoteDepth, "retailQuoteDepth");
            if (sequence < 0 || !Double.isFinite(quotePrice) || quotePrice <= 0
                    || firstActivitySequence < 0
                    || lastActivitySequence < firstActivitySequence
                    || (sequence == 0
                            ? operationKind != OperationKind.BASELINE || !activityKinds.isEmpty()
                            : operationKind == OperationKind.BASELINE || activityKinds.isEmpty()
                                    || lastActivitySequence - firstActivitySequence + 1
                                            != activityKinds.size())) {
                throw new IllegalArgumentException("Career quote/depth record identity is invalid");
            }
        }
    }

    /** Compact source-native link retained when a display row is summarized. */
    public record ActivityLink(long sourceSequence,
            CareerPublicActivityLifecycleStamp lifecycleStamp, OperationKind operationKind,
            long firstActivitySequence, long lastActivitySequence,
            List<PublicMarketActivityEvent.Kind> activityKinds) {
        public ActivityLink {
            Objects.requireNonNull(lifecycleStamp, "lifecycleStamp");
            Objects.requireNonNull(operationKind, "operationKind");
            activityKinds = List.copyOf(Objects.requireNonNull(activityKinds, "activityKinds"));
            if (sourceSequence < 0 || firstActivitySequence < 0
                    || lastActivitySequence < firstActivitySequence
                    || (sourceSequence == 0
                            ? operationKind != OperationKind.BASELINE || !activityKinds.isEmpty()
                                    || firstActivitySequence != lastActivitySequence
                            : operationKind == OperationKind.BASELINE || activityKinds.isEmpty()
                                    || lastActivitySequence - firstActivitySequence + 1
                                            != activityKinds.size())) {
                throw new IllegalArgumentException("Career quote/depth activity link is invalid");
            }
        }

        static ActivityLink from(QuoteDepthRecord record) {
            return new ActivityLink(record.sequence(), record.lifecycleStamp(),
                    record.operationKind(), record.firstActivitySequence(),
                    record.lastActivitySequence(), record.activityKinds());
        }
    }

    /** Display values shared by every source row in an exact-duplicate summary. */
    public record DisplayValue(double quotePrice, PublicMarketOrderBookFacts facts,
            RetailQuoteDepth retailQuoteDepth) {
        public DisplayValue {
            if (!Double.isFinite(quotePrice) || quotePrice <= 0.0) {
                throw new IllegalArgumentException("Career summary quote price is invalid");
            }
            Objects.requireNonNull(facts, "facts");
            Objects.requireNonNull(retailQuoteDepth, "retailQuoteDepth");
        }

        static DisplayValue from(QuoteDepthRecord record) {
            return new DisplayValue(record.quotePrice(), record.facts(), record.retailQuoteDepth());
        }
    }

    /** Non-overlapping run of old, unreferenced, exactly repeated display values. */
    public record SummarySegment(long firstSourceSequence, long lastSourceSequence,
            int tradingDay, long tickBucket, int firstSimulationTick, int lastSimulationTick,
            int count, OperationKind operationKind, DisplayValue display,
            List<ActivityLink> activityLinks) {
        public SummarySegment {
            Objects.requireNonNull(operationKind, "operationKind");
            Objects.requireNonNull(display, "display");
            activityLinks = Objects.requireNonNull(activityLinks, "activityLinks");
            boolean compactView = activityLinks instanceof ActivityLinkView;
            if (!compactView) activityLinks = List.copyOf(activityLinks);
            long sequenceCount = lastSourceSequence - firstSourceSequence + 1;
            if (firstSourceSequence <= 0 || lastSourceSequence < firstSourceSequence
                    || tradingDay <= 0 || tickBucket < 0 || firstSimulationTick < 0
                    || lastSimulationTick < firstSimulationTick || count < 2
                    || sequenceCount != count || activityLinks.size() != count
                    || (operationKind != OperationKind.ORDER_ACCEPTANCE
                            && operationKind != OperationKind.ORDER_CANCELLATION)) {
                throw new IllegalArgumentException("Career quote/depth summary range is invalid");
            }
            if (compactView) {
                ActivityLink first = activityLinks.get(0);
                ActivityLink last = activityLinks.get(activityLinks.size() - 1);
                if (first.sourceSequence() != firstSourceSequence
                        || last.sourceSequence() != lastSourceSequence
                        || first.operationKind() != operationKind
                        || last.operationKind() != operationKind
                        || first.lifecycleStamp().day() != tradingDay
                        || last.lifecycleStamp().day() != tradingDay
                        || first.lifecycleStamp().simulationTick() / 60L != tickBucket
                        || last.lifecycleStamp().simulationTick() / 60L != tickBucket) {
                    throw new IllegalArgumentException(
                            "Career compact quote/depth summary endpoints are inconsistent");
                }
            } else {
                long expectedSequence = firstSourceSequence;
                int previousTick = -1;
                for (ActivityLink link : activityLinks) {
                    Objects.requireNonNull(link, "activityLink");
                    int tick = link.lifecycleStamp().simulationTick();
                    if (link.sourceSequence() != expectedSequence
                            || link.operationKind() != operationKind
                            || link.lifecycleStamp().day() != tradingDay
                            || tick / 60L != tickBucket
                            || tick < previousTick) {
                        throw new IllegalArgumentException(
                                "Career quote/depth summary activity links are inconsistent");
                    }
                    previousTick = tick;
                    expectedSequence = Math.addExact(expectedSequence, 1L);
                }
            }
            if (activityLinks.get(0).lifecycleStamp().simulationTick() != firstSimulationTick
                    || activityLinks.get(activityLinks.size() - 1)
                            .lifecycleStamp().simulationTick() != lastSimulationTick) {
                throw new IllegalArgumentException("Career quote/depth summary tick bounds differ");
            }
        }

        /** Exact-duplicate eligibility makes first, last, minimum and maximum identical. */
        public DisplayValue firstDisplay() { return display; }
        public DisplayValue lastDisplay() { return display; }
        public DisplayValue minimumDisplay() { return display; }
        public DisplayValue maximumDisplay() { return display; }
    }

    static int operationCode(OperationKind value) {
        return switch (Objects.requireNonNull(value, "operationKind")) {
            case BASELINE -> 1;
            case ORDER_ACCEPTANCE -> 2;
            case ORDER_CANCELLATION -> 3;
            case TRADE_SETTLEMENT -> 4;
            case MIXED -> 5;
        };
    }

    static OperationKind operationFromCode(int code) {
        return switch (code) {
            case 1 -> OperationKind.BASELINE;
            case 2 -> OperationKind.ORDER_ACCEPTANCE;
            case 3 -> OperationKind.ORDER_CANCELLATION;
            case 4 -> OperationKind.TRADE_SETTLEMENT;
            case 5 -> OperationKind.MIXED;
            default -> throw new IllegalArgumentException(
                    "Career quote/depth operation code is unsupported");
        };
    }

    static int activityKindCode(PublicMarketActivityEvent.Kind value) {
        return switch (Objects.requireNonNull(value, "activityKind")) {
            case LIMIT_ORDER_ACCEPTED -> 1;
            case LIMIT_ORDER_CANCELLED -> 2;
            case TRADE_SETTLED -> 3;
        };
    }

    static PublicMarketActivityEvent.Kind activityKindFromCode(int code) {
        return switch (code) {
            case 1 -> PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED;
            case 2 -> PublicMarketActivityEvent.Kind.LIMIT_ORDER_CANCELLED;
            case 3 -> PublicMarketActivityEvent.Kind.TRADE_SETTLED;
            default -> throw new IllegalArgumentException(
                    "Career quote/depth activity code is unsupported");
        };
    }

    static int phaseCode(CareerTradingPhase value) {
        return switch (Objects.requireNonNull(value, "phase")) {
            case PRE_MARKET -> 1;
            case OPEN -> 2;
            case INTRADAY -> 3;
            case LATE -> 4;
            case CLOSE_PENDING -> 5;
            case AFTER_MARKET -> 6;
        };
    }

    static CareerTradingPhase phaseFromCode(int code) {
        return switch (code) {
            case 1 -> CareerTradingPhase.PRE_MARKET;
            case 2 -> CareerTradingPhase.OPEN;
            case 3 -> CareerTradingPhase.INTRADAY;
            case 4 -> CareerTradingPhase.LATE;
            case 5 -> CareerTradingPhase.CLOSE_PENDING;
            case 6 -> CareerTradingPhase.AFTER_MARKET;
            default -> throw new IllegalArgumentException(
                    "Career quote/depth phase code is unsupported");
        };
    }

    static int availabilityCode(StockMainAction.model.intelligence.FactAvailability value) {
        return switch (Objects.requireNonNull(value, "availability")) {
            case AVAILABLE -> 1;
            case UNAVAILABLE -> 2;
        };
    }

    static StockMainAction.model.intelligence.FactAvailability availabilityFromCode(int code) {
        return switch (code) {
            case 1 -> StockMainAction.model.intelligence.FactAvailability.AVAILABLE;
            case 2 -> StockMainAction.model.intelligence.FactAvailability.UNAVAILABLE;
            default -> throw new IllegalArgumentException(
                    "Career quote/depth availability code is unsupported");
        };
    }

    static int sideCode(OrderSide value) {
        return switch (Objects.requireNonNull(value, "side")) {
            case BUY -> 1;
            case SELL -> 2;
        };
    }

    static OrderSide sideFromCode(int code) {
        return switch (code) {
            case 1 -> OrderSide.BUY;
            case 2 -> OrderSide.SELL;
            default -> throw new IllegalArgumentException("Career quote/depth side code is unsupported");
        };
    }

    private final CareerId careerId;
    private final long generation;
    private final int installDay;
    private final CareerTradingPhase installPhase;
    private final int installTradingTicksCompleted;
    private final long installPhaseEpoch;
    private final int installSimulationTick;
    private final long baselineActivitySequence;
    private final int day;
    private final CareerTradingPhase phase;
    private final int tradingTicksCompleted;
    private final long phaseEpoch;
    private final int simulationTick;
    private final long activityHighWater;
    private final long ownerHighWater;
    private final int pendingCount;
    private final CompactRows compactRows;
    private final List<QuoteDepthRecord> records;
    private final List<SummarySegment> summaries;
    private final CareerOrderBookQueryHistorySnapshot queryHistory;
    private final boolean ownsQueryHistory;
    private volatile boolean closed;

    CareerOrderBookQuoteDepthHistorySnapshot(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, int installSimulationTick,
            long baselineActivitySequence, CareerTradingDaySnapshot dayState,
            int simulationTick, long activityHighWater, long ownerHighWater,
            int pendingCount, List<QuoteDepthRecord> records, List<SummarySegment> summaries,
            CareerOrderBookQueryHistorySnapshot queryHistory) {
        this(careerId, generation, installStamp, installSimulationTick,
                baselineActivitySequence, dayState, simulationTick, activityHighWater,
                ownerHighWater, pendingCount,
                CompactRows.fromLists(records, summaries, ownerHighWater,
                        CompactRows.countActivityKinds(records, summaries), null), queryHistory);
    }

    static CareerOrderBookQuoteDepthHistorySnapshot fromCompactPayload(CareerId careerId,
            long generation, CareerPublicActivityLifecycleStamp installStamp,
            int installSimulationTick, long baselineActivitySequence,
            CareerTradingDaySnapshot dayState, int simulationTick, long activityHighWater,
            long ownerHighWater, int pendingCount, CompactPayload compactPayload,
            CareerOrderBookQueryHistorySnapshot queryHistory) {
        return new CareerOrderBookQuoteDepthHistorySnapshot(careerId, generation, installStamp,
                installSimulationTick, baselineActivitySequence, dayState, simulationTick,
                activityHighWater, ownerHighWater, pendingCount,
                compactPayload.compactRows(), queryHistory);
    }

    static CareerOrderBookQuoteDepthHistorySnapshot fromOwnerRows(CareerId careerId,
            long generation, CareerPublicActivityLifecycleStamp installStamp,
            int installSimulationTick, long baselineActivitySequence,
            CareerTradingDaySnapshot dayState, int simulationTick, long activityHighWater,
            long ownerHighWater, int pendingCount, List<QuoteDepthRecord> records,
            List<SummarySegment> summaries, CareerOrderBookQueryHistorySnapshot queryHistory,
            Qch1AllocationBudget budget) {
        long expectedActivityCount;
        try {
            expectedActivityCount = Math.subtractExact(activityHighWater,
                    baselineActivitySequence);
        } catch (ArithmeticException overflow) {
            IllegalArgumentException failure = new IllegalArgumentException(
                    "Career quote/depth activity count is invalid", overflow);
            closeQueryHistoryOnFailure(queryHistory, failure);
            throw failure;
        }
        if (expectedActivityCount < 0 || expectedActivityCount > Integer.MAX_VALUE) {
            IllegalArgumentException failure = new IllegalArgumentException(
                    "Career quote/depth activity count is invalid");
            closeQueryHistoryOnFailure(queryHistory, failure);
            throw failure;
        }
        CompactRows compactRows = null;
        try {
            compactRows = CompactRows.fromLists(records, summaries, ownerHighWater,
                    expectedActivityCount, budget);
            CareerOrderBookQuoteDepthHistorySnapshot snapshot =
                    new CareerOrderBookQuoteDepthHistorySnapshot(careerId, generation,
                    installStamp, installSimulationTick, baselineActivitySequence, dayState,
                    simulationTick, activityHighWater, ownerHighWater, pendingCount,
                    compactRows, queryHistory);
            compactRows.releaseCaptureScratch();
            return snapshot;
        } catch (RuntimeException | Error failure) {
            if (compactRows != null) {
                try {
                    compactRows.close();
                } catch (RuntimeException | Error cleanupFailure) {
                    failure.addSuppressed(cleanupFailure);
                }
            }
            closeQueryHistoryOnFailure(queryHistory, failure);
            throw failure;
        }
    }

    private static void closeQueryHistoryOnFailure(
            CareerOrderBookQueryHistorySnapshot queryHistory, Throwable failure) {
        try {
            if (queryHistory != null) queryHistory.close();
        } catch (RuntimeException | Error cleanupFailure) {
            failure.addSuppressed(cleanupFailure);
        }
    }

    private CareerOrderBookQuoteDepthHistorySnapshot(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, int installSimulationTick,
            long baselineActivitySequence, CareerTradingDaySnapshot dayState,
            int simulationTick, long activityHighWater, long ownerHighWater,
            int pendingCount, CompactRows compactRows,
            CareerOrderBookQueryHistorySnapshot queryHistory) {
        this(careerId, generation, installStamp, installSimulationTick,
                baselineActivitySequence, dayState, simulationTick, activityHighWater,
                ownerHighWater, pendingCount, compactRows, queryHistory, true);
    }

    private CareerOrderBookQuoteDepthHistorySnapshot(CareerId careerId, long generation,
            CareerPublicActivityLifecycleStamp installStamp, int installSimulationTick,
            long baselineActivitySequence, CareerTradingDaySnapshot dayState,
            int simulationTick, long activityHighWater, long ownerHighWater,
            int pendingCount, CompactRows compactRows,
            CareerOrderBookQueryHistorySnapshot queryHistory, boolean ownsQueryHistory) {
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        Objects.requireNonNull(installStamp, "installStamp");
        Objects.requireNonNull(dayState, "dayState");
        this.compactRows = Objects.requireNonNull(compactRows, "compactRows");
        this.records = compactRows.rawRowsView();
        this.summaries = compactRows.summariesView();
        this.queryHistory = Objects.requireNonNull(queryHistory, "queryHistory");
        this.ownsQueryHistory = ownsQueryHistory;
        long representedCount = compactRows.rowCount();
        if (generation <= 0 || installSimulationTick < 0 || baselineActivitySequence < 0
                || installStamp.simulationTick() != installSimulationTick
                || simulationTick < installSimulationTick || activityHighWater < baselineActivitySequence
                || ownerHighWater < 0 || pendingCount != 0 || this.records.isEmpty()
                || representedCount > Integer.MAX_VALUE
                || representedCount != Math.addExact(ownerHighWater, 1L)) {
            throw new IllegalArgumentException("Career quote/depth history identity is invalid");
        }
        if (this.records.get(0).sequence() != 0
                || this.records.get(0).operationKind() != OperationKind.BASELINE
                || this.records.get(this.records.size() - 1).sequence() != ownerHighWater) {
            throw new IllegalArgumentException("Career quote/depth raw boundaries are invalid");
        }
        int rawIndex = 0;
        int summaryIndex = 0;
        long expectedOwnerSequence = 0;
        long expectedActivitySequence = baselineActivitySequence;
        long previousTick = installSimulationTick;
        long previousEpoch = installStamp.phaseEpoch();
        int previousDay = installStamp.day();
        while (rawIndex < this.records.size() || summaryIndex < this.summaries.size()) {
            QuoteDepthRecord record = rawIndex < this.records.size()
                    ? this.records.get(rawIndex) : null;
            SummarySegment summary = summaryIndex < this.summaries.size()
                    ? this.summaries.get(summaryIndex) : null;
            if (record != null && record.sequence() == expectedOwnerSequence) {
                if (record.lifecycleStamp().simulationTick() < previousTick
                        || record.lifecycleStamp().day() < previousDay
                        || record.lifecycleStamp().phaseEpoch() < previousEpoch) {
                    throw new IllegalArgumentException(
                            "Career quote/depth history prefix is inconsistent");
                }
                if (record.sequence() > 0) {
                    if (record.firstActivitySequence() != expectedActivitySequence + 1) {
                        throw new IllegalArgumentException(
                                "Career quote/depth activity link has a gap");
                    }
                    expectedActivitySequence = record.lastActivitySequence();
                } else if (record.firstActivitySequence() != baselineActivitySequence
                        || record.lastActivitySequence() != baselineActivitySequence) {
                    throw new IllegalArgumentException(
                            "Career quote/depth baseline is inconsistent");
                }
                previousTick = record.lifecycleStamp().simulationTick();
                previousEpoch = record.lifecycleStamp().phaseEpoch();
                previousDay = record.lifecycleStamp().day();
                expectedOwnerSequence = Math.addExact(expectedOwnerSequence, 1L);
                rawIndex++;
                continue;
            }
            if (summary != null && summary.firstSourceSequence() == expectedOwnerSequence) {
                if (summary.lastSourceSequence() > ownerHighWater) {
                    throw new IllegalArgumentException(
                            "Career quote/depth summary exceeds source high-water");
                }
                for (ActivityLink link : summary.activityLinks()) {
                    CareerPublicActivityLifecycleStamp linkStamp = link.lifecycleStamp();
                    if (linkStamp.simulationTick() < previousTick || linkStamp.day() < previousDay
                            || linkStamp.phaseEpoch() < previousEpoch
                            || link.firstActivitySequence() != expectedActivitySequence + 1) {
                        throw new IllegalArgumentException(
                                "Career quote/depth summary link prefix is inconsistent");
                    }
                    expectedActivitySequence = link.lastActivitySequence();
                    previousTick = linkStamp.simulationTick();
                    previousEpoch = linkStamp.phaseEpoch();
                    previousDay = linkStamp.day();
                    expectedOwnerSequence = Math.addExact(expectedOwnerSequence, 1L);
                }
                summaryIndex++;
                continue;
            }
            throw new IllegalArgumentException(
                    "Career quote/depth source coverage has a gap or overlap");
        }
        if (expectedActivitySequence != activityHighWater
                || expectedOwnerSequence != Math.addExact(ownerHighWater, 1L)
                || !this.queryHistory.careerId().equals(careerId)
                || this.queryHistory.generation() != generation
                || this.queryHistory.day() != dayState.day()
                || this.queryHistory.phase() != dayState.phase()
                || this.queryHistory.tradingTicksCompleted() != dayState.tradingTicksCompleted()
                || this.queryHistory.phaseEpoch() != dayState.phaseEpoch()
                || this.queryHistory.simulationTick() != simulationTick
                || this.queryHistory.quoteDepthSourceHighWater() != ownerHighWater) {
            throw new IllegalArgumentException("Career quote/depth high-water is inconsistent");
        }
        if (!this.queryHistory.allQueryQuoteDepthSequencesMatch(
                sequence -> rawRecord(sequence) != null)) {
            throw new IllegalArgumentException(
                    "Career OrderBook query references a summarized quote/depth row");
        }
        this.generation = generation;
        this.installDay = installStamp.day();
        this.installPhase = installStamp.phase();
        this.installTradingTicksCompleted = installStamp.tradingTicksCompleted();
        this.installPhaseEpoch = installStamp.phaseEpoch();
        this.installSimulationTick = installSimulationTick;
        this.baselineActivitySequence = baselineActivitySequence;
        this.day = dayState.day();
        this.phase = dayState.phase();
        this.tradingTicksCompleted = dayState.tradingTicksCompleted();
        this.phaseEpoch = dayState.phaseEpoch();
        this.simulationTick = simulationTick;
        this.activityHighWater = activityHighWater;
        this.ownerHighWater = ownerHighWater;
        this.pendingCount = pendingCount;
    }

    public CareerId careerId() { return careerId; }
    public String producerKind() { return "CAREER_PUBLIC_MARKET_QUOTE_DEPTH"; }
    public String producerInstance() { return "ORDER_BOOK:PRIMARY"; }
    public int revision() { return REVISION; }
    public Coverage coverage() { return Coverage.POST_INSTALL_PREFIX; }
    public FailureState failureState() { return FailureState.COMPLETE; }
    public long generation() { return generation; }
    public int installDay() { return installDay; }
    public CareerTradingPhase installPhase() { return installPhase; }
    public int installTradingTicksCompleted() { return installTradingTicksCompleted; }
    public long installPhaseEpoch() { return installPhaseEpoch; }
    public int installSimulationTick() { return installSimulationTick; }
    public long baselineActivitySequence() { return baselineActivitySequence; }
    public int day() { return day; }
    public CareerTradingPhase phase() { return phase; }
    public int tradingTicksCompleted() { return tradingTicksCompleted; }
    public long phaseEpoch() { return phaseEpoch; }
    public int simulationTick() { return simulationTick; }
    public long activityHighWater() { return activityHighWater; }
    public long ownerHighWater() { return ownerHighWater; }
    public int pendingCount() { return pendingCount; }
    public List<QuoteDepthRecord> records() { ensureOpen(); return records; }
    public List<SummarySegment> summaries() { ensureOpen(); return summaries; }
    public CareerOrderBookQueryHistorySnapshot queryHistory() { ensureOpen(); return queryHistory; }

    @Override
    public synchronized void close() {
        if (closed) return;
        closed = true;
        try {
            compactRows.close();
        } finally {
            if (ownsQueryHistory) queryHistory.close();
        }
    }

    private void ensureOpen() {
        if (closed) throw new IllegalStateException("Career quote/depth snapshot is closed");
    }

    int compactRowCount() { ensureOpen(); return compactRows.rowCount(); }
    int compactRawCount() { ensureOpen(); return compactRows.rawCount(); }
    int compactSummaryCount() { ensureOpen(); return compactRows.summaryCount(); }
    int compactStampCount() { ensureOpen(); return compactRows.stampCount(); }
    int compactDisplayCount() { ensureOpen(); return compactRows.displayCount(); }
    int compactActivityKindCount() { ensureOpen(); return compactRows.activityKindCount(); }
    long compactSequenceAt(int sequence) { ensureOpen(); return compactRows.sequenceAt(sequence); }
    CareerPublicActivityLifecycleStamp compactStampAt(int index) {
        ensureOpen();
        return compactRows.stampAt(index);
    }
    DisplayValue compactDisplayAt(int index) { ensureOpen(); return compactRows.displayAt(index); }
    long compactRawSequenceAt(int index) { ensureOpen(); return compactRows.rawSequenceAt(index); }
    CompactDisplayTable compactDisplayTable() { ensureOpen(); return compactRows.displayTable(); }
    long compactValidationScratchBytes() { ensureOpen(); return compactRows.validationScratchBytes(); }
    long compactLogicalDecodedBytes() { ensureOpen(); return compactRows.logicalDecodedBytes(); }
    int compactSummaryFirstSequenceAt(int index) {
        ensureOpen();
        return compactRows.summaryFirstSequenceAt(index);
    }
    int compactSummaryLastSequenceAt(int index) {
        ensureOpen();
        return compactRows.summaryLastSequenceAt(index);
    }
    int compactStampIndexAt(int sequence) { ensureOpen(); return compactRows.stampIndexAt(sequence); }
    int compactDisplayIndexAt(int sequence) { ensureOpen(); return compactRows.displayIndexAt(sequence); }
    int compactOperationCodeAt(int sequence) {
        ensureOpen();
        return compactRows.operationCodeAt(sequence);
    }
    long compactFirstActivityAt(int sequence) {
        ensureOpen();
        return compactRows.firstActivityAt(sequence);
    }
    long compactLastActivityAt(int sequence) {
        ensureOpen();
        return compactRows.lastActivityAt(sequence);
    }
    int compactActivityOffsetAt(int index) { ensureOpen(); return compactRows.activityOffsetAt(index); }
    int compactActivityKindCodeAt(int index) {
        ensureOpen();
        return compactRows.activityKindCodeAt(index);
    }
    int compactSummaryIndexAt(int sequence) {
        ensureOpen();
        return compactRows.summaryIndexAt(sequence);
    }
    public boolean compactStorageValid() { ensureOpen(); return compactRows.hasValidShape(); }
    boolean compactRowsEqual(CareerOrderBookQuoteDepthHistorySnapshot other) {
        ensureOpen();
        if (other != null) other.ensureOpen();
        return other != null && compactRows.sameValues(other.compactRows);
    }

    public QuoteDepthRecord rawRecord(long sourceSequence) {
        ensureOpen();
        return compactRows.rawRecord(sourceSequence);
    }

    public SummarySegment summaryContaining(long sourceSequence) {
        ensureOpen();
        return compactRows.summaryContaining(sourceSequence);
    }

    public ActivityLink activityLink(long sourceSequence) {
        ensureOpen();
        return compactRows.activityLink(sourceSequence);
    }

    public DisplayValue displayAt(long sourceSequence) {
        ensureOpen();
        return compactRows.displayAt(sourceSequence);
    }

    public List<ActivityLink> activityLinks() {
        ensureOpen();
        return compactRows.activityLinksView();
    }

    public CareerOrderBookQuoteDepthHistorySnapshot summarizeEligible(Set<Long> referencedSequences) {
        ensureOpen();
        Objects.requireNonNull(referencedSequences, "referencedSequences");
        return summarizeEligibleInternal(referencedSequences, queryHistory.lifecycleBudget());
    }

    /** Builds the reference set only after its temporary storage has been reserved. */
    public CareerOrderBookQuoteDepthHistorySnapshot summarizeEligible(
            java.util.function.Supplier<Set<Long>> referencedSequences) {
        ensureOpen();
        Objects.requireNonNull(referencedSequences, "referencedSequences");
        if (day < 31 || records.size() < 3) return this;
        Qch1AllocationBudget budget = queryHistory.lifecycleBudget();
        Qch1AllocationBudget.Lease referenceSetLease = budget == null ? null
                : budget.reserve(summarizeReferenceSetBytes(ownerHighWater));
        CareerOrderBookQuoteDepthHistorySnapshot result = null;
        Throwable failure = null;
        try {
            Set<Long> references = referencedSequences.get();
            result = references == null ? this
                    : summarizeEligibleInternal(references, budget);
        } catch (RuntimeException | Error caught) {
            failure = caught;
            throw caught;
        } finally {
            try {
                closeLeasePreservingFailure(referenceSetLease, failure);
            } catch (RuntimeException | Error cleanupFailure) {
                if (result != null && result != this) {
                    try {
                        result.close();
                    } catch (RuntimeException | Error rollbackFailure) {
                        cleanupFailure.addSuppressed(rollbackFailure);
                    }
                }
                throw cleanupFailure;
            }
        }
        return result;
    }

    private CareerOrderBookQuoteDepthHistorySnapshot summarizeEligibleInternal(
            Set<Long> references, Qch1AllocationBudget budget) {
        if (day < 31 || records.size() < 3) return this;
        int rowCount = Math.toIntExact(Math.addExact(ownerHighWater, 1L));
        long activityCountLong = Math.subtractExact(activityHighWater,
                baselineActivitySequence);
        int activityCount = Math.toIntExact(activityCountLong);
        Qch1AllocationBudget.Lease workLease = budget == null ? null
                : budget.reserve(summarizeWorkBytes(rowCount, activityCount));
        CareerOrderBookQuoteDepthHistorySnapshot result = this;
        CompactRows candidateRows = null;
        Throwable failure = null;
        try {
            if (references.size() > rowCount) {
                throw new IllegalArgumentException(
                        "Career quote/depth reference set exceeds owner coverage");
            }
            Set<Long> safeReferences = Set.copyOf(references);
            List<QuoteDepthRecord> raw = new java.util.ArrayList<>(records.size());
            List<SummarySegment> compacted = new java.util.ArrayList<>(summaries);
            int index = 0;
            while (index < records.size()) {
                QuoteDepthRecord first = records.get(index);
                int end = index + 1;
                if (eligibleForSummary(first, safeReferences)) {
                    while (end < records.size()) {
                        QuoteDepthRecord previous = records.get(end - 1);
                        QuoteDepthRecord candidate = records.get(end);
                        if (candidate.sequence() != previous.sequence() + 1
                                || !eligibleForSummary(candidate, safeReferences)
                                || candidate.lifecycleStamp().day()
                                        != first.lifecycleStamp().day()
                                || candidate.lifecycleStamp().simulationTick() / 60L
                                        != first.lifecycleStamp().simulationTick() / 60L
                                || candidate.operationKind() != first.operationKind()
                                || !sameDisplay(first, candidate)) {
                            break;
                        }
                        end++;
                    }
                }
                if (end - index >= 2) {
                    List<ActivityLink> links = new java.util.ArrayList<>(end - index);
                    for (int linkIndex = index; linkIndex < end; linkIndex++) {
                        links.add(ActivityLink.from(records.get(linkIndex)));
                    }
                    QuoteDepthRecord last = records.get(end - 1);
                    compacted.add(new SummarySegment(first.sequence(), last.sequence(),
                            first.lifecycleStamp().day(),
                            first.lifecycleStamp().simulationTick() / 60L,
                            first.lifecycleStamp().simulationTick(),
                            last.lifecycleStamp().simulationTick(), end - index,
                            first.operationKind(), DisplayValue.from(first), links));
                    index = end;
                } else {
                    raw.add(first);
                    index++;
                }
            }
            if (compacted.size() == summaries.size()) return this;
            compacted.sort(java.util.Comparator.comparingLong(
                    SummarySegment::firstSourceSequence));
            candidateRows = CompactRows.fromLists(raw, compacted, ownerHighWater,
                    activityCount, budget);
            result = new CareerOrderBookQuoteDepthHistorySnapshot(careerId, generation,
                    new CareerPublicActivityLifecycleStamp(installDay, installPhase,
                            installTradingTicksCompleted, installPhaseEpoch,
                            installSimulationTick),
                    installSimulationTick, baselineActivitySequence,
                    new CareerTradingDaySnapshot(day, phase, tradingTicksCompleted,
                            phaseEpoch, false, ""), simulationTick, activityHighWater,
                    ownerHighWater, pendingCount, candidateRows, queryHistory, false);
            candidateRows.releaseCaptureScratch();
            candidateRows = null;
        } catch (RuntimeException | Error caught) {
            failure = caught;
            if (candidateRows != null) {
                try {
                    candidateRows.close();
                } catch (RuntimeException | Error cleanupFailure) {
                    caught.addSuppressed(cleanupFailure);
                }
            }
            throw caught;
        } finally {
            try {
                closeLeasePreservingFailure(workLease, failure);
            } catch (RuntimeException | Error cleanupFailure) {
                if (result != this) {
                    try {
                        result.close();
                    } catch (RuntimeException | Error rollbackFailure) {
                        cleanupFailure.addSuppressed(rollbackFailure);
                    }
                }
                throw cleanupFailure;
            }
        }
        return result;
    }

    private static long summarizeReferenceSetBytes(long highWater) {
        long rows = Math.addExact(highWater, 1L);
        return Math.addExact(4_096L, Math.multiplyExact(rows, 96L));
    }

    private static long summarizeWorkBytes(int rowCount, int activityCount) {
        long rowScratch = Math.multiplyExact(rowCount, 1_024L);
        long activityScratch = Math.multiplyExact(activityCount, 32L);
        return Math.addExact(32_768L, Math.addExact(rowScratch, activityScratch));
    }

    private static void closeLeasePreservingFailure(Qch1AllocationBudget.Lease lease,
            Throwable failure) {
        if (lease == null) return;
        try {
            lease.close();
        } catch (RuntimeException | Error cleanupFailure) {
            if (failure != null) failure.addSuppressed(cleanupFailure);
            else throw cleanupFailure;
        }
    }

    static record CompactSummaryMeta(long firstSequence, long lastSequence, int tradingDay,
            long tickBucket, int firstTick, int lastTick, int count,
            OperationKind operationKind, int displayIndex) { }

    /** Primitive display columns and separately interned fact and retail vectors. */
    static final class CompactDisplayTable {
        long[] quotePriceBits;
        byte[] tickAvailability;
        long[] tickValueBits;
        byte[] bidSides;
        byte[] bidAvailability;
        long[] bidVisibleDepth;
        int[] bidFactVectorIndexes;
        int[] bidRetailVectorIndexes;
        byte[] askSides;
        byte[] askAvailability;
        long[] askVisibleDepth;
        int[] askFactVectorIndexes;
        int[] askRetailVectorIndexes;
        FactVector[] factVectors;
        RetailVector[] retailVectors;
        private volatile boolean closed;

        CompactDisplayTable(long[] quotePriceBits, byte[] tickAvailability,
                long[] tickValueBits, byte[] bidSides, byte[] bidAvailability,
                long[] bidVisibleDepth, int[] bidFactVectorIndexes,
                int[] bidRetailVectorIndexes, byte[] askSides, byte[] askAvailability,
                long[] askVisibleDepth, int[] askFactVectorIndexes,
                int[] askRetailVectorIndexes, FactVector[] factVectors,
                RetailVector[] retailVectors) {
            this.quotePriceBits = quotePriceBits;
            this.tickAvailability = tickAvailability;
            this.tickValueBits = tickValueBits;
            this.bidSides = bidSides;
            this.bidAvailability = bidAvailability;
            this.bidVisibleDepth = bidVisibleDepth;
            this.bidFactVectorIndexes = bidFactVectorIndexes;
            this.bidRetailVectorIndexes = bidRetailVectorIndexes;
            this.askSides = askSides;
            this.askAvailability = askAvailability;
            this.askVisibleDepth = askVisibleDepth;
            this.askFactVectorIndexes = askFactVectorIndexes;
            this.askRetailVectorIndexes = askRetailVectorIndexes;
            this.factVectors = factVectors;
            this.retailVectors = retailVectors;
        }

        static CompactDisplayTable fromValues(List<DisplayValue> values) {
            int count = values.size();
            long[] quoteBits = new long[count];
            byte[] tickAvailability = new byte[count];
            long[] tickBits = new long[count];
            byte[] bidSides = new byte[count];
            byte[] bidAvailability = new byte[count];
            long[] bidDepth = new long[count];
            int[] bidFacts = new int[count];
            int[] bidRetail = new int[count];
            byte[] askSides = new byte[count];
            byte[] askAvailability = new byte[count];
            long[] askDepth = new long[count];
            int[] askFacts = new int[count];
            int[] askRetail = new int[count];
            ArrayList<FactVector> factValues = new ArrayList<>();
            ArrayList<RetailVector> retailValues = new ArrayList<>();
            Map<FactVector, Integer> factLookup = new HashMap<>();
            Map<RetailVector, Integer> retailLookup = new HashMap<>();
            for (int index = 0; index < count; index++) {
                DisplayValue value = Objects.requireNonNull(values.get(index), "display");
                PublicMarketOrderBookFacts facts = value.facts();
                quoteBits[index] = Double.doubleToRawLongBits(value.quotePrice());
                tickAvailability[index] = (byte) availabilityCode(facts.tickSize().availability());
                tickBits[index] = Double.doubleToRawLongBits(facts.tickSize().value());
                var bids = facts.bids();
                bidSides[index] = (byte) sideCode(bids.side());
                bidAvailability[index] = (byte) availabilityCode(bids.availability());
                bidDepth[index] = bids.visibleDepth();
                bidFacts[index] = internFactVector(bids.levels(), factValues, factLookup);
                bidRetail[index] = internRetailVector(
                        value.retailQuoteDepth().bids(), retailValues, retailLookup);
                var asks = facts.asks();
                askSides[index] = (byte) sideCode(asks.side());
                askAvailability[index] = (byte) availabilityCode(asks.availability());
                askDepth[index] = asks.visibleDepth();
                askFacts[index] = internFactVector(asks.levels(), factValues, factLookup);
                askRetail[index] = internRetailVector(
                        value.retailQuoteDepth().asks(), retailValues, retailLookup);
            }
            return new CompactDisplayTable(quoteBits, tickAvailability, tickBits,
                    bidSides, bidAvailability, bidDepth, bidFacts, bidRetail,
                    askSides, askAvailability, askDepth, askFacts, askRetail,
                    factValues.toArray(FactVector[]::new),
                    retailValues.toArray(RetailVector[]::new));
        }

        private static int internFactVector(List<PublicMarketOrderBookFacts.Level> levels,
                ArrayList<FactVector> values, Map<FactVector, Integer> lookup) {
            FactVector candidate = FactVector.fromLevels(levels);
            Integer existing = lookup.get(candidate);
            if (existing != null) return existing;
            int index = values.size();
            values.add(candidate);
            lookup.put(candidate, index);
            return index;
        }

        private static int internRetailVector(List<TopOrderDepth> levels,
                ArrayList<RetailVector> values, Map<RetailVector, Integer> lookup) {
            RetailVector candidate = RetailVector.fromLevels(levels);
            Integer existing = lookup.get(candidate);
            if (existing != null) return existing;
            int index = values.size();
            values.add(candidate);
            lookup.put(candidate, index);
            return index;
        }

        int size() { ensureOpen(); return quotePriceBits.length; }

        DisplayValue valueAt(int index) {
            ensureOpen();
            Objects.checkIndex(index, size());
            var tick = new PublicMarketOrderBookFacts.TickSizeFacts(
                    availabilityFromCode(Byte.toUnsignedInt(tickAvailability[index])),
                    Double.longBitsToDouble(tickValueBits[index]));
            var facts = new PublicMarketOrderBookFacts(tick,
                    sideFacts(index, true), sideFacts(index, false));
            return new DisplayValue(Double.longBitsToDouble(quotePriceBits[index]), facts,
                    new RetailQuoteDepth(retailLevels(bidRetailVectorIndexes[index]),
                            retailLevels(askRetailVectorIndexes[index])));
        }

        private PublicMarketOrderBookFacts.SideFacts sideFacts(int index, boolean bid) {
            int vector = bid ? bidFactVectorIndexes[index] : askFactVectorIndexes[index];
            FactVector levels = factVectors[vector];
            ArrayList<PublicMarketOrderBookFacts.Level> values = new ArrayList<>(levels.size());
            for (int level = 0; level < levels.size(); level++) {
                values.add(new PublicMarketOrderBookFacts.Level(
                        Double.longBitsToDouble(levels.priceBits[level]),
                        levels.remainingVolumes[level], levels.orderCounts[level]));
            }
            return new PublicMarketOrderBookFacts.SideFacts(
                    sideFromCode(Byte.toUnsignedInt(bid ? bidSides[index] : askSides[index])),
                    availabilityFromCode(Byte.toUnsignedInt(
                            bid ? bidAvailability[index] : askAvailability[index])),
                    values, bid ? bidVisibleDepth[index] : askVisibleDepth[index]);
        }

        private List<TopOrderDepth> retailLevels(int vectorIndex) {
            RetailVector vector = retailVectors[vectorIndex];
            ArrayList<TopOrderDepth> values = new ArrayList<>(vector.size());
            for (int level = 0; level < vector.size(); level++) {
                values.add(new TopOrderDepth(Double.longBitsToDouble(vector.priceBits[level]),
                        vector.remainingVolumes[level]));
            }
            return List.copyOf(values);
        }

        void validate() {
            ensureOpen();
            int count = size();
            if (count == 0 || tickAvailability.length != count || tickValueBits.length != count
                    || bidSides.length != count || bidAvailability.length != count
                    || bidVisibleDepth.length != count || bidFactVectorIndexes.length != count
                    || bidRetailVectorIndexes.length != count || askSides.length != count
                    || askAvailability.length != count || askVisibleDepth.length != count
                    || askFactVectorIndexes.length != count || askRetailVectorIndexes.length != count
                    || factVectors.length == 0 || retailVectors.length == 0) {
                throw new IllegalArgumentException("Career compact display columns are invalid");
            }
            validateVectors();
            java.util.HashSet<DisplayKey> displayKeys = new java.util.HashSet<>();
            boolean[] seenFacts = new boolean[factVectors.length];
            boolean[] seenRetail = new boolean[retailVectors.length];
            int nextFact = 0;
            int nextRetail = 0;
            for (int index = 0; index < count; index++) {
                if (!Double.isFinite(Double.longBitsToDouble(quotePriceBits[index]))
                        || Double.longBitsToDouble(quotePriceBits[index]) <= 0.0) {
                    throw new IllegalArgumentException("Career compact quote price is invalid");
                }
                int tickAvail = Byte.toUnsignedInt(tickAvailability[index]);
                FactAvailability availability = availabilityFromCode(tickAvail);
                double tickValue = Double.longBitsToDouble(tickValueBits[index]);
                if (availability == FactAvailability.AVAILABLE
                        ? !Double.isFinite(tickValue) || tickValue <= 0.0
                        : tickValueBits[index] != Double.doubleToRawLongBits(0.0)) {
                    throw new IllegalArgumentException("Career compact tick-size facts are invalid");
                }
                validateFactSide(index, true);
                validateFactSide(index, false);
                validateRetailVector(bidRetailVectorIndexes[index]);
                validateRetailVector(askRetailVectorIndexes[index]);
                DisplayKey key = new DisplayKey(quotePriceBits[index], tickAvailability[index],
                        tickValueBits[index], bidSides[index], bidAvailability[index],
                        bidVisibleDepth[index], bidFactVectorIndexes[index],
                        bidRetailVectorIndexes[index], askSides[index], askAvailability[index],
                        askVisibleDepth[index], askFactVectorIndexes[index],
                        askRetailVectorIndexes[index]);
                if (!displayKeys.add(key)) {
                    throw new IllegalArgumentException("Career compact display table is not canonical");
                }
                nextFact = markFirstUse(bidFactVectorIndexes[index], seenFacts, nextFact);
                nextFact = markFirstUse(askFactVectorIndexes[index], seenFacts, nextFact);
                nextRetail = markFirstUse(bidRetailVectorIndexes[index], seenRetail, nextRetail);
                nextRetail = markFirstUse(askRetailVectorIndexes[index], seenRetail, nextRetail);
            }
            if (nextFact != factVectors.length || nextRetail != retailVectors.length) {
                throw new IllegalArgumentException("Career compact vector table has unused values");
            }
        }

        private void validateVectors() {
            java.util.HashSet<FactVector> uniqueFacts = new java.util.HashSet<>();
            for (FactVector vector : factVectors) {
                if (vector == null || vector.size() > 5 || !uniqueFacts.add(vector)) {
                    throw new IllegalArgumentException("Career compact fact vectors are not canonical");
                }
            }
            java.util.HashSet<RetailVector> uniqueRetail = new java.util.HashSet<>();
            for (RetailVector vector : retailVectors) {
                if (vector == null || vector.size() > 5 || !uniqueRetail.add(vector)) {
                    throw new IllegalArgumentException("Career compact retail vectors are not canonical");
                }
            }
        }

        private void validateFactSide(int index, boolean bid) {
            int vectorIndex = bid ? bidFactVectorIndexes[index] : askFactVectorIndexes[index];
            if (vectorIndex < 0 || vectorIndex >= factVectors.length) {
                throw new IllegalArgumentException("Career compact fact vector index is invalid");
            }
            FactVector vector = factVectors[vectorIndex];
            FactAvailability availability = availabilityFromCode(Byte.toUnsignedInt(
                    bid ? bidAvailability[index] : askAvailability[index]));
            long visibleDepth = bid ? bidVisibleDepth[index] : askVisibleDepth[index];
            if (visibleDepth < 0 || (availability == FactAvailability.UNAVAILABLE
                    && (vector.size() != 0 || visibleDepth != 0))) {
                throw new IllegalArgumentException("Career compact fact side is invalid");
            }
            long total = 0;
            for (int level = 0; level < vector.size(); level++) {
                double price = Double.longBitsToDouble(vector.priceBits[level]);
                if (!Double.isFinite(price) || price <= 0.0 || vector.remainingVolumes[level] <= 0
                        || vector.orderCounts[level] <= 0) {
                    throw new IllegalArgumentException("Career compact fact level is invalid");
                }
                total = Math.addExact(total, vector.remainingVolumes[level]);
                if (level > 0) {
                    double previous = Double.longBitsToDouble(vector.priceBits[level - 1]);
                    boolean buy = sideFromCode(Byte.toUnsignedInt(
                            bid ? bidSides[index] : askSides[index])) == OrderSide.BUY;
                    if (buy ? previous <= price : previous >= price) {
                        throw new IllegalArgumentException("Career compact fact levels are unordered");
                    }
                }
            }
            if (availability == FactAvailability.AVAILABLE && total != visibleDepth) {
                throw new IllegalArgumentException("Career compact fact depth does not match levels");
            }
        }

        private void validateRetailVector(int vectorIndex) {
            if (vectorIndex < 0 || vectorIndex >= retailVectors.length) {
                throw new IllegalArgumentException("Career compact retail vector index is invalid");
            }
            RetailVector vector = retailVectors[vectorIndex];
            for (int level = 0; level < vector.size(); level++) {
                if (!Double.isFinite(Double.longBitsToDouble(vector.priceBits[level]))
                        || Double.longBitsToDouble(vector.priceBits[level]) <= 0.0
                        || vector.remainingVolumes[level] <= 0) {
                    throw new IllegalArgumentException("Career compact retail level is invalid");
                }
            }
        }

        private static int markFirstUse(int index, boolean[] seen, int expected) {
            if (index < 0 || index >= seen.length) {
                throw new IllegalArgumentException("Career compact vector index is invalid");
            }
            if (!seen[index]) {
                if (index != expected) {
                    throw new IllegalArgumentException("Career compact vector first-use order is invalid");
                }
                seen[index] = true;
                return expected + 1;
            }
            return expected;
        }

        boolean sameValues(CompactDisplayTable other) {
            ensureOpen();
            if (other != null) other.ensureOpen();
            return other != null && Arrays.equals(quotePriceBits, other.quotePriceBits)
                    && Arrays.equals(tickAvailability, other.tickAvailability)
                    && Arrays.equals(tickValueBits, other.tickValueBits)
                    && Arrays.equals(bidSides, other.bidSides)
                    && Arrays.equals(bidAvailability, other.bidAvailability)
                    && Arrays.equals(bidVisibleDepth, other.bidVisibleDepth)
                    && Arrays.equals(bidFactVectorIndexes, other.bidFactVectorIndexes)
                    && Arrays.equals(bidRetailVectorIndexes, other.bidRetailVectorIndexes)
                    && Arrays.equals(askSides, other.askSides)
                    && Arrays.equals(askAvailability, other.askAvailability)
                    && Arrays.equals(askVisibleDepth, other.askVisibleDepth)
                    && Arrays.equals(askFactVectorIndexes, other.askFactVectorIndexes)
                    && Arrays.equals(askRetailVectorIndexes, other.askRetailVectorIndexes)
                    && Arrays.equals(factVectors, other.factVectors)
                    && Arrays.equals(retailVectors, other.retailVectors);
        }

        long logicalDecodedBytes() {
            ensureOpen();
            long total = displayColumnsBytes(size());
            total = Math.addExact(total, factVectorTableBytes(factVectors.length));
            total = Math.addExact(total, retailVectorTableBytes(retailVectors.length));
            for (FactVector vector : factVectors) {
                total = Math.addExact(total, factVectorBytes(vector.size()));
            }
            for (RetailVector vector : retailVectors) {
                total = Math.addExact(total, retailVectorBytes(vector.size()));
            }
            return total;
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("Career compact display table is closed");
        }

        void close() {
            if (closed) return;
            closed = true;
            for (FactVector vector : factVectors) vector.close();
            for (RetailVector vector : retailVectors) vector.close();
            quotePriceBits = null;
            tickAvailability = null;
            tickValueBits = null;
            bidSides = null;
            bidAvailability = null;
            bidVisibleDepth = null;
            bidFactVectorIndexes = null;
            bidRetailVectorIndexes = null;
            askSides = null;
            askAvailability = null;
            askVisibleDepth = null;
            askFactVectorIndexes = null;
            askRetailVectorIndexes = null;
            factVectors = null;
            retailVectors = null;
        }

        static long primitiveArrayBytes(int width, long count) {
            long bytes = Math.addExact(32L, Math.multiplyExact(width, count));
            return Math.addExact(bytes, 7L) & ~7L;
        }

        static long displayColumnsBytes(int count) {
            long total = 32L;
            int[] widths = {8, 1, 8, 1, 1, 8, 4, 4, 1, 1, 8, 4, 4};
            for (int width : widths) {
                total = Math.addExact(total, primitiveArrayBytes(width, count));
            }
            return total;
        }

        static long factVectorTableBytes(int count) {
            return Math.addExact(32L, primitiveArrayBytes(Long.BYTES, count));
        }

        static long factVectorBytes(int levelCount) {
            return Math.addExact(32L, Math.addExact(
                    Math.multiplyExact(2L, primitiveArrayBytes(Long.BYTES, levelCount)),
                    primitiveArrayBytes(Integer.BYTES, levelCount)));
        }

        static long retailVectorTableBytes(int count) {
            return Math.addExact(32L, primitiveArrayBytes(Long.BYTES, count));
        }

        static long retailVectorBytes(int levelCount) {
            return Math.addExact(32L, Math.addExact(
                    primitiveArrayBytes(Long.BYTES, levelCount),
                    primitiveArrayBytes(Integer.BYTES, levelCount)));
        }

        private record DisplayKey(long quoteBits, byte tickAvailability, long tickBits,
                byte bidSide, byte bidAvailability, long bidDepth, int bidFact, int bidRetail,
                byte askSide, byte askAvailability, long askDepth, int askFact, int askRetail) { }
    }

    static final class FactVector {
        long[] priceBits;
        long[] remainingVolumes;
        int[] orderCounts;
        private boolean closed;

        FactVector(long[] priceBits, long[] remainingVolumes, int[] orderCounts) {
            this.priceBits = priceBits;
            this.remainingVolumes = remainingVolumes;
            this.orderCounts = orderCounts;
        }

        static FactVector fromLevels(List<PublicMarketOrderBookFacts.Level> levels) {
            long[] prices = new long[levels.size()];
            long[] volumes = new long[levels.size()];
            int[] counts = new int[levels.size()];
            for (int index = 0; index < levels.size(); index++) {
                var level = levels.get(index);
                prices[index] = Double.doubleToRawLongBits(level.price());
                volumes[index] = level.remainingVolume();
                counts[index] = level.orderCount();
            }
            return new FactVector(prices, volumes, counts);
        }

        int size() { ensureOpen(); return priceBits.length; }
        @Override public boolean equals(Object other) {
            ensureOpen();
            if (other instanceof FactVector value) value.ensureOpen();
            return other instanceof FactVector value
                    && Arrays.equals(priceBits, value.priceBits)
                    && Arrays.equals(remainingVolumes, value.remainingVolumes)
                    && Arrays.equals(orderCounts, value.orderCounts);
        }
        @Override public int hashCode() {
            ensureOpen();
            int result = Arrays.hashCode(priceBits);
            result = 31 * result + Arrays.hashCode(remainingVolumes);
            return 31 * result + Arrays.hashCode(orderCounts);
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("Career fact vector is closed");
        }

        void close() {
            if (closed) return;
            closed = true;
            priceBits = null;
            remainingVolumes = null;
            orderCounts = null;
        }
    }

    static final class RetailVector {
        long[] priceBits;
        int[] remainingVolumes;
        private boolean closed;

        RetailVector(long[] priceBits, int[] remainingVolumes) {
            this.priceBits = priceBits;
            this.remainingVolumes = remainingVolumes;
        }

        static RetailVector fromLevels(List<TopOrderDepth> levels) {
            long[] prices = new long[levels.size()];
            int[] volumes = new int[levels.size()];
            for (int index = 0; index < levels.size(); index++) {
                TopOrderDepth level = levels.get(index);
                prices[index] = Double.doubleToRawLongBits(level.price());
                volumes[index] = level.remainingVolume();
            }
            return new RetailVector(prices, volumes);
        }

        int size() { ensureOpen(); return priceBits.length; }
        @Override public boolean equals(Object other) {
            ensureOpen();
            if (other instanceof RetailVector value) value.ensureOpen();
            return other instanceof RetailVector value
                    && Arrays.equals(priceBits, value.priceBits)
                    && Arrays.equals(remainingVolumes, value.remainingVolumes);
        }
        @Override public int hashCode() {
            ensureOpen();
            return 31 * Arrays.hashCode(priceBits) + Arrays.hashCode(remainingVolumes);
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("Career retail vector is closed");
        }

        void close() {
            if (closed) return;
            closed = true;
            priceBits = null;
            remainingVolumes = null;
        }
    }

    /** Decoder-owned arrays; consumed once by the immutable snapshot. */
    static final class CompactPayload implements AutoCloseable {
        final int rowCount;
        final long[] sequences;
        final int[] stampIndexes;
        final byte[] operationKinds;
        final long[] firstActivitySequences;
        final long[] lastActivitySequences;
        final int[] displayIndexes;
        final int[] summaryIndexes;
        final int[] activityOffsets;
        final byte[] activityKinds;
        final CareerPublicActivityLifecycleStamp[] stamps;
        final CompactDisplayTable displays;
        final CompactSummaryMeta[] summaries;
        private CompactRows validatedRows;
        private Qch1AllocationBudget.Lease storageLease;

        CompactPayload(int rowCount, long[] sequences, int[] stampIndexes, byte[] operationKinds,
                long[] firstActivitySequences, long[] lastActivitySequences,
                int[] displayIndexes, int[] summaryIndexes, int[] activityOffsets,
                byte[] activityKinds, CareerPublicActivityLifecycleStamp[] stamps,
                CompactDisplayTable displays, CompactSummaryMeta[] summaries,
                Qch1AllocationBudget.Lease storageLease) {
            this.rowCount = rowCount;
            this.sequences = sequences;
            this.stampIndexes = stampIndexes;
            this.operationKinds = operationKinds;
            this.firstActivitySequences = firstActivitySequences;
            this.lastActivitySequences = lastActivitySequences;
            this.displayIndexes = displayIndexes;
            this.summaryIndexes = summaryIndexes;
            this.activityOffsets = activityOffsets;
            this.activityKinds = activityKinds;
            this.stamps = stamps;
            this.displays = displays;
            this.summaries = summaries;
            this.storageLease = storageLease;
        }

        long validationScratchBytes() {
            long rowScratch = Math.multiplyExact(rowCount, 6L);
            long stampScratch = Math.multiplyExact(stamps.length, 64L);
            long displayScratch = Math.multiplyExact(displays.size(), 144L);
            long vectorCount = Math.addExact(displays.factVectors.length,
                    displays.retailVectors.length);
            long vectorScratch = Math.multiplyExact(vectorCount, 64L);
            long summaryScratch = Math.multiplyExact(summaries.length, 32L);
            return Math.addExact(4_096L, Math.addExact(rowScratch,
                    Math.addExact(stampScratch, Math.addExact(displayScratch,
                            Math.addExact(vectorScratch, summaryScratch)))));
        }

        void validateAndRetain() {
            if (validatedRows != null) return;
            CompactRows rows = new CompactRows(this);
            rows.attachStorageLease(storageLease);
            storageLease = null;
            validatedRows = rows;
        }

        private CompactRows compactRows() {
            validateAndRetain();
            return validatedRows;
        }

        @Override
        public void close() {
            if (validatedRows != null) {
                validatedRows.close();
                validatedRows = null;
            }
            if (storageLease != null) {
                storageLease.close();
                storageLease = null;
            }
        }
    }

    /** Immutable column storage; record/list values are materialized only when requested. */
    private static final class CompactRows implements AutoCloseable {
        private final int rowCount;
        private long[] sequences;
        private int[] stampIndexes;
        private byte[] operationKinds;
        private long[] firstActivitySequences;
        private long[] lastActivitySequences;
        private int[] displayIndexes;
        private int[] summaryIndexes;
        private int[] activityOffsets;
        private byte[] activityKinds;
        private long[] rawSequences;
        private CareerPublicActivityLifecycleStamp[] stamps;
        private CompactDisplayTable displays;
        private CompactSummaryMeta[] summaryMetadata;
        private List<QuoteDepthRecord> rawRowsView;
        private List<SummarySegment> summariesView;
        private List<ActivityLink> activityLinksView;
        private Qch1AllocationBudget.Lease storageLease;
        private Qch1AllocationBudget.Lease captureScratchLease;
        private boolean closed;

        private static CompactRows fromLists(List<QuoteDepthRecord> rawRows,
                List<SummarySegment> summaries, long ownerHighWater,
                long expectedActivityKindCount,
                Qch1AllocationBudget budget) {
            List<QuoteDepthRecord> safeRows = rawRows == null ? List.of() : rawRows;
            List<SummarySegment> safeSummaries = summaries == null ? List.of() : summaries;
            long representedCount = 0;
            long candidateFactBytes = 0;
            long candidateRetailBytes = 0;
            for (QuoteDepthRecord row : safeRows) {
                Objects.requireNonNull(row, "record");
                representedCount = Math.addExact(representedCount, 1L);
                candidateFactBytes = Math.addExact(candidateFactBytes,
                        factCandidateBytes(row.facts()));
                candidateRetailBytes = Math.addExact(candidateRetailBytes,
                        retailCandidateBytes(row.retailQuoteDepth()));
            }
            for (SummarySegment summary : safeSummaries) {
                Objects.requireNonNull(summary, "summary");
                representedCount = Math.addExact(representedCount,
                        summary.count());
                candidateFactBytes = Math.addExact(candidateFactBytes,
                        factCandidateBytes(summary.display().facts()));
                candidateRetailBytes = Math.addExact(candidateRetailBytes,
                        retailCandidateBytes(summary.display().retailQuoteDepth()));
            }
            if (ownerHighWater < 0 || safeRows.isEmpty()
                    || representedCount > Integer.MAX_VALUE
                    || representedCount != Math.addExact(ownerHighWater, 1L)
                    || expectedActivityKindCount < 0
                    || expectedActivityKindCount > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(
                        "Career quote/depth source coverage is invalid");
            }
            int rowCount = Math.toIntExact(representedCount);
            int activityCount = Math.toIntExact(expectedActivityKindCount);
            long displayCount = Math.addExact(safeRows.size(), safeSummaries.size());
            if (displayCount > rowCount) {
                throw new IllegalArgumentException(
                        "Career quote/depth source display count is invalid");
            }
            long vectorCount = Math.multiplyExact(displayCount, 2L);
            if (vectorCount > Integer.MAX_VALUE) {
                throw new IllegalArgumentException(
                        "Career quote/depth source vector count is too large");
            }

            Qch1AllocationBudget.Lease storageLease = null;
            Qch1AllocationBudget.Lease scratchLease = null;
            CompactRows result = null;
            Throwable failure = null;
            try {
                if (budget != null) {
                    storageLease = budget.reserve(captureStorageBytes(rowCount,
                            safeRows.size(), safeSummaries.size(), activityCount,
                            Math.toIntExact(displayCount), candidateFactBytes,
                            candidateRetailBytes));
                    scratchLease = budget.reserve(captureScratchBytes(rowCount,
                            Math.toIntExact(displayCount), activityCount));
                }
                result = new CompactRows(safeRows, safeSummaries, rowCount,
                        activityCount, storageLease, scratchLease);
                storageLease = null;
                scratchLease = null;
            } catch (RuntimeException | Error caught) {
                failure = caught;
                closeLeaseOnFailure(storageLease, failure);
                storageLease = null;
                closeLeaseOnFailure(scratchLease, failure);
                scratchLease = null;
                throw caught;
            }
            return result;
        }

        private static long countActivityKinds(List<QuoteDepthRecord> rawRows,
                List<SummarySegment> summaries) {
            long result = 0;
            if (rawRows != null) {
                for (QuoteDepthRecord row : rawRows) {
                    result = Math.addExact(result,
                            Objects.requireNonNull(row, "record").activityKinds().size());
                }
            }
            if (summaries != null) {
                for (SummarySegment summary : summaries) {
                    for (ActivityLink link : Objects.requireNonNull(summary, "summary")
                            .activityLinks()) {
                        result = Math.addExact(result,
                                Objects.requireNonNull(link, "activityLink")
                                        .activityKinds().size());
                    }
                }
            }
            return result;
        }

        private static long factCandidateBytes(PublicMarketOrderBookFacts facts) {
            return Math.addExact(
                    CompactDisplayTable.factVectorBytes(facts.bids().levels().size()),
                    CompactDisplayTable.factVectorBytes(facts.asks().levels().size()));
        }

        private static long retailCandidateBytes(RetailQuoteDepth depth) {
            return Math.addExact(
                    CompactDisplayTable.retailVectorBytes(depth.bids().size()),
                    CompactDisplayTable.retailVectorBytes(depth.asks().size()));
        }

        private static long captureStorageBytes(int rowCount, int rawCount,
                int summaryCount, int activityCount, int displayCount,
                long candidateFactBytes, long candidateRetailBytes) {
            long total = CompactDisplayTable.primitiveArrayBytes(Long.BYTES, rowCount);
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Integer.BYTES, rowCount));
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Byte.BYTES, rowCount));
            total = Math.addExact(total, Math.multiplyExact(2L,
                    CompactDisplayTable.primitiveArrayBytes(Long.BYTES, rowCount)));
            total = Math.addExact(total, Math.multiplyExact(2L,
                    CompactDisplayTable.primitiveArrayBytes(Integer.BYTES, rowCount)));
            total = Math.addExact(total, CompactDisplayTable.primitiveArrayBytes(
                    Integer.BYTES, Math.addExact(rowCount, 1L)));
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Long.BYTES, rawCount));
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Byte.BYTES, activityCount));
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Long.BYTES, rowCount));
            total = Math.addExact(total, Math.multiplyExact(rowCount, 48L));
            total = Math.addExact(total, CompactDisplayTable.displayColumnsBytes(displayCount));
            long vectorCount = Math.multiplyExact(displayCount, 2L);
            total = Math.addExact(total,
                    CompactDisplayTable.factVectorTableBytes(Math.toIntExact(vectorCount)));
            total = Math.addExact(total, candidateFactBytes);
            total = Math.addExact(total,
                    CompactDisplayTable.retailVectorTableBytes(Math.toIntExact(vectorCount)));
            total = Math.addExact(total, candidateRetailBytes);
            total = Math.addExact(total, Math.multiplyExact(summaryCount, 192L));
            return Math.addExact(total, 4_096L);
        }

        private static long captureScratchBytes(int rowCount, int displayCount,
                int activityCount) {
            long perRow = Math.multiplyExact(rowCount, 256L);
            long perDisplay = Math.multiplyExact(displayCount, 256L);
            long perActivity = Math.multiplyExact(activityCount, 16L);
            return Math.addExact(16_384L,
                    Math.addExact(perActivity, Math.addExact(perRow, perDisplay)));
        }

        private static void closeLeaseOnFailure(Qch1AllocationBudget.Lease lease,
                Throwable failure) {
            if (lease == null) return;
            try {
                lease.close();
            } catch (RuntimeException | Error cleanupFailure) {
                if (failure != null) failure.addSuppressed(cleanupFailure);
                else throw cleanupFailure;
            }
        }

        private CompactRows(List<QuoteDepthRecord> rawRows,
                List<SummarySegment> summaries, int rowCount, int activityKindCount,
                Qch1AllocationBudget.Lease storageLease,
                Qch1AllocationBudget.Lease captureScratchLease) {
            this.rowCount = rowCount;
            this.storageLease = storageLease;
            this.captureScratchLease = captureScratchLease;
            stampIndexes = new int[rowCount];
            sequences = new long[rowCount];
            operationKinds = new byte[rowCount];
            firstActivitySequences = new long[rowCount];
            lastActivitySequences = new long[rowCount];
            displayIndexes = new int[rowCount];
            summaryIndexes = new int[rowCount];
            Arrays.fill(summaryIndexes, -1);
            activityOffsets = new int[Math.addExact(rowCount, 1)];
            activityKinds = new byte[activityKindCount];
            rawSequences = new long[rawRows.size()];
            summaryMetadata = new CompactSummaryMeta[summaries.size()];

            ArrayList<CareerPublicActivityLifecycleStamp> stampValues = new ArrayList<>();
            Map<CareerPublicActivityLifecycleStamp, Integer> stampLookup = new HashMap<>();
            ArrayList<DisplayValue> displayValues = new ArrayList<>();
            Map<DisplayKey, Integer> displayLookup = new HashMap<>();
            int rawIndex = 0;
            int summaryIndex = 0;
            int rawOutput = 0;
            int activityOffset = 0;
            int sequence = 0;
            while (sequence < rowCount) {
                QuoteDepthRecord raw = rawIndex < rawRows.size()
                        ? rawRows.get(rawIndex) : null;
                SummarySegment summary = summaryIndex < summaries.size()
                        ? summaries.get(summaryIndex) : null;
                if (raw != null && raw.sequence() == sequence) {
                    int stampIndex = internStamp(raw.lifecycleStamp(), stampValues, stampLookup);
                    int displayIndex = internDisplay(DisplayValue.from(raw),
                            displayValues, displayLookup);
                    setRow(sequence, stampIndex, raw.operationKind(),
                            raw.firstActivitySequence(), raw.lastActivitySequence(), displayIndex,
                            -1, raw.activityKinds(), activityOffset);
                    rawSequences[rawOutput++] = sequence;
                    activityOffset = activityOffsets[sequence + 1];
                    rawIndex++;
                    sequence++;
                    continue;
                }
                if (summary == null || summary.firstSourceSequence() != sequence) {
                    throw new IllegalArgumentException(
                            "Career quote/depth compact source has a gap or overlap");
                }
                int summaryDisplayIndex = internDisplay(summary.display(),
                        displayValues, displayLookup);
                summaryMetadata[summaryIndex] = new CompactSummaryMeta(
                        summary.firstSourceSequence(), summary.lastSourceSequence(),
                        summary.tradingDay(), summary.tickBucket(),
                        summary.firstSimulationTick(), summary.lastSimulationTick(),
                        summary.count(), summary.operationKind(), summaryDisplayIndex);
                for (ActivityLink link : summary.activityLinks()) {
                    if (link.sourceSequence() != sequence) {
                        throw new IllegalArgumentException(
                                "Career quote/depth compact summary sequence is invalid");
                    }
                    int stampIndex = internStamp(link.lifecycleStamp(), stampValues, stampLookup);
                    setRow(sequence, stampIndex, link.operationKind(),
                            link.firstActivitySequence(), link.lastActivitySequence(),
                            summaryDisplayIndex, summaryIndex, link.activityKinds(),
                            activityOffset);
                    activityOffset = activityOffsets[sequence + 1];
                    sequence++;
                }
                summaryIndex++;
            }
            if (rawIndex != rawRows.size() || summaryIndex != summaries.size()
                    || rawOutput != rawSequences.length || activityOffset != activityKinds.length) {
                throw new IllegalArgumentException("Career quote/depth compact coverage is invalid");
            }
            stamps = stampValues.toArray(CareerPublicActivityLifecycleStamp[]::new);
            displays = CompactDisplayTable.fromValues(displayValues);
            initializeViews();
        }

        private CompactRows(CompactPayload payload) {
            Objects.requireNonNull(payload, "payload");
            rowCount = payload.rowCount;
            sequences = payload.sequences;
            stampIndexes = payload.stampIndexes;
            operationKinds = payload.operationKinds;
            firstActivitySequences = payload.firstActivitySequences;
            lastActivitySequences = payload.lastActivitySequences;
            displayIndexes = payload.displayIndexes;
            summaryIndexes = payload.summaryIndexes;
            activityOffsets = payload.activityOffsets;
            activityKinds = payload.activityKinds;
            stamps = payload.stamps;
            displays = payload.displays;
            summaryMetadata = payload.summaries;
            validateCompactPayload();
            int rawCount = 0;
            for (int summaryIndex : summaryIndexes) if (summaryIndex == -1) rawCount++;
            rawSequences = new long[rawCount];
            int rawIndex = 0;
            for (int sequence = 0; sequence < rowCount; sequence++) {
                if (summaryIndexes[sequence] == -1) {
                    rawSequences[rawIndex++] = sequences[sequence];
                }
            }
            initializeViews();
        }

        private void initializeViews() {
            rawRowsView = new RandomAccessList<>() {
                @Override public QuoteDepthRecord get(int index) {
                    ensureOpen();
                    Objects.checkIndex(index, rawSequences.length);
                    return recordAt(Math.toIntExact(rawSequences[index]));
                }
                @Override public int size() { ensureOpen(); return rawSequences.length; }
            };
            summariesView = new RandomAccessList<>() {
                @Override public SummarySegment get(int index) {
                    ensureOpen();
                    Objects.checkIndex(index, summaryMetadata.length);
                    return summaryAt(index);
                }
                @Override public int size() { ensureOpen(); return summaryMetadata.length; }
            };
            activityLinksView = new RandomAccessList<>() {
                @Override public ActivityLink get(int index) {
                    ensureOpen();
                    Objects.checkIndex(index, rowCount);
                    return activityLink(index);
                }
                @Override public int size() { ensureOpen(); return rowCount; }
            };
        }

        private void attachStorageLease(Qch1AllocationBudget.Lease lease) {
            if (storageLease != null) {
                throw new IllegalStateException("Career compact rows already own a storage lease");
            }
            storageLease = lease;
        }

        private void releaseCaptureScratch() {
            ensureOpen();
            Qch1AllocationBudget.Lease lease = captureScratchLease;
            captureScratchLease = null;
            if (lease != null) lease.close();
        }

        @Override
        public void close() {
            if (closed) return;
            closed = true;
            rawRowsView = null;
            summariesView = null;
            activityLinksView = null;
            if (displays != null) displays.close();
            sequences = null;
            stampIndexes = null;
            operationKinds = null;
            firstActivitySequences = null;
            lastActivitySequences = null;
            displayIndexes = null;
            summaryIndexes = null;
            activityOffsets = null;
            activityKinds = null;
            rawSequences = null;
            stamps = null;
            displays = null;
            summaryMetadata = null;
            Qch1AllocationBudget.Lease scratchLease = captureScratchLease;
            Qch1AllocationBudget.Lease lease = storageLease;
            captureScratchLease = null;
            storageLease = null;
            RuntimeException runtimeFailure = null;
            Error errorFailure = null;
            try {
                if (scratchLease != null) scratchLease.close();
            } catch (RuntimeException failure) {
                runtimeFailure = failure;
            } catch (Error failure) {
                errorFailure = failure;
            }
            try {
                if (lease != null) lease.close();
            } catch (RuntimeException failure) {
                if (runtimeFailure != null) runtimeFailure.addSuppressed(failure);
                else if (errorFailure != null) errorFailure.addSuppressed(failure);
                else runtimeFailure = failure;
            } catch (Error failure) {
                if (runtimeFailure != null) runtimeFailure.addSuppressed(failure);
                else if (errorFailure != null) errorFailure.addSuppressed(failure);
                else errorFailure = failure;
            }
            if (runtimeFailure != null) throw runtimeFailure;
            if (errorFailure != null) throw errorFailure;
        }

        private void ensureOpen() {
            if (closed) throw new IllegalStateException("Career compact quote/depth rows are closed");
        }

        private void validateCompactPayload() {
            if (rowCount <= 0 || sequences.length != rowCount || stampIndexes.length != rowCount
                    || operationKinds.length != rowCount
                    || firstActivitySequences.length != rowCount
                    || lastActivitySequences.length != rowCount
                    || displayIndexes.length != rowCount
                    || summaryIndexes.length != rowCount
                    || activityOffsets.length != rowCount + 1
                    || activityOffsets[0] != 0
                    || activityOffsets[rowCount] != activityKinds.length
                    || stamps.length == 0 || displays.size() == 0) {
                throw new IllegalArgumentException("Career compact quote/depth arrays are invalid");
            }
            displays.validate();
            HashMap<CareerPublicActivityLifecycleStamp, Boolean> uniqueStamps = new HashMap<>();
            for (CareerPublicActivityLifecycleStamp stamp : stamps) {
                if (stamp == null || uniqueStamps.put(stamp, Boolean.TRUE) != null) {
                    throw new IllegalArgumentException("Career compact stamp table is not canonical");
                }
            }
            boolean[] seenStamps = new boolean[stamps.length];
            boolean[] seenDisplays = new boolean[displays.size()];
            int nextStamp = 0;
            int nextDisplay = 0;
            int[] operationValues = new int[rowCount];
            for (int sequence = 0; sequence < rowCount; sequence++) {
                int stampIndex = stampIndexes[sequence];
                int displayIndex = displayIndexes[sequence];
                int operation = Byte.toUnsignedInt(operationKinds[sequence]);
                if (sequences[sequence] != sequence || stampIndex < 0
                        || stampIndex >= stamps.length || displayIndex < 0
                        || displayIndex >= displays.size() || summaryIndexes[sequence] < -1
                        || summaryIndexes[sequence] >= summaryMetadata.length
                        || operation < 1 || operation > 5
                        || activityOffsets[sequence] < 0
                        || activityOffsets[sequence + 1] < activityOffsets[sequence]
                        || activityOffsets[sequence + 1] > activityKinds.length) {
                    throw new IllegalArgumentException("Career compact quote/depth row is invalid");
                }
                operationValues[sequence] = operation;
                if (!seenStamps[stampIndex]) {
                    if (stampIndex != nextStamp++) {
                        throw new IllegalArgumentException(
                                "Career compact stamp first-use order is invalid");
                    }
                    seenStamps[stampIndex] = true;
                }
                if (!seenDisplays[displayIndex]) {
                    if (displayIndex != nextDisplay++) {
                        throw new IllegalArgumentException(
                                "Career compact display first-use order is invalid");
                    }
                    seenDisplays[displayIndex] = true;
                }
                for (int kindIndex = activityOffsets[sequence];
                        kindIndex < activityOffsets[sequence + 1]; kindIndex++) {
                    activityKindFromCode(Byte.toUnsignedInt(activityKinds[kindIndex]));
                }
            }
            if (nextStamp != stamps.length || nextDisplay != displays.size()) {
                throw new IllegalArgumentException("Career compact table has unused values");
            }
            for (int index = 0; index < summaryMetadata.length; index++) {
                CompactSummaryMeta summary = summaryMetadata[index];
                if (summary == null || summary.firstSequence() <= 0
                        || summary.lastSequence() < summary.firstSequence()
                        || summary.lastSequence() >= rowCount || summary.count() < 2
                        || summary.operationKind() == null
                        || summary.lastSequence() - summary.firstSequence() + 1
                                != summary.count()
                        || summary.displayIndex() < 0
                        || summary.displayIndex() >= displays.size()) {
                    throw new IllegalArgumentException(
                            "Career compact summary metadata is invalid");
                }
                int previousTick = -1;
                for (int sequence = Math.toIntExact(summary.firstSequence());
                        sequence <= summary.lastSequence(); sequence++) {
                    int tick = stamps[stampIndexes[sequence]].simulationTick();
                    if (summaryIndexes[sequence] != index
                            || operationValues[sequence] != operationCode(summary.operationKind())
                            || displayIndexes[sequence] != summary.displayIndex()
                            || stamps[stampIndexes[sequence]].day() != summary.tradingDay()
                            || tick / 60L != summary.tickBucket() || tick < previousTick) {
                        throw new IllegalArgumentException(
                                "Career compact summary row mapping is invalid");
                    }
                    previousTick = tick;
                }
                if (stamps[stampIndexes[Math.toIntExact(summary.firstSequence())]]
                                .simulationTick() != summary.firstTick()
                        || stamps[stampIndexes[Math.toIntExact(summary.lastSequence())]]
                                .simulationTick() != summary.lastTick()) {
                    throw new IllegalArgumentException(
                            "Career compact summary tick bounds are invalid");
                }
            }
        }

        private void setRow(int sequence, int stampIndex, OperationKind operationKind,
                long firstActivity, long lastActivity, int displayIndex, int summaryIndex,
                List<PublicMarketActivityEvent.Kind> kinds, int activityOffset) {
            stampIndexes[sequence] = stampIndex;
            sequences[sequence] = sequence;
            operationKinds[sequence] = (byte) operationCode(operationKind);
            firstActivitySequences[sequence] = firstActivity;
            lastActivitySequences[sequence] = lastActivity;
            displayIndexes[sequence] = displayIndex;
            summaryIndexes[sequence] = summaryIndex;
            activityOffsets[sequence] = activityOffset;
            int offset = activityOffset;
            for (PublicMarketActivityEvent.Kind kind : kinds) {
                activityKinds[offset++] = (byte) activityKindCode(kind);
            }
            activityOffsets[sequence + 1] = offset;
        }

        private static int internStamp(CareerPublicActivityLifecycleStamp stamp,
                ArrayList<CareerPublicActivityLifecycleStamp> values,
                Map<CareerPublicActivityLifecycleStamp, Integer> lookup) {
            Integer existing = lookup.get(stamp);
            if (existing != null) return existing;
            int index = values.size();
            values.add(stamp);
            lookup.put(stamp, index);
            return index;
        }

        private static int internDisplay(DisplayValue display, ArrayList<DisplayValue> values,
                Map<DisplayKey, Integer> lookup) {
            DisplayKey key = new DisplayKey(display);
            Integer existing = lookup.get(key);
            if (existing != null) return existing;
            int index = values.size();
            values.add(display);
            lookup.put(key, index);
            return index;
        }

        private QuoteDepthRecord recordAt(int sequence) {
            ensureOpen();
            if (summaryIndexes[sequence] >= 0) return null;
            DisplayValue display = displays.valueAt(displayIndexes[sequence]);
            return new QuoteDepthRecord(sequence, stamps[stampIndexes[sequence]],
                    operationKindAt(sequence), firstActivitySequences[sequence],
                    lastActivitySequences[sequence], activityKindsAt(sequence),
                    display.quotePrice(), display.facts(), display.retailQuoteDepth());
        }

        private ActivityLink activityLink(long sequence) {
            ensureOpen();
            if (sequence < 0 || sequence >= rowCount) return null;
            int index = (int) sequence;
            return new ActivityLink(sequence, stamps[stampIndexes[index]],
                    operationKindAt(index), firstActivitySequences[index],
                    lastActivitySequences[index], activityKindsAt(index));
        }

        private List<PublicMarketActivityEvent.Kind> activityKindsAt(int sequence) {
            ensureOpen();
            int start = activityOffsets[sequence];
            int end = activityOffsets[sequence + 1];
            ArrayList<PublicMarketActivityEvent.Kind> result = new ArrayList<>(end - start);
            for (int index = start; index < end; index++) {
                result.add(activityKindFromCode(Byte.toUnsignedInt(activityKinds[index])));
            }
            return List.copyOf(result);
        }

        private OperationKind operationKindAt(int sequence) {
            ensureOpen();
            return operationFromCode(Byte.toUnsignedInt(operationKinds[sequence]));
        }

        private SummarySegment summaryAt(int index) {
            ensureOpen();
            CompactSummaryMeta summary = summaryMetadata[index];
            return new SummarySegment(summary.firstSequence(), summary.lastSequence(),
                    summary.tradingDay(), summary.tickBucket(), summary.firstTick(),
                    summary.lastTick(), summary.count(), summary.operationKind(),
                    displays.valueAt(summary.displayIndex()), new ActivityLinkView(this,
                            Math.toIntExact(summary.firstSequence()), summary.count()));
        }

        private QuoteDepthRecord rawRecord(long sequence) {
            ensureOpen();
            if (sequence < 0 || sequence >= rowCount) return null;
            int index = (int) sequence;
            return sequences[index] == sequence && summaryIndexes[index] < 0
                    ? recordAt(index) : null;
        }

        private SummarySegment summaryContaining(long sequence) {
            ensureOpen();
            int low = 0;
            int high = summaryMetadata.length - 1;
            while (low <= high) {
                int middle = (low + high) >>> 1;
                CompactSummaryMeta summary = summaryMetadata[middle];
                if (sequence < summary.firstSequence()) high = middle - 1;
                else if (sequence > summary.lastSequence()) low = middle + 1;
                else return summaryAt(middle);
            }
            return null;
        }

        private DisplayValue displayAt(long sequence) {
            ensureOpen();
            return sequence < 0 || sequence >= rowCount
                    ? null : displays.valueAt(displayIndexes[(int) sequence]);
        }

        private List<QuoteDepthRecord> rawRowsView() { ensureOpen(); return rawRowsView; }
        private List<SummarySegment> summariesView() { ensureOpen(); return summariesView; }
        private List<ActivityLink> activityLinksView() { ensureOpen(); return activityLinksView; }
        private int rowCount() { ensureOpen(); return rowCount; }
        private int rawCount() { ensureOpen(); return rawSequences.length; }
        private int summaryCount() { ensureOpen(); return summaryMetadata.length; }
        private int stampCount() { ensureOpen(); return stamps.length; }
        private int displayCount() { ensureOpen(); return displays.size(); }
        private int activityKindCount() { ensureOpen(); return activityKinds.length; }
        private long sequenceAt(int sequence) { ensureOpen(); return sequences[sequence]; }
        private CareerPublicActivityLifecycleStamp stampAt(int index) {
            ensureOpen(); return stamps[index];
        }
        private DisplayValue displayAt(int index) { ensureOpen(); return displays.valueAt(index); }
        private long rawSequenceAt(int index) { ensureOpen(); return rawSequences[index]; }
        private CompactDisplayTable displayTable() { ensureOpen(); return displays; }
        private long validationScratchBytes() {
            ensureOpen();
            long rowScratch = Math.multiplyExact(rowCount, 6L);
            long stampScratch = Math.multiplyExact(stamps.length, 64L);
            long displayScratch = Math.multiplyExact(displays.size(), 144L);
            long vectorCount = Math.addExact(displays.factVectors.length,
                    displays.retailVectors.length);
            long vectorScratch = Math.multiplyExact(vectorCount, 64L);
            long summaryScratch = Math.multiplyExact(summaryMetadata.length, 32L);
            return Math.addExact(4_096L, Math.addExact(rowScratch,
                    Math.addExact(stampScratch, Math.addExact(displayScratch,
                            Math.addExact(vectorScratch, summaryScratch)))));
        }
        private long logicalDecodedBytes() {
            ensureOpen();
            long total = CompactDisplayTable.primitiveArrayBytes(Long.BYTES, rowCount);
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Integer.BYTES, rowCount));
            total = Math.addExact(total,
                    CompactDisplayTable.primitiveArrayBytes(Byte.BYTES, rowCount));
            total = Math.addExact(total, Math.multiplyExact(2L,
                    CompactDisplayTable.primitiveArrayBytes(Long.BYTES, rowCount)));
            total = Math.addExact(total, Math.multiplyExact(2L,
                    CompactDisplayTable.primitiveArrayBytes(Integer.BYTES, rowCount)));
            total = Math.addExact(total, CompactDisplayTable.primitiveArrayBytes(
                    Integer.BYTES, Math.addExact(rowCount, 1L)));
            total = Math.addExact(total, CompactDisplayTable.primitiveArrayBytes(
                    Long.BYTES, rawSequences.length));
            total = Math.addExact(total, CompactDisplayTable.primitiveArrayBytes(
                    Byte.BYTES, activityKinds.length));
            total = Math.addExact(total, CompactDisplayTable.primitiveArrayBytes(
                    Long.BYTES, stamps.length));
            total = Math.addExact(total, Math.multiplyExact(stamps.length, 48L));
            total = Math.addExact(total, displays.logicalDecodedBytes());
            total = Math.addExact(total, Math.multiplyExact(summaryMetadata.length,
                    192L));
            return Math.addExact(total, 256L);
        }
        private int summaryFirstSequenceAt(int index) {
            ensureOpen();
            return Math.toIntExact(summaryMetadata[index].firstSequence());
        }
        private int summaryLastSequenceAt(int index) {
            ensureOpen();
            return Math.toIntExact(summaryMetadata[index].lastSequence());
        }
        private int stampIndexAt(int sequence) { ensureOpen(); return stampIndexes[sequence]; }
        private int displayIndexAt(int sequence) { ensureOpen(); return displayIndexes[sequence]; }
        private int operationCodeAt(int sequence) {
            ensureOpen();
            return Byte.toUnsignedInt(operationKinds[sequence]);
        }
        private long firstActivityAt(int sequence) {
            ensureOpen();
            return firstActivitySequences[sequence];
        }
        private long lastActivityAt(int sequence) { ensureOpen(); return lastActivitySequences[sequence]; }
        private int activityOffsetAt(int index) { ensureOpen(); return activityOffsets[index]; }
        private int activityKindCodeAt(int index) {
            ensureOpen();
            return Byte.toUnsignedInt(activityKinds[index]);
        }
        private int summaryIndexAt(int sequence) { ensureOpen(); return summaryIndexes[sequence]; }

        private boolean hasValidShape() {
            ensureOpen();
            return rowCount > 0 && sequences.length == rowCount && stampIndexes.length == rowCount
                    && operationKinds.length == rowCount
                    && firstActivitySequences.length == rowCount
                    && lastActivitySequences.length == rowCount
                    && displayIndexes.length == rowCount
                    && summaryIndexes.length == rowCount
                    && activityOffsets.length == rowCount + 1
                    && activityOffsets[rowCount] == activityKinds.length;
        }

        private boolean sameValues(CompactRows other) {
            ensureOpen();
            if (other != null) other.ensureOpen();
            if (other == null || rowCount != other.rowCount
                    || !Arrays.equals(sequences, other.sequences)
                    || !Arrays.equals(stampIndexes, other.stampIndexes)
                    || !Arrays.equals(operationKinds, other.operationKinds)
                    || !Arrays.equals(firstActivitySequences, other.firstActivitySequences)
                    || !Arrays.equals(lastActivitySequences, other.lastActivitySequences)
                    || !Arrays.equals(displayIndexes, other.displayIndexes)
                    || !Arrays.equals(summaryIndexes, other.summaryIndexes)
                    || !Arrays.equals(activityOffsets, other.activityOffsets)
                    || !Arrays.equals(activityKinds, other.activityKinds)
                    || !Arrays.equals(rawSequences, other.rawSequences)
                    || !Arrays.equals(stamps, other.stamps)
                    || !Arrays.equals(summaryMetadata, other.summaryMetadata)) return false;
            return displays.sameValues(other.displays);
        }

        private record DisplayKey(DisplayValue value) {
            @Override public boolean equals(Object other) {
                return other instanceof DisplayKey key && sameDisplayValue(value, key.value);
            }

            @Override public int hashCode() { return displayHash(value); }
        }
    }

    private abstract static class RandomAccessList<E> extends AbstractList<E>
            implements RandomAccess { }

    private static final class ActivityLinkView extends AbstractList<ActivityLink>
            implements RandomAccess {
        private final CompactRows rows;
        private final int firstSequence;
        private final int count;

        private ActivityLinkView(CompactRows rows, int firstSequence, int count) {
            this.rows = rows;
            this.firstSequence = firstSequence;
            this.count = count;
        }

        @Override public ActivityLink get(int index) {
            rows.ensureOpen();
            Objects.checkIndex(index, count);
            return rows.activityLink(firstSequence + index);
        }

        @Override public int size() { rows.ensureOpen(); return count; }
    }

    private static boolean sameDisplayValue(DisplayValue left, DisplayValue right) {
        return Double.doubleToRawLongBits(left.quotePrice())
                        == Double.doubleToRawLongBits(right.quotePrice())
                && sameFacts(left.facts(), right.facts())
                && sameRetailDepth(left.retailQuoteDepth(), right.retailQuoteDepth());
    }

    private static boolean sameFacts(PublicMarketOrderBookFacts left,
            PublicMarketOrderBookFacts right) {
        return left.tickSize().availability() == right.tickSize().availability()
                && Double.doubleToRawLongBits(left.tickSize().value())
                        == Double.doubleToRawLongBits(right.tickSize().value())
                && sameSide(left.bids(), right.bids()) && sameSide(left.asks(), right.asks());
    }

    private static boolean sameSide(PublicMarketOrderBookFacts.SideFacts left,
            PublicMarketOrderBookFacts.SideFacts right) {
        if (left.side() != right.side() || left.availability() != right.availability()
                || left.visibleDepth() != right.visibleDepth()
                || left.levels().size() != right.levels().size()) return false;
        for (int index = 0; index < left.levels().size(); index++) {
            PublicMarketOrderBookFacts.Level leftLevel = left.levels().get(index);
            PublicMarketOrderBookFacts.Level rightLevel = right.levels().get(index);
            if (Double.doubleToRawLongBits(leftLevel.price())
                            != Double.doubleToRawLongBits(rightLevel.price())
                    || leftLevel.remainingVolume() != rightLevel.remainingVolume()
                    || leftLevel.orderCount() != rightLevel.orderCount()) return false;
        }
        return true;
    }

    private static boolean sameRetailDepth(RetailQuoteDepth left, RetailQuoteDepth right) {
        return sameRetailSide(left.bids(), right.bids())
                && sameRetailSide(left.asks(), right.asks());
    }

    private static boolean sameRetailSide(List<TopOrderDepth> left, List<TopOrderDepth> right) {
        if (left.size() != right.size()) return false;
        for (int index = 0; index < left.size(); index++) {
            TopOrderDepth leftOrder = left.get(index);
            TopOrderDepth rightOrder = right.get(index);
            if (Double.doubleToRawLongBits(leftOrder.price())
                            != Double.doubleToRawLongBits(rightOrder.price())
                    || leftOrder.remainingVolume() != rightOrder.remainingVolume()) return false;
        }
        return true;
    }

    private static int displayHash(DisplayValue display) {
        int result = Long.hashCode(Double.doubleToRawLongBits(display.quotePrice()));
        PublicMarketOrderBookFacts facts = display.facts();
        result = 31 * result + facts.tickSize().availability().hashCode();
        result = 31 * result + Long.hashCode(
                Double.doubleToRawLongBits(facts.tickSize().value()));
        result = 31 * result + sideHash(facts.bids());
        result = 31 * result + sideHash(facts.asks());
        result = 31 * result + retailSideHash(display.retailQuoteDepth().bids());
        result = 31 * result + retailSideHash(display.retailQuoteDepth().asks());
        return result;
    }

    private static int sideHash(PublicMarketOrderBookFacts.SideFacts side) {
        int result = side.side().hashCode();
        result = 31 * result + side.availability().hashCode();
        result = 31 * result + Long.hashCode(side.visibleDepth());
        for (PublicMarketOrderBookFacts.Level level : side.levels()) {
            result = 31 * result + Long.hashCode(Double.doubleToRawLongBits(level.price()));
            result = 31 * result + Long.hashCode(level.remainingVolume());
            result = 31 * result + level.orderCount();
        }
        return result;
    }

    private static int retailSideHash(List<TopOrderDepth> side) {
        int result = 1;
        for (TopOrderDepth order : side) {
            result = 31 * result + Long.hashCode(Double.doubleToRawLongBits(order.price()));
            result = 31 * result + order.remainingVolume();
        }
        return result;
    }

    private boolean eligibleForSummary(QuoteDepthRecord record, Set<Long> references) {
        return record.sequence() > 0 && record.lifecycleStamp().day() <= day - 30
                && !references.contains(record.sequence())
                && (record.operationKind() == OperationKind.ORDER_ACCEPTANCE
                        || record.operationKind() == OperationKind.ORDER_CANCELLATION);
    }

    private static boolean sameDisplay(QuoteDepthRecord left, QuoteDepthRecord right) {
        return sameDisplayValue(DisplayValue.from(left), DisplayValue.from(right));
    }
}
