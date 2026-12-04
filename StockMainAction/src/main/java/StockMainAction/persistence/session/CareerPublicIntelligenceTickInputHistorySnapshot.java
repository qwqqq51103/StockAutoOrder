package StockMainAction.persistence.session;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.CareerNamedActorInferenceEvidenceFrame;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.core.CareerCurrentQuoteDepthSource;
import StockMainAction.model.core.StockSnapshot;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import java.util.Objects;

/** Detached exact inputs delivered to the three trusted Career public-intelligence consumers. */
public final class CareerPublicIntelligenceTickInputHistorySnapshot {
    public static final int REVISION = 10;
    public static final String STABLE_INSTANCE_ID = "PRIMARY";

    public enum OwnerKind { CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY }
    public enum Origin { TRUSTED_FACTORY }
    public enum Coverage { POST_INSTALL_TICK_INPUTS_COMPLETE }
    public enum PassOutcome { NONE, COMPLETED, PREVENTED }
    public enum ProducerKind {
        CAREER_PUBLIC_MARKET_FACT_INPUT,
        CAREER_MODEL_PRE_TICK_INFERENCE_INPUT,
        CAREER_PLAYER_POST_PASS_INFERENCE_INPUT
    }
    public enum QuoteDepthSourceStatus { EXACT, UNKNOWN }
    public enum QuoteSourceStatus { EXACT, UNKNOWN }
    public enum KevinPrepareDepthDeliveryStatus { NOT_REACHED, DELIVERED }
    public enum KevinGoalPreflightDepthDeliveryStatus { NOT_REACHED, DELIVERED }
    public enum RetailOpportunityConsumerKind {
        ELITE_COORDINATOR, LOCAL_STRATEGY, KEVIN_GOAL_COORDINATOR
    }

    public record CaptureIdentity(CareerId careerId, long generation, Origin origin,
            int day, CareerTradingPhase phase, int tradingTicksCompleted,
            long phaseEpoch, long simulationTick, String symbol, long journalGeneration) {
        public CaptureIdentity {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(phase, "phase");
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            if (generation <= 0 || day <= 0 || tradingTicksCompleted < 0
                    || tradingTicksCompleted > 1_200 || phaseEpoch < 0 || simulationTick < 0
                    || symbol.isEmpty() || journalGeneration <= 0) {
                throw new IllegalArgumentException("Career tick-input capture stamp is invalid");
            }
        }
    }

    public record StreamMetadata(ProducerKind producerKind, String stableInstanceId,
            long baselineSequence, long confirmedHighWater, long eventCount,
            long installBaselineDay, long installBaselineSimulationTick,
            long completedPassCount, long preventedPassCount, List<Long> preventedPassStamps,
            long lastPassStamp,
            PassOutcome lastPassOutcome, long pendingCount, boolean inDoubt) {
        public StreamMetadata {
            Objects.requireNonNull(producerKind, "producerKind");
            Objects.requireNonNull(lastPassOutcome, "lastPassOutcome");
            stableInstanceId = Objects.requireNonNull(stableInstanceId, "stableInstanceId").strip();
            preventedPassStamps = List.copyOf(
                    Objects.requireNonNull(preventedPassStamps, "preventedPassStamps"));
            if (!STABLE_INSTANCE_ID.equals(stableInstanceId)
                    || baselineSequence < 0 || confirmedHighWater < baselineSequence
                    || eventCount < 0 || installBaselineDay < 1
                    || installBaselineSimulationTick < 0 || completedPassCount < 0
                    || preventedPassCount < 0 || lastPassStamp < 0
                    || preventedPassCount != preventedPassStamps.size()
                    || pendingCount < 0 || inDoubt) {
                throw new IllegalArgumentException("Career tick-input stream metadata is incomplete");
            }
            long previousPreventedStamp = 0L;
            for (long preventedStamp : preventedPassStamps) {
                if (preventedStamp <= previousPreventedStamp || preventedStamp > lastPassStamp) {
                    throw new IllegalArgumentException("Career prevented pass stamps are invalid");
                }
                previousPreventedStamp = preventedStamp;
            }
            if (Math.subtractExact(confirmedHighWater, baselineSequence) != eventCount
                    || completedPassCount != eventCount || pendingCount != 0
                    || ((completedPassCount == 0 && preventedPassCount == 0)
                        != (lastPassStamp == 0 && lastPassOutcome == PassOutcome.NONE))
                    || (lastPassOutcome != PassOutcome.NONE && lastPassStamp <= 0)) {
                throw new IllegalArgumentException("Career tick-input stream prefix is not contiguous");
            }
        }
    }

    public record EventKey(CareerId careerId, ProducerKind producerKind,
            String stableInstanceId, long producerSequence) {
        public EventKey {
            Objects.requireNonNull(careerId, "careerId");
            Objects.requireNonNull(producerKind, "producerKind");
            stableInstanceId = Objects.requireNonNull(stableInstanceId, "stableInstanceId").strip();
            if (!STABLE_INSTANCE_ID.equals(stableInstanceId) || producerSequence <= 0) {
                throw new IllegalArgumentException("Career tick-input event key is invalid");
            }
        }
    }

    /** Shared immutable source identity; fact key and pass stamp stay on each fact row. */
    public record QuoteDepthSourceCore(QuoteDepthSourceStatus status,
            CareerId sourceCareerId, long sourceGeneration, String sourceProducerKind,
            String sourceProducerInstance, long sourceOwnerSequence) {
        public QuoteDepthSourceCore {
            Objects.requireNonNull(status, "status");
            sourceProducerKind = Objects.requireNonNull(sourceProducerKind,
                    "sourceProducerKind").strip();
            sourceProducerInstance = Objects.requireNonNull(sourceProducerInstance,
                    "sourceProducerInstance").strip();
            if (status == QuoteDepthSourceStatus.EXACT) {
                Objects.requireNonNull(sourceCareerId, "sourceCareerId");
                if (sourceGeneration <= 0 || sourceOwnerSequence < 0
                        || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(sourceProducerKind)
                        || !"ORDER_BOOK:PRIMARY".equals(sourceProducerInstance)) {
                    throw new IllegalArgumentException("Career depth source core is invalid");
                }
            } else if (sourceCareerId != null || sourceGeneration != 0
                    || sourceOwnerSequence != -1 || !sourceProducerKind.isEmpty()
                    || !sourceProducerInstance.isEmpty()) {
                throw new IllegalArgumentException("unknown Career depth core claims a source");
            }
        }

        static QuoteDepthSourceCore fromSource(CareerCurrentQuoteDepthSource source) {
            if (source == null || source.status() != CareerCurrentQuoteDepthSource.Status.EXACT) {
                return new QuoteDepthSourceCore(QuoteDepthSourceStatus.UNKNOWN, null, 0,
                        "", "", -1);
            }
            return new QuoteDepthSourceCore(QuoteDepthSourceStatus.EXACT,
                    source.careerId(), source.generation(), source.producerKind(),
                    source.producerInstance(), source.ownerSequence());
        }
    }

    /** Internal receipt connecting one 36I fact event to its current 36J.2 depth source. */
    public static final class QuoteDepthSourceReceipt {
        private final QuoteDepthSourceCore sourceCore;
        private final EventKey factInputKey;
        private final long passStamp;

        public QuoteDepthSourceReceipt(QuoteDepthSourceStatus status,
                CareerId sourceCareerId, long sourceGeneration, String sourceProducerKind,
                String sourceProducerInstance, long sourceOwnerSequence,
                EventKey factInputKey, long passStamp) {
            this(new QuoteDepthSourceCore(status, sourceCareerId, sourceGeneration,
                    sourceProducerKind, sourceProducerInstance, sourceOwnerSequence),
                    factInputKey, passStamp);
        }

        public QuoteDepthSourceReceipt(QuoteDepthSourceCore sourceCore,
                EventKey factInputKey, long passStamp) {
            this.sourceCore = Objects.requireNonNull(sourceCore, "sourceCore");
            this.factInputKey = Objects.requireNonNull(factInputKey, "factInputKey");
            this.passStamp = passStamp;
            if (factInputKey.producerKind() != ProducerKind.CAREER_PUBLIC_MARKET_FACT_INPUT
                    || passStamp <= 0
                    || (sourceCore.status() == QuoteDepthSourceStatus.EXACT
                        && !sourceCore.sourceCareerId().equals(factInputKey.careerId()))) {
                throw new IllegalArgumentException("Career depth receipt pass identity is invalid");
            }
        }

