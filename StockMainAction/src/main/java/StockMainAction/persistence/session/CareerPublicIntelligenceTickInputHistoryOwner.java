package StockMainAction.persistence.session;

import StockMainAction.model.StockMarketModel;
import StockMainAction.application.intelligence.SimulationOwnedPublicIntelligenceJournal;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.core.CareerCurrentQuoteDepthSource;
import StockMainAction.model.intelligence.CareerNamedActorInferenceEvidenceFrame;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Private trusted-root owner for exact post-install public-intelligence consumer inputs. */
final class CareerPublicIntelligenceTickInputHistoryOwner {
    private static final String PRIMARY = CareerPublicIntelligenceTickInputHistorySnapshot.STABLE_INSTANCE_ID;

    static final class PreparedPass {
        private final long passStamp;
        private final long consumerTick;
        private final FactEntry fact;
        private final InferenceEntry preTick;
        private final InferenceEntry postPass;
        private final KevinDeliveryEntry kevinDelivery;
        private final KevinGoalPreflightDeliveryEntry kevinGoalPreflightDelivery;
        private final RetailOpportunitySelectionEntry retailOpportunitySelection;
        private final ArrayList<RetailActorDeliveryEntry> retailActorDeliveries = new ArrayList<>();
        private final ArrayList<RetailOpportunityDeliveryEntry>
                retailOpportunityDeliveries = new ArrayList<>();

        private PreparedPass(long passStamp, long consumerTick, long factSequence,
                long preTickSequence, long postPassSequence) {
            this.passStamp = passStamp;
            this.consumerTick = consumerTick;
            this.fact = new FactEntry(factSequence, consumerTick, passStamp);
            this.preTick = new InferenceEntry(preTickSequence, consumerTick, passStamp);
            this.postPass = new InferenceEntry(postPassSequence, consumerTick, passStamp);
            this.kevinDelivery = new KevinDeliveryEntry(consumerTick, passStamp);
            this.kevinGoalPreflightDelivery =
                    new KevinGoalPreflightDeliveryEntry(consumerTick, passStamp);
            this.retailOpportunitySelection =
                    new RetailOpportunitySelectionEntry(consumerTick, passStamp);
        }

        long consumerTick() { return consumerTick; }
    }

    private static final class KevinDeliveryEntry {
        private enum State { NOT_REACHED, PENDING, DELIVERED }
        private final long consumerTick;
        private final long passStamp;
        private State state = State.NOT_REACHED;
        private CareerId sourceCareerId;
        private long sourceGeneration;
        private String sourceProducerKind = "";
        private String sourceProducerInstance = "";
        private long sourceOwnerSequence = -1L;
        private double bestBid;
        private double bestAsk;
        private int bidVolume;
        private int askVolume;
        private boolean inDoubt;

        private KevinDeliveryEntry(long consumerTick, long passStamp) {
            this.consumerTick = consumerTick;
            this.passStamp = passStamp;
        }

        private void begin(CareerCurrentQuoteDepthSource source, double candidateBestBid,
                double candidateBestAsk, int candidateBidVolume, int candidateAskVolume) {
            if (state != State.NOT_REACHED || inDoubt || source == null
                    || source.status() != CareerCurrentQuoteDepthSource.Status.EXACT
                    || source.retailQuoteDepth() == null
                    || !sameDouble(source.retailQuoteDepth().bestBid(), candidateBestBid)
                    || !sameDouble(source.retailQuoteDepth().bestAsk(), candidateBestAsk)
                    || source.retailQuoteDepth().bidVolume() != candidateBidVolume
                    || source.retailQuoteDepth().askVolume() != candidateAskVolume) {
                throw new IllegalStateException("Kevin prepare depth source is not exact");
            }
            sourceCareerId = source.careerId();
            sourceGeneration = source.generation();
            sourceProducerKind = source.producerKind();
            sourceProducerInstance = source.producerInstance();
            sourceOwnerSequence = source.ownerSequence();
            bestBid = candidateBestBid;
            bestAsk = candidateBestAsk;
            bidVolume = candidateBidVolume;
            askVolume = candidateAskVolume;
            state = State.PENDING;
        }

        private void complete(double candidateBestBid, double candidateBestAsk,
                int candidateBidVolume, int candidateAskVolume) {
            if (state != State.PENDING || inDoubt
                    || !sameDouble(bestBid, candidateBestBid)
                    || !sameDouble(bestAsk, candidateBestAsk)
                    || bidVolume != candidateBidVolume || askVolume != candidateAskVolume) {
                throw new IllegalStateException("Kevin prepare depth delivery is mismatched");
            }
            state = State.DELIVERED;
        }

        private CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery
                snapshot() {
            if (inDoubt || state == State.PENDING) {
                throw new IllegalStateException("Kevin prepare depth delivery is incomplete");
            }
            if (state == State.NOT_REACHED) {
                return CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery
                        .notReached(consumerTick, passStamp);
            }
            return new CareerPublicIntelligenceTickInputHistorySnapshot
                    .KevinPrepareDepthDelivery(consumerTick, passStamp,
                            CareerPublicIntelligenceTickInputHistorySnapshot
                                    .KevinPrepareDepthDeliveryStatus.DELIVERED,
                            sourceCareerId, sourceGeneration, sourceProducerKind,
                            sourceProducerInstance, sourceOwnerSequence,
                            bestBid, bestAsk, bidVolume, askVolume);
        }

        private static boolean sameDouble(double left, double right) {
            return Double.doubleToLongBits(left) == Double.doubleToLongBits(right);
        }
    }

    private static final class KevinGoalPreflightDeliveryEntry {
        private enum State { NOT_REACHED, PENDING, DELIVERED }
        private final long consumerTick;
        private final long passStamp;
        private State state = State.NOT_REACHED;
        private CareerId sourceCareerId;
        private long sourceGeneration;
        private String sourceProducerKind = "";
        private String sourceProducerInstance = "";
        private long sourceOwnerSequence = -1L;
        private double bestBid;
        private double bestAsk;
        private int bidVolume;
        private int askVolume;
        private boolean inDoubt;

        private KevinGoalPreflightDeliveryEntry(long consumerTick, long passStamp) {
            this.consumerTick = consumerTick;
            this.passStamp = passStamp;
        }

        private void begin(CareerCurrentQuoteDepthSource source, double candidateBestBid,
                double candidateBestAsk, int candidateBidVolume, int candidateAskVolume) {
            if (state != State.NOT_REACHED || inDoubt || source == null
                    || source.status() != CareerCurrentQuoteDepthSource.Status.EXACT
                    || source.retailQuoteDepth() == null
                    || !sameDouble(source.retailQuoteDepth().bestBid(), candidateBestBid)
                    || !sameDouble(source.retailQuoteDepth().bestAsk(), candidateBestAsk)
                    || source.retailQuoteDepth().bidVolume() != candidateBidVolume
                    || source.retailQuoteDepth().askVolume() != candidateAskVolume) {
                throw new IllegalStateException("Kevin Goal preflight depth source is not exact");
            }
            sourceCareerId = source.careerId();
            sourceGeneration = source.generation();
            sourceProducerKind = source.producerKind();
            sourceProducerInstance = source.producerInstance();
            sourceOwnerSequence = source.ownerSequence();
            bestBid = candidateBestBid;
            bestAsk = candidateBestAsk;
            bidVolume = candidateBidVolume;
            askVolume = candidateAskVolume;
            state = State.PENDING;
        }

        private void complete(double candidateBestBid, double candidateBestAsk,
                int candidateBidVolume, int candidateAskVolume) {
            if (state != State.PENDING || inDoubt
                    || !sameDouble(bestBid, candidateBestBid)
                    || !sameDouble(bestAsk, candidateBestAsk)
                    || bidVolume != candidateBidVolume || askVolume != candidateAskVolume) {
                throw new IllegalStateException("Kevin Goal preflight delivery is mismatched");
            }
            state = State.DELIVERED;
        }

        private CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery
                snapshot() {
            if (inDoubt || state == State.PENDING) {
                throw new IllegalStateException(
                        "Kevin Goal preflight depth delivery is incomplete");
            }
            if (state == State.NOT_REACHED) {
                return CareerPublicIntelligenceTickInputHistorySnapshot
                        .KevinGoalPreflightDepthDelivery.notReached(consumerTick, passStamp);
            }
            return new CareerPublicIntelligenceTickInputHistorySnapshot
                    .KevinGoalPreflightDepthDelivery(consumerTick, passStamp,
                            CareerPublicIntelligenceTickInputHistorySnapshot
                                    .KevinGoalPreflightDepthDeliveryStatus.DELIVERED,
                            sourceCareerId, sourceGeneration, sourceProducerKind,
                            sourceProducerInstance, sourceOwnerSequence,
                            bestBid, bestAsk, bidVolume, askVolume);
        }

        private static boolean sameDouble(double left, double right) {
            return Double.doubleToLongBits(left) == Double.doubleToLongBits(right);
        }
    }

    private static final class RetailActorDeliveryEntry {
        private enum State { PENDING, DELIVERED }
        private final long consumerTick;
        private final long passStamp;
        private final int actorIndex;
        private State state;
        private CareerId sourceCareerId;
        private long sourceGeneration;
        private String sourceProducerKind;
        private String sourceProducerInstance;
        private long sourceOwnerSequence;
        private double bestBid;
        private double bestAsk;
        private int bidVolume;
        private int askVolume;
        private boolean inDoubt;

        private RetailActorDeliveryEntry(long consumerTick, long passStamp, int actorIndex) {
            this.consumerTick = consumerTick;
            this.passStamp = passStamp;
            this.actorIndex = actorIndex;
        }

        private void begin(CareerCurrentQuoteDepthSource source, double candidateBestBid,
                double candidateBestAsk, int candidateBidVolume, int candidateAskVolume) {
            if (state != null || inDoubt || source == null
                    || source.status() != CareerCurrentQuoteDepthSource.Status.EXACT
                    || source.retailQuoteDepth() == null
                    || !sameDouble(source.retailQuoteDepth().bestBid(), candidateBestBid)
                    || !sameDouble(source.retailQuoteDepth().bestAsk(), candidateBestAsk)
                    || source.retailQuoteDepth().bidVolume() != candidateBidVolume
                    || source.retailQuoteDepth().askVolume() != candidateAskVolume) {
                throw new IllegalStateException("Retail actor depth source is not exact");
            }
            sourceCareerId = source.careerId();
            sourceGeneration = source.generation();
            sourceProducerKind = source.producerKind();
            sourceProducerInstance = source.producerInstance();
            sourceOwnerSequence = source.ownerSequence();
            bestBid = candidateBestBid;
            bestAsk = candidateBestAsk;
            bidVolume = candidateBidVolume;
            askVolume = candidateAskVolume;
            state = State.PENDING;
        }

        private void complete(double candidateBestBid, double candidateBestAsk,
                int candidateBidVolume, int candidateAskVolume) {
            if (state != State.PENDING || inDoubt
                    || !sameDouble(bestBid, candidateBestBid)
                    || !sameDouble(bestAsk, candidateBestAsk)
                    || bidVolume != candidateBidVolume || askVolume != candidateAskVolume) {
                throw new IllegalStateException("Retail actor depth delivery is mismatched");
            }
            state = State.DELIVERED;
        }

        private CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery
                snapshot() {
            if (inDoubt || state != State.DELIVERED) {
                throw new IllegalStateException("Retail actor depth delivery is incomplete");
            }
            return new CareerPublicIntelligenceTickInputHistorySnapshot
                    .RetailActorDepthDelivery(consumerTick, passStamp, actorIndex,
                            sourceCareerId, sourceGeneration, sourceProducerKind,
                            sourceProducerInstance, sourceOwnerSequence,
                            bestBid, bestAsk, bidVolume, askVolume);
        }

