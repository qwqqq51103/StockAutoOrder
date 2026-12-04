package StockMainAction.persistence.snapshot;

import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.bot.BotStrategyContinuationState;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Immutable, detached representation of a live game at a quiescent tick
 * boundary.  This type is deliberately a snapshot DTO, not a save-file
 * codec, repository entity, or second runtime source of truth.
 */
public record GameSessionSnapshot(
        int schemaVersion,
        SnapshotMetadata metadata,
        SessionSnapshot session,
        WorldSnapshot world,
        MarketAnalyzerSnapshot marketAnalyzer,
        CandleSnapshot candle,
        OrderBookSnapshot orderBook,
        List<AccountSnapshot> accounts,
        TransactionJournalSnapshot transactionJournal,
        RngSnapshot rng,
        EventSnapshot events,
        List<IdentitySnapshot> identities,
        List<ActorRuntimeSnapshot> actorRuntimes,
        List<GoalBeliefRiskSnapshot> goalBeliefRisk,
        List<PendingObservationSnapshot> pendingObservations,
        @JsonInclude(JsonInclude.Include.NON_NULL)
        LaoWangDepthV2Continuation laoWangDepthV2Continuation) {

    /** The existing default remains V1; V2 is selected only for V2-ever sessions. */
    public static final int SCHEMA_VERSION = 1;
    public static final int SCHEMA_VERSION_DEPTH_V2 = 2;

    public GameSessionSnapshot {
        if (schemaVersion <= 0) throw new IllegalArgumentException("schemaVersion must be positive");
        if ((schemaVersion == SCHEMA_VERSION_DEPTH_V2) != (laoWangDepthV2Continuation != null)) {
            throw new IllegalArgumentException("Lao Wang V2 continuation is required exactly for schema 2");
        }
        metadata = Objects.requireNonNull(metadata, "metadata");
        session = Objects.requireNonNull(session, "session");
        world = Objects.requireNonNull(world, "world");
        marketAnalyzer = Objects.requireNonNull(marketAnalyzer, "marketAnalyzer");
        candle = Objects.requireNonNull(candle, "candle");
        orderBook = Objects.requireNonNull(orderBook, "orderBook");
        accounts = copy(accounts);
        transactionJournal = Objects.requireNonNull(transactionJournal, "transactionJournal");
        rng = Objects.requireNonNull(rng, "rng");
        events = Objects.requireNonNull(events, "events");
        identities = copy(identities);
        actorRuntimes = copy(actorRuntimes);
        goalBeliefRisk = copy(goalBeliefRisk);
        pendingObservations = copy(pendingObservations);
    }

    /** Source-compatible constructor for all existing schema-1 callers. */
    public GameSessionSnapshot(
            int schemaVersion,
            SnapshotMetadata metadata,
            SessionSnapshot session,
            WorldSnapshot world,
            MarketAnalyzerSnapshot marketAnalyzer,
            CandleSnapshot candle,
            OrderBookSnapshot orderBook,
            List<AccountSnapshot> accounts,
            TransactionJournalSnapshot transactionJournal,
            RngSnapshot rng,
            EventSnapshot events,
            List<IdentitySnapshot> identities,
            List<ActorRuntimeSnapshot> actorRuntimes,
            List<GoalBeliefRiskSnapshot> goalBeliefRisk,
            List<PendingObservationSnapshot> pendingObservations) {
        this(schemaVersion, metadata, session, world, marketAnalyzer, candle, orderBook,
                accounts, transactionJournal, rng, events, identities, actorRuntimes,
                goalBeliefRisk, pendingObservations, null);
    }

    /** Versioned actor-owned exact continuation; all nested values are detached DTOs. */
    public record LaoWangDepthV2Continuation(
            int version, String actorId, String symbol, LaoWangRuntime.ContinuationState state) {
        public static final int CURRENT_VERSION = 1;

        public LaoWangDepthV2Continuation {
            if (version != CURRENT_VERSION) {
                throw new IllegalArgumentException("unsupported Lao Wang V2 continuation version");
            }
            actorId = requireNonBlank(actorId, "actorId");
            symbol = requireNonBlank(symbol, "symbol");
            state = Objects.requireNonNull(state, "state");
            if (state.beliefState().engineContinuation() == null) {
                throw new IllegalArgumentException("exact belief continuation is required");
            }
        }
    }

    public String semanticFingerprint() {
        return GameSessionSnapshotFingerprint.semanticFingerprint(this);
    }

    public boolean isSchemaVersion(int version) { return schemaVersion == version; }

    private static <T> List<T> copy(List<T> values) {
        return List.copyOf(Objects.requireNonNull(values, "snapshot collection"));
    }

    /** Metadata is intentionally excluded from the continuation fingerprint. */
    public record SnapshotMetadata(
            String snapshotId,
            String sessionId,
            long capturedAtEpochMillis,
            String boundary) {
        public SnapshotMetadata {
            snapshotId = requireNonBlank(snapshotId, "snapshotId");
            sessionId = requireNonBlank(sessionId, "sessionId");
            boundary = requireNonBlank(boundary, "boundary");
        }
    }

    public record SessionSnapshot(
            String sessionId,
            long tick,
            long seedReference,
            String activeMode,
            Map<String, String> actorModeGates,
            String rulesetReference,
            boolean atQuiescentBoundary) {
        public SessionSnapshot {
            sessionId = requireNonBlank(sessionId, "sessionId");
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
            activeMode = requireNonBlank(activeMode, "activeMode");
            rulesetReference = requireNonBlank(rulesetReference, "rulesetReference");
            actorModeGates = sortedCopy(actorModeGates);
            if (!atQuiescentBoundary) throw new IllegalArgumentException("snapshot must be quiescent");
        }
    }

    public record WorldSnapshot(
            String symbol,
            double currentPrice,
            double previousPrice,
            int stockVolume,
            double lastTradePrice,
            int lastTradeVolume,
            long marketInventory,
            long marketCapacity) {
        public WorldSnapshot {
            symbol = requireNonBlank(symbol, "symbol");
            requirePositiveFinite(currentPrice, "currentPrice");
            requirePositiveFinite(previousPrice, "previousPrice");
            if (stockVolume < 0 || lastTradeVolume < 0 || marketInventory < 0 || marketCapacity < 0) {
                throw new IllegalArgumentException("world quantities must not be negative");
            }
        }
    }

    public record MarketAnalyzerSnapshot(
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
            Double previousClose,
            TechnicalIndicatorsSnapshot technicalIndicators) {
        public MarketAnalyzerSnapshot {
            if (smaPeriod <= 0 || priceHistoryCapacity < smaPeriod || rsiPeriod <= 0
                    || sumVolume < 0 || !Double.isFinite(volatility)
                    || !Double.isFinite(sumPriceVolume) || !Double.isFinite(averageGain)
                    || !Double.isFinite(averageLoss)
                    || previousClose != null && !Double.isFinite(previousClose)) {
                throw new IllegalArgumentException("invalid analyzer snapshot");
            }
            recentPriceData = List.copyOf(recentPriceData);
            recentTransactionPrices = List.copyOf(recentTransactionPrices);
            recentVolumes = List.copyOf(recentVolumes);
            gainHistory = List.copyOf(gainHistory);
            lossHistory = List.copyOf(lossHistory);
            technicalIndicators = Objects.requireNonNull(technicalIndicators, "technicalIndicators");
        }

        /** Backward-compatible constructor before derived technical state was captured. */
        public MarketAnalyzerSnapshot(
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
            this(smaPeriod, priceHistoryCapacity, recentPriceData, recentTransactionPrices,
                    recentVolumes, volatility, sumPriceVolume, sumVolume, rsiPeriod,
                    gainHistory, lossHistory, averageGain, averageLoss, rsiInitialized,
                    previousClose, TechnicalIndicatorsSnapshot.empty());
        }
    }

    /** Derived technical-indicator memory consumed by retail strategy snapshots. */
    public record TechnicalIndicatorsSnapshot(
            TechnicalIndicatorsCalculator.State state,
            double lastMacdHist,
            double lastK) {
        public TechnicalIndicatorsSnapshot {
            state = Objects.requireNonNull(state, "state");
            if (!validNaN(lastMacdHist) || !validNaN(lastK)) {
                throw new IllegalArgumentException("invalid technical indicator outputs");
            }
        }

        public static TechnicalIndicatorsSnapshot empty() {
            return new TechnicalIndicatorsSnapshot(
                    TechnicalIndicatorsCalculator.State.empty(), Double.NaN, Double.NaN);
        }

        private static boolean validNaN(double value) {
            return Double.isNaN(value) || Double.isFinite(value);
        }
    }

    public record CandleSnapshot(
            int ticksPerCandle,
            int bucket,
            double open,
            double high,
            double low,
            double close,
            long volume,
            String pattern,
            double score,
            double confidence,
            List<Candle> closedCandles) {
        public CandleSnapshot {
            if (ticksPerCandle <= 0 || bucket < -1 || volume < 0
                    || !Double.isFinite(open) || !Double.isFinite(high)
                    || !Double.isFinite(low) || !Double.isFinite(close)
                    || !Double.isFinite(score) || !Double.isFinite(confidence)) {
                throw new IllegalArgumentException("invalid candle snapshot");
            }
            pattern = requireNonBlank(pattern, "pattern");
            closedCandles = copy(closedCandles);
        }

        public record Candle(double open, double high, double low, double close, double volume) {
            public Candle {
                if (!Double.isFinite(open) || !Double.isFinite(high) || !Double.isFinite(low)
                        || !Double.isFinite(close) || !Double.isFinite(volume) || volume < 0
                        || high < low) throw new IllegalArgumentException("invalid candle");
            }
        }
    }

    public record OrderBookSnapshot(
            String matchingMode,
            double maxMarketSlippageRatio,
            long orderSequenceHighWater,
            List<WorkingOrderSnapshot> workingOrders) {
        public OrderBookSnapshot {
            matchingMode = requireNonBlank(matchingMode, "matchingMode");
            if (!Double.isFinite(maxMarketSlippageRatio) || maxMarketSlippageRatio < 0
                    || orderSequenceHighWater < 0) throw new IllegalArgumentException("invalid order book snapshot");
            workingOrders = copy(workingOrders);
        }
    }

    public record WorkingOrderSnapshot(
            String orderId,
            String ownerId,
            String accountId,
            String symbol,
            String side,
            String orderType,
            double price,
            int originalQuantity,
            int remainingQuantity,
            String status,
            long sequence,
            long logicalPlacementTick,
            long logicalAgeTicks,
            String reservationKind,
            long reservedAmount,
            boolean simulation) {
        public WorkingOrderSnapshot {
            orderId = requireNonBlank(orderId, "orderId");
            ownerId = requireNonBlank(ownerId, "ownerId");
            accountId = requireNonBlank(accountId, "accountId");
            symbol = requireNonBlank(symbol, "symbol");
            side = requireNonBlank(side, "side");
            orderType = requireNonBlank(orderType, "orderType");
            status = requireNonBlank(status, "status");
            reservationKind = requireNonBlank(reservationKind, "reservationKind");
            if (!Double.isFinite(price) || price <= 0 || originalQuantity <= 0
                    || remainingQuantity <= 0 || remainingQuantity > originalQuantity
                    || sequence <= 0 || logicalPlacementTick < -1 || logicalAgeTicks < 0
                    || reservedAmount < 0) throw new IllegalArgumentException("invalid working order snapshot");
        }
    }

    public record AccountSnapshot(
            String accountId,
            String ownerId,
            long availableCashCents,
            long frozenCashCents,
            int availableShares,
            int frozenShares,
            long auditSequence,
            List<AccountAuditEntry> auditTrail) {
        public AccountSnapshot {
            accountId = requireNonBlank(accountId, "accountId");
            ownerId = requireNonBlank(ownerId, "ownerId");
            if (availableCashCents < 0 || frozenCashCents < 0
                    || availableShares < 0 || frozenShares < 0 || auditSequence < 0) {
                throw new IllegalArgumentException("invalid account snapshot");
            }
            auditTrail = copy(auditTrail);
        }

        public long totalCashCents() { return Math.addExact(availableCashCents, frozenCashCents); }
        public int totalShares() { return Math.addExact(availableShares, frozenShares); }
    }

    public record AccountAuditEntry(
            long sequence,
            String operation,
            boolean success,
            String failureReason,
            long beforeAvailableCashCents,
            long beforeFrozenCashCents,
            int beforeAvailableShares,
            int beforeFrozenShares,
            long afterAvailableCashCents,
            long afterFrozenCashCents,
            int afterAvailableShares,
            int afterFrozenShares) {
        public AccountAuditEntry {
            if (sequence <= 0) throw new IllegalArgumentException("audit sequence must be positive");
            operation = requireNonBlank(operation, "operation");
            failureReason = failureReason == null ? "" : failureReason.strip();
            if (beforeAvailableCashCents < 0 || beforeFrozenCashCents < 0
                    || beforeAvailableShares < 0 || beforeFrozenShares < 0
                    || afterAvailableCashCents < 0 || afterFrozenCashCents < 0
                    || afterAvailableShares < 0 || afterFrozenShares < 0) {
                throw new IllegalArgumentException("audit values must not be negative");
            }
        }
    }

    public record TransactionJournalSnapshot(
            int capacity,
            List<TransactionRecordSnapshot> records) {
        public TransactionJournalSnapshot {
            if (capacity <= 0) throw new IllegalArgumentException("journal capacity must be positive");
            records = copy(records);
        }
    }

    public record TransactionRecordSnapshot(
            String transactionId,
            long tick,
            long timestamp,
            double price,
            int volume,
            String side,
            String orderType,
            String transactionType,
            String buyerId,
            String sellerId,
            String buyerAccountId,
            String sellerAccountId,
            String initiatingTraderType,
            double estimatedPrice,
            double averagePrice,
            double slippage,
            double slippagePercentage,
            int requestedVolume,
            int actualVolume,
            boolean fullyFilled,
            String failureReason,
            double preTradePrice,
            double postTradePrice,
            boolean buyerInitiated,
            String matchingMode,
            long ageMillisAtCapture) {
        public TransactionRecordSnapshot {
            transactionId = requireNonBlank(transactionId, "transactionId");
            if (tick < -1 || volume < 0 || actualVolume < 0 || requestedVolume < 0
                    || !Double.isFinite(price) || !Double.isFinite(estimatedPrice)
                    || !Double.isFinite(averagePrice) || !Double.isFinite(slippage)
                    || !Double.isFinite(slippagePercentage) || !Double.isFinite(preTradePrice)
                    || !Double.isFinite(postTradePrice) || ageMillisAtCapture < -1) {
                throw new IllegalArgumentException("invalid transaction snapshot");
            }
            side = normalizeNullable(side);
            orderType = normalizeNullable(orderType);
            transactionType = normalizeNullable(transactionType);
            buyerId = normalizeNullable(buyerId);
            sellerId = normalizeNullable(sellerId);
            buyerAccountId = normalizeNullable(buyerAccountId);
            sellerAccountId = normalizeNullable(sellerAccountId);
            initiatingTraderType = normalizeNullable(initiatingTraderType);
            failureReason = failureReason == null ? "" : failureReason.strip();
            matchingMode = normalizeNullable(matchingMode);
        }

        /** Backward-compatible constructor before relative wall-clock age was explicit. */
        public TransactionRecordSnapshot(
                String transactionId,
                long tick,
                long timestamp,
                double price,
                int volume,
                String side,
                String orderType,
                String transactionType,
                String buyerId,
                String sellerId,
                String buyerAccountId,
                String sellerAccountId,
                String initiatingTraderType,
                double estimatedPrice,
                double averagePrice,
                double slippage,
                double slippagePercentage,
                int requestedVolume,
                int actualVolume,
                boolean fullyFilled,
                String failureReason,
                double preTradePrice,
                double postTradePrice,
                boolean buyerInitiated,
                String matchingMode) {
            this(transactionId, tick, timestamp, price, volume, side, orderType, transactionType,
                    buyerId, sellerId, buyerAccountId, sellerAccountId, initiatingTraderType,
                    estimatedPrice, averagePrice, slippage, slippagePercentage, requestedVolume,
                    actualVolume, fullyFilled, failureReason, preTradePrice, postTradePrice,
                    buyerInitiated, matchingMode, -1L);
        }
    }

    public record RngSnapshot(int formatVersion, List<RngStreamSnapshot> streams) {
        public RngSnapshot {
            if (formatVersion <= 0) throw new IllegalArgumentException("RNG format must be positive");
            streams = copy(streams);
        }
    }

    public record RngStreamSnapshot(
            String streamId,
            String algorithmId,
            int algorithmVersion,
            long state,
            boolean gaussianCached,
            double gaussianNext,
            long drawCount) {
        public RngStreamSnapshot {
            streamId = requireNonBlank(streamId, "streamId");
            algorithmId = requireNonBlank(algorithmId, "algorithmId");
            if (algorithmVersion <= 0 || state < 0 || drawCount < 0 || !Double.isFinite(gaussianNext)) {
                throw new IllegalArgumentException("invalid RNG stream snapshot");
            }
        }
    }

    public record EventSnapshot(
            boolean automatic,
            int intervalTicks,
            int lastStartTick,
            long sequence,
            String requestedEventId,
            boolean cancelRequested,
            EventFrameSnapshot active,
            List<EventDefinitionSnapshot> definitions,
            List<String> history) {
        public EventSnapshot {
            // ScenarioEventEngine uses a negative pre-first-event sentinel
            // (currently -120).  Preserve that logical value instead of
            // coercing it to zero or -1 during capture.
            if (intervalTicks < 0 || sequence < 0) {
                throw new IllegalArgumentException("invalid event snapshot");
            }
            requestedEventId = normalizeNullable(requestedEventId);
            definitions = copy(definitions);
            history = copy(history);
        }
    }

    public record EventFrameSnapshot(
            String eventId,
            String title,
            String description,
            int startTick,
            int tick,
            long sequence,
            int phase) {
        public EventFrameSnapshot {
            eventId = requireNonBlank(eventId, "eventId");
            title = requireNonBlank(title, "title");
            description = description == null ? "" : description;
            if (startTick < 0 || tick < startTick || sequence <= 0 || phase <= 0) {
                throw new IllegalArgumentException("invalid event frame");
            }
        }
    }

    public record EventDefinitionSnapshot(
            String eventId,
            boolean enabled,
            int weight,
            int durationTicks,
            int phaseSwitchPercent,
            Map<String, EventImpactSnapshot> firstPhase,
            Map<String, EventImpactSnapshot> secondPhase,
            String title,
            String description) {
        public EventDefinitionSnapshot {
            eventId = requireNonBlank(eventId, "eventId");
            title = requireNonBlank(title, "title");
            description = description == null ? "" : description;
            if (weight < 0 || durationTicks <= 0 || phaseSwitchPercent <= 0) {
                throw new IllegalArgumentException("invalid event definition");
            }
            firstPhase = sortedCopy(firstPhase);
            secondPhase = sortedCopy(secondPhase);
        }

        /** Backward-compatible constructor for pre-title continuation DTOs. */
        public EventDefinitionSnapshot(
                String eventId,
                boolean enabled,
                int weight,
                int durationTicks,
                int phaseSwitchPercent,
                Map<String, EventImpactSnapshot> firstPhase,
                Map<String, EventImpactSnapshot> secondPhase) {
            this(eventId, enabled, weight, durationTicks, phaseSwitchPercent,
                    firstPhase, secondPhase, eventId, "");
        }
    }

    public record EventImpactSnapshot(
            double coverage,
            double direction,
            double activity,
            double volumeMultiplier,
            double aggression,
            double spreadMultiplier) {
        public EventImpactSnapshot {
            if (!finiteBetween(coverage, 0.0, 1.0)
                    || !finiteBetween(direction, -1.0, 1.0)
                    || !finiteBetween(activity, 0.0, 3.0)
                    || !finiteBetween(volumeMultiplier, 0.0, 3.0)
                    || !finiteBetween(aggression, 0.0, 1.0)
                    || !finiteBetween(spreadMultiplier, 0.5, 4.0)) {
                throw new IllegalArgumentException("invalid event impact snapshot");
            }
        }

        private static boolean finiteBetween(double value, double low, double high) {
            return Double.isFinite(value) && value >= low && value <= high;
        }
    }

    public record IdentitySnapshot(
            String actorId,
            String accountId,
            String family,
            String legacyTraderId,
            String legacyTraderType,
            boolean importantActor) {
        public IdentitySnapshot {
            actorId = requireNonBlank(actorId, "actorId");
            accountId = requireNonBlank(accountId, "accountId");
            family = requireNonBlank(family, "family");
            legacyTraderId = requireNonBlank(legacyTraderId, "legacyTraderId");
            legacyTraderType = requireNonBlank(legacyTraderType, "legacyTraderType");
        }
    }

    /** Bounded state affecting actor continuation; external executors are omitted. */
    public record ActorRuntimeSnapshot(
            String actorId,
            String family,
            String accountId,
            String activeMode,
            long decisionCycleCount,
            String currentGoalId,
            long lastTradeTick,
            long lastOrderTick,
            long cooldownRemainingTicks,
            String phase,
            int phaseTicks,
            boolean manualLock,
            double averageCostPrice,
            double realizedPnl,
            double peakReference,
            int consecutiveLosses,
            Map<String, Long> counters,
            ActorContinuationSnapshot continuation) {
        public ActorRuntimeSnapshot {
            actorId = requireNonBlank(actorId, "actorId");
            family = requireNonBlank(family, "family");
            accountId = requireNonBlank(accountId, "accountId");
            activeMode = requireNonBlank(activeMode, "activeMode");
            currentGoalId = normalizeNullable(currentGoalId);
            if (decisionCycleCount < 0 || lastTradeTick < -1 || lastOrderTick < -1
                    || cooldownRemainingTicks < 0 || phaseTicks < 0
                    || !Double.isFinite(averageCostPrice) || !Double.isFinite(realizedPnl)
                    || !Double.isFinite(peakReference) || consecutiveLosses < 0) {
                throw new IllegalArgumentException("invalid actor runtime snapshot");
            }
            phase = phase == null ? "" : phase.strip();
            counters = sortedLongCopy(counters);
            continuation = Objects.requireNonNull(continuation, "continuation");
        }

        /** Backward-compatible constructor before actor-specific continuation state was explicit. */
        public ActorRuntimeSnapshot(
                String actorId,
                String family,
                String accountId,
                String activeMode,
                long decisionCycleCount,
                String currentGoalId,
                long lastTradeTick,
                long lastOrderTick,
                long cooldownRemainingTicks,
                String phase,
                int phaseTicks,
                boolean manualLock,
                double averageCostPrice,
                double realizedPnl,
                double peakReference,
                int consecutiveLosses,
                Map<String, Long> counters) {
            this(actorId, family, accountId, activeMode, decisionCycleCount, currentGoalId,
                    lastTradeTick, lastOrderTick, cooldownRemainingTicks, phase, phaseTicks,
                    manualLock, averageCostPrice, realizedPnl, peakReference, consecutiveLosses,
                    counters, ActorContinuationSnapshot.empty());
        }
    }

    /**
     * Actor-owned continuation details that do not fit the shared runtime
     * counters. All time values are logical ticks or relative ages; no live
     * Clock, executor, or absolute wall-clock authority is retained.
     */
    public record ActorContinuationSnapshot(
            Map<String, Long> trackedOrderAgesMillis,
            Map<String, Long> managedOrderPlacementTicks,
            long orderManagementCounter,
            long nextEventTick,
            double targetReferencePrice,
            MarketBehaviorSnapshot marketBehavior,
            BotStrategyContinuationState botStrategy) {
        public ActorContinuationSnapshot {
            trackedOrderAgesMillis = sortedLongCopy(trackedOrderAgesMillis);
            managedOrderPlacementTicks = sortedLongCopy(managedOrderPlacementTicks);
            if (orderManagementCounter < 0 || nextEventTick < -1
                    || !Double.isFinite(targetReferencePrice) || targetReferencePrice < 0.0) {
                throw new IllegalArgumentException("invalid actor continuation snapshot");
            }
        }

        /** Backward-compatible constructor before bot strategy memory was captured. */
        public ActorContinuationSnapshot(
                Map<String, Long> trackedOrderAgesMillis,
                Map<String, Long> managedOrderPlacementTicks,
                long orderManagementCounter,
                long nextEventTick,
                double targetReferencePrice,
                MarketBehaviorSnapshot marketBehavior) {
            this(trackedOrderAgesMillis, managedOrderPlacementTicks, orderManagementCounter,
                    nextEventTick, targetReferencePrice, marketBehavior, null);
        }

        public static ActorContinuationSnapshot empty() {
            return new ActorContinuationSnapshot(Map.of(), Map.of(), 0L, -1L, 0.0, null, null);
        }
    }

    /** Relative continuation representation for MarketBehavior's wall-clock cooldown. */
    public record MarketBehaviorSnapshot(
            int timeStep,
            double marketTrend,
            double longTermMeanPrice,
            long lastOrderAgeMillis,
            long orderCooldownMillis) {
        public MarketBehaviorSnapshot {
            if (timeStep < 0 || !Double.isFinite(marketTrend)
                    || !Double.isFinite(longTermMeanPrice)
                    || lastOrderAgeMillis < -1 || orderCooldownMillis <= 0) {
                throw new IllegalArgumentException("invalid market behavior snapshot");
            }
        }
    }

    public record GoalBeliefRiskSnapshot(
            String actorId,
            String activeMode,
            GoalSnapshot actualGoal,
            GoalSnapshot terminalGoal,
            List<GoalSnapshot> goalHistory,
            GoalEvidenceSnapshot goalEvidence,
            BeliefRuntimeSnapshot beliefRuntime,
            RiskSnapshot risk,
            PendingGoalSnapshot pendingGoal) {
        public GoalBeliefRiskSnapshot {
            actorId = requireNonBlank(actorId, "actorId");
            activeMode = requireNonBlank(activeMode, "activeMode");
            goalHistory = copy(goalHistory);
            goalEvidence = Objects.requireNonNull(goalEvidence, "goalEvidence");
            beliefRuntime = Objects.requireNonNull(beliefRuntime, "beliefRuntime");
            risk = Objects.requireNonNull(risk, "risk");
        }

        /** Backward-compatible constructor before delayed Goal CREATE was explicit. */
        public GoalBeliefRiskSnapshot(
                String actorId,
                String activeMode,
                GoalSnapshot actualGoal,
                GoalSnapshot terminalGoal,
                List<GoalSnapshot> goalHistory,
                GoalEvidenceSnapshot goalEvidence,
                BeliefRuntimeSnapshot beliefRuntime,
                RiskSnapshot risk) {
            this(actorId, activeMode, actualGoal, terminalGoal, goalHistory,
                    goalEvidence, beliefRuntime, risk, null);
        }
    }

    /**
     * Actor-private delayed CREATE state.  It is a continuation boundary
     * value, not a second Goal owner; the actual AgentGoal is still created by
     * the existing mutation adapter at activationTick.
     */
    public record PendingGoalSnapshot(
            String actorId,
            String actualGoalId,
            String decisionGoalId,
            String symbol,
            String goalType,
            int baselineSettledShares,
            int targetDeltaShares,
            int proposalTick,
            int activationTick,
            String reasonCategory,
            int nextGoalSequence) {
        public PendingGoalSnapshot {
            actorId = requireNonBlank(actorId, "actorId");
            actualGoalId = requireNonBlank(actualGoalId, "actualGoalId");
            decisionGoalId = requireNonBlank(decisionGoalId, "decisionGoalId");
            symbol = requireNonBlank(symbol, "symbol");
            goalType = requireNonBlank(goalType, "goalType");
            reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
            if (baselineSettledShares < 0 || targetDeltaShares <= 0
                    || proposalTick < 0 || activationTick != proposalTick + 1
                    || nextGoalSequence <= 0) {
                throw new IllegalArgumentException("invalid pending Goal snapshot");
            }
        }
    }

    public record GoalSnapshot(
            String goalId,
            String actorId,
            String symbol,
            String goalType,
            int baselineSettledShares,
            int targetDeltaShares,
            String state,
            int createdTick,
            int activationTick,
            int updatedTick,
            String reasonCategory,
            String terminationReason,
            GoalProgressSnapshot progress) {
        public GoalSnapshot {
            goalId = requireNonBlank(goalId, "goalId");
            actorId = requireNonBlank(actorId, "actorId");
            symbol = requireNonBlank(symbol, "symbol");
            goalType = requireNonBlank(goalType, "goalType");
            state = requireNonBlank(state, "state");
            reasonCategory = reasonCategory == null ? "" : reasonCategory.strip();
            terminationReason = normalizeNullable(terminationReason);
            if (baselineSettledShares < 0 || targetDeltaShares <= 0
                    || createdTick < 0 || updatedTick < createdTick
                    || activationTick < -1) throw new IllegalArgumentException("invalid goal snapshot");
        }
    }

    public record GoalProgressSnapshot(
            long currentSettledShares,
            long progressShares,
            long remainingShares,
            long targetDeltaShares,
            boolean completed) {
        public GoalProgressSnapshot {
            if (currentSettledShares < 0 || progressShares < 0 || remainingShares < 0
                    || targetDeltaShares <= 0) throw new IllegalArgumentException("invalid goal progress");
        }
    }

    public record GoalEvidenceSnapshot(
            String activeGoalType,
            String lifecycle,
            int supportStreak,
            int supportCountWindow,
            int contradictionStreak,
            int contradictionCountWindow,
            int firstQualifyingTick,
            int lastQualifyingTick,
            int lastMeaningfulSettledProgressTick,
            int ticksSinceMeaningfulSettledProgress,
            int crossDirectionStabilizationCount,
            int conflictCount,
            int uncertaintyCount,
            int sameDirectionCooldownRemaining,
            String lastDecisionOperation,
            String lastDecisionReason,
            int lastEvaluatedTick) {
        public GoalEvidenceSnapshot {
            activeGoalType = normalizeNullable(activeGoalType);
            lifecycle = requireNonBlank(lifecycle, "lifecycle");
            lastDecisionOperation = requireNonBlank(lastDecisionOperation, "lastDecisionOperation");
            lastDecisionReason = requireNonBlank(lastDecisionReason, "lastDecisionReason");
            if (supportStreak < 0 || supportCountWindow < 0 || contradictionStreak < 0
                    || contradictionCountWindow < 0 || firstQualifyingTick < -1
                    || lastQualifyingTick < -1 || lastMeaningfulSettledProgressTick < -1
                    || ticksSinceMeaningfulSettledProgress < 0 || crossDirectionStabilizationCount < 0
                    || conflictCount < 0 || uncertaintyCount < 0 || sameDirectionCooldownRemaining < 0
                    || lastEvaluatedTick < -1) throw new IllegalArgumentException("invalid goal evidence");
        }
    }

    public record BeliefRuntimeSnapshot(
            String activeMode,
            String requestedMode,
            long lastObservationTick,
            long lastUpdateTick,
            long updateCount,
            long duplicateUpdateCount,
            List<BeliefStateSnapshot> beliefs,
            List<PendingObservationSnapshot> currentTickQueue,
            List<PendingObservationSnapshot> nextTickQueue,
            List<String> traceFingerprints) {
        public BeliefRuntimeSnapshot {
            activeMode = requireNonBlank(activeMode, "activeMode");
            requestedMode = requireNonBlank(requestedMode, "requestedMode");
            if (lastObservationTick < -1 || lastUpdateTick < -1 || updateCount < 0
                    || duplicateUpdateCount < 0) throw new IllegalArgumentException("invalid belief runtime");
            beliefs = copy(beliefs);
            currentTickQueue = copy(currentTickQueue);
            nextTickQueue = copy(nextTickQueue);
            traceFingerprints = copy(traceFingerprints);
        }
    }

    public record BeliefStateSnapshot(
            String key,
            String subject,
            String proposition,
            String category,
            String stance,
            double confidence,
            String lifecycle,
            long firstObservedTick,
            long lastEvidenceTick,
            long lastContradictedTick,
            List<String> contributors) {
        public BeliefStateSnapshot {
            key = requireNonBlank(key, "key");
            subject = requireNonBlank(subject, "subject");
            proposition = requireNonBlank(proposition, "proposition");
            category = requireNonBlank(category, "category");
            stance = requireNonBlank(stance, "stance");
            lifecycle = requireNonBlank(lifecycle, "lifecycle");
            if (!Double.isFinite(confidence) || confidence < 0 || confidence > 1
                    || firstObservedTick < -1 || lastEvidenceTick < -1 || lastContradictedTick < -1) {
                throw new IllegalArgumentException("invalid belief state");
            }
            contributors = copy(contributors);
        }
    }

    public record PendingObservationSnapshot(
            String actorId,
            String sourceIdentity,
            long sourceTick,
            long deliveryTick,
            String kind,
            String side,
            String orderType,
            double price,
            int quantity,
            boolean accepted,
            String semantic) {
        public PendingObservationSnapshot {
            actorId = requireNonBlank(actorId, "actorId");
            sourceIdentity = requireNonBlank(sourceIdentity, "sourceIdentity");
            kind = requireNonBlank(kind, "kind");
            side = requireNonBlank(side, "side");
            orderType = requireNonBlank(orderType, "orderType");
            semantic = semantic == null ? "" : semantic.strip();
            if (sourceTick < 0 || deliveryTick < sourceTick || !Double.isFinite(price)
                    || price < 0 || quantity <= 0) throw new IllegalArgumentException("invalid pending observation");
        }
    }

    public record RiskSnapshot(
            String state,
            String cause,
            String trackedGoalId,
            int lastEvaluationTick,
            int stableTicks,
            int pauseAgeTicks,
            int requiredStableTicks,
            int maxPauseTicks,
            boolean riskActive,
            boolean defensiveRequired,
            boolean recoverySafe,
            boolean resolved,
            boolean fallbackActive,
            String reasonCode) {
        public RiskSnapshot {
            state = requireNonBlank(state, "state");
            cause = requireNonBlank(cause, "cause");
            trackedGoalId = trackedGoalId == null ? "" : trackedGoalId.strip();
            reasonCode = requireNonBlank(reasonCode, "reasonCode");
            if (lastEvaluationTick < -1 || stableTicks < 0 || pauseAgeTicks < 0 || requiredStableTicks <= 0
                    || maxPauseTicks < requiredStableTicks) throw new IllegalArgumentException("invalid risk snapshot");
        }

        /** Backward-compatible constructor before lastEvaluationTick was explicit. */
        public RiskSnapshot(
                String state,
                String cause,
                String trackedGoalId,
                int stableTicks,
                int pauseAgeTicks,
                int requiredStableTicks,
                int maxPauseTicks,
                boolean riskActive,
                boolean defensiveRequired,
                boolean recoverySafe,
                boolean resolved,
                boolean fallbackActive,
                String reasonCode) {
            this(state, cause, trackedGoalId, -1, stableTicks, pauseAgeTicks,
                    requiredStableTicks, maxPauseTicks, riskActive, defensiveRequired,
                    recoverySafe, resolved, fallbackActive, reasonCode);
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }

    private static String normalizeNullable(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static void requirePositiveFinite(double value, String field) {
        if (!Double.isFinite(value) || value <= 0) throw new IllegalArgumentException(field + " must be positive and finite");
    }

    private static <K extends Comparable<? super K>, V> Map<K, V> sortedCopy(Map<K, V> values) {
        TreeMap<K, V> copy = new TreeMap<>();
        if (values != null) copy.putAll(values);
        return Map.copyOf(copy);
    }

    private static Map<String, Long> sortedLongCopy(Map<String, Long> values) {
        TreeMap<String, Long> copy = new TreeMap<>();
        if (values != null) copy.putAll(values);
        return Map.copyOf(copy);
    }
}