        public QuoteDepthSourceStatus status() { return sourceCore.status(); }
        public CareerId sourceCareerId() { return sourceCore.sourceCareerId(); }
        public long sourceGeneration() { return sourceCore.sourceGeneration(); }
        public String sourceProducerKind() { return sourceCore.sourceProducerKind(); }
        public String sourceProducerInstance() { return sourceCore.sourceProducerInstance(); }
        public long sourceOwnerSequence() { return sourceCore.sourceOwnerSequence(); }
        public EventKey factInputKey() { return factInputKey; }
        public long passStamp() { return passStamp; }
        QuoteDepthSourceCore sourceCore() { return sourceCore; }

        public static QuoteDepthSourceReceipt fromSource(CareerCurrentQuoteDepthSource source,
                EventKey factInputKey, long passStamp) {
            return new QuoteDepthSourceReceipt(QuoteDepthSourceCore.fromSource(source),
                    factInputKey, passStamp);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof QuoteDepthSourceReceipt that
                    && sourceCore.equals(that.sourceCore)
                    && factInputKey.equals(that.factInputKey) && passStamp == that.passStamp;
        }

        @Override
        public int hashCode() { return Objects.hash(sourceCore, factInputKey, passStamp); }

        @Override
        public String toString() {
            return "QuoteDepthSourceReceipt[status=" + status() + ", sourceCareerId="
                    + sourceCareerId() + ", sourceGeneration=" + sourceGeneration()
                    + ", sourceProducerKind=" + sourceProducerKind()
                    + ", sourceProducerInstance=" + sourceProducerInstance()
                    + ", sourceOwnerSequence=" + sourceOwnerSequence()
                    + ", factInputKey=" + factInputKey + ", passStamp=" + passStamp + "]";
        }
    }

    /** One prior-depth sample's ordered source link within a fact input. */
    public record PriorDepthSourceReceipt(int sampleIndex, QuoteDepthSourceReceipt sourceReceipt) {
        public PriorDepthSourceReceipt {
            if (sampleIndex < 0) {
                throw new IllegalArgumentException("Career prior-depth sample index is invalid");
            }
            Objects.requireNonNull(sourceReceipt, "sourceReceipt");
        }
    }

    /** Compact per-fact receipt link; fact identity is stored once on the owning fact row. */
    public record DepthSourceLink(int sampleIndex, QuoteDepthSourceCore sourceCore) {
        public DepthSourceLink {
            if (sampleIndex < 0) {
                throw new IllegalArgumentException("Career prior-depth sample index is invalid");
            }
            Objects.requireNonNull(sourceCore, "sourceCore");
        }
    }

    /** Separate pass-aligned receipt for the selected Kevin prepare call's depth fields. */
    public record KevinPrepareDepthDelivery(long consumerTick, long passStamp,
            KevinPrepareDepthDeliveryStatus status, CareerId sourceCareerId,
            long sourceGeneration, String sourceProducerKind, String sourceProducerInstance,
            long sourceOwnerSequence, double bestBid, double bestAsk,
            int bidVolume, int askVolume) {
        public KevinPrepareDepthDelivery {
            Objects.requireNonNull(status, "status");
            sourceProducerKind = Objects.requireNonNull(sourceProducerKind,
                    "sourceProducerKind").strip();
            sourceProducerInstance = Objects.requireNonNull(sourceProducerInstance,
                    "sourceProducerInstance").strip();
            if (consumerTick <= 0 || passStamp <= 0) {
                throw new IllegalArgumentException("Kevin prepare delivery pass identity is invalid");
            }
            if (status == KevinPrepareDepthDeliveryStatus.DELIVERED) {
                Objects.requireNonNull(sourceCareerId, "sourceCareerId");
                if (sourceGeneration <= 0 || sourceOwnerSequence < 0
                        || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(sourceProducerKind)
                        || !"ORDER_BOOK:PRIMARY".equals(sourceProducerInstance)
                        || !Double.isFinite(bestBid) || bestBid < 0.0
                        || !Double.isFinite(bestAsk) || bestAsk < 0.0) {
                    throw new IllegalArgumentException("Kevin prepare depth source is invalid");
                }
            } else if (sourceCareerId != null || sourceGeneration != 0
                    || !sourceProducerKind.isEmpty() || !sourceProducerInstance.isEmpty()
                    || sourceOwnerSequence != -1 || bestBid != 0.0 || bestAsk != 0.0
                    || bidVolume != 0 || askVolume != 0) {
                throw new IllegalArgumentException("unreached Kevin delivery claims a source");
            }
        }

        public static KevinPrepareDepthDelivery notReached(long consumerTick, long passStamp) {
            return new KevinPrepareDepthDelivery(consumerTick, passStamp,
                    KevinPrepareDepthDeliveryStatus.NOT_REACHED, null, 0, "", "", -1,
                    0.0, 0.0, 0, 0);
        }
    }

    /** Separate pass-aligned receipt for Kevin's conditional Goal preflight frame delivery. */
    public record KevinGoalPreflightDepthDelivery(long consumerTick, long passStamp,
            KevinGoalPreflightDepthDeliveryStatus status, CareerId sourceCareerId,
            long sourceGeneration, String sourceProducerKind, String sourceProducerInstance,
            long sourceOwnerSequence, double bestBid, double bestAsk,
            int bidVolume, int askVolume) {
        public KevinGoalPreflightDepthDelivery {
            Objects.requireNonNull(status, "status");
            sourceProducerKind = Objects.requireNonNull(sourceProducerKind,
                    "sourceProducerKind").strip();
            sourceProducerInstance = Objects.requireNonNull(sourceProducerInstance,
                    "sourceProducerInstance").strip();
            if (consumerTick <= 0 || passStamp <= 0) {
                throw new IllegalArgumentException(
                        "Kevin Goal preflight delivery pass identity is invalid");
            }
            if (status == KevinGoalPreflightDepthDeliveryStatus.DELIVERED) {
                Objects.requireNonNull(sourceCareerId, "sourceCareerId");
                if (sourceGeneration <= 0 || sourceOwnerSequence < 0
                        || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(sourceProducerKind)
                        || !"ORDER_BOOK:PRIMARY".equals(sourceProducerInstance)
                        || !Double.isFinite(bestBid) || bestBid < 0.0
                        || !Double.isFinite(bestAsk) || bestAsk < 0.0
                        || bidVolume < 0 || askVolume < 0) {
                    throw new IllegalArgumentException(
                            "Kevin Goal preflight depth source is invalid");
                }
            } else if (sourceCareerId != null || sourceGeneration != 0
                    || !sourceProducerKind.isEmpty() || !sourceProducerInstance.isEmpty()
                    || sourceOwnerSequence != -1 || bestBid != 0.0 || bestAsk != 0.0
                    || bidVolume != 0 || askVolume != 0) {
                throw new IllegalArgumentException(
                        "unreached Kevin Goal preflight claims a source");
            }
        }

        public static KevinGoalPreflightDepthDelivery notReached(
                long consumerTick, long passStamp) {
            return new KevinGoalPreflightDepthDelivery(consumerTick, passStamp,
                    KevinGoalPreflightDepthDeliveryStatus.NOT_REACHED,
                    null, 0, "", "", -1, 0.0, 0.0, 0, 0);
        }
    }

    /** Exact shared retail-frame depth delivered to one actor's decision path. */
    public record RetailActorDepthDelivery(long consumerTick, long passStamp, int actorIndex,
            CareerId sourceCareerId, long sourceGeneration, String sourceProducerKind,
            String sourceProducerInstance, long sourceOwnerSequence, double bestBid,
            double bestAsk, int bidVolume, int askVolume) {
        public RetailActorDepthDelivery {
            Objects.requireNonNull(sourceCareerId, "sourceCareerId");
            sourceProducerKind = Objects.requireNonNull(sourceProducerKind,
                    "sourceProducerKind").strip();
            sourceProducerInstance = Objects.requireNonNull(sourceProducerInstance,
                    "sourceProducerInstance").strip();
            if (consumerTick <= 0 || passStamp <= 0 || actorIndex < 0
                    || sourceGeneration <= 0 || sourceOwnerSequence < 0
                    || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(sourceProducerKind)
                    || !"ORDER_BOOK:PRIMARY".equals(sourceProducerInstance)
                    || !Double.isFinite(bestBid) || bestBid < 0.0
                    || !Double.isFinite(bestAsk) || bestAsk < 0.0
                    || bidVolume < 0 || askVolume < 0) {
                throw new IllegalArgumentException("Career retail actor depth delivery is invalid");
            }
        }
    }