        private static boolean sameDouble(double left, double right) {
            return Double.doubleToLongBits(left) == Double.doubleToLongBits(right);
        }
    }

    private static final class RetailOpportunityDeliveryEntry {
        private enum State { PENDING, DELIVERED }
        private final long consumerTick;
        private final long passStamp;
        private final int invocationOrdinal;
        private final int actorIndex;
        private final CareerPublicIntelligenceTickInputHistorySnapshot
                .RetailOpportunityConsumerKind consumerKind;
        private CareerId sourceCareerId;
        private long sourceGeneration;
        private String sourceProducerKind;
        private String sourceProducerInstance;
        private long sourceOwnerSequence;
        private double bestBid;
        private double bestAsk;
        private int bidVolume;
        private int askVolume;
        private State state;
        private boolean inDoubt;

        private RetailOpportunityDeliveryEntry(long consumerTick, long passStamp,
                int invocationOrdinal, int actorIndex,
                CareerPublicIntelligenceTickInputHistorySnapshot
                        .RetailOpportunityConsumerKind consumerKind) {
            this.consumerTick = consumerTick;
            this.passStamp = passStamp;
            this.invocationOrdinal = invocationOrdinal;
            this.actorIndex = actorIndex;
            this.consumerKind = consumerKind;
        }

        private void begin(CareerCurrentQuoteDepthSource source, double candidateBestBid,
                double candidateBestAsk, int candidateBidVolume, int candidateAskVolume) {
            if (state != null || inDoubt || source == null
                    || source.status() != CareerCurrentQuoteDepthSource.Status.EXACT
                    || source.retailQuoteDepth() == null
                    || !sameDouble(source.retailQuoteDepth().bestBid(), candidateBestBid)
                    || !sameDouble(source.retailQuoteDepth().bestAsk(), candidateBestAsk)
                    || source.retailQuoteDepth().bidVolume() != candidateBidVolume
                    || source.retailQuoteDepth().askVolume() != candidateAskVolume) {
                throw new IllegalStateException(
                        "Retail opportunity depth source is not exact");
            }
            sourceCareerId = source.careerId();
            sourceGeneration = source.generation();
            sourceProducerKind = source.producerKind();
            sourceProducerInstance = source.producerInstance();
            sourceOwnerSequence = source.ownerSequence();
            bestBid = candidateBestBid;
            bestAsk = candidateBestAsk;
            bidVolume = candidateBidVolume;
            askVolume = candidateAskVolume;
            state = State.PENDING;
        }

        private void complete(double candidateBestBid, double candidateBestAsk,
                int candidateBidVolume, int candidateAskVolume) {
            if (state != State.PENDING || inDoubt
                    || !sameDouble(bestBid, candidateBestBid)
                    || !sameDouble(bestAsk, candidateBestAsk)
                    || bidVolume != candidateBidVolume || askVolume != candidateAskVolume) {
                throw new IllegalStateException(
                        "Retail opportunity depth delivery is mismatched");
            }
            state = State.DELIVERED;
        }

        private CareerPublicIntelligenceTickInputHistorySnapshot
                .RetailOpportunityDepthDelivery snapshot() {
            if (inDoubt || state != State.DELIVERED) {
                throw new IllegalStateException(
                        "Retail opportunity depth delivery is incomplete");
            }
            return new CareerPublicIntelligenceTickInputHistorySnapshot
                    .RetailOpportunityDepthDelivery(consumerTick, passStamp,
                            invocationOrdinal, actorIndex, consumerKind, sourceCareerId,
                            sourceGeneration, sourceProducerKind, sourceProducerInstance,
                            sourceOwnerSequence, bestBid, bestAsk, bidVolume, askVolume);
        }

        private static boolean sameDouble(double left, double right) {
            return Double.doubleToLongBits(left) == Double.doubleToLongBits(right);
        }
    }

    private static final class RetailOpportunitySelectionEntry {
        private enum State { NOT_REACHED, ACTIVE, COMPLETED }
        private final long consumerTick;
        private final long passStamp;
        private final ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot
                .ExpectedRetailOpportunityCall> expectedCalls = new ArrayList<>();
        private State state = State.NOT_REACHED;
        private boolean eligibilityTriggered;
        private boolean inDoubt;

        private RetailOpportunitySelectionEntry(long consumerTick, long passStamp) {
            this.consumerTick = consumerTick;
            this.passStamp = passStamp;
        }

        private void begin(boolean candidateEligibilityTriggered,
                List<CareerPublicIntelligenceTickInputHistorySnapshot
                        .ExpectedRetailOpportunityCall> candidateExpectedCalls) {
            Objects.requireNonNull(candidateExpectedCalls, "candidateExpectedCalls");
            if (state != State.NOT_REACHED || inDoubt
                    || (!candidateEligibilityTriggered && !candidateExpectedCalls.isEmpty())) {
                throw new IllegalStateException(
                        "Career opportunity selection pass has already begun or is invalid");
            }
            new CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass(
                    consumerTick, passStamp, candidateEligibilityTriggered,
                    candidateExpectedCalls);
            expectedCalls.ensureCapacity(Math.addExact(candidateExpectedCalls.size(), 1));
            expectedCalls.addAll(candidateExpectedCalls);
            eligibilityTriggered = candidateEligibilityTriggered;
            state = State.ACTIVE;
        }

        private void expectKevinFollowUp(
                List<RetailOpportunityDeliveryEntry> deliveries) {
            if (state != State.ACTIVE || inDoubt || expectedCalls.isEmpty()) {
                throw new IllegalStateException(
                        "Kevin opportunity follow-up has no active primary call");
            }
            int primaryIndex = -1;
            for (int index = 0; index < expectedCalls.size(); index++) {
                CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall call =
                        expectedCalls.get(index);
                if (call.actorIndex() == 3 && call.consumerKind()
                        == CareerPublicIntelligenceTickInputHistorySnapshot
                                .RetailOpportunityConsumerKind.LOCAL_STRATEGY) {
                    primaryIndex = index;
                    break;
                }
            }
            if (primaryIndex < 0 || deliveries.isEmpty()
                    || deliveries.get(deliveries.size() - 1).actorIndex != 3
                    || deliveries.get(deliveries.size() - 1).consumerKind
                            != CareerPublicIntelligenceTickInputHistorySnapshot
                                    .RetailOpportunityConsumerKind.LOCAL_STRATEGY
                    || deliveries.get(deliveries.size() - 1).state
                            != RetailOpportunityDeliveryEntry.State.DELIVERED
                    || expectedCalls.stream().anyMatch(call -> call.actorIndex() == 3
                            && call.consumerKind() == CareerPublicIntelligenceTickInputHistorySnapshot
                                    .RetailOpportunityConsumerKind.KEVIN_GOAL_COORDINATOR)) {
                throw new IllegalStateException(
                        "Kevin opportunity follow-up roster is invalid");
            }
            expectedCalls.add(primaryIndex + 1,
                    new CareerPublicIntelligenceTickInputHistorySnapshot
                            .ExpectedRetailOpportunityCall(primaryIndex + 1, 3,
                                    CareerPublicIntelligenceTickInputHistorySnapshot
                                            .RetailOpportunityConsumerKind
                                                    .KEVIN_GOAL_COORDINATOR));
            for (int index = primaryIndex + 2; index < expectedCalls.size(); index++) {
                CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall call =
                        expectedCalls.get(index);
                expectedCalls.set(index, new CareerPublicIntelligenceTickInputHistorySnapshot
                        .ExpectedRetailOpportunityCall(index, call.actorIndex(),
                                call.consumerKind()));
            }
        }

        private void complete(List<RetailOpportunityDeliveryEntry> deliveries) {
            if (state != State.ACTIVE || inDoubt || deliveries.size() != expectedCalls.size()) {
                throw new IllegalStateException(
                        "Career opportunity selection did not consume its expected calls");
            }
            for (int index = 0; index < deliveries.size(); index++) {
                RetailOpportunityDeliveryEntry delivery = deliveries.get(index);
                CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall expected =
                        expectedCalls.get(index);
                if (delivery.state != RetailOpportunityDeliveryEntry.State.DELIVERED
                        || delivery.inDoubt || delivery.invocationOrdinal != index
                        || delivery.actorIndex != expected.actorIndex()
                        || delivery.consumerKind != expected.consumerKind()) {
                    throw new IllegalStateException(
                            "Career opportunity selection receipt differs from its roster");
                }
            }
            state = State.COMPLETED;
        }

        private CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass snapshot() {
            if (state != State.COMPLETED || inDoubt) {
                throw new IllegalStateException(
                        "Career opportunity selection pass is incomplete");
            }
            return new CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass(
                    consumerTick, passStamp, eligibilityTriggered, expectedCalls);
        }
    }

    private abstract static class PendingEntry {
        final long sequence;
        final long consumerTick;
        final long passStamp;
        int tradingDay;
        long generation;
        CareerTradingPhase phase;
        int tradingTicksCompleted;
        long phaseEpoch;
        String symbol;
        CareerPublicIntelligenceTickInputHistorySnapshot.Coverage coverage;
        long sourceTick = -1L;
        String sourceStatus;
        boolean recorded;
        boolean confirmed;
        boolean inDoubt;

        PendingEntry(long sequence, long consumerTick, long passStamp) {
            this.sequence = sequence;
            this.consumerTick = consumerTick;
            this.passStamp = passStamp;
        }
    }

    private static final class FactEntry extends PendingEntry {
        PublicMarketFactFrame frame;
        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore currentDepthCore;
        CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt
                quoteSourceReceipt;
        CareerPublicIntelligenceTickInputHistorySnapshot.L1FactLastTradeVolumeSourceReceipt
                lastTradeVolumeSourceReceipt;
        List<CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink> priorDepthLinks;

        FactEntry(long sequence, long consumerTick, long passStamp) {
            super(sequence, consumerTick, passStamp);
        }
    }

    private static final class InferenceEntry extends PendingEntry {
        CareerNamedActorInferenceEvidenceFrame frame;

        InferenceEntry(long sequence, long consumerTick, long passStamp) {
            super(sequence, consumerTick, passStamp);
        }
    }

    private final StockMarketModel model;
    private final SimulationOwnedPublicIntelligenceJournal journal;
    private final CareerId careerId;
    private final long generation;
    private final String symbol;
    private final int installBaselineDay;
    private final long installBaselineSimulationTick;
    private final boolean detachedRestoreProjection;
    private final CareerPublicIntelligenceTickInputHistorySnapshot detachedSourceSnapshot;
    private final ArrayList<FactEntry> publicMarketFacts = new ArrayList<>();
    private final Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore> depthSourceCores =
                    new HashMap<>();
    private final Map<PublicMarketFactFrame.DepthSample, PublicMarketFactFrame.DepthSample>
            depthSamples = new HashMap<>();
    private Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore>
            detachedReboundDepthCores = Map.of();
    private final ArrayList<InferenceEntry> modelPreTickInference = new ArrayList<>();
    private final ArrayList<InferenceEntry> playerPostPassInference = new ArrayList<>();
    private final ArrayList<KevinDeliveryEntry> kevinPrepareDepthDeliveries = new ArrayList<>();
    private final ArrayList<KevinGoalPreflightDeliveryEntry>
            kevinGoalPreflightDepthDeliveries = new ArrayList<>();
    private final ArrayList<RetailActorDeliveryEntry> retailActorDepthDeliveries = new ArrayList<>();
    private final ArrayList<RetailOpportunityDeliveryEntry>
            retailOpportunityDepthDeliveries = new ArrayList<>();
    private final ArrayList<RetailOpportunitySelectionEntry>
            retailOpportunitySelectionPasses = new ArrayList<>();
    private final ArrayList<Long> preventedPassStamps = new ArrayList<>();
    private long publicMarketFactHighWater;
    private long modelPreTickHighWater;
    private long playerPostPassHighWater;
    private long completedPassCount;
    private long preventedPassCount;
    private long lastPassStamp;
    private CareerPublicIntelligenceTickInputHistorySnapshot.PassOutcome lastPassOutcome =
            CareerPublicIntelligenceTickInputHistorySnapshot.PassOutcome.NONE;
    private PreparedPass active;
    private boolean inDoubt;