    /** Exact shared-frame depth delivered to one actual opportunity eligibility call. */
    public record RetailOpportunityDepthDelivery(long consumerTick, long passStamp,
            int invocationOrdinal, int actorIndex, RetailOpportunityConsumerKind consumerKind,
            CareerId sourceCareerId, long sourceGeneration, String sourceProducerKind,
            String sourceProducerInstance, long sourceOwnerSequence, double bestBid,
            double bestAsk, int bidVolume, int askVolume) {
        public RetailOpportunityDepthDelivery {
            Objects.requireNonNull(consumerKind, "consumerKind");
            Objects.requireNonNull(sourceCareerId, "sourceCareerId");
            sourceProducerKind = Objects.requireNonNull(sourceProducerKind,
                    "sourceProducerKind").strip();
            sourceProducerInstance = Objects.requireNonNull(sourceProducerInstance,
                    "sourceProducerInstance").strip();
            if (consumerTick <= 0 || passStamp <= 0 || invocationOrdinal < 0
                    || actorIndex < 0 || sourceGeneration <= 0 || sourceOwnerSequence < 0
                    || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(sourceProducerKind)
                    || !"ORDER_BOOK:PRIMARY".equals(sourceProducerInstance)
                    || !Double.isFinite(bestBid) || bestBid < 0.0
                    || !Double.isFinite(bestAsk) || bestAsk < 0.0
                    || bidVolume < 0 || askVolume < 0) {
                throw new IllegalArgumentException(
                        "Career retail opportunity depth delivery is invalid");
            }
            if (consumerKind == RetailOpportunityConsumerKind.KEVIN_GOAL_COORDINATOR
                    && actorIndex != 3) {
                throw new IllegalArgumentException(
                        "Kevin opportunity delivery is outside the Kevin actor slot");
            }
        }
    }

    public record ExpectedRetailOpportunityCall(int invocationOrdinal, int actorIndex,
            RetailOpportunityConsumerKind consumerKind) {
        public ExpectedRetailOpportunityCall {
            Objects.requireNonNull(consumerKind, "consumerKind");
            if (invocationOrdinal < 0 || actorIndex < 0
                    || (consumerKind == RetailOpportunityConsumerKind.KEVIN_GOAL_COORDINATOR
                        && actorIndex != 3)) {
                throw new IllegalArgumentException(
                        "Career expected opportunity call is invalid");
            }
        }
    }

    /** Per-pass source-derived call roster, including ticks with no opportunity scan. */
    public record RetailOpportunityPass(long consumerTick, long passStamp,
            boolean eligibilityTriggered, List<ExpectedRetailOpportunityCall> expectedCalls) {
        public RetailOpportunityPass {
            expectedCalls = List.copyOf(Objects.requireNonNull(expectedCalls, "expectedCalls"));
            if (consumerTick <= 0 || passStamp <= 0
                    || (!eligibilityTriggered && !expectedCalls.isEmpty())) {
                throw new IllegalArgumentException(
                        "Career retail opportunity pass plan is invalid");
            }
            int previousActor = -1;
            RetailOpportunityConsumerKind previousKind = null;
            for (int index = 0; index < expectedCalls.size(); index++) {
                ExpectedRetailOpportunityCall call = Objects.requireNonNull(
                        expectedCalls.get(index), "expected opportunity call");
                boolean repeatedActor = call.actorIndex() == previousActor;
                boolean repeatedActorIsValid = previousKind
                                == RetailOpportunityConsumerKind.LOCAL_STRATEGY
                        && call.consumerKind()
                                == RetailOpportunityConsumerKind.KEVIN_GOAL_COORDINATOR;
                if (call.invocationOrdinal() != index || call.actorIndex() < previousActor
                        || (repeatedActor && !repeatedActorIsValid)) {
                    throw new IllegalArgumentException(
                            "Career expected opportunity calls are misordered");
                }
                previousActor = call.actorIndex();
                previousKind = call.consumerKind();
            }
        }
    }

    /** Receipts produced while registering one 36I fact input. */
    public record FactSourceReceipts(QuoteDepthSourceReceipt current,
            List<PriorDepthSourceReceipt> prior) {
        public FactSourceReceipts {
            Objects.requireNonNull(current, "current");
            prior = List.copyOf(Objects.requireNonNull(prior, "prior"));
        }
    }

    /** Raw quote fields from the exact StockSnapshot consumed to build one L1 frame. */
    public record L1FactQuoteSourceReceipt(EventKey factInputKey, long generation,
            long sourceTick, long passStamp, String sourceKind, String sourceInstance,
            String sourceName, long currentPriceBits, long previousPriceBits,
            QuoteSourceStatus status) {
        public static final String SOURCE_KIND = "STOCK_SNAPSHOT";
        public static final String SOURCE_INSTANCE = "PRIMARY";

        public L1FactQuoteSourceReceipt {
            Objects.requireNonNull(factInputKey, "factInputKey");
            sourceKind = Objects.requireNonNull(sourceKind, "sourceKind").strip();
            sourceInstance = Objects.requireNonNull(sourceInstance, "sourceInstance").strip();
            Objects.requireNonNull(status, "status");
            if (generation <= 0 || sourceTick < 0 || passStamp <= 0
                    || factInputKey.producerKind() != ProducerKind.CAREER_PUBLIC_MARKET_FACT_INPUT
                    || factInputKey.producerSequence() <= 0 || sourceKind.isEmpty()
                    || sourceInstance.isEmpty()
                    || (status == QuoteSourceStatus.EXACT
                        && (!SOURCE_KIND.equals(sourceKind)
                            || !SOURCE_INSTANCE.equals(sourceInstance)))) {
                throw new IllegalArgumentException("Career L1 quote-source receipt is invalid");
            }
        }

        public static L1FactQuoteSourceReceipt fromSnapshot(StockSnapshot snapshot,
                EventKey factInputKey, long generation, long sourceTick, long passStamp) {
            Objects.requireNonNull(snapshot, "snapshot");
            return new L1FactQuoteSourceReceipt(factInputKey, generation, sourceTick, passStamp,
                    SOURCE_KIND, SOURCE_INSTANCE, snapshot.name(),
                    Double.doubleToRawLongBits(snapshot.price()),
                    Double.doubleToRawLongBits(snapshot.previousPrice()), QuoteSourceStatus.EXACT);
        }

        public static L1FactQuoteSourceReceipt unknown(EventKey factInputKey,
                long generation, long sourceTick, long passStamp) {
            return new L1FactQuoteSourceReceipt(factInputKey, generation, sourceTick, passStamp,
                    "UNKNOWN", "UNKNOWN", null, 0L, 0L, QuoteSourceStatus.UNKNOWN);
        }
    }

    /** Receipt for the exact scalar getter used by one L1 last-trade-volume field. */
    public record L1FactLastTradeVolumeSourceReceipt(EventKey factInputKey, long generation,
            long sourceTick, long passStamp, int rawValue, String sourceKind,
            String sourceInstance, QuoteSourceStatus status) {
        public static final String SOURCE_KIND = "MODEL_GET_LAST_TRADE_VOLUME";
        public static final String SOURCE_INSTANCE = "PRIMARY";

        public L1FactLastTradeVolumeSourceReceipt {
            Objects.requireNonNull(factInputKey, "factInputKey");
            sourceKind = Objects.requireNonNull(sourceKind, "sourceKind").strip();
            sourceInstance = Objects.requireNonNull(sourceInstance, "sourceInstance").strip();
            Objects.requireNonNull(status, "status");
            if (generation <= 0 || sourceTick < 0 || passStamp <= 0
                    || factInputKey.producerKind() != ProducerKind.CAREER_PUBLIC_MARKET_FACT_INPUT
                    || factInputKey.producerSequence() <= 0 || sourceKind.isEmpty()
                    || sourceInstance.isEmpty()
                    || (status == QuoteSourceStatus.EXACT
                        && (!SOURCE_KIND.equals(sourceKind)
                            || !SOURCE_INSTANCE.equals(sourceInstance)))) {
                throw new IllegalArgumentException(
                        "Career L1 last-trade-volume receipt is invalid");
            }
        }

        public static L1FactLastTradeVolumeSourceReceipt exact(EventKey factInputKey,
                long generation, long sourceTick, long passStamp, int rawValue) {
            return new L1FactLastTradeVolumeSourceReceipt(factInputKey, generation, sourceTick,
                    passStamp, rawValue, SOURCE_KIND, SOURCE_INSTANCE, QuoteSourceStatus.EXACT);
        }

        public static L1FactLastTradeVolumeSourceReceipt unknown(EventKey factInputKey,
                long generation, long sourceTick, long passStamp) {
            return new L1FactLastTradeVolumeSourceReceipt(factInputKey, generation, sourceTick,
                    passStamp, 0, "UNKNOWN", "UNKNOWN", QuoteSourceStatus.UNKNOWN);
        }
    }

    public static final class PublicMarketFactInput {
        private final EventKey key;
        private final long generation;
        private final int tradingDay;
        private final CareerTradingPhase phase;
        private final int tradingTicksCompleted;
        private final long phaseEpoch;
        private final String symbol;
        private final long consumerTick;
        private final long sourceTick;
        private final long passStamp;
        private final String sourceStatus;
        private final Coverage coverage;
        private final PublicMarketFactFrame frame;
        private final QuoteDepthSourceCore currentDepthCore;
        private final List<DepthSourceLink> priorDepthLinks;
        private final L1FactQuoteSourceReceipt quoteSourceReceipt;
        private final L1FactLastTradeVolumeSourceReceipt lastTradeVolumeSourceReceipt;

        public PublicMarketFactInput(EventKey key, long generation, int tradingDay,
                CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
                long consumerTick, long sourceTick, long passStamp, String sourceStatus,
                Coverage coverage, PublicMarketFactFrame frame,
                QuoteDepthSourceReceipt currentDepthReceipt,
                List<PriorDepthSourceReceipt> priorDepthReceipts) {
            this(key, generation, tradingDay, phase, tradingTicksCompleted, phaseEpoch, symbol,
                    consumerTick, sourceTick, passStamp, sourceStatus, coverage, frame,
                    Objects.requireNonNull(currentDepthReceipt, "currentDepthReceipt").sourceCore(),
                    compactLinks(priorDepthReceipts),
                    L1FactQuoteSourceReceipt.unknown(key, generation, sourceTick, passStamp),
                    L1FactLastTradeVolumeSourceReceipt.unknown(
                            key, generation, sourceTick, passStamp),
                    currentDepthReceipt, priorDepthReceipts);
        }

        public PublicMarketFactInput(EventKey key, long generation, int tradingDay,
                CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
                long consumerTick, long sourceTick, long passStamp, String sourceStatus,
                Coverage coverage, PublicMarketFactFrame frame,
                QuoteDepthSourceReceipt currentDepthReceipt,
                List<PriorDepthSourceReceipt> priorDepthReceipts,
                L1FactQuoteSourceReceipt quoteSourceReceipt) {
            this(key, generation, tradingDay, phase, tradingTicksCompleted, phaseEpoch, symbol,
                    consumerTick, sourceTick, passStamp, sourceStatus, coverage, frame,
                    Objects.requireNonNull(currentDepthReceipt, "currentDepthReceipt").sourceCore(),
                    compactLinks(priorDepthReceipts), quoteSourceReceipt,
                    L1FactLastTradeVolumeSourceReceipt.unknown(
                            key, generation, sourceTick, passStamp),
                    currentDepthReceipt, priorDepthReceipts);
        }

        public PublicMarketFactInput(EventKey key, long generation, int tradingDay,
                CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
                long consumerTick, long sourceTick, long passStamp, String sourceStatus,
                Coverage coverage, PublicMarketFactFrame frame,
                QuoteDepthSourceReceipt currentDepthReceipt,
                List<PriorDepthSourceReceipt> priorDepthReceipts,
                L1FactQuoteSourceReceipt quoteSourceReceipt,
                L1FactLastTradeVolumeSourceReceipt lastTradeVolumeSourceReceipt) {
            this(key, generation, tradingDay, phase, tradingTicksCompleted, phaseEpoch, symbol,
                    consumerTick, sourceTick, passStamp, sourceStatus, coverage, frame,
                    Objects.requireNonNull(currentDepthReceipt, "currentDepthReceipt").sourceCore(),
                    compactLinks(priorDepthReceipts), quoteSourceReceipt,
                    lastTradeVolumeSourceReceipt, currentDepthReceipt, priorDepthReceipts);
        }

        private PublicMarketFactInput(EventKey key, long generation, int tradingDay,
                CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
                long consumerTick, long sourceTick, long passStamp, String sourceStatus,
                Coverage coverage, PublicMarketFactFrame frame,
                QuoteDepthSourceCore currentDepthCore, List<DepthSourceLink> priorDepthLinks,
                L1FactQuoteSourceReceipt quoteSourceReceipt,
                L1FactLastTradeVolumeSourceReceipt lastTradeVolumeSourceReceipt,
                QuoteDepthSourceReceipt expandedCurrent,
                List<PriorDepthSourceReceipt> expandedPrior) {
            this.key = Objects.requireNonNull(key, "key");
            this.generation = generation;
            this.tradingDay = tradingDay;
            this.phase = Objects.requireNonNull(phase, "phase");
            this.tradingTicksCompleted = tradingTicksCompleted;
            this.phaseEpoch = phaseEpoch;
            this.symbol = Objects.requireNonNull(symbol, "symbol").strip();
            this.consumerTick = consumerTick;
            this.sourceTick = sourceTick;
            this.passStamp = passStamp;
            this.sourceStatus = Objects.requireNonNull(sourceStatus, "sourceStatus").strip();
            this.coverage = Objects.requireNonNull(coverage, "coverage");
            this.frame = Objects.requireNonNull(frame, "frame");
            this.currentDepthCore = Objects.requireNonNull(currentDepthCore, "currentDepthCore");
            this.priorDepthLinks = List.copyOf(Objects.requireNonNull(
                    priorDepthLinks, "priorDepthLinks"));
            this.quoteSourceReceipt = Objects.requireNonNull(
                    quoteSourceReceipt, "quoteSourceReceipt");
            this.lastTradeVolumeSourceReceipt = Objects.requireNonNull(
                    lastTradeVolumeSourceReceipt, "lastTradeVolumeSourceReceipt");
            validateInput(this.key, this.generation, this.phase, this.tradingTicksCompleted,
                    this.phaseEpoch, this.symbol,
                    ProducerKind.CAREER_PUBLIC_MARKET_FACT_INPUT, this.tradingDay,
                    this.consumerTick, this.sourceTick, this.passStamp, this.sourceStatus,
                    this.coverage);
            if (sourceTick != consumerTick || frame.tick() != sourceTick
                    || !"CAPTURED".equals(this.sourceStatus)
                    || !this.quoteSourceReceipt.factInputKey().equals(this.key)
                    || this.quoteSourceReceipt.generation() != this.generation
                    || this.quoteSourceReceipt.sourceTick() != this.sourceTick
                    || this.quoteSourceReceipt.passStamp() != this.passStamp
                    || !this.lastTradeVolumeSourceReceipt.factInputKey().equals(this.key)
                    || this.lastTradeVolumeSourceReceipt.generation() != this.generation
                    || this.lastTradeVolumeSourceReceipt.sourceTick() != this.sourceTick
                    || this.lastTradeVolumeSourceReceipt.passStamp() != this.passStamp
                    || this.priorDepthLinks.size()
                        != this.frame.orderBook().recentDepthSamples().size()) {
                throw new IllegalArgumentException("Career L1 input source stamp is invalid");
            }
            validateReceiptCore(this.currentDepthCore, this.key, this.passStamp,
                    this.generation);
            if (expandedCurrent != null && (!expandedCurrent.sourceCore().equals(
                    this.currentDepthCore) || !expandedCurrent.factInputKey().equals(this.key)
                    || expandedCurrent.passStamp() != this.passStamp)) {
                throw new IllegalArgumentException("Career current depth receipt is misbound");
            }
            for (int index = 0; index < this.priorDepthLinks.size(); index++) {
                DepthSourceLink link = Objects.requireNonNull(
                        this.priorDepthLinks.get(index), "priorDepthLink");
                validateReceiptCore(link.sourceCore(), this.key, this.passStamp, this.generation);
                if (link.sampleIndex() != index) {
                    throw new IllegalArgumentException(
                            "Career prior-depth input receipt is misaligned");
                }
            }
            if (expandedPrior != null) {
                List<PriorDepthSourceReceipt> checkedPrior = List.copyOf(expandedPrior);
                if (checkedPrior.size() != this.priorDepthLinks.size()) {
                    throw new IllegalArgumentException("Career prior depth link count differs");
                }
                for (int index = 0; index < checkedPrior.size(); index++) {
                    PriorDepthSourceReceipt receipt = checkedPrior.get(index);
                    DepthSourceLink link = this.priorDepthLinks.get(index);
                    if (receipt.sampleIndex() != link.sampleIndex()
                            || !receipt.sourceReceipt().sourceCore().equals(link.sourceCore())
                            || !receipt.sourceReceipt().factInputKey().equals(this.key)
                            || receipt.sourceReceipt().passStamp() != this.passStamp) {
                        throw new IllegalArgumentException("Career prior depth receipt is misbound");
                    }
                }
            }
        }