    CareerPublicIntelligenceTickInputHistoryOwner(StockMarketModel model,
            SimulationOwnedPublicIntelligenceJournal journal, CareerId careerId,
            long generation, String symbol, CareerTradingDaySnapshot installDay,
            long installBaselineSimulationTick) {
        this(model, journal, careerId, generation, symbol,
                Objects.requireNonNull(installDay, "installDay").day(),
                installBaselineSimulationTick, installBaselineSimulationTick, false, null);
    }

    private CareerPublicIntelligenceTickInputHistoryOwner(StockMarketModel model,
            SimulationOwnedPublicIntelligenceJournal journal, CareerId careerId,
            long generation, String symbol, int installBaselineDay,
            long installBaselineSimulationTick, long expectedCurrentSimulationTick,
            boolean detachedRestoreProjection,
            CareerPublicIntelligenceTickInputHistorySnapshot detachedSourceSnapshot) {
        this.model = Objects.requireNonNull(model, "model");
        this.journal = Objects.requireNonNull(journal, "journal");
        this.careerId = Objects.requireNonNull(careerId, "careerId");
        this.symbol = Objects.requireNonNull(symbol, "symbol").strip();
        this.generation = generation;
        if (generation <= 0 || this.symbol.isEmpty() || journal.generation() != generation
                || !journal.symbol().equals(this.symbol)
                || installBaselineDay < 1
                || installBaselineSimulationTick < 0
                || expectedCurrentSimulationTick < installBaselineSimulationTick
                || expectedCurrentSimulationTick != model.getTimeStep()
                || detachedRestoreProjection != (detachedSourceSnapshot != null)
                || !model.isCareerSession() || !model.isCareerInformationRestricted()) {
            throw new IllegalArgumentException("trusted Career tick-input owner binding is invalid");
        }
        this.installBaselineDay = installBaselineDay;
        this.installBaselineSimulationTick = installBaselineSimulationTick;
        this.detachedRestoreProjection = detachedRestoreProjection;
        this.detachedSourceSnapshot = detachedSourceSnapshot;
    }

    static CareerPublicIntelligenceTickInputHistoryOwner restoreDetachedProjection(
            StockMarketModel model, SimulationOwnedPublicIntelligenceJournal journal,
            CareerPublicIntelligenceTickInputHistorySnapshot source,
            GameSessionRuntime.CareerPublicIntelligenceTickInputHistoryRestorePermit permit) {
        return restoreDetachedProjection(model, journal, source, source, permit);
    }

    static CareerPublicIntelligenceTickInputHistoryOwner restoreDetachedProjection(
            StockMarketModel model, SimulationOwnedPublicIntelligenceJournal journal,
            CareerPublicIntelligenceTickInputHistorySnapshot source,
            CareerPublicIntelligenceTickInputHistorySnapshot decoded,
            GameSessionRuntime.CareerPublicIntelligenceTickInputHistoryRestorePermit permit) {
        Objects.requireNonNull(model, "model");
        Objects.requireNonNull(journal, "journal");
        Objects.requireNonNull(source, "source");
        Objects.requireNonNull(decoded, "decoded");
        Objects.requireNonNull(permit, "permit");
        if (!CareerPublicIntelligenceTickInputHistoryBinaryCodec.hasSameEncoding(source, decoded)) {
            throw new IllegalArgumentException("Career tick-input codec changed source evidence");
        }
        long targetGeneration = permit.targetGenerationFor(model, journal, source);
        CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity identity = decoded.identity();
        CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata facts =
                decoded.publicMarketFacts();
        CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata preTick =
                decoded.modelPreTickInference();
        CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata postPass =
                decoded.playerPostPassInference();
        int baselineDay = Math.toIntExact(facts.installBaselineDay());
        long baselineTick = facts.installBaselineSimulationTick();
        long sourceGeneration = identity.generation();
        long expectedTargetGeneration;
        try {
            expectedTargetGeneration = Math.addExact(sourceGeneration, 1L);
        } catch (ArithmeticException overflow) {
            throw new IllegalArgumentException(
                    "Career tick-input generation cannot be advanced", overflow);
        }
        if (source.revision() != CareerPublicIntelligenceTickInputHistorySnapshot.REVISION
                || source.ownerKind() != CareerPublicIntelligenceTickInputHistorySnapshot.OwnerKind
                .CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY
                || source.origin() != CareerPublicIntelligenceTickInputHistorySnapshot.Origin
                .TRUSTED_FACTORY
                || !CareerPublicIntelligenceTickInputHistorySnapshot.STABLE_INSTANCE_ID.equals(
                        source.stableInstanceId())
                || source.coverage() != CareerPublicIntelligenceTickInputHistorySnapshot.Coverage
                .POST_INSTALL_TICK_INPUTS_COMPLETE
                || identity.phase() != CareerTradingPhase.AFTER_MARKET
                || identity.tradingTicksCompleted() != 1_200
                || identity.journalGeneration() != sourceGeneration
                || targetGeneration != expectedTargetGeneration
                || identity.simulationTick() != model.getTimeStep()
                || identity.simulationTick() != journal.metrics().lastProducedSimulationTick()
                || identity.careerId() == null
                || identity.symbol().isEmpty()
                || !identity.symbol().equals(journal.symbol())
                || journal.generation() != targetGeneration
                || !validRestoredStream(facts,
                        CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                                .CAREER_PUBLIC_MARKET_FACT_INPUT,
                        decoded.publicMarketFactInputs().size())
                || !validRestoredStream(preTick,
                        CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                                .CAREER_MODEL_PRE_TICK_INFERENCE_INPUT,
                        decoded.modelPreTickInferenceInputs().size())
                || !validRestoredStream(postPass,
                        CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                                .CAREER_PLAYER_POST_PASS_INFERENCE_INPUT,
                        decoded.playerPostPassInferenceInputs().size())
                || baselineDay != preTick.installBaselineDay()
                || baselineDay != postPass.installBaselineDay()
                || baselineTick != preTick.installBaselineSimulationTick()
                || baselineTick != postPass.installBaselineSimulationTick()
                || !samePassMetadata(facts, preTick)
                || !samePassMetadata(facts, postPass)
                || Math.addExact(baselineTick, facts.eventCount()) != identity.simulationTick()) {
            throw new IllegalArgumentException(
                    "Career tick-input source snapshot is not restorable");
        }

        CareerPublicIntelligenceTickInputHistoryOwner restored =
                new CareerPublicIntelligenceTickInputHistoryOwner(model, journal,
                        identity.careerId(), targetGeneration, identity.symbol(), baselineDay,
                        baselineTick, identity.simulationTick(), true, source);
        restored.copySourceRowsIntoTargetProjection(decoded, sourceGeneration, targetGeneration);
        if (!restored.matchesDetachedProjectionRows(sourceGeneration, targetGeneration)) {
            throw new IllegalArgumentException(
                    "Career tick-input decoded projection failed its pre-install readback");
        }
        permit.consumeFor(restored, source);
        return restored;
    }

    private static boolean validRestoredStream(
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata metadata,
            CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind expectedKind,
            int rowCount) {
        return metadata != null && metadata.producerKind() == expectedKind
                && CareerPublicIntelligenceTickInputHistorySnapshot.STABLE_INSTANCE_ID.equals(
                        metadata.stableInstanceId())
                && metadata.eventCount() == rowCount && metadata.pendingCount() == 0
                && !metadata.inDoubt()
                && Math.subtractExact(metadata.confirmedHighWater(), metadata.baselineSequence())
                        == rowCount;
    }

    private static boolean samePassMetadata(
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata left,
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata right) {
        return left.completedPassCount() == right.completedPassCount()
                && left.preventedPassCount() == right.preventedPassCount()
                && left.preventedPassStamps().equals(right.preventedPassStamps())
                && left.lastPassStamp() == right.lastPassStamp()
                && left.lastPassOutcome() == right.lastPassOutcome();
    }