        static PublicMarketFactInput compact(EventKey key, long generation, int tradingDay,
                CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
                long consumerTick, long sourceTick, long passStamp, String sourceStatus,
                Coverage coverage, PublicMarketFactFrame frame,
                QuoteDepthSourceCore currentDepthCore, List<DepthSourceLink> priorDepthLinks,
                L1FactQuoteSourceReceipt quoteSourceReceipt,
                L1FactLastTradeVolumeSourceReceipt lastTradeVolumeSourceReceipt) {
            return new PublicMarketFactInput(key, generation, tradingDay, phase,
                    tradingTicksCompleted, phaseEpoch, symbol, consumerTick, sourceTick, passStamp,
                    sourceStatus, coverage, frame, currentDepthCore, priorDepthLinks,
                    quoteSourceReceipt, lastTradeVolumeSourceReceipt, null, null);
        }

        private static List<DepthSourceLink> compactLinks(
                List<PriorDepthSourceReceipt> priorDepthReceipts) {
            return Objects.requireNonNull(priorDepthReceipts, "priorDepthReceipts").stream()
                    .map(prior -> new DepthSourceLink(prior.sampleIndex(),
                            prior.sourceReceipt().sourceCore())).toList();
        }

        private static void validateReceiptCore(QuoteDepthSourceCore core, EventKey key,
                long passStamp, long generation) {
            if (key.producerKind() != ProducerKind.CAREER_PUBLIC_MARKET_FACT_INPUT
                    || passStamp <= 0) {
                throw new IllegalArgumentException("Career depth receipt pass identity is invalid");
            }
            if (core.status() == QuoteDepthSourceStatus.EXACT
                    && (!core.sourceCareerId().equals(key.careerId())
                        || core.sourceGeneration() != generation)) {
                throw new IllegalArgumentException("Career depth receipt generation differs");
            }
        }

        public EventKey key() { return key; }
        public long generation() { return generation; }
        public int tradingDay() { return tradingDay; }
        public CareerTradingPhase phase() { return phase; }
        public int tradingTicksCompleted() { return tradingTicksCompleted; }
        public long phaseEpoch() { return phaseEpoch; }
        public String symbol() { return symbol; }
        public long consumerTick() { return consumerTick; }
        public long sourceTick() { return sourceTick; }
        public long passStamp() { return passStamp; }
        public String sourceStatus() { return sourceStatus; }
        public Coverage coverage() { return coverage; }
        public PublicMarketFactFrame frame() { return frame; }
        public QuoteDepthSourceCore currentDepthCore() { return currentDepthCore; }
        public List<DepthSourceLink> priorDepthLinks() { return priorDepthLinks; }
        public QuoteDepthSourceReceipt currentDepthReceipt() {
            return new QuoteDepthSourceReceipt(currentDepthCore, key, passStamp);
        }
        public List<PriorDepthSourceReceipt> priorDepthReceipts() {
            return priorDepthLinks.stream().map(link -> new PriorDepthSourceReceipt(
                    link.sampleIndex(), new QuoteDepthSourceReceipt(link.sourceCore(), key,
                            passStamp))).toList();
        }
        public L1FactQuoteSourceReceipt quoteSourceReceipt() { return quoteSourceReceipt; }
        public L1FactLastTradeVolumeSourceReceipt lastTradeVolumeSourceReceipt() {
            return lastTradeVolumeSourceReceipt;
        }

        @Override
        public boolean equals(Object other) {
            if (!(other instanceof PublicMarketFactInput that)) return false;
            return generation == that.generation && tradingDay == that.tradingDay
                    && tradingTicksCompleted == that.tradingTicksCompleted
                    && phaseEpoch == that.phaseEpoch && consumerTick == that.consumerTick
                    && sourceTick == that.sourceTick && passStamp == that.passStamp
                    && key.equals(that.key) && phase == that.phase && symbol.equals(that.symbol)
                    && sourceStatus.equals(that.sourceStatus) && coverage == that.coverage
                    && frame.equals(that.frame) && currentDepthCore.equals(that.currentDepthCore)
                    && priorDepthLinks.equals(that.priorDepthLinks)
                    && quoteSourceReceipt.equals(that.quoteSourceReceipt)
                    && lastTradeVolumeSourceReceipt.equals(that.lastTradeVolumeSourceReceipt);
        }

        @Override
        public int hashCode() {
            return Objects.hash(key, generation, tradingDay, phase, tradingTicksCompleted,
                    phaseEpoch, symbol, consumerTick, sourceTick, passStamp, sourceStatus,
                    coverage, frame, currentDepthCore, priorDepthLinks, quoteSourceReceipt,
                    lastTradeVolumeSourceReceipt);
        }

        @Override
        public String toString() {
            return "PublicMarketFactInput[key=" + key + ", generation=" + generation
                    + ", tradingDay=" + tradingDay + ", phase=" + phase
                    + ", tradingTicksCompleted=" + tradingTicksCompleted
                    + ", phaseEpoch=" + phaseEpoch + ", symbol=" + symbol
                    + ", consumerTick=" + consumerTick + ", sourceTick=" + sourceTick
                    + ", passStamp=" + passStamp + ", sourceStatus=" + sourceStatus
                    + ", coverage=" + coverage + ", frame=" + frame
                    + ", currentDepthReceipt=" + currentDepthReceipt()
                    + ", priorDepthReceipts=" + priorDepthReceipts()
                    + ", quoteSourceReceipt=" + quoteSourceReceipt
                    + ", lastTradeVolumeSourceReceipt=" + lastTradeVolumeSourceReceipt + "]";
        }
    }

    public record ModelPreTickInferenceInput(EventKey key, long generation, int tradingDay,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
            long consumerTick, long sourceTick, long passStamp, String sourceStatus,
            Coverage coverage,
            CareerNamedActorInferenceEvidenceFrame frame) {
        public ModelPreTickInferenceInput {
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            sourceStatus = Objects.requireNonNull(sourceStatus, "sourceStatus").strip();
            validateInput(key, generation, phase, tradingTicksCompleted, phaseEpoch,
                    symbol, ProducerKind.CAREER_MODEL_PRE_TICK_INFERENCE_INPUT, tradingDay,
                    consumerTick, sourceTick, passStamp, sourceStatus, coverage);
            validateInferenceInput(frame, sourceTick, consumerTick, sourceStatus, false);
        }
    }

    public record PlayerPostPassInferenceInput(EventKey key, long generation, int tradingDay,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
            long consumerTick, long sourceTick, long passStamp, String sourceStatus,
            Coverage coverage,
            CareerNamedActorInferenceEvidenceFrame frame) {
        public PlayerPostPassInferenceInput {
            symbol = Objects.requireNonNull(symbol, "symbol").strip();
            sourceStatus = Objects.requireNonNull(sourceStatus, "sourceStatus").strip();
            validateInput(key, generation, phase, tradingTicksCompleted, phaseEpoch,
                    symbol, ProducerKind.CAREER_PLAYER_POST_PASS_INFERENCE_INPUT, tradingDay,
                    consumerTick, sourceTick, passStamp, sourceStatus, coverage);
            validateInferenceInput(frame, sourceTick, consumerTick, sourceStatus, true);
        }
    }

    private final CaptureIdentity identity;
    private final StreamMetadata publicMarketFacts;
    private final StreamMetadata modelPreTickInference;
    private final StreamMetadata playerPostPassInference;
    private final List<PublicMarketFactInput> publicMarketFactInputs;
    private final List<QuoteDepthSourceCore> depthSourceCoreTable;
    private final List<PublicMarketFactFrame.DepthSample> depthSampleTable;
    private final Map<QuoteDepthSourceCore, Integer> depthSourceCoreIndexes;
    private final Map<PublicMarketFactFrame.DepthSample, Integer> depthSampleIndexes;
    private final List<ModelPreTickInferenceInput> modelPreTickInferenceInputs;
    private final List<PlayerPostPassInferenceInput> playerPostPassInferenceInputs;
    private final List<KevinPrepareDepthDelivery> kevinPrepareDepthDeliveries;
    private final List<KevinGoalPreflightDepthDelivery> kevinGoalPreflightDepthDeliveries;
    private final List<RetailActorDepthDelivery> retailActorDepthDeliveries;
    private final List<RetailOpportunityDepthDelivery> retailOpportunityDepthDeliveries;
    private final List<RetailOpportunityPass> retailOpportunityPasses;

    CareerPublicIntelligenceTickInputHistorySnapshot(CaptureIdentity identity,
            StreamMetadata publicMarketFacts, StreamMetadata modelPreTickInference,
            StreamMetadata playerPostPassInference,
            List<PublicMarketFactInput> publicMarketFactInputs,
            List<ModelPreTickInferenceInput> modelPreTickInferenceInputs,
            List<PlayerPostPassInferenceInput> playerPostPassInferenceInputs,
            List<KevinPrepareDepthDelivery> kevinPrepareDepthDeliveries,
            List<KevinGoalPreflightDepthDelivery> kevinGoalPreflightDepthDeliveries,
            List<RetailActorDepthDelivery> retailActorDepthDeliveries,
            List<RetailOpportunityDepthDelivery> retailOpportunityDepthDeliveries,
            List<RetailOpportunityPass> retailOpportunityPasses) {
        this.identity = Objects.requireNonNull(identity, "identity");
        StreamMetadata factMetadata = Objects.requireNonNull(publicMarketFacts,
                "publicMarketFacts");
        this.modelPreTickInference = validateStream(modelPreTickInference,
                ProducerKind.CAREER_MODEL_PRE_TICK_INFERENCE_INPUT, modelPreTickInferenceInputs);
        this.playerPostPassInference = validateStream(playerPostPassInference,
                ProducerKind.CAREER_PLAYER_POST_PASS_INFERENCE_INPUT, playerPostPassInferenceInputs);
        LinkedHashMap<QuoteDepthSourceCore, QuoteDepthSourceCore> uniqueCores =
                new LinkedHashMap<>();
        LinkedHashMap<PublicMarketFactFrame.DepthSample, PublicMarketFactFrame.DepthSample>
                uniqueSamples = new LinkedHashMap<>();
        List<PublicMarketFactInput> compactFacts = new java.util.ArrayList<>(
                Objects.requireNonNull(publicMarketFactInputs, "publicMarketFactInputs").size());
        for (PublicMarketFactInput input : publicMarketFactInputs) {
            Objects.requireNonNull(input, "publicMarketFactInput");
            PublicMarketFactFrame compactFrame = withInternedDepthSamples(input.frame(), uniqueSamples);
            QuoteDepthSourceCore currentCore = uniqueCores.computeIfAbsent(
                    input.currentDepthCore(), core -> core);
            List<DepthSourceLink> links = new java.util.ArrayList<>(
                    input.priorDepthLinks().size());
            for (DepthSourceLink link : input.priorDepthLinks()) {
                QuoteDepthSourceCore core = uniqueCores.computeIfAbsent(
                        link.sourceCore(), value -> value);
                links.add(core == link.sourceCore() ? link
                        : new DepthSourceLink(link.sampleIndex(), core));
            }
            compactFacts.add(PublicMarketFactInput.compact(input.key(), input.generation(),
                    input.tradingDay(), input.phase(), input.tradingTicksCompleted(),
                    input.phaseEpoch(), input.symbol(), input.consumerTick(), input.sourceTick(),
                    input.passStamp(), input.sourceStatus(), input.coverage(), compactFrame,
                    currentCore, List.copyOf(links), input.quoteSourceReceipt(),
                    input.lastTradeVolumeSourceReceipt()));
        }
        this.publicMarketFactInputs = List.copyOf(compactFacts);
        this.publicMarketFacts = validateStream(factMetadata,
                ProducerKind.CAREER_PUBLIC_MARKET_FACT_INPUT, this.publicMarketFactInputs);
        this.depthSourceCoreTable = List.copyOf(uniqueCores.values());
        this.depthSampleTable = List.copyOf(uniqueSamples.values());
        this.depthSourceCoreIndexes = indexes(this.depthSourceCoreTable);
        this.depthSampleIndexes = indexes(this.depthSampleTable);
        this.modelPreTickInferenceInputs = List.copyOf(modelPreTickInferenceInputs);
        this.playerPostPassInferenceInputs = List.copyOf(playerPostPassInferenceInputs);
        this.kevinPrepareDepthDeliveries = List.copyOf(kevinPrepareDepthDeliveries);
        this.kevinGoalPreflightDepthDeliveries = List.copyOf(
                kevinGoalPreflightDepthDeliveries);
        this.retailActorDepthDeliveries = List.copyOf(retailActorDepthDeliveries);
        this.retailOpportunityDepthDeliveries = List.copyOf(
                retailOpportunityDepthDeliveries);
        this.retailOpportunityPasses = List.copyOf(retailOpportunityPasses);
        if (this.kevinPrepareDepthDeliveries.size() != this.publicMarketFactInputs.size()
                || this.kevinGoalPreflightDepthDeliveries.size()
                        != this.publicMarketFactInputs.size()
                || this.retailOpportunityPasses.size()
                        != this.publicMarketFactInputs.size()) {
            throw new IllegalArgumentException("Career Kevin delivery pass count is incomplete");
        }
        for (int index = 0; index < this.kevinPrepareDepthDeliveries.size(); index++) {
            KevinPrepareDepthDelivery delivery = Objects.requireNonNull(
                    this.kevinPrepareDepthDeliveries.get(index), "Kevin delivery");
            PublicMarketFactInput fact = this.publicMarketFactInputs.get(index);
            if (delivery.consumerTick() != fact.consumerTick()
                    || delivery.passStamp() != fact.passStamp()
                    || (delivery.status() == KevinPrepareDepthDeliveryStatus.DELIVERED
                        && !delivery.sourceCareerId().equals(identity.careerId()))) {
                throw new IllegalArgumentException("Career Kevin delivery pass is misaligned");
            }
        }
        for (int index = 0; index < this.kevinGoalPreflightDepthDeliveries.size(); index++) {
            KevinGoalPreflightDepthDelivery delivery = Objects.requireNonNull(
                    this.kevinGoalPreflightDepthDeliveries.get(index),
                    "Kevin Goal preflight delivery");
            PublicMarketFactInput fact = this.publicMarketFactInputs.get(index);
            if (delivery.consumerTick() != fact.consumerTick()
                    || delivery.passStamp() != fact.passStamp()
                    || (delivery.status() == KevinGoalPreflightDepthDeliveryStatus.DELIVERED
                        && (!delivery.sourceCareerId().equals(identity.careerId())
                            || delivery.sourceGeneration() != identity.generation()))) {
                throw new IllegalArgumentException(
                        "Career Kevin Goal preflight delivery pass is misaligned");
            }
        }
        Map<Long, RetailOpportunityPass> opportunityPassesByStamp = new HashMap<>();
        for (int index = 0; index < this.retailOpportunityPasses.size(); index++) {
            RetailOpportunityPass pass = Objects.requireNonNull(
                    this.retailOpportunityPasses.get(index), "retail opportunity pass");
            PublicMarketFactInput fact = this.publicMarketFactInputs.get(index);
            if (pass.consumerTick() != fact.consumerTick()
                    || pass.passStamp() != fact.passStamp()
                    || opportunityPassesByStamp.put(pass.passStamp(), pass) != null) {
                throw new IllegalArgumentException(
                        "Career retail opportunity pass is misaligned");
            }
        }
        Map<Long, PublicMarketFactInput> factInputsByPass = new HashMap<>();
        for (PublicMarketFactInput fact : this.publicMarketFactInputs) {
            if (factInputsByPass.put(fact.passStamp(), fact) != null) {
                throw new IllegalArgumentException("Career fact input pass is duplicated");
            }
        }
        long previousRetailPass = 0L;
        long previousRetailTick = 0L;
        int previousRetailActor = -1;
        for (RetailActorDepthDelivery delivery : this.retailActorDepthDeliveries) {
            Objects.requireNonNull(delivery, "retail actor delivery");
            PublicMarketFactInput fact = factInputsByPass.get(delivery.passStamp());
            if (delivery.passStamp() < previousRetailPass
                    || (delivery.passStamp() == previousRetailPass
                        && (delivery.consumerTick() != previousRetailTick
                            || delivery.actorIndex() <= previousRetailActor))
                    || (delivery.passStamp() > previousRetailPass
                        && delivery.consumerTick() <= previousRetailTick)
                    || fact == null || fact.consumerTick() != delivery.consumerTick()
                    || !delivery.sourceCareerId().equals(identity.careerId())
                    || delivery.sourceGeneration() != identity.generation()) {
                throw new IllegalArgumentException(
                        "Career retail actor depth deliveries are misordered or misbound");
            }
            previousRetailPass = delivery.passStamp();
            previousRetailTick = delivery.consumerTick();
            previousRetailActor = delivery.actorIndex();
        }
        long previousOpportunityPass = 0L;
        long previousOpportunityTick = 0L;
        int previousOpportunityOrdinal = -1;
        int previousOpportunityActor = -1;
        RetailOpportunityConsumerKind previousOpportunityKind = null;
        Map<Long, Integer> actualOpportunityCounts = new HashMap<>();
        for (RetailOpportunityDepthDelivery delivery : this.retailOpportunityDepthDeliveries) {
            Objects.requireNonNull(delivery, "retail opportunity delivery");
            PublicMarketFactInput fact = factInputsByPass.get(delivery.passStamp());
            RetailOpportunityPass opportunityPass =
                    opportunityPassesByStamp.get(delivery.passStamp());
            if (opportunityPass == null
                    || delivery.invocationOrdinal() >= opportunityPass.expectedCalls().size()) {
                throw new IllegalArgumentException(
                        "Career opportunity delivery has no expected call");
            }
            ExpectedRetailOpportunityCall expectedCall = opportunityPass.expectedCalls()
                    .get(delivery.invocationOrdinal());
            boolean samePass = delivery.passStamp() == previousOpportunityPass;
            boolean newPass = delivery.passStamp() > previousOpportunityPass;
            boolean repeatedActor = samePass
                    && delivery.actorIndex() == previousOpportunityActor;
            boolean repeatedActorIsValid = previousOpportunityKind
                            == RetailOpportunityConsumerKind.LOCAL_STRATEGY
                    && delivery.consumerKind()
                            == RetailOpportunityConsumerKind.KEVIN_GOAL_COORDINATOR;
            if (delivery.passStamp() < previousOpportunityPass
                    || (samePass && (delivery.consumerTick() != previousOpportunityTick
                            || delivery.invocationOrdinal() != previousOpportunityOrdinal + 1
                            || delivery.actorIndex() < previousOpportunityActor
                            || (repeatedActor && !repeatedActorIsValid)))
                    || (newPass && (delivery.consumerTick() <= previousOpportunityTick
                            || delivery.invocationOrdinal() != 0))
                    || fact == null || fact.consumerTick() != delivery.consumerTick()
                    || expectedCall.invocationOrdinal() != delivery.invocationOrdinal()
                    || expectedCall.actorIndex() != delivery.actorIndex()
                    || expectedCall.consumerKind() != delivery.consumerKind()
                    || !delivery.sourceCareerId().equals(identity.careerId())
                    || delivery.sourceGeneration() != identity.generation()) {
                throw new IllegalArgumentException(
                        "Career retail opportunity deliveries are misordered or misbound");
            }
            previousOpportunityPass = delivery.passStamp();
            previousOpportunityTick = delivery.consumerTick();
            previousOpportunityOrdinal = delivery.invocationOrdinal();
            previousOpportunityActor = delivery.actorIndex();
            previousOpportunityKind = delivery.consumerKind();
            actualOpportunityCounts.merge(delivery.passStamp(), 1, Math::addExact);
        }
        for (RetailOpportunityPass pass : this.retailOpportunityPasses) {
            if (actualOpportunityCounts.getOrDefault(pass.passStamp(), 0)
                    != pass.expectedCalls().size()) {
                throw new IllegalArgumentException(
                        "Career opportunity deliveries do not match expected calls");
            }
        }
        if (this.publicMarketFacts.installBaselineDay()
                        != this.modelPreTickInference.installBaselineDay()
                || this.publicMarketFacts.installBaselineDay()
                        != this.playerPostPassInference.installBaselineDay()
                || this.publicMarketFacts.installBaselineSimulationTick()
                        != this.modelPreTickInference.installBaselineSimulationTick()
                || this.publicMarketFacts.installBaselineSimulationTick()
                        != this.playerPostPassInference.installBaselineSimulationTick()) {
            throw new IllegalArgumentException("Career tick-input stream baselines differ");
        }
        if (this.publicMarketFacts.baselineSequence() != this.modelPreTickInference.baselineSequence()
                || this.publicMarketFacts.baselineSequence()
                        != this.playerPostPassInference.baselineSequence()
                || this.publicMarketFacts.confirmedHighWater()
                        != this.modelPreTickInference.confirmedHighWater()
                || this.publicMarketFacts.confirmedHighWater()
                        != this.playerPostPassInference.confirmedHighWater()
                || this.publicMarketFacts.preventedPassCount()
                        != this.modelPreTickInference.preventedPassCount()
                || this.publicMarketFacts.preventedPassCount()
                        != this.playerPostPassInference.preventedPassCount()
                || !this.publicMarketFacts.preventedPassStamps()
                        .equals(this.modelPreTickInference.preventedPassStamps())
                || !this.publicMarketFacts.preventedPassStamps()
                        .equals(this.playerPostPassInference.preventedPassStamps())
                || this.publicMarketFacts.lastPassStamp() != this.modelPreTickInference.lastPassStamp()
                || this.publicMarketFacts.lastPassStamp()
                        != this.playerPostPassInference.lastPassStamp()
                || this.publicMarketFacts.lastPassOutcome()
                        != this.modelPreTickInference.lastPassOutcome()
                || this.publicMarketFacts.lastPassOutcome()
                        != this.playerPostPassInference.lastPassOutcome()) {
            throw new IllegalArgumentException("Career tick-input streams do not share one pass prefix");
        }
        long expectedCurrentTick = Math.addExact(
                this.publicMarketFacts.installBaselineSimulationTick(),
                this.publicMarketFacts.eventCount());
        if (identity.simulationTick() != expectedCurrentTick) {
            throw new IllegalArgumentException("Career tick-input stream has a tick gap");
        }
        validateIdentity(identity, this.publicMarketFacts, this.publicMarketFactInputs);
        validateIdentity(identity, this.modelPreTickInference, this.modelPreTickInferenceInputs);
        validateIdentity(identity, this.playerPostPassInference, this.playerPostPassInferenceInputs);
        validateTerminalPass(this.publicMarketFacts, this.publicMarketFactInputs);
        validateTerminalPass(this.modelPreTickInference, this.modelPreTickInferenceInputs);
        validateTerminalPass(this.playerPostPassInference, this.playerPostPassInferenceInputs);
    }