    private void copySourceRowsIntoTargetProjection(
            CareerPublicIntelligenceTickInputHistorySnapshot source,
            long sourceGeneration, long targetGeneration) {
        detachedReboundDepthCores = rebindDepthSourceCoreTable(
                source.depthSourceCoreTable(), sourceGeneration, targetGeneration,
                source.identity().careerId());
        for (CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput input
                : source.publicMarketFactInputs()) {
            requireSourceGeneration(input.generation(), sourceGeneration);
            FactEntry entry = new FactEntry(input.key().producerSequence(),
                    input.consumerTick(), input.passStamp());
            copyInputStamp(entry, input.tradingDay(), targetGeneration, input.phase(),
                    input.tradingTicksCompleted(), input.phaseEpoch(), input.symbol(),
                    input.sourceTick(), input.sourceStatus(), input.coverage());
            entry.frame = internDepthSamples(input.frame());
            entry.currentDepthCore = requireReboundDepthCore(
                    detachedReboundDepthCores, input.currentDepthCore());
            entry.priorDepthLinks = input.priorDepthLinks().stream()
                    .map(link -> reboundDepthLink(link, detachedReboundDepthCores))
                    .toList();
            entry.quoteSourceReceipt = rebindQuoteReceipt(input.quoteSourceReceipt(),
                    sourceGeneration, targetGeneration, input.key());
            entry.lastTradeVolumeSourceReceipt = rebindVolumeReceipt(
                    input.lastTradeVolumeSourceReceipt(), sourceGeneration,
                    targetGeneration, input.key());
            confirmRestoredEntry(entry);
            publicMarketFacts.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput input
                : source.modelPreTickInferenceInputs()) {
            requireSourceGeneration(input.generation(), sourceGeneration);
            InferenceEntry entry = new InferenceEntry(input.key().producerSequence(),
                    input.consumerTick(), input.passStamp());
            copyInputStamp(entry, input.tradingDay(), targetGeneration, input.phase(),
                    input.tradingTicksCompleted(), input.phaseEpoch(), input.symbol(),
                    input.sourceTick(), input.sourceStatus(), input.coverage());
            entry.frame = rebindInferenceFrame(input.frame(), sourceGeneration,
                    targetGeneration);
            confirmRestoredEntry(entry);
            modelPreTickInference.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput input
                : source.playerPostPassInferenceInputs()) {
            requireSourceGeneration(input.generation(), sourceGeneration);
            InferenceEntry entry = new InferenceEntry(input.key().producerSequence(),
                    input.consumerTick(), input.passStamp());
            copyInputStamp(entry, input.tradingDay(), targetGeneration, input.phase(),
                    input.tradingTicksCompleted(), input.phaseEpoch(), input.symbol(),
                    input.sourceTick(), input.sourceStatus(), input.coverage());
            entry.frame = rebindInferenceFrame(input.frame(), sourceGeneration,
                    targetGeneration);
            confirmRestoredEntry(entry);
            playerPostPassInference.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery delivery
                : source.kevinPrepareDepthDeliveries()) {
            KevinDeliveryEntry entry = new KevinDeliveryEntry(
                    delivery.consumerTick(), delivery.passStamp());
            if (delivery.status()
                    == CareerPublicIntelligenceTickInputHistorySnapshot
                            .KevinPrepareDepthDeliveryStatus.DELIVERED) {
                requireDeliveredSource(delivery.sourceCareerId(), delivery.sourceGeneration(),
                        sourceGeneration, source.identity().careerId());
                entry.state = KevinDeliveryEntry.State.DELIVERED;
                entry.sourceCareerId = delivery.sourceCareerId();
                entry.sourceGeneration = targetGeneration;
                entry.sourceProducerKind = delivery.sourceProducerKind();
                entry.sourceProducerInstance = delivery.sourceProducerInstance();
                entry.sourceOwnerSequence = delivery.sourceOwnerSequence();
                entry.bestBid = delivery.bestBid();
                entry.bestAsk = delivery.bestAsk();
                entry.bidVolume = delivery.bidVolume();
                entry.askVolume = delivery.askVolume();
            }
            kevinPrepareDepthDeliveries.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery delivery
                : source.kevinGoalPreflightDepthDeliveries()) {
            KevinGoalPreflightDeliveryEntry entry = new KevinGoalPreflightDeliveryEntry(
                    delivery.consumerTick(), delivery.passStamp());
            if (delivery.status()
                    == CareerPublicIntelligenceTickInputHistorySnapshot
                            .KevinGoalPreflightDepthDeliveryStatus.DELIVERED) {
                requireDeliveredSource(delivery.sourceCareerId(), delivery.sourceGeneration(),
                        sourceGeneration, source.identity().careerId());
                entry.state = KevinGoalPreflightDeliveryEntry.State.DELIVERED;
                entry.sourceCareerId = delivery.sourceCareerId();
                entry.sourceGeneration = targetGeneration;
                entry.sourceProducerKind = delivery.sourceProducerKind();
                entry.sourceProducerInstance = delivery.sourceProducerInstance();
                entry.sourceOwnerSequence = delivery.sourceOwnerSequence();
                entry.bestBid = delivery.bestBid();
                entry.bestAsk = delivery.bestAsk();
                entry.bidVolume = delivery.bidVolume();
                entry.askVolume = delivery.askVolume();
            }
            kevinGoalPreflightDepthDeliveries.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery delivery
                : source.retailActorDepthDeliveries()) {
            requireDeliveredSource(delivery.sourceCareerId(), delivery.sourceGeneration(),
                    sourceGeneration, source.identity().careerId());
            RetailActorDeliveryEntry entry = new RetailActorDeliveryEntry(
                    delivery.consumerTick(), delivery.passStamp(), delivery.actorIndex());
            entry.state = RetailActorDeliveryEntry.State.DELIVERED;
            entry.sourceCareerId = delivery.sourceCareerId();
            entry.sourceGeneration = targetGeneration;
            entry.sourceProducerKind = delivery.sourceProducerKind();
            entry.sourceProducerInstance = delivery.sourceProducerInstance();
            entry.sourceOwnerSequence = delivery.sourceOwnerSequence();
            entry.bestBid = delivery.bestBid();
            entry.bestAsk = delivery.bestAsk();
            entry.bidVolume = delivery.bidVolume();
            entry.askVolume = delivery.askVolume();
            retailActorDepthDeliveries.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery delivery
                : source.retailOpportunityDepthDeliveries()) {
            requireDeliveredSource(delivery.sourceCareerId(), delivery.sourceGeneration(),
                    sourceGeneration, source.identity().careerId());
            RetailOpportunityDeliveryEntry entry = new RetailOpportunityDeliveryEntry(
                    delivery.consumerTick(), delivery.passStamp(), delivery.invocationOrdinal(),
                    delivery.actorIndex(), delivery.consumerKind());
            entry.state = RetailOpportunityDeliveryEntry.State.DELIVERED;
            entry.sourceCareerId = delivery.sourceCareerId();
            entry.sourceGeneration = targetGeneration;
            entry.sourceProducerKind = delivery.sourceProducerKind();
            entry.sourceProducerInstance = delivery.sourceProducerInstance();
            entry.sourceOwnerSequence = delivery.sourceOwnerSequence();
            entry.bestBid = delivery.bestBid();
            entry.bestAsk = delivery.bestAsk();
            entry.bidVolume = delivery.bidVolume();
            entry.askVolume = delivery.askVolume();
            retailOpportunityDepthDeliveries.add(entry);
        }
        for (CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass pass
                : source.retailOpportunityPasses()) {
            RetailOpportunitySelectionEntry entry = new RetailOpportunitySelectionEntry(
                    pass.consumerTick(), pass.passStamp());
            entry.state = RetailOpportunitySelectionEntry.State.COMPLETED;
            entry.eligibilityTriggered = pass.eligibilityTriggered();
            entry.expectedCalls.addAll(pass.expectedCalls());
            retailOpportunitySelectionPasses.add(entry);
        }

        CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata facts =
                source.publicMarketFacts();
        CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata preTick =
                source.modelPreTickInference();
        CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata postPass =
                source.playerPostPassInference();
        publicMarketFactHighWater = facts.confirmedHighWater();
        modelPreTickHighWater = preTick.confirmedHighWater();
        playerPostPassHighWater = postPass.confirmedHighWater();
        completedPassCount = facts.completedPassCount();
        preventedPassCount = facts.preventedPassCount();
        lastPassStamp = facts.lastPassStamp();
        lastPassOutcome = facts.lastPassOutcome();
        preventedPassStamps.addAll(facts.preventedPassStamps());
    }

    private static void copyInputStamp(PendingEntry target, int tradingDay,
            long targetGeneration, CareerTradingPhase phase, int tradingTicksCompleted,
            long phaseEpoch, String symbol, long sourceTick, String sourceStatus,
            CareerPublicIntelligenceTickInputHistorySnapshot.Coverage coverage) {
        target.tradingDay = tradingDay;
        target.generation = targetGeneration;
        target.phase = phase;
        target.tradingTicksCompleted = tradingTicksCompleted;
        target.phaseEpoch = phaseEpoch;
        target.symbol = symbol;
        target.sourceTick = sourceTick;
        target.sourceStatus = sourceStatus;
        target.coverage = coverage;
    }

    private static void confirmRestoredEntry(PendingEntry entry) {
        entry.recorded = true;
        entry.confirmed = true;
    }

    private static CareerNamedActorInferenceEvidenceFrame rebindInferenceFrame(
            CareerNamedActorInferenceEvidenceFrame source, long sourceGeneration,
            long targetGeneration) {
        if (source == null) return null;
        requireSourceGeneration(source.generation(), sourceGeneration);
        return new CareerNamedActorInferenceEvidenceFrame(targetGeneration, source.sourceTick(),
                source.symbol(), source.status(), source.activities(), source.risingPriceTrend());
    }

    private CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore
            rebindDepthCore(
                    CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore source,
                    long sourceGeneration, long targetGeneration, CareerId careerId) {
        if (source.status()
                == CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceStatus.UNKNOWN) {
            return source;
        }
        requireDeliveredSource(source.sourceCareerId(), source.sourceGeneration(),
                sourceGeneration, careerId);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore(
                source.status(), source.sourceCareerId(), targetGeneration,
                source.sourceProducerKind(), source.sourceProducerInstance(),
                source.sourceOwnerSequence());
    }