    private static <T> Map<T, Integer> indexes(List<T> values) {
        Map<T, Integer> indexes = new HashMap<>();
        for (int index = 0; index < values.size(); index++) {
            if (indexes.put(values.get(index), index) != null) {
                throw new IllegalArgumentException("Career tick-input compact table is duplicated");
            }
        }
        return Collections.unmodifiableMap(indexes);
    }

    static PublicMarketFactFrame withInternedDepthSamples(PublicMarketFactFrame frame,
            Map<PublicMarketFactFrame.DepthSample, PublicMarketFactFrame.DepthSample> table) {
        Objects.requireNonNull(frame, "frame");
        Objects.requireNonNull(table, "table");
        PublicMarketFactFrame.OrderBookFacts book = frame.orderBook();
        List<PublicMarketFactFrame.DepthSample> samples =
                new java.util.ArrayList<>(book.recentDepthSamples().size());
        boolean unchanged = true;
        for (PublicMarketFactFrame.DepthSample sample : book.recentDepthSamples()) {
            PublicMarketFactFrame.DepthSample shared = table.computeIfAbsent(
                    sample, value -> value);
            samples.add(shared);
            if (shared != sample) unchanged = false;
        }
        if (unchanged) return frame;
        PublicMarketFactFrame.OrderBookFacts compactBook = new PublicMarketFactFrame.OrderBookFacts(
                book.bestBid(), book.bestAsk(), book.tickSize(), book.bidDepth(), book.askDepth(),
                book.levels(), List.copyOf(samples), book.bidAvailability(), book.askAvailability(),
                book.tickSizeAvailability(), book.bestBidVolume(), book.bestAskVolume());
        return new PublicMarketFactFrame(frame.tick(), frame.symbol(), frame.price(),
                frame.volume(), compactBook, frame.tradeFlow(), frame.candles(), frame.events());
    }

    public OwnerKind ownerKind() { return OwnerKind.CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY; }
    public int revision() { return REVISION; }
    public String stableInstanceId() { return STABLE_INSTANCE_ID; }
    public Origin origin() { return Origin.TRUSTED_FACTORY; }
    public Coverage coverage() { return Coverage.POST_INSTALL_TICK_INPUTS_COMPLETE; }
    public CaptureIdentity identity() { return identity; }
    public StreamMetadata publicMarketFacts() { return publicMarketFacts; }
    public StreamMetadata modelPreTickInference() { return modelPreTickInference; }
    public StreamMetadata playerPostPassInference() { return playerPostPassInference; }
    public List<PublicMarketFactInput> publicMarketFactInputs() { return publicMarketFactInputs; }
    List<QuoteDepthSourceCore> depthSourceCoreTable() { return depthSourceCoreTable; }
    List<PublicMarketFactFrame.DepthSample> depthSampleTable() { return depthSampleTable; }
    int depthSourceCoreIndex(QuoteDepthSourceCore core) {
        Integer index = depthSourceCoreIndexes.get(Objects.requireNonNull(core, "core"));
        if (index == null) throw new IllegalArgumentException("Career depth source core is absent");
        return index;
    }
    int depthSampleIndex(PublicMarketFactFrame.DepthSample sample) {
        Integer index = depthSampleIndexes.get(Objects.requireNonNull(sample, "sample"));
        if (index == null) throw new IllegalArgumentException("Career depth sample is absent");
        return index;
    }
    public List<ModelPreTickInferenceInput> modelPreTickInferenceInputs() {
        return modelPreTickInferenceInputs;
    }
    public List<PlayerPostPassInferenceInput> playerPostPassInferenceInputs() {
        return playerPostPassInferenceInputs;
    }

    public List<KevinPrepareDepthDelivery> kevinPrepareDepthDeliveries() {
        return kevinPrepareDepthDeliveries;
    }

    public List<KevinGoalPreflightDepthDelivery> kevinGoalPreflightDepthDeliveries() {
        return kevinGoalPreflightDepthDeliveries;
    }

    public List<RetailActorDepthDelivery> retailActorDepthDeliveries() {
        return retailActorDepthDeliveries;
    }

    public List<RetailOpportunityDepthDelivery> retailOpportunityDepthDeliveries() {
        return retailOpportunityDepthDeliveries;
    }

    public List<RetailOpportunityPass> retailOpportunityPasses() {
        return retailOpportunityPasses;
    }

    private static StreamMetadata validateStream(StreamMetadata metadata,
            ProducerKind expectedKind, List<?> events) {
        Objects.requireNonNull(metadata, "metadata");
        Objects.requireNonNull(events, "events");
        if (metadata.producerKind() != expectedKind || metadata.eventCount() != events.size()) {
            throw new IllegalArgumentException("Career tick-input stream identity or count differs");
        }
        return metadata;
    }

    private static void validateIdentity(CaptureIdentity identity,
            StreamMetadata metadata, List<? extends Object> events) {
        long expected = Math.addExact(metadata.baselineSequence(), 1L);
        long previousPassStamp = 0L;
        for (Object raw : events) {
            EventKey key;
            long passStamp;
            if (raw instanceof PublicMarketFactInput event) key = event.key();
            else if (raw instanceof ModelPreTickInferenceInput event) key = event.key();
            else if (raw instanceof PlayerPostPassInferenceInput event) key = event.key();
            else throw new IllegalArgumentException("Unknown Career tick-input event");
            if (raw instanceof PublicMarketFactInput event) passStamp = event.passStamp();
            else if (raw instanceof ModelPreTickInferenceInput event) passStamp = event.passStamp();
            else passStamp = ((PlayerPostPassInferenceInput) raw).passStamp();
            if (!identity.careerId().equals(key.careerId())
                    || !STABLE_INSTANCE_ID.equals(key.stableInstanceId())
                    || key.producerKind() != metadata.producerKind()
                    || key.producerSequence() != expected || passStamp <= previousPassStamp
                    || passStamp > metadata.lastPassStamp()) {
                throw new IllegalArgumentException("Career tick-input event prefix is invalid");
            }
            if (raw instanceof PublicMarketFactInput event
                    && (event.generation() != identity.generation()
                        || !identity.symbol().equals(event.symbol())
                        || !identity.symbol().equals(event.frame().symbol()))) {
                throw new IllegalArgumentException("Career L1 input symbol differs from capture");
            }
            if (raw instanceof ModelPreTickInferenceInput event
                    && (event.generation() != identity.generation()
                        || !identity.symbol().equals(event.symbol())
                        || (event.frame() != null && (event.frame().generation() != identity.generation()
                            || !identity.symbol().equals(event.frame().symbol()))))) {
                throw new IllegalArgumentException("Career model inference input differs from capture");
            }
            if (raw instanceof PlayerPostPassInferenceInput event
                    && (event.generation() != identity.generation()
                        || !identity.symbol().equals(event.symbol())
                        || (event.frame() != null && (event.frame().generation() != identity.generation()
                            || !identity.symbol().equals(event.frame().symbol()))))) {
                throw new IllegalArgumentException("Career player inference input differs from capture");
            }
            previousPassStamp = passStamp;
            expected = Math.addExact(expected, 1L);
        }
        if (expected - 1L != metadata.confirmedHighWater()) {
            throw new IllegalArgumentException("Career tick-input high-water differs from events");
        }
    }

    private static void validateTerminalPass(StreamMetadata metadata, List<?> events) {
        int eventIndex = 0;
        int preventedIndex = 0;
        for (long expectedPassStamp = 1L;
                expectedPassStamp <= metadata.lastPassStamp();
                expectedPassStamp = Math.addExact(expectedPassStamp, 1L)) {
            long eventPassStamp = eventIndex < events.size()
                    ? passStampOf(events.get(eventIndex)) : Long.MAX_VALUE;
            long preventedPassStamp = preventedIndex < metadata.preventedPassStamps().size()
                    ? metadata.preventedPassStamps().get(preventedIndex) : Long.MAX_VALUE;
            if (eventPassStamp == expectedPassStamp) eventIndex++;
            else if (preventedPassStamp == expectedPassStamp) preventedIndex++;
            else throw new IllegalArgumentException("Career tick-input pass outcome has a gap");
        }
        if (eventIndex != events.size()
                || preventedIndex != metadata.preventedPassStamps().size()) {
            throw new IllegalArgumentException("Career tick-input pass outcome prefix is reversed");
        }
        if (metadata.lastPassOutcome() == PassOutcome.NONE) {
            if (!events.isEmpty() || metadata.preventedPassCount() != 0) {
                throw new IllegalArgumentException("Career tick-input stream has no pass outcome");
            }
            return;
        }
        if (metadata.lastPassOutcome() == PassOutcome.COMPLETED) {
            if (events.isEmpty()) {
                throw new IllegalArgumentException("Career completed pass has no input events");
            }
            Object last = events.get(events.size() - 1);
            long lastEventPassStamp = passStampOf(last);
            if (lastEventPassStamp != metadata.lastPassStamp()) {
                throw new IllegalArgumentException("Career completed input pass stamp differs");
            }
            return;
        }
        if (metadata.preventedPassCount() <= 0
                || (!events.isEmpty()
                    && passStampOf(events.get(events.size() - 1)) >= metadata.lastPassStamp())) {
            throw new IllegalArgumentException("Career prevented pass does not follow confirmed prefix");
        }
    }

    private static long passStampOf(Object event) {
        if (event instanceof PublicMarketFactInput fact) return fact.passStamp();
        if (event instanceof ModelPreTickInferenceInput pre) return pre.passStamp();
        if (event instanceof PlayerPostPassInferenceInput post) return post.passStamp();
        throw new IllegalArgumentException("Unknown Career tick-input event");
    }

    private static void validateInput(EventKey key, long generation,
            CareerTradingPhase phase, int tradingTicksCompleted, long phaseEpoch, String symbol,
            ProducerKind expectedKind, int tradingDay, long consumerTick, long sourceTick,
            long passStamp, String sourceStatus, Coverage coverage) {
        Objects.requireNonNull(key, "key");
        Objects.requireNonNull(phase, "phase");
        symbol = Objects.requireNonNull(symbol, "symbol").strip();
        Objects.requireNonNull(coverage, "coverage");
        sourceStatus = Objects.requireNonNull(sourceStatus, "sourceStatus").strip();
        if (generation <= 0 || tradingDay <= 0 || phaseEpoch < 0
                || tradingTicksCompleted < 0 || tradingTicksCompleted > 1_200
                || symbol.isEmpty() || coverage != Coverage.POST_INSTALL_TICK_INPUTS_COMPLETE
                || key.producerKind() != expectedKind || consumerTick < 0
                || sourceTick < -1 || passStamp <= 0 || sourceStatus.isEmpty()) {
            throw new IllegalArgumentException("Career tick-input event is invalid");
        }
    }

    private static void validateInferenceInput(
            CareerNamedActorInferenceEvidenceFrame frame, long sourceTick,
            long consumerTick, String sourceStatus, boolean postPass) {
        if (frame == null) {
            if (sourceTick != -1L || !"NO_INPUT".equals(sourceStatus)) {
                throw new IllegalArgumentException("Career inference input absence is inconsistent");
            }
            return;
        }
        if (sourceTick != frame.sourceTick()
                || (postPass ? sourceTick != consumerTick : sourceTick > consumerTick - 1L)
                || !frame.status().name().equals(sourceStatus)) {
            throw new IllegalArgumentException("Career inference input source stamp is invalid");
        }
    }
}