    private Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore>
            rebindDepthSourceCoreTable(
                    List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore> source,
                    long sourceGeneration, long targetGeneration, CareerId careerId) {
        Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
                CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore> rebound =
                        new HashMap<>();
        for (CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore sourceCore
                : source) {
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore targetCore =
                    internDepthSourceCore(rebindDepthCore(sourceCore, sourceGeneration,
                            targetGeneration, careerId));
            if (rebound.put(sourceCore, targetCore) != null) {
                throw new IllegalArgumentException(
                        "Career depth-source core table contains duplicates");
            }
        }
        return Collections.unmodifiableMap(rebound);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore
            requireReboundDepthCore(
                    Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
                            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore>
                            rebound,
                    CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore source) {
        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore target =
                rebound.get(Objects.requireNonNull(source, "source depth core"));
        if (target == null) {
            throw new IllegalArgumentException(
                    "Career depth-source link is absent from its trusted core table");
        }
        return target;
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink
            reboundDepthLink(
                    CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink source,
                    Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
                            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore>
                            rebound) {
        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore target =
                requireReboundDepthCore(rebound, source.sourceCore());
        return target == source.sourceCore() ? source
                : new CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink(
                        source.sampleIndex(), target);
    }

    private CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore
            internDepthSourceCore(
                    CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore core) {
        return depthSourceCores.computeIfAbsent(Objects.requireNonNull(core, "core"),
                value -> value);
    }

    private PublicMarketFactFrame internDepthSamples(PublicMarketFactFrame frame) {
        return CareerPublicIntelligenceTickInputHistorySnapshot.withInternedDepthSamples(
                frame, depthSamples);
    }

    private static List<CareerPublicIntelligenceTickInputHistorySnapshot.PriorDepthSourceReceipt>
            expandPriorLinks(
                    CareerPublicIntelligenceTickInputHistorySnapshot.EventKey factInputKey,
                    long passStamp,
                    List<CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink> links) {
        return links.stream().map(link -> new CareerPublicIntelligenceTickInputHistorySnapshot
                .PriorDepthSourceReceipt(link.sampleIndex(),
                        new CareerPublicIntelligenceTickInputHistorySnapshot
                                .QuoteDepthSourceReceipt(link.sourceCore(), factInputKey,
                                        passStamp))).toList();
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt
            rebindQuoteReceipt(
                    CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt source,
                    long sourceGeneration, long targetGeneration,
                    CareerPublicIntelligenceTickInputHistorySnapshot.EventKey key) {
        requireSourceGeneration(source.generation(), sourceGeneration);
        if (!source.factInputKey().equals(key)) {
            throw new IllegalArgumentException("Career quote receipt EventKey differs");
        }
        return new CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt(
                source.factInputKey(), targetGeneration, source.sourceTick(), source.passStamp(),
                source.sourceKind(), source.sourceInstance(), source.sourceName(),
                source.currentPriceBits(), source.previousPriceBits(), source.status());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot
            .L1FactLastTradeVolumeSourceReceipt rebindVolumeReceipt(
                    CareerPublicIntelligenceTickInputHistorySnapshot
                            .L1FactLastTradeVolumeSourceReceipt source,
                    long sourceGeneration, long targetGeneration,
                    CareerPublicIntelligenceTickInputHistorySnapshot.EventKey key) {
        requireSourceGeneration(source.generation(), sourceGeneration);
        if (!source.factInputKey().equals(key)) {
            throw new IllegalArgumentException("Career volume receipt EventKey differs");
        }
        return new CareerPublicIntelligenceTickInputHistorySnapshot
                .L1FactLastTradeVolumeSourceReceipt(source.factInputKey(), targetGeneration,
                        source.sourceTick(), source.passStamp(), source.rawValue(),
                        source.sourceKind(), source.sourceInstance(), source.status());
    }

    private static void requireDeliveredSource(CareerId sourceCareerId,
            long sourceGeneration, long expectedSourceGeneration, CareerId expectedCareerId) {
        if (!expectedCareerId.equals(sourceCareerId)
                || sourceGeneration != expectedSourceGeneration) {
            throw new IllegalArgumentException(
                    "Career tick-input delivered source is not from the source generation");
        }
    }

    private static void requireSourceGeneration(long actual, long expected) {
        if (actual != expected) {
            throw new IllegalArgumentException(
                    "Career tick-input row is not from the source generation");
        }
    }

    boolean matchesDetachedProjection(StockMarketModel candidateModel,
            SimulationOwnedPublicIntelligenceJournal candidateJournal,
            CareerPublicIntelligenceTickInputHistorySnapshot source,
            long expectedSourceGeneration, long expectedTargetGeneration) {
        return detachedRestoreProjection && model == candidateModel
                && journal == candidateJournal && detachedSourceSnapshot == source
                && careerId.equals(source.identity().careerId())
                && generation == expectedTargetGeneration
                && source.identity().generation() == expectedSourceGeneration
                && installBaselineDay == source.publicMarketFacts().installBaselineDay()
                && installBaselineSimulationTick
                        == source.publicMarketFacts().installBaselineSimulationTick();
    }

    /** Compares the private N+1 projection with its immutable N source, without exporting it. */
    synchronized boolean matchesDetachedProjectionRows(
            long expectedSourceGeneration, long expectedTargetGeneration) {
        CareerPublicIntelligenceTickInputHistorySnapshot source = detachedSourceSnapshot;
        if (!detachedRestoreProjection || source == null || inDoubt || active != null
                || expectedTargetGeneration != expectedSourceGeneration + 1L
                || generation != expectedTargetGeneration
                || source.revision() != CareerPublicIntelligenceTickInputHistorySnapshot.REVISION
                || source.identity().generation() != expectedSourceGeneration
                || source.identity().journalGeneration() != expectedSourceGeneration
                || !careerId.equals(source.identity().careerId())
                || !symbol.equals(source.identity().symbol())
                || model.getTimeStep() != source.identity().simulationTick()
                || journal.generation() != expectedTargetGeneration
                || journal.metrics().lastProducedSimulationTick()
                        != source.identity().simulationTick()) {
            return false;
        }

        var targetDay = model.getCareerTradingDaySnapshot();
        if (source.identity().day() != targetDay.day()
                || source.identity().phase() != targetDay.phase()
                || source.identity().tradingTicksCompleted()
                        != targetDay.tradingTicksCompleted()
                || source.identity().phaseEpoch() != targetDay.phaseEpoch()) return false;

        if (publicMarketFacts.size() != source.publicMarketFactInputs().size()
                || modelPreTickInference.size() != source.modelPreTickInferenceInputs().size()
                || playerPostPassInference.size()
                        != source.playerPostPassInferenceInputs().size()
                || kevinPrepareDepthDeliveries.size()
                        != source.kevinPrepareDepthDeliveries().size()
                || kevinGoalPreflightDepthDeliveries.size()
                        != source.kevinGoalPreflightDepthDeliveries().size()
                || retailActorDepthDeliveries.size()
                        != source.retailActorDepthDeliveries().size()
                || retailOpportunityDepthDeliveries.size()
                        != source.retailOpportunityDepthDeliveries().size()
                || retailOpportunitySelectionPasses.size()
                        != source.retailOpportunityPasses().size()
                || !metadata(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_PUBLIC_MARKET_FACT_INPUT, publicMarketFactHighWater,
                        publicMarketFacts.size()).equals(source.publicMarketFacts())
                || !metadata(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_MODEL_PRE_TICK_INFERENCE_INPUT, modelPreTickHighWater,
                        modelPreTickInference.size()).equals(source.modelPreTickInference())
                || !metadata(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_PLAYER_POST_PASS_INFERENCE_INPUT, playerPostPassHighWater,
                        playerPostPassInference.size())
                        .equals(source.playerPostPassInference())) {
            return false;
        }
        if (detachedReboundDepthCores.size() != source.depthSourceCoreTable().size()) {
            return false;
        }

        try {
            for (int index = 0; index < publicMarketFacts.size(); index++) {
                FactEntry actual = publicMarketFacts.get(index);
                CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput input =
                        source.publicMarketFactInputs().get(index);
                requireConfirmed(actual);
                if (!matchesRestoredFact(actual, input, expectedSourceGeneration,
                        expectedTargetGeneration, detachedReboundDepthCores)) return false;
            }

            for (int index = 0; index < modelPreTickInference.size(); index++) {
                InferenceEntry actual = modelPreTickInference.get(index);
                CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput input =
                        source.modelPreTickInferenceInputs().get(index);
                requireConfirmed(actual);
                CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput
                        expected = new CareerPublicIntelligenceTickInputHistorySnapshot
                                .ModelPreTickInferenceInput(input.key(), expectedTargetGeneration,
                                        input.tradingDay(), input.phase(),
                                        input.tradingTicksCompleted(), input.phaseEpoch(),
                                        input.symbol(), input.consumerTick(), input.sourceTick(),
                                        input.passStamp(), input.sourceStatus(), input.coverage(),
                                        rebindInferenceFrame(input.frame(),
                                                expectedSourceGeneration,
                                                expectedTargetGeneration));
                CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput
                        restored = new CareerPublicIntelligenceTickInputHistorySnapshot
                                .ModelPreTickInferenceInput(eventKey(
                                        CareerPublicIntelligenceTickInputHistorySnapshot
                                                .ProducerKind
                                                .CAREER_MODEL_PRE_TICK_INFERENCE_INPUT,
                                        actual.sequence), actual.generation, actual.tradingDay,
                                        actual.phase, actual.tradingTicksCompleted,
                                        actual.phaseEpoch, actual.symbol, actual.consumerTick,
                                        actual.sourceTick, actual.passStamp, actual.sourceStatus,
                                        actual.coverage, actual.frame);
                if (!expected.equals(restored)) return false;
            }

            for (int index = 0; index < playerPostPassInference.size(); index++) {
                InferenceEntry actual = playerPostPassInference.get(index);
                CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput input =
                        source.playerPostPassInferenceInputs().get(index);
                requireConfirmed(actual);
                CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput
                        expected = new CareerPublicIntelligenceTickInputHistorySnapshot
                                .PlayerPostPassInferenceInput(input.key(), expectedTargetGeneration,
                                        input.tradingDay(), input.phase(),
                                        input.tradingTicksCompleted(), input.phaseEpoch(),
                                        input.symbol(), input.consumerTick(), input.sourceTick(),
                                        input.passStamp(), input.sourceStatus(), input.coverage(),
                                        rebindInferenceFrame(input.frame(),
                                                expectedSourceGeneration,
                                                expectedTargetGeneration));
                CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput
                        restored = new CareerPublicIntelligenceTickInputHistorySnapshot
                                .PlayerPostPassInferenceInput(eventKey(
                                        CareerPublicIntelligenceTickInputHistorySnapshot
                                                .ProducerKind
                                                .CAREER_PLAYER_POST_PASS_INFERENCE_INPUT,
                                        actual.sequence), actual.generation, actual.tradingDay,
                                        actual.phase, actual.tradingTicksCompleted,
                                        actual.phaseEpoch, actual.symbol, actual.consumerTick,
                                        actual.sourceTick, actual.passStamp, actual.sourceStatus,
                                        actual.coverage, actual.frame);
                if (!expected.equals(restored)) return false;
            }

            for (int index = 0; index < kevinPrepareDepthDeliveries.size(); index++) {
                if (!project(source.kevinPrepareDepthDeliveries().get(index),
                        expectedSourceGeneration, expectedTargetGeneration,
                        source.identity().careerId()).equals(
                                kevinPrepareDepthDeliveries.get(index).snapshot())) return false;
            }
            for (int index = 0; index < kevinGoalPreflightDepthDeliveries.size(); index++) {
                if (!project(source.kevinGoalPreflightDepthDeliveries().get(index),
                        expectedSourceGeneration, expectedTargetGeneration,
                        source.identity().careerId()).equals(
                                kevinGoalPreflightDepthDeliveries.get(index).snapshot())) {
                    return false;
                }
            }
            for (int index = 0; index < retailActorDepthDeliveries.size(); index++) {
                if (!project(source.retailActorDepthDeliveries().get(index),
                        expectedTargetGeneration).equals(
                                retailActorDepthDeliveries.get(index).snapshot())) return false;
            }
            for (int index = 0; index < retailOpportunityDepthDeliveries.size(); index++) {
                if (!project(source.retailOpportunityDepthDeliveries().get(index),
                        expectedTargetGeneration).equals(
                                retailOpportunityDepthDeliveries.get(index).snapshot())) {
                    return false;
                }
            }
            for (int index = 0; index < retailOpportunitySelectionPasses.size(); index++) {
                if (!source.retailOpportunityPasses().get(index).equals(
                        retailOpportunitySelectionPasses.get(index).snapshot())) return false;
            }
        } catch (RuntimeException invalidProjection) {
            return false;
        }
        return true;
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery
            project(CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery source,
                    long sourceGeneration, long targetGeneration, CareerId expectedCareerId) {
        if (source.status() != CareerPublicIntelligenceTickInputHistorySnapshot
                .KevinPrepareDepthDeliveryStatus.DELIVERED) {
            return CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery
                    .notReached(source.consumerTick(), source.passStamp());
        }
        requireDeliveredSource(source.sourceCareerId(), source.sourceGeneration(),
                sourceGeneration, expectedCareerId);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery(
                source.consumerTick(), source.passStamp(), source.status(),
                source.sourceCareerId(), targetGeneration, source.sourceProducerKind(),
                source.sourceProducerInstance(), source.sourceOwnerSequence(), source.bestBid(),
                source.bestAsk(), source.bidVolume(), source.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery
            project(CareerPublicIntelligenceTickInputHistorySnapshot
                    .KevinGoalPreflightDepthDelivery source,
                    long sourceGeneration, long targetGeneration, CareerId expectedCareerId) {
        if (source.status() != CareerPublicIntelligenceTickInputHistorySnapshot
                .KevinGoalPreflightDepthDeliveryStatus.DELIVERED) {
            return CareerPublicIntelligenceTickInputHistorySnapshot
                    .KevinGoalPreflightDepthDelivery.notReached(
                            source.consumerTick(), source.passStamp());
        }
        requireDeliveredSource(source.sourceCareerId(), source.sourceGeneration(),
                sourceGeneration, expectedCareerId);
        return new CareerPublicIntelligenceTickInputHistorySnapshot
                .KevinGoalPreflightDepthDelivery(source.consumerTick(), source.passStamp(),
                        source.status(), source.sourceCareerId(), targetGeneration,
                        source.sourceProducerKind(), source.sourceProducerInstance(),
                        source.sourceOwnerSequence(), source.bestBid(), source.bestAsk(),
                        source.bidVolume(), source.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery
            project(CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery source,
                    long targetGeneration) {
        return new CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery(
                source.consumerTick(), source.passStamp(), source.actorIndex(),
                source.sourceCareerId(), targetGeneration, source.sourceProducerKind(),
                source.sourceProducerInstance(), source.sourceOwnerSequence(), source.bestBid(),
                source.bestAsk(), source.bidVolume(), source.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot
            .RetailOpportunityDepthDelivery project(
                    CareerPublicIntelligenceTickInputHistorySnapshot
                            .RetailOpportunityDepthDelivery source,
                    long targetGeneration) {
        return new CareerPublicIntelligenceTickInputHistorySnapshot
                .RetailOpportunityDepthDelivery(source.consumerTick(), source.passStamp(),
                        source.invocationOrdinal(), source.actorIndex(), source.consumerKind(),
                        source.sourceCareerId(), targetGeneration, source.sourceProducerKind(),
                        source.sourceProducerInstance(), source.sourceOwnerSequence(),
                        source.bestBid(), source.bestAsk(), source.bidVolume(),
                        source.askVolume());
    }

    CareerPublicIntelligenceTickInputHistorySnapshot detachedSourceSnapshot() {
        return detachedRestoreProjection ? detachedSourceSnapshot : null;
    }

    boolean isDetachedRestoreProjection() {
        if (!detachedRestoreProjection || detachedSourceSnapshot == null) return false;
        CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity identity =
                detachedSourceSnapshot.identity();
        return identity.careerId().equals(careerId)
                && identity.generation() + 1L == generation
                && identity.journalGeneration() == identity.generation()
                && identity.simulationTick() == model.getTimeStep()
                && identity.symbol().equals(symbol)
                && journal.generation() == generation
                && journal.metrics().lastProducedSimulationTick() == identity.simulationTick();
    }

    synchronized PreparedPass prepare(StockMarketModel candidate,
            SimulationOwnedPublicIntelligenceJournal candidateJournal, CareerId candidateCareerId,
            long candidateGeneration, long passStamp, long expectedConsumerTick) {
        if (detachedRestoreProjection) {
            throw new IllegalStateException(
                    "detached tick-input projection cannot execute a target pass");
        }
        requireBinding(candidate, candidateJournal, candidateCareerId, candidateGeneration);
        if (inDoubt || active != null || passStamp <= lastPassStamp || expectedConsumerTick < 0
                || passStamp != Math.addExact(
                        Math.addExact(completedPassCount, preventedPassCount), 1L)
                || expectedConsumerTick != Math.addExact(model.getTimeStep(), 1L)) {
            throw new IllegalStateException("Career tick-input owner cannot prepare this pass");
        }
        long factSequence = Math.addExact(publicMarketFactHighWater, 1L);
        long preTickSequence = Math.addExact(modelPreTickHighWater, 1L);
        long postPassSequence = Math.addExact(playerPostPassHighWater, 1L);
        publicMarketFacts.ensureCapacity(Math.addExact(publicMarketFacts.size(), 1));
        modelPreTickInference.ensureCapacity(Math.addExact(modelPreTickInference.size(), 1));
        playerPostPassInference.ensureCapacity(Math.addExact(playerPostPassInference.size(), 1));
        kevinPrepareDepthDeliveries.ensureCapacity(
                Math.addExact(kevinPrepareDepthDeliveries.size(), 1));
        kevinGoalPreflightDepthDeliveries.ensureCapacity(
                Math.addExact(kevinGoalPreflightDepthDeliveries.size(), 1));
        retailOpportunitySelectionPasses.ensureCapacity(
                Math.addExact(retailOpportunitySelectionPasses.size(), 1));
        preventedPassStamps.ensureCapacity(Math.addExact(preventedPassStamps.size(), 1));
        PreparedPass prepared = new PreparedPass(passStamp, expectedConsumerTick,
                factSequence, preTickSequence, postPassSequence);
        publicMarketFacts.add(prepared.fact);
        modelPreTickInference.add(prepared.preTick);
        playerPostPassInference.add(prepared.postPass);
        active = prepared;
        return prepared;
    }

    synchronized CareerPublicIntelligenceTickInputHistorySnapshot.FactSourceReceipts
            recordPublicMarketFactInput(PreparedPass pass,
            StockMarketModel candidate, SimulationOwnedPublicIntelligenceJournal candidateJournal,
            CareerTradingDaySnapshot dayState, PublicMarketFactFrame frame,
            CareerCurrentQuoteDepthSource currentDepthSource,
            List<CareerCurrentQuoteDepthSource> priorDepthSources) {
        return recordPublicMarketFactInput(pass, candidate, candidateJournal, dayState, frame,
                null, null, currentDepthSource, priorDepthSources);
    }

    synchronized CareerPublicIntelligenceTickInputHistorySnapshot.FactSourceReceipts
            recordPublicMarketFactInput(PreparedPass pass,
            StockMarketModel candidate, SimulationOwnedPublicIntelligenceJournal candidateJournal,
            CareerTradingDaySnapshot dayState, PublicMarketFactFrame frame,
            StockMainAction.model.core.StockSnapshot stockSnapshot,
            CareerCurrentQuoteDepthSource currentDepthSource,
            List<CareerCurrentQuoteDepthSource> priorDepthSources) {
        return recordPublicMarketFactInput(pass, candidate, candidateJournal, dayState, frame,
                stockSnapshot, null, currentDepthSource, priorDepthSources);
    }

    synchronized CareerPublicIntelligenceTickInputHistorySnapshot.FactSourceReceipts
            recordPublicMarketFactInput(PreparedPass pass,
            StockMarketModel candidate, SimulationOwnedPublicIntelligenceJournal candidateJournal,
            CareerTradingDaySnapshot dayState, PublicMarketFactFrame frame,
            StockMainAction.model.core.StockSnapshot stockSnapshot,
            Integer rawLastTradeVolume,
            CareerCurrentQuoteDepthSource currentDepthSource,
            List<CareerCurrentQuoteDepthSource> priorDepthSources) {
        requireActive(pass);
        requireBinding(candidate, candidateJournal, careerId, generation);
        Objects.requireNonNull(dayState, "dayState");
        Objects.requireNonNull(frame, "frame");
        if (frame.tick() != pass.consumerTick || !symbol.equals(frame.symbol())) {
            throw new IllegalStateException("Career L1 input does not match its root tick");
        }
        Objects.requireNonNull(priorDepthSources, "priorDepthSources");
        if (priorDepthSources.size() != frame.orderBook().recentDepthSamples().size()) {
            throw new IllegalStateException("Career L1 prior-depth sources are misaligned");
        }
        FactEntry entry = pass.fact;
        if (entry.recorded) throw new IllegalStateException("Career L1 input was recorded twice");
        captureDayStamp(entry, dayState);
        entry.sourceTick = frame.tick();
        entry.sourceStatus = "CAPTURED";
        entry.frame = internDepthSamples(frame);
        CareerPublicIntelligenceTickInputHistorySnapshot.EventKey factInputKey =
                eventKey(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_PUBLIC_MARKET_FACT_INPUT, entry.sequence);
        entry.quoteSourceReceipt = stockSnapshot == null
                ? CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt
                        .unknown(factInputKey, generation, frame.tick(), entry.passStamp)
                : CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt
                        .fromSnapshot(stockSnapshot, factInputKey, generation,
                                frame.tick(), entry.passStamp);
        entry.lastTradeVolumeSourceReceipt = rawLastTradeVolume == null
                ? CareerPublicIntelligenceTickInputHistorySnapshot
                        .L1FactLastTradeVolumeSourceReceipt.unknown(
                                factInputKey, generation, frame.tick(), entry.passStamp)
                : CareerPublicIntelligenceTickInputHistorySnapshot
                        .L1FactLastTradeVolumeSourceReceipt.exact(
                                factInputKey, generation, frame.tick(), entry.passStamp,
                                rawLastTradeVolume);
        entry.currentDepthCore = internDepthSourceCore(
                CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore
                        .fromSource(currentDepthSource));
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink>
                priorLinks = new ArrayList<>(priorDepthSources.size());
        for (int index = 0; index < priorDepthSources.size(); index++) {
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore core =
                    CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore
                            .fromSource(Objects.requireNonNull(priorDepthSources.get(index),
                                    "prior depth source"));
            priorLinks.add(new CareerPublicIntelligenceTickInputHistorySnapshot
                    .DepthSourceLink(index, internDepthSourceCore(core)));
        }
        entry.priorDepthLinks = List.copyOf(priorLinks);
        entry.recorded = true;
        return new CareerPublicIntelligenceTickInputHistorySnapshot.FactSourceReceipts(
                new CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt(
                        entry.currentDepthCore, factInputKey, entry.passStamp),
                expandPriorLinks(factInputKey, entry.passStamp, entry.priorDepthLinks));
    }

    synchronized void recordModelPreTickInferenceInput(PreparedPass pass,
            StockMarketModel candidate, CareerTradingDaySnapshot dayState,
            CareerNamedActorInferenceEvidenceFrame frame) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        Objects.requireNonNull(dayState, "dayState");
        InferenceEntry entry = pass.preTick;
        if (entry.recorded) {
            throw new IllegalStateException("Career model pre-tick input was recorded twice");
        }
        captureDayStamp(entry, dayState);
        if (frame == null) {
            entry.sourceTick = -1L;
            entry.sourceStatus = "NO_INPUT";
        } else {
            if (frame.generation() != generation || !symbol.equals(frame.symbol())
                    || frame.sourceTick() > pass.consumerTick - 1L) {
                throw new IllegalStateException("Career model pre-tick input is mismatched");
            }
            entry.sourceTick = frame.sourceTick();
            entry.sourceStatus = frame.status().name();
            entry.frame = frame;
        }
        entry.recorded = true;
    }

    synchronized void recordPlayerPostPassInferenceInput(PreparedPass pass,
            StockMarketModel candidate, CareerTradingDaySnapshot dayState,
            CareerNamedActorInferenceEvidenceFrame frame) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        Objects.requireNonNull(dayState, "dayState");
        InferenceEntry entry = pass.postPass;
        if (entry.recorded) {
            throw new IllegalStateException("Career player post-pass input was recorded twice");
        }
        captureDayStamp(entry, dayState);
        if (frame == null) {
            entry.sourceTick = -1L;
            entry.sourceStatus = "NO_INPUT";
        } else {
            if (frame.generation() != generation || !symbol.equals(frame.symbol())
                    || frame.sourceTick() != pass.consumerTick) {
                throw new IllegalStateException("Career player post-pass input is mismatched");
            }
            entry.sourceTick = frame.sourceTick();
            entry.sourceStatus = frame.status().name();
            entry.frame = frame;
        }
        entry.recorded = true;
    }

    synchronized void beginKevinPrepareDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, CareerCurrentQuoteDepthSource source,
            double bestBid, double bestAsk, int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (source == null || !careerId.equals(source.careerId())
                || source.generation() != generation
                || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(source.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(source.producerInstance())) {
            throw new IllegalStateException("Kevin prepare source identity is mismatched");
        }
        pass.kevinDelivery.begin(source, bestBid, bestAsk, bidVolume, askVolume);
    }

    synchronized void completeKevinPrepareDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, double bestBid, double bestAsk,
            int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        pass.kevinDelivery.complete(bestBid, bestAsk, bidVolume, askVolume);
    }

    synchronized void beginKevinGoalPreflightDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, CareerCurrentQuoteDepthSource source,
            double bestBid, double bestAsk, int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (source == null || !careerId.equals(source.careerId())
                || source.generation() != generation
                || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(source.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(source.producerInstance())) {
            throw new IllegalStateException("Kevin Goal preflight source identity is mismatched");
        }
        pass.kevinGoalPreflightDelivery.begin(source, bestBid, bestAsk, bidVolume, askVolume);
    }

    synchronized void completeKevinGoalPreflightDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, double bestBid, double bestAsk,
            int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        pass.kevinGoalPreflightDelivery.complete(
                bestBid, bestAsk, bidVolume, askVolume);
    }

    synchronized void beginRetailActorDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, int actorIndex, CareerCurrentQuoteDepthSource source,
            double bestBid, double bestAsk, int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (actorIndex < 0 || (pass.retailActorDeliveries.size() > 0
                && pass.retailActorDeliveries.get(pass.retailActorDeliveries.size() - 1)
                        .actorIndex >= actorIndex)
                || source == null || !careerId.equals(source.careerId())
                || source.generation() != generation
                || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(source.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(source.producerInstance())) {
            throw new IllegalStateException("Retail actor depth delivery identity is invalid");
        }
        RetailActorDeliveryEntry entry = new RetailActorDeliveryEntry(
                pass.consumerTick, pass.passStamp, actorIndex);
        entry.begin(source, bestBid, bestAsk, bidVolume, askVolume);
        retailActorDepthDeliveries.ensureCapacity(Math.addExact(
                retailActorDepthDeliveries.size(),
                Math.addExact(pass.retailActorDeliveries.size(), 1)));
        pass.retailActorDeliveries.ensureCapacity(
                Math.addExact(pass.retailActorDeliveries.size(), 1));
        pass.retailActorDeliveries.add(entry);
    }

    synchronized void completeRetailActorDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, int actorIndex, double bestBid, double bestAsk,
            int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (pass.retailActorDeliveries.isEmpty()) {
            throw new IllegalStateException("Retail actor depth delivery was not begun");
        }
        RetailActorDeliveryEntry entry = pass.retailActorDeliveries.get(
                pass.retailActorDeliveries.size() - 1);
        if (entry.actorIndex != actorIndex) {
            throw new IllegalStateException("Retail actor depth delivery order is mismatched");
        }
        entry.complete(bestBid, bestAsk, bidVolume, askVolume);
    }

    synchronized void failRetailActorDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, int actorIndex, Throwable failure) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (failure == null || pass.retailActorDeliveries.isEmpty()) {
            throw new IllegalStateException("Retail actor depth delivery failure is invalid");
        }
        RetailActorDeliveryEntry entry = pass.retailActorDeliveries.get(
                pass.retailActorDeliveries.size() - 1);
        if (entry.actorIndex != actorIndex) {
            throw new IllegalStateException("Retail actor depth delivery failure is mismatched");
        }
        entry.inDoubt = true;
    }

    synchronized void beginRetailOpportunityDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, int actorIndex,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind
                    consumerKind,
            CareerCurrentQuoteDepthSource source, double bestBid, double bestAsk,
            int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        Objects.requireNonNull(consumerKind, "consumerKind");
        if (actorIndex < 0 || (pass.retailOpportunityDeliveries.size() > 0
                && pass.retailOpportunityDeliveries.get(
                        pass.retailOpportunityDeliveries.size() - 1).actorIndex > actorIndex)
                || source == null || !careerId.equals(source.careerId())
                || source.generation() != generation
                || !"CAREER_PUBLIC_MARKET_QUOTE_DEPTH".equals(source.producerKind())
                || !"ORDER_BOOK:PRIMARY".equals(source.producerInstance())) {
            throw new IllegalStateException(
                    "Retail opportunity depth delivery identity is invalid");
        }
        int invocationOrdinal = pass.retailOpportunityDeliveries.size();
        if (pass.retailOpportunitySelection.state
                    != RetailOpportunitySelectionEntry.State.ACTIVE
                || invocationOrdinal >= pass.retailOpportunitySelection.expectedCalls.size()) {
            throw new IllegalStateException(
                    "Retail opportunity delivery is outside its expected call roster");
        }
        CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall expected =
                pass.retailOpportunitySelection.expectedCalls.get(invocationOrdinal);
        if (expected.actorIndex() != actorIndex || expected.consumerKind() != consumerKind) {
            throw new IllegalStateException(
                    "Retail opportunity delivery differs from its expected consumer");
        }
        RetailOpportunityDeliveryEntry entry = new RetailOpportunityDeliveryEntry(
                pass.consumerTick, pass.passStamp, invocationOrdinal,
                actorIndex, consumerKind);
        entry.begin(source, bestBid, bestAsk, bidVolume, askVolume);
        retailOpportunityDepthDeliveries.ensureCapacity(Math.addExact(
                retailOpportunityDepthDeliveries.size(),
                Math.addExact(pass.retailOpportunityDeliveries.size(), 1)));
        pass.retailOpportunityDeliveries.ensureCapacity(
                Math.addExact(pass.retailOpportunityDeliveries.size(), 1));
        pass.retailOpportunityDeliveries.add(entry);
    }

    synchronized void beginRetailOpportunitySelection(PreparedPass pass,
            StockMarketModel candidate, boolean eligibilityTriggered,
            List<CareerPublicIntelligenceTickInputHistorySnapshot
                    .ExpectedRetailOpportunityCall> expectedCalls) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        pass.retailOpportunitySelection.begin(eligibilityTriggered, expectedCalls);
    }

    synchronized void expectRetailOpportunityCall(PreparedPass pass,
            StockMarketModel candidate, int actorIndex,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind
                    consumerKind) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (actorIndex != 3 || consumerKind
                != CareerPublicIntelligenceTickInputHistorySnapshot
                        .RetailOpportunityConsumerKind.KEVIN_GOAL_COORDINATOR) {
            throw new IllegalStateException(
                    "only Kevin's conditional opportunity follow-up can extend the roster");
        }
        pass.retailOpportunitySelection.expectKevinFollowUp(
                pass.retailOpportunityDeliveries);
    }

    synchronized void completeRetailOpportunitySelection(PreparedPass pass,
            StockMarketModel candidate) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        pass.retailOpportunitySelection.complete(pass.retailOpportunityDeliveries);
    }

    synchronized void completeRetailOpportunityDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, int actorIndex,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind
                    consumerKind,
            double bestBid, double bestAsk, int bidVolume, int askVolume) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        RetailOpportunityDeliveryEntry entry = lastRetailOpportunityDelivery(pass, actorIndex,
                consumerKind);
        entry.complete(bestBid, bestAsk, bidVolume, askVolume);
    }

    synchronized void failRetailOpportunityDepthDelivery(PreparedPass pass,
            StockMarketModel candidate, int actorIndex,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind
                    consumerKind,
            Throwable failure) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (failure == null) {
            throw new IllegalStateException(
                    "Retail opportunity depth delivery failure is invalid");
        }
        lastRetailOpportunityDelivery(pass, actorIndex, consumerKind).inDoubt = true;
    }

    private static RetailOpportunityDeliveryEntry lastRetailOpportunityDelivery(
            PreparedPass pass, int actorIndex,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind
                    consumerKind) {
        if (pass.retailOpportunityDeliveries.isEmpty()) {
            throw new IllegalStateException(
                    "Retail opportunity depth delivery was not begun");
        }
        RetailOpportunityDeliveryEntry entry = pass.retailOpportunityDeliveries.get(
                pass.retailOpportunityDeliveries.size() - 1);
        if (entry.actorIndex != actorIndex || entry.consumerKind != consumerKind) {
            throw new IllegalStateException(
                    "Retail opportunity depth delivery consumer is mismatched");
        }
        return entry;
    }

    synchronized void prevent(PreparedPass pass, StockMarketModel candidate) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        if (model.getTimeStep() != pass.consumerTick - 1L
                || pass.fact.recorded || pass.postPass.recorded
                || publicMarketFacts.get(publicMarketFacts.size() - 1) != pass.fact
                || modelPreTickInference.get(modelPreTickInference.size() - 1) != pass.preTick
                || playerPostPassInference.get(playerPostPassInference.size() - 1) != pass.postPass) {
            throw new IllegalStateException("Career tick-input pass cannot be safely prevented");
        }
        long nextPreventedPassCount = Math.addExact(preventedPassCount, 1L);
        if (preventedPassStamps.size() == Integer.MAX_VALUE) {
            throw new IllegalStateException("Career prevented-pass history is full");
        }
        publicMarketFacts.remove(publicMarketFacts.size() - 1);
        modelPreTickInference.remove(modelPreTickInference.size() - 1);
        playerPostPassInference.remove(playerPostPassInference.size() - 1);
        preventedPassStamps.add(pass.passStamp);
        preventedPassCount = nextPreventedPassCount;
        lastPassStamp = pass.passStamp;
        lastPassOutcome = CareerPublicIntelligenceTickInputHistorySnapshot.PassOutcome.PREVENTED;
        active = null;
    }

    synchronized void confirm(PreparedPass pass, StockMarketModel candidate,
            CareerTradingDaySnapshot dayState, long simulationTick) {
        requireActive(pass);
        requireBinding(candidate, journal, careerId, generation);
        Objects.requireNonNull(dayState, "dayState");
        if (!pass.fact.recorded || !pass.preTick.recorded || !pass.postPass.recorded
                || simulationTick != pass.consumerTick || model.getTimeStep() != simulationTick
                || pass.passStamp <= lastPassStamp
                || !sameDayStamp(pass.fact, dayState)
                || !sameDayStamp(pass.postPass, dayState)) {
            throw new IllegalStateException("Career tick-input pass cannot be confirmed");
        }
        long nextCompletedPassCount = Math.addExact(completedPassCount, 1L);
        if (pass.kevinDelivery.state == KevinDeliveryEntry.State.PENDING
                || pass.kevinDelivery.inDoubt) {
            throw new IllegalStateException("Career Kevin delivery is not complete");
        }
        if (pass.kevinGoalPreflightDelivery.state
                    == KevinGoalPreflightDeliveryEntry.State.PENDING
                || pass.kevinGoalPreflightDelivery.inDoubt) {
            throw new IllegalStateException(
                    "Career Kevin Goal preflight delivery is not complete");
        }
        if (pass.retailOpportunitySelection.state
                    != RetailOpportunitySelectionEntry.State.COMPLETED
                || pass.retailOpportunitySelection.inDoubt) {
            throw new IllegalStateException(
                    "Career retail opportunity selection is incomplete");
        }
        for (RetailActorDeliveryEntry delivery : pass.retailActorDeliveries) {
            if (delivery.state != RetailActorDeliveryEntry.State.DELIVERED
                    || delivery.inDoubt) {
                throw new IllegalStateException("Career retail actor delivery is not complete");
            }
        }
        for (RetailOpportunityDeliveryEntry delivery : pass.retailOpportunityDeliveries) {
            if (delivery.state != RetailOpportunityDeliveryEntry.State.DELIVERED
                    || delivery.inDoubt) {
                throw new IllegalStateException(
                        "Career retail opportunity delivery is not complete");
            }
        }
        kevinPrepareDepthDeliveries.add(pass.kevinDelivery);
        kevinGoalPreflightDepthDeliveries.add(pass.kevinGoalPreflightDelivery);
        retailOpportunitySelectionPasses.add(pass.retailOpportunitySelection);
        for (RetailActorDeliveryEntry delivery : pass.retailActorDeliveries) {
            retailActorDepthDeliveries.add(delivery);
        }
        for (RetailOpportunityDeliveryEntry delivery : pass.retailOpportunityDeliveries) {
            retailOpportunityDepthDeliveries.add(delivery);
        }
        confirmEntry(pass.fact);
        confirmEntry(pass.preTick);
        confirmEntry(pass.postPass);
        publicMarketFactHighWater = pass.fact.sequence;
        modelPreTickHighWater = pass.preTick.sequence;
        playerPostPassHighWater = pass.postPass.sequence;
        completedPassCount = nextCompletedPassCount;
        lastPassStamp = pass.passStamp;
        lastPassOutcome = CareerPublicIntelligenceTickInputHistorySnapshot.PassOutcome.COMPLETED;
        active = null;
    }

    synchronized void markInDoubt(PreparedPass pass) {
        if (pass == null || active != pass) {
            inDoubt = true;
            return;
        }
        inDoubt = true;
        pass.fact.inDoubt = true;
        pass.preTick.inDoubt = true;
        pass.postPass.inDoubt = true;
        pass.kevinDelivery.inDoubt = true;
        pass.kevinGoalPreflightDelivery.inDoubt = true;
        pass.retailOpportunitySelection.inDoubt = true;
        pass.retailActorDeliveries.forEach(delivery -> delivery.inDoubt = true);
        pass.retailOpportunityDeliveries.forEach(delivery -> delivery.inDoubt = true);
    }

    synchronized CareerPublicIntelligenceTickInputHistorySnapshot snapshot(
            CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity identity) {
        Objects.requireNonNull(identity, "identity");
        if (detachedRestoreProjection) {
            throw new IllegalStateException(
                    "detached tick-input projection is not source history");
        }
        if (inDoubt || active != null || !identity.careerId().equals(careerId)
                || identity.generation() != generation || !identity.symbol().equals(symbol)
                || identity.journalGeneration() != journal.generation()
                || publicMarketFactHighWater != publicMarketFacts.size()
                || modelPreTickHighWater != modelPreTickInference.size()
                || playerPostPassHighWater != playerPostPassInference.size()
                || kevinPrepareDepthDeliveries.size() != publicMarketFacts.size()
                || kevinGoalPreflightDepthDeliveries.size() != publicMarketFacts.size()
                || retailOpportunitySelectionPasses.size() != publicMarketFacts.size()
                || completedPassCount != publicMarketFacts.size()) {
            throw new IllegalStateException("Career tick-input history is incomplete");
        }
        long expectedCurrentTick = Math.addExact(installBaselineSimulationTick,
                publicMarketFactHighWater);
        if (identity.simulationTick() != expectedCurrentTick) {
            throw new IllegalStateException("Career tick-input history has a tick gap");
        }
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput> facts =
                new ArrayList<>(publicMarketFacts.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput> pre =
                new ArrayList<>(modelPreTickInference.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput> post =
                new ArrayList<>(playerPostPassInference.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery>
                kevinDeliveries = new ArrayList<>(kevinPrepareDepthDeliveries.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery>
                kevinGoalPreflightDeliveries = new ArrayList<>(
                        kevinGoalPreflightDepthDeliveries.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery>
                retailDeliveries = new ArrayList<>(retailActorDepthDeliveries.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery>
                retailOpportunityDeliveries = new ArrayList<>(
                        retailOpportunityDepthDeliveries.size());
        ArrayList<CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass>
                retailOpportunityPasses = new ArrayList<>(
                        retailOpportunitySelectionPasses.size());
        for (FactEntry entry : publicMarketFacts) {
            requireConfirmed(entry);
            facts.add(CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput.compact(
                    eventKey(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                            .CAREER_PUBLIC_MARKET_FACT_INPUT, entry.sequence),
                    entry.generation, entry.tradingDay, entry.phase, entry.tradingTicksCompleted,
                    entry.phaseEpoch, entry.symbol, entry.consumerTick, entry.sourceTick,
                    entry.passStamp, entry.sourceStatus, entry.coverage, entry.frame,
                    entry.currentDepthCore, entry.priorDepthLinks,
                    entry.quoteSourceReceipt, entry.lastTradeVolumeSourceReceipt));
        }
        for (InferenceEntry entry : modelPreTickInference) {
            requireConfirmed(entry);
            pre.add(new CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput(
                    eventKey(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                            .CAREER_MODEL_PRE_TICK_INFERENCE_INPUT, entry.sequence),
                    entry.generation, entry.tradingDay, entry.phase, entry.tradingTicksCompleted,
                    entry.phaseEpoch, entry.symbol, entry.consumerTick, entry.sourceTick,
                    entry.passStamp, entry.sourceStatus, entry.coverage, entry.frame));
        }
        for (InferenceEntry entry : playerPostPassInference) {
            requireConfirmed(entry);
            post.add(new CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput(
                    eventKey(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                            .CAREER_PLAYER_POST_PASS_INFERENCE_INPUT, entry.sequence),
                    entry.generation, entry.tradingDay, entry.phase, entry.tradingTicksCompleted,
                    entry.phaseEpoch, entry.symbol, entry.consumerTick, entry.sourceTick,
                    entry.passStamp, entry.sourceStatus, entry.coverage, entry.frame));
        }
        for (KevinDeliveryEntry entry : kevinPrepareDepthDeliveries) {
            kevinDeliveries.add(entry.snapshot());
        }
        for (KevinGoalPreflightDeliveryEntry entry : kevinGoalPreflightDepthDeliveries) {
            kevinGoalPreflightDeliveries.add(entry.snapshot());
        }
        for (RetailActorDeliveryEntry entry : retailActorDepthDeliveries) {
            retailDeliveries.add(entry.snapshot());
        }
        for (RetailOpportunityDeliveryEntry entry : retailOpportunityDepthDeliveries) {
            retailOpportunityDeliveries.add(entry.snapshot());
        }
        for (RetailOpportunitySelectionEntry entry : retailOpportunitySelectionPasses) {
            retailOpportunityPasses.add(entry.snapshot());
        }
        validatePassAlignment(facts, pre, post, installBaselineSimulationTick);
        return new CareerPublicIntelligenceTickInputHistorySnapshot(identity,
                metadata(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_PUBLIC_MARKET_FACT_INPUT,
                        publicMarketFactHighWater, publicMarketFacts.size()),
                metadata(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_MODEL_PRE_TICK_INFERENCE_INPUT,
                        modelPreTickHighWater, modelPreTickInference.size()),
                metadata(CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_PLAYER_POST_PASS_INFERENCE_INPUT,
                        playerPostPassHighWater, playerPostPassInference.size()), facts, pre, post,
                kevinDeliveries, kevinGoalPreflightDeliveries, retailDeliveries,
                retailOpportunityDeliveries, retailOpportunityPasses);
    }

    private void requireBinding(StockMarketModel candidate,
            SimulationOwnedPublicIntelligenceJournal candidateJournal, CareerId candidateCareerId,
            long candidateGeneration) {
        if (candidate != model || candidateJournal != journal || !careerId.equals(candidateCareerId)
                || generation != candidateGeneration || journal.generation() != generation) {
            throw new IllegalStateException("Career tick-input owner binding is stale");
        }
    }

    private boolean matchesRestoredFact(FactEntry actual,
            CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput source,
            long sourceGeneration, long targetGeneration,
            Map<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore,
                    CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore>
                    reboundCores) {
        CareerPublicIntelligenceTickInputHistorySnapshot.EventKey expectedKey = eventKey(
                CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind
                        .CAREER_PUBLIC_MARKET_FACT_INPUT,
                actual.sequence);
        if (!expectedKey.equals(source.key()) || source.generation() != sourceGeneration
                || actual.generation != targetGeneration
                || actual.tradingDay != source.tradingDay() || actual.phase != source.phase()
                || actual.tradingTicksCompleted != source.tradingTicksCompleted()
                || actual.phaseEpoch != source.phaseEpoch() || !actual.symbol.equals(source.symbol())
                || actual.consumerTick != source.consumerTick()
                || actual.sourceTick != source.sourceTick()
                || actual.passStamp != source.passStamp()
                || !actual.sourceStatus.equals(source.sourceStatus())
                || actual.coverage != source.coverage() || !actual.frame.equals(source.frame())
                || !actual.currentDepthCore.equals(requireReboundDepthCore(
                        reboundCores, source.currentDepthCore()))
                || actual.priorDepthLinks.size() != source.priorDepthLinks().size()
                || !actual.quoteSourceReceipt.equals(rebindQuoteReceipt(
                        source.quoteSourceReceipt(), sourceGeneration, targetGeneration,
                        source.key()))
                || !actual.lastTradeVolumeSourceReceipt.equals(rebindVolumeReceipt(
                        source.lastTradeVolumeSourceReceipt(), sourceGeneration,
                        targetGeneration, source.key()))) {
            return false;
        }
        for (int index = 0; index < actual.priorDepthLinks.size(); index++) {
            CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink actualLink =
                    actual.priorDepthLinks.get(index);
            CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink sourceLink =
                    source.priorDepthLinks().get(index);
            if (actualLink.sampleIndex() != sourceLink.sampleIndex()
                    || !actualLink.sourceCore().equals(requireReboundDepthCore(
                            reboundCores, sourceLink.sourceCore()))) {
                return false;
            }
        }
        return true;
    }

    private void requireActive(PreparedPass pass) {
        if (inDoubt || pass == null || active != pass || pass.passStamp <= 0) {
            throw new IllegalStateException("Career tick-input pass is inactive");
        }
    }

    private void captureDayStamp(PendingEntry entry, CareerTradingDaySnapshot dayState) {
        entry.tradingDay = dayState.day();
        entry.generation = generation;
        entry.phase = dayState.phase();
        entry.tradingTicksCompleted = dayState.tradingTicksCompleted();
        entry.phaseEpoch = dayState.phaseEpoch();
        entry.symbol = symbol;
    }

    private static boolean sameDayStamp(PendingEntry entry, CareerTradingDaySnapshot dayState) {
        return dayState.day() == entry.tradingDay && dayState.phase() == entry.phase
                && dayState.tradingTicksCompleted() == entry.tradingTicksCompleted
                && dayState.phaseEpoch() == entry.phaseEpoch;
    }

    private static void confirmEntry(PendingEntry entry) {
        entry.coverage = CareerPublicIntelligenceTickInputHistorySnapshot.Coverage
                .POST_INSTALL_TICK_INPUTS_COMPLETE;
        entry.confirmed = true;
    }

    private void requireConfirmed(PendingEntry entry) {
        if (!entry.confirmed || entry.inDoubt || !entry.recorded || entry.tradingDay <= 0
                || entry.generation != generation || entry.phase == null
                || entry.tradingTicksCompleted < 0 || entry.phaseEpoch < 0
                || !symbol.equals(entry.symbol) || entry.coverage == null
                || entry.sourceStatus == null || entry.sourceStatus.isBlank()
                || (entry instanceof FactEntry fact && (fact.currentDepthCore == null
                    || fact.quoteSourceReceipt == null
                    || fact.lastTradeVolumeSourceReceipt == null
                    || fact.priorDepthLinks == null || fact.frame == null
                    || fact.priorDepthLinks.size()
                        != fact.frame.orderBook().recentDepthSamples().size()))) {
            throw new IllegalStateException("Career tick-input entry is not confirmed");
        }
    }

    private CareerPublicIntelligenceTickInputHistorySnapshot.EventKey eventKey(
            CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind kind, long sequence) {
        return new CareerPublicIntelligenceTickInputHistorySnapshot.EventKey(
                careerId, kind, PRIMARY, sequence);
    }

    private CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata metadata(
            CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind kind,
            long highWater, long count) {
        return new CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata(
                kind, PRIMARY, 0L, highWater, count, installBaselineDay,
                installBaselineSimulationTick, completedPassCount, preventedPassCount,
                List.copyOf(preventedPassStamps), lastPassStamp, lastPassOutcome, 0L, false);
    }

    private static void validatePassAlignment(
            java.util.List<CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput> facts,
            java.util.List<CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput> pre,
            java.util.List<CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput> post,
            long baselineTick) {
        if (facts.size() != pre.size() || facts.size() != post.size()) {
            throw new IllegalStateException("Career tick-input stream counts differ");
        }
        for (int index = 0; index < facts.size(); index++) {
            var fact = facts.get(index);
            var before = pre.get(index);
            var after = post.get(index);
            long expectedConsumerTick = Math.addExact(baselineTick, index + 1L);
            if (fact.consumerTick() != expectedConsumerTick
                    || fact.sourceTick() != fact.consumerTick()
                    || fact.consumerTick() != before.consumerTick()
                    || fact.consumerTick() != after.consumerTick()
                    || fact.passStamp() != before.passStamp()
                    || fact.passStamp() != after.passStamp()
                    || fact.generation() != before.generation()
                    || fact.generation() != after.generation()
                    || !fact.symbol().equals(before.symbol())
                    || !fact.symbol().equals(after.symbol())
                    || fact.coverage() != before.coverage()
                    || fact.coverage() != after.coverage()
                    || fact.tradingDay() != after.tradingDay()
                    || fact.phase() != after.phase()
                    || fact.tradingTicksCompleted() != after.tradingTicksCompleted()
                    || fact.phaseEpoch() != after.phaseEpoch()) {
                throw new IllegalStateException("Career tick-input pass stamps are misaligned");
            }
            if (index > 0 && fact.passStamp() <= facts.get(index - 1).passStamp()) {
                throw new IllegalStateException("Career tick-input pass stamps are not monotone");
            }
        }
    }
}
