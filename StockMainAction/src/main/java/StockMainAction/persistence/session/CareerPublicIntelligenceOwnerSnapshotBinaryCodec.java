package StockMainAction.persistence.session;

import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivePassOutcome;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivedTransition;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.ArchivedTransitionIdentity;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.CaptureStamp;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.DecodedValues;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.DepthSampleReference;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.FactProviderValues;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.SourceReference;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveMetadata;
import StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot.TransitionArchiveState;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord;
import StockMainAction.application.intelligence.PlayerPublicTransitionRecord.PlayerPublicEvidence;
import StockMainAction.application.intelligence.PlayerPublicTransitionKind;
import StockMainAction.application.intelligence.PublicMarketFactProvider;
import StockMainAction.application.intelligence.SimulationOwnedPublicIntelligenceJournal.CareerOwnerState;
import StockMainAction.application.intelligence.SimulationPublicIntelligenceRetentionPolicy;
import StockMainAction.model.core.CareerCurrentQuoteDepthSource;
import StockMainAction.model.core.CareerOrderBookQuoteDepthHistorySnapshot;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.BoundedMarketSignalState;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalExplanationKey;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.BoundedParticipantActivityState;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityEngine;
import StockMainAction.model.intelligence.activity.ParticipantActivityEvidenceRef;
import StockMainAction.model.intelligence.activity.ParticipantActivityExplanationKey;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import StockMainAction.model.intelligence.activity.ParticipantAttributionLevel;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Fixed revision-2 binary representation of Career public-intelligence owner revision 8. */
public final class CareerPublicIntelligenceOwnerSnapshotBinaryCodec {
    private static final int MAGIC = 0x43504931; // CPI1
    private static final int SCHEMA_REVISION = 2;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final int MAX_ROWS = 1_000_000;

    private CareerPublicIntelligenceOwnerSnapshotBinaryCodec() { }

    public static byte[] encode(CareerPublicIntelligenceOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return encodeValues(snapshot.decodedValues());
    }

    public static DecodedValues decodeValues(byte[] encoded) {
        if (encoded == null || encoded.length < 8 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career public-intelligence payload size is invalid");
        }
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget =
                new CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget();
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(encoded))) {
            budget.add(16);
            if (in.readInt() != MAGIC || in.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career public-intelligence codec revision is unsupported");
            }
            String producerKind = readText(in, budget);
            String producerInstance = readText(in, budget);
            int ownerRevision = in.readInt();
            int committedSourcePresentValue = in.readUnsignedByte();
            if (committedSourcePresentValue > 1) {
                throw new IllegalArgumentException(
                        "Career committed-source presence flag is not canonical");
            }
            boolean committedSourcePresent = committedSourcePresentValue == 1;
            CareerPublicIntelligenceOwnerSnapshot.CapabilityState capability = readEnum(in,
                    CareerPublicIntelligenceOwnerSnapshot.CapabilityState.class, budget);
            CareerPublicIntelligenceOwnerSnapshot.ProductionContinuity continuity = readEnum(in,
                    CareerPublicIntelligenceOwnerSnapshot.ProductionContinuity.class, budget);
            CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage rootCoverage = readEnum(in,
                    CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.class, budget);
            CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage l1Coverage = readEnum(in,
                    CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.class, budget);
            CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage l2Coverage = readEnum(in,
                    CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.class, budget);
            CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage depthCoverage = readEnum(in,
                    CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.class, budget);
            long coverageStartTick = in.readLong();
            CaptureStamp stamp = readStamp(in, budget);
            CareerOwnerState journal = readJournal(in, budget);
            BoundedMarketSignalState.CareerOwnerState l1 = readL1(in, budget);
            BoundedParticipantActivityState.CareerOwnerState l2 = readL2(in, budget);
            FactProviderValues provider = readProvider(in, budget);
            TransitionArchiveState archive = readArchive(in, budget);
            if (in.available() != 0) {
                throw new IllegalArgumentException("Career public-intelligence payload has trailing bytes");
            }
            DecodedValues values = new DecodedValues(coverageStartTick, stamp, journal,
                    l1, l2, provider, archive, committedSourcePresent);
            if (!CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND.equals(producerKind)
                    || !CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE.equals(producerInstance)
                    || ownerRevision != CareerPublicIntelligenceOwnerSnapshot.REVISION
                    || capability != CareerPublicIntelligenceOwnerSnapshot.CapabilityState.PRESENT
                    || continuity != CareerPublicIntelligenceOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN
                    || rootCoverage != (journal.droppedCount() == 0
                            ? CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN
                            : CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.INCOMPLETE)
                    || l1Coverage != CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN
                    || l2Coverage != CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN
                    || depthCoverage != CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN
                    || stamp.journalGeneration() != journal.generation()
                    || !stamp.symbol().equals(journal.symbol())) {
                throw new IllegalArgumentException("Career public-intelligence owner identity is invalid");
            }
            return values;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career public-intelligence payload is malformed", failure);
        }
    }

    public static DecodedValues roundTripValues(CareerPublicIntelligenceOwnerSnapshot snapshot) {
        byte[] source = encode(snapshot);
        try {
            DecodedValues decoded = decodeValues(source);
            if (!hasSameEncodingValues(decoded, source)) {
                throw new IllegalStateException(
                        "Career public-intelligence codec changed decoded values");
            }
            return decoded;
        } finally {
            Arrays.fill(source, (byte) 0);
        }
    }

    public static boolean hasSameEncodingValues(CareerPublicIntelligenceOwnerSnapshot source,
            DecodedValues decoded) {
        if (source == null || decoded == null) return false;
        byte[] expected = encode(source);
        try {
            return hasSameEncodingValues(decoded, expected);
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    public static boolean hasSameEncoding(CareerPublicIntelligenceOwnerSnapshot left,
            CareerPublicIntelligenceOwnerSnapshot right) {
        if (left == null || right == null) return false;
        byte[] expected = encode(left);
        try {
            return hasSameEncodingValues(right.decodedValues(), expected);
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    public static byte[] encodeValues(DecodedValues values) {
        Objects.requireNonNull(values, "values");
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget =
                new CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget();
        BoundedOutputStream bytes = new BoundedOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            writeValues(values, out, budget);
            return bytes.toByteArray();
        } catch (IOException failure) {
            throw new IllegalArgumentException("Career public-intelligence payload cannot be encoded", failure);
        }
    }

    private static boolean hasSameEncodingValues(DecodedValues values, byte[] expected) {
        Objects.requireNonNull(values, "values");
        Objects.requireNonNull(expected, "expected");
        if (expected.length == 0 || expected.length > MAX_ENCODED_BYTES) return false;
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget =
                new CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget();
        ComparingOutputStream comparison = new ComparingOutputStream(expected);
        try (DataOutputStream out = new DataOutputStream(comparison)) {
            writeValues(values, out, budget);
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career public-intelligence comparison failed", impossible);
        }
        return comparison.matches();
    }

    private static void writeValues(DecodedValues values, DataOutputStream out,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        budget.add(16);
        out.writeInt(MAGIC);
        out.writeInt(SCHEMA_REVISION);
        writeText(out, CareerPublicIntelligenceOwnerSnapshot.PRODUCER_KIND, budget);
        writeText(out, CareerPublicIntelligenceOwnerSnapshot.PRODUCER_INSTANCE, budget);
        out.writeInt(CareerPublicIntelligenceOwnerSnapshot.REVISION);
        out.writeByte(values.committedSourcePresent() ? 1 : 0);
        writeEnum(out, CareerPublicIntelligenceOwnerSnapshot.CapabilityState.PRESENT, budget);
        writeEnum(out, CareerPublicIntelligenceOwnerSnapshot.ProductionContinuity.UNKNOWN_UNPROVEN,
                budget);
        writeEnum(out, values.journal().droppedCount() == 0
                ? CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN
                : CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.INCOMPLETE, budget);
        writeEnum(out, CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN, budget);
        writeEnum(out, CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN, budget);
        writeEnum(out, CareerPublicIntelligenceOwnerSnapshot.HistoryCoverage.UNKNOWN, budget);
        out.writeLong(values.coverageStartTick());
        writeStamp(out, values.stamp(), budget);
        writeJournal(out, values.journal(), budget);
        writeL1(out, values.l1(), budget);
        writeL2(out, values.l2(), budget);
        writeProvider(out, values.factProvider(), budget);
        writeArchive(out, values.transitionArchive(), budget);
        out.flush();
    }

    private static void writeStamp(DataOutputStream out, CaptureStamp value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeCareerId(out, value.careerId());
        out.writeLong(value.generation());
        out.writeInt(value.day());
        writeEnum(out, value.phase(), budget);
        out.writeInt(value.tradingTicksCompleted());
        out.writeLong(value.phaseEpoch());
        out.writeLong(value.simulationTick());
        writeText(out, value.symbol(), budget);
        out.writeLong(value.journalGeneration());
    }

    private static CaptureStamp readStamp(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return new CaptureStamp(readCareerId(in), in.readLong(), in.readInt(),
                readEnum(in, CareerTradingPhase.class, budget), in.readInt(), in.readLong(),
                in.readLong(), readText(in, budget), in.readLong());
    }

    private static void writeJournal(DataOutputStream out, CareerOwnerState value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeLong(value.generation());
        writeText(out, value.symbol(), budget);
        out.writeInt(value.retentionPolicy().maxRecords());
        out.writeLong(value.retentionPolicy().retentionTicks());
        out.writeLong(value.lastProducedSimulationTick());
        out.writeLong(value.nextSequence());
        out.writeLong(value.sourceConfirmedHighWater());
        out.writeLong(value.droppedCount());
        out.writeLong(value.l1EvaluationCount());
        out.writeLong(value.l2EvaluationCount());
        out.writeLong(value.productionPassCount());
        writeEnumLongMap(out, PlayerPublicTransitionKind.class,
                value.l1TransitionCounts(), budget);
        writeEnumLongMap(out, PlayerPublicTransitionKind.class,
                value.l2TransitionCounts(), budget);
        writeEnumSet(out, MarketSignalType.class, value.seenL1Types(), budget);
        writeEnumSet(out, ParticipantActivityType.class, value.seenL2Types(), budget);
        writeList(out, value.transitions(), budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeTransition);
        writeMarketView(out, value.currentMarketView(), budget);
        writeActivityView(out, value.currentActivityView(), budget);
        writeEnumValueMap(out, MarketSignalType.class, value.lastL1Current(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeMarketSignal);
        writeEnumValueMap(out, ParticipantActivityType.class, value.lastL2Current(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeActivitySignal);
    }

    private static CareerOwnerState readJournal(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        long generation = in.readLong();
        String symbol = readText(in, budget);
        SimulationPublicIntelligenceRetentionPolicy retention =
                new SimulationPublicIntelligenceRetentionPolicy(in.readInt(), in.readLong());
        long lastTick = in.readLong();
        long next = in.readLong();
        long highWater = in.readLong();
        long dropped = in.readLong();
        long l1Count = in.readLong();
        long l2Count = in.readLong();
        long passes = in.readLong();
        Map<PlayerPublicTransitionKind, Long> l1Counts =
                readEnumLongMap(in, PlayerPublicTransitionKind.class, budget);
        Map<PlayerPublicTransitionKind, Long> l2Counts =
                readEnumLongMap(in, PlayerPublicTransitionKind.class, budget);
        java.util.Set<MarketSignalType> seenL1 = readEnumSet(in, MarketSignalType.class, budget);
        java.util.Set<ParticipantActivityType> seenL2 =
                readEnumSet(in, ParticipantActivityType.class, budget);
        List<PlayerPublicTransitionRecord> transitions = readList(in, budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readTransition);
        PublicMarketIntelligenceView market = readMarketView(in, budget);
        ParticipantActivityView activity = readActivityView(in, budget);
        Map<MarketSignalType, MarketSignal> lastL1 = readEnumValueMap(in, MarketSignalType.class,
                budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readMarketSignal);
        Map<ParticipantActivityType, ParticipantActivitySignal> lastL2 =
                readEnumValueMap(in, ParticipantActivityType.class, budget,
                        CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readActivitySignal);
        return new CareerOwnerState(generation, symbol, retention, lastTick, next, highWater,
                dropped, l1Count, l2Count, passes, l1Counts, l2Counts, seenL1, seenL2,
                transitions, market, activity, lastL1, lastL2);
    }

    private static void writeL1(DataOutputStream out, BoundedMarketSignalState.CareerOwnerState value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnumValueMap(out, MarketSignalType.class, value.current(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeMarketSignal);
        writeList(out, value.transitions(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeMarketSignal);
        out.writeLong(value.coalescedObservationCount());
        out.writeLong(value.expiredSignalCount());
    }

    private static BoundedMarketSignalState.CareerOwnerState readL1(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        Map<MarketSignalType, MarketSignal> current = readEnumValueMap(in, MarketSignalType.class,
                budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readMarketSignal);
        List<MarketSignal> transitions = readList(in, budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readMarketSignal);
        return new BoundedMarketSignalState.CareerOwnerState(current, transitions,
                in.readLong(), in.readLong());
    }

    private static void writeL2(DataOutputStream out,
            BoundedParticipantActivityState.CareerOwnerState value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnumValueMap(out, ParticipantActivityType.class, value.current(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeActivitySignal);
        writeCount(out, value.candidateWindows().size(), budget);
        for (Map.Entry<ParticipantActivityType, List<ParticipantActivityEngine.ActivityObservation>> entry
                : enumEntries(ParticipantActivityType.class, value.candidateWindows())) {
            writeEnum(out, entry.getKey(), budget);
            writeList(out, entry.getValue(), budget,
                    CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeObservation);
        }
        writeEnumLongMap(out, ParticipantActivityType.class, value.candidateCounts(), budget);
        writeEnumLongMap(out, ParticipantActivityType.class, value.activationCounts(), budget);
        writeEnumLongMap(out, ParticipantActivityType.class, value.expiryCounts(), budget);
        writeEnumLongMap(out, ParticipantActivityType.class, value.coalescedCounts(), budget);
        writeEnumLongMap(out, ParticipantActivityType.class, value.conflictCounts(), budget);
        writeList(out, value.transitions(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeActivitySignal);
        out.writeLong(value.lastAppliedTick());
        out.writeLong(value.candidateCount());
        out.writeLong(value.activationCount());
        out.writeLong(value.expiryCount());
        out.writeLong(value.coalescedObservationCount());
        out.writeLong(value.conflictCount());
    }

    private static BoundedParticipantActivityState.CareerOwnerState readL2(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        Map<ParticipantActivityType, ParticipantActivitySignal> current = readEnumValueMap(in,
                ParticipantActivityType.class, budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readActivitySignal);
        int windows = readCount(in, budget, 8);
        EnumMap<ParticipantActivityType, List<ParticipantActivityEngine.ActivityObservation>> candidates =
                new EnumMap<>(ParticipantActivityType.class);
        for (int i = 0; i < windows; i++) {
            ParticipantActivityType type = readEnum(in, ParticipantActivityType.class, budget);
            if (candidates.put(type, readList(in, budget,
                    CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readObservation)) != null) {
                throw new IllegalArgumentException("Career L2 candidate map has duplicate keys");
            }
        }
        Map<ParticipantActivityType, Long> candidateCounts =
                readEnumLongMap(in, ParticipantActivityType.class, budget);
        Map<ParticipantActivityType, Long> activationCounts =
                readEnumLongMap(in, ParticipantActivityType.class, budget);
        Map<ParticipantActivityType, Long> expiryCounts =
                readEnumLongMap(in, ParticipantActivityType.class, budget);
        Map<ParticipantActivityType, Long> coalescedCounts =
                readEnumLongMap(in, ParticipantActivityType.class, budget);
        Map<ParticipantActivityType, Long> conflictCounts =
                readEnumLongMap(in, ParticipantActivityType.class, budget);
        List<ParticipantActivitySignal> transitions = readList(in, budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readActivitySignal);
        return new BoundedParticipantActivityState.CareerOwnerState(current, candidates,
                candidateCounts, activationCounts, expiryCounts, coalescedCounts, conflictCounts,
                transitions, in.readLong(), in.readLong(), in.readLong(), in.readLong(),
                in.readLong(), in.readLong());
    }

    private static void writeProvider(DataOutputStream out, FactProviderValues value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        List<SourceReference> refs = value.sourceReferences().values().stream()
                .sorted(java.util.Comparator.comparingInt(SourceReference::id)).toList();
        writeCount(out, refs.size(), budget);
        for (SourceReference ref : refs) writeSourceReference(out, ref, budget);
        writeList(out, value.depthHistory(), budget, (stream, entry, b) -> {
            writeDepthSample(stream, entry.sample(), b);
            stream.writeInt(entry.sourceReferenceId());
        });
        out.writeLong(value.cachedTick());
        out.writeBoolean(value.cachedFrame() != null);
        if (value.cachedFrame() != null) {
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeMarketFrame(
                    out, value.cachedFrame(), budget);
        }
        out.writeBoolean(value.cachedQuoteSourceSnapshot() != null);
        if (value.cachedQuoteSourceSnapshot() != null) {
            writeText(out, value.cachedQuoteSourceSnapshot().name(), budget);
            out.writeLong(value.cachedQuoteSourceSnapshot().priceBits());
            out.writeLong(value.cachedQuoteSourceSnapshot().previousPriceBits());
        }
        out.writeInt(value.cachedCurrentSourceReferenceId());
        writeNullableReceipt(out, value.cachedCurrentDepthReceipt(), budget);
        writeList(out, value.cachedPriorSourceReferenceIds(), budget,
                (stream, id, ignored) -> stream.writeInt(id));
        writeList(out, value.cachedPriorDepthReceipts(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeReceipt);
        out.writeInt(value.cachedRawLastTradeVolume());
    }

    private static FactProviderValues readProvider(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        int referenceCount = readCount(in, budget, 8);
        Map<Integer, SourceReference> refs = new LinkedHashMap<>();
        for (int i = 0; i < referenceCount; i++) {
            SourceReference ref = readSourceReference(in, budget);
            if (refs.put(ref.id(), ref) != null) {
                throw new IllegalArgumentException("Career source-reference table has duplicate ids");
            }
        }
        List<DepthSampleReference> depth = readList(in, budget, (stream, b) ->
                new DepthSampleReference(readDepthSample(stream, b), stream.readInt()));
        long cachedTick = in.readLong();
        PublicMarketFactFrame frame = readBoolean(in)
                ? CareerPublicIntelligenceTickInputHistoryBinaryCodec.readMarketFrame(in, budget) : null;
        PublicMarketFactProvider.QuoteSourceSnapshot quote = readBoolean(in)
                ? new PublicMarketFactProvider.QuoteSourceSnapshot(readText(in, budget),
                        in.readLong(), in.readLong()) : null;
        int currentRef = in.readInt();
        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt currentReceipt =
                readNullableReceipt(in, budget);
        List<Integer> priorRefs = readList(in, budget, (stream, ignored) -> stream.readInt());
        List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt> priorReceipts =
                readList(in, budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readReceipt);
        int volume = in.readInt();
        return new FactProviderValues(depth, cachedTick, frame, quote, currentRef,
                currentReceipt, priorRefs, priorReceipts, volume, refs);
    }

    private static void writeSourceReference(DataOutputStream out, SourceReference value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeInt(value.id());
        writeEnum(out, value.status(), budget);
        if (value.status() == CareerCurrentQuoteDepthSource.Status.EXACT) {
            writeCareerId(out, value.sourceCareerId());
            out.writeLong(value.sourceGeneration());
            out.writeLong(value.ownerSequence());
            writePublicOrderBookFacts(out, value.facts(), budget);
            writeRetailDepth(out, value.retailQuoteDepth(), budget);
        }
    }

    private static SourceReference readSourceReference(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        int id = in.readInt();
        CareerCurrentQuoteDepthSource.Status status = readEnum(in,
                CareerCurrentQuoteDepthSource.Status.class, budget);
        if (status == CareerCurrentQuoteDepthSource.Status.UNKNOWN) {
            return new SourceReference(id, status, null, 0L, -1L, null, null);
        }
        return new SourceReference(id, status, readCareerId(in), in.readLong(), in.readLong(),
                readPublicOrderBookFacts(in, budget), readRetailDepth(in, budget));
    }

    private static void writePublicOrderBookFacts(DataOutputStream out,
            PublicMarketOrderBookFacts value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnum(out, value.tickSize().availability(), budget);
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeRawDouble(out, value.tickSize().value());
        writeSideFacts(out, value.bids(), budget);
        writeSideFacts(out, value.asks(), budget);
    }

    private static PublicMarketOrderBookFacts readPublicOrderBookFacts(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        PublicMarketOrderBookFacts.TickSizeFacts tick = new PublicMarketOrderBookFacts.TickSizeFacts(
                readEnum(in, FactAvailability.class, budget),
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.readRawDouble(in));
        return new PublicMarketOrderBookFacts(tick, readSideFacts(in, budget), readSideFacts(in, budget));
    }

    private static void writeSideFacts(DataOutputStream out, PublicMarketOrderBookFacts.SideFacts value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnum(out, value.side(), budget);
        writeEnum(out, value.availability(), budget);
        writeCount(out, value.levels().size(), budget);
        for (PublicMarketOrderBookFacts.Level level : value.levels()) {
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeRawDouble(out, level.price());
            out.writeLong(level.remainingVolume());
            out.writeInt(level.orderCount());
        }
        out.writeLong(value.visibleDepth());
    }

    private static PublicMarketOrderBookFacts.SideFacts readSideFacts(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        OrderSide side = readEnum(in, OrderSide.class, budget);
        FactAvailability availability = readEnum(in, FactAvailability.class, budget);
        int count = readCount(in, budget, 20);
        List<PublicMarketOrderBookFacts.Level> levels = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            levels.add(new PublicMarketOrderBookFacts.Level(
                    CareerPublicIntelligenceTickInputHistoryBinaryCodec.readRawDouble(in),
                    in.readLong(), in.readInt()));
        }
        return new PublicMarketOrderBookFacts.SideFacts(side, availability, levels, in.readLong());
    }

    private static void writeRetailDepth(DataOutputStream out,
            CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeList(out, value.bids(), budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeTopDepth);
        writeList(out, value.asks(), budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeTopDepth);
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth readRetailDepth(
            DataInputStream in, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        return new CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth(
                readList(in, budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readTopDepth),
                readList(in, budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readTopDepth));
    }

    private static void writeTopDepth(DataOutputStream out,
            CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeRawDouble(out, value.price());
        out.writeInt(value.remainingVolume());
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth readTopDepth(
            DataInputStream in, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        return new CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth(
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.readRawDouble(in), in.readInt());
    }

    private static void writeDepthSample(DataOutputStream out, PublicMarketFactFrame.DepthSample value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeLong(value.bidDepth());
        out.writeLong(value.askDepth());
        writeEnum(out, value.bidAvailability(), budget);
        writeEnum(out, value.askAvailability(), budget);
    }

    private static PublicMarketFactFrame.DepthSample readDepthSample(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return new PublicMarketFactFrame.DepthSample(in.readLong(), in.readLong(),
                readEnum(in, FactAvailability.class, budget), readEnum(in, FactAvailability.class, budget));
    }

    private static void writeNullableReceipt(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt receipt,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeBoolean(receipt != null);
        if (receipt != null) writeReceipt(out, receipt, budget);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
            readNullableReceipt(DataInputStream in,
                    CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return readBoolean(in) ? readReceipt(in, budget) : null;
    }

    private static void writeReceipt(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnum(out, value.status(), budget);
        writeNullableCareerId(out, value.sourceCareerId());
        out.writeLong(value.sourceGeneration());
        writeText(out, value.sourceProducerKind(), budget);
        writeText(out, value.sourceProducerInstance(), budget);
        out.writeLong(value.sourceOwnerSequence());
        writeEventKey(out, value.factInputKey(), budget);
        out.writeLong(value.passStamp());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt
            readReceipt(DataInputStream in,
                    CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return new CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceReceipt(
                readEnum(in, CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceStatus.class,
                        budget), readNullableCareerId(in), in.readLong(), readText(in, budget),
                readText(in, budget), in.readLong(), readEventKey(in, budget), in.readLong());
    }

    private static void writeEventKey(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.EventKey value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeCareerId(out, value.careerId());
        writeEnum(out, value.producerKind(), budget);
        writeText(out, value.stableInstanceId(), budget);
        out.writeLong(value.producerSequence());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.EventKey readEventKey(
            DataInputStream in, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        return new CareerPublicIntelligenceTickInputHistorySnapshot.EventKey(readCareerId(in),
                readEnum(in, CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind.class,
                        budget), readText(in, budget), in.readLong());
    }

    private static void writeArchive(DataOutputStream out, TransitionArchiveState value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeList(out, value.entries(), budget, (stream, entry, b) -> {
            ArchivedTransitionIdentity identity = entry.identity();
            writeCareerId(stream, identity.careerId());
            writeText(stream, identity.producerKind(), b);
            writeText(stream, identity.producerInstance(), b);
            stream.writeLong(identity.sequence());
            writeTransition(stream, entry.record(), b);
        });
        TransitionArchiveMetadata metadata = value.metadata();
        out.writeLong(metadata.archiveHighWater());
        out.writeLong(metadata.lastCompletedPassTick());
        writeEnum(out, metadata.lastPassOutcome(), budget);
        out.writeLong(metadata.lastPreparationStamp());
        out.writeLong(metadata.activePassStamp());
        out.writeBoolean(metadata.failureAuthorityOutstanding());
        out.writeBoolean(metadata.candidatePending());
        out.writeLong(metadata.pendingCandidateSequence());
        out.writeLong(metadata.pendingCandidatePassStamp());
    }

    private static TransitionArchiveState readArchive(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        List<ArchivedTransition> entries = readList(in, budget, (stream, b) -> {
            ArchivedTransitionIdentity identity = new ArchivedTransitionIdentity(readCareerId(stream),
                    readText(stream, b), readText(stream, b), stream.readLong());
            return new ArchivedTransition(identity, readTransition(stream, b));
        });
        TransitionArchiveMetadata metadata = new TransitionArchiveMetadata(in.readLong(), in.readLong(),
                readEnum(in, ArchivePassOutcome.class, budget), in.readLong(), in.readLong(),
                readBoolean(in), readBoolean(in), in.readLong(), in.readLong());
        return new TransitionArchiveState(entries, metadata);
    }

    private static void writeTransition(DataOutputStream out, PlayerPublicTransitionRecord value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeLong(value.generation());
        out.writeLong(value.sequence());
        writeEnum(out, value.layer(), budget);
        writeText(out, value.publicType(), budget);
        writeEnum(out, value.transitionKind(), budget);
        out.writeLong(value.observedTick());
        out.writeLong(value.startTick());
        out.writeBoolean(value.endTick() != null);
        if (value.endTick() != null) out.writeLong(value.endTick());
        writeEnum(out, value.direction(), budget);
        writeEnum(out, value.strength(), budget);
        writeEnum(out, value.attribution(), budget);
        writeList(out, value.evidence(), budget, (stream, evidence, b) -> {
            writeText(stream, evidence.key(), b);
            writeText(stream, evidence.data(), b);
        });
    }

    private static PlayerPublicTransitionRecord readTransition(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        long generation = in.readLong();
        long sequence = in.readLong();
        var layer = readEnum(in, StockMainAction.application.intelligence.PlayerPublicTransitionLayer.class,
                budget);
        String publicType = readText(in, budget);
        var kind = readEnum(in, StockMainAction.application.intelligence.PlayerPublicTransitionKind.class,
                budget);
        long observedTick = in.readLong();
        long startTick = in.readLong();
        Long endTick = readBoolean(in) ? in.readLong() : null;
        var direction = readEnum(in, StockMainAction.application.intelligence.PlayerPublicDirection.class,
                budget);
        SignalStrength strength = readEnum(in, SignalStrength.class, budget);
        var attribution = readEnum(in,
                StockMainAction.application.intelligence.PlayerPublicAttribution.class, budget);
        List<PlayerPublicEvidence> evidence = readList(in, budget, (stream, b) ->
                new PlayerPublicEvidence(readText(stream, b), readText(stream, b)));
        return new PlayerPublicTransitionRecord(generation, sequence, layer, publicType, kind,
                observedTick, startTick, endTick, direction, strength, attribution, evidence);
    }

    private static void writeMarketView(DataOutputStream out, PublicMarketIntelligenceView value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeLong(value.sourceTick());
        writeText(out, value.symbol(), budget);
        writeList(out, value.currentSignals(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeMarketSignal);
        writeList(out, value.recentTransitions(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeMarketSignal);
        writeEnumList(out, value.insufficientDataSignals(), budget);
        writeEnumList(out, value.deferredSignals(), budget);
        out.writeInt(value.historySize());
    }

    private static PublicMarketIntelligenceView readMarketView(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        long tick = in.readLong();
        String symbol = readText(in, budget);
        List<MarketSignal> current = readList(in, budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readMarketSignal);
        List<MarketSignal> transitions = readList(in, budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readMarketSignal);
        List<MarketSignalType> insufficient = readEnumList(in, MarketSignalType.class, budget);
        List<MarketSignalType> deferred = readEnumList(in, MarketSignalType.class, budget);
        return new PublicMarketIntelligenceView(tick, symbol, current, transitions,
                insufficient, deferred, in.readInt());
    }

    private static void writeActivityView(DataOutputStream out, ParticipantActivityView value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        out.writeLong(value.sourceTick());
        writeList(out, value.currentActivities(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeActivitySignal);
        writeList(out, value.recentTransitions(), budget,
                CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeActivitySignal);
        writeEnumList(out, value.insufficientEvidence(), budget);
        writeEnumList(out, value.deferredTypes(), budget);
        out.writeInt(value.historySize());
    }

    private static ParticipantActivityView readActivityView(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return new ParticipantActivityView(in.readLong(),
                readList(in, budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readActivitySignal),
                readList(in, budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::readActivitySignal),
                readEnumList(in, ParticipantActivityType.class, budget),
                readEnumList(in, ParticipantActivityType.class, budget), in.readInt());
    }

    private static void writeMarketSignal(DataOutputStream out, MarketSignal value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnum(out, value.type(), budget);
        out.writeLong(value.observedTick());
        out.writeLong(value.lastObservedTick());
        out.writeLong(value.lastChangedTick());
        out.writeLong(value.expiresTick());
        writeEnum(out, value.freshness(), budget);
        writeEnum(out, value.bias(), budget);
        writeEnum(out, value.condition(), budget);
        writeEnum(out, value.strength(), budget);
        writeEnum(out, value.evidenceQuality(), budget);
        writeEnum(out, value.explanationKey(), budget);
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeRawDouble(out,
                value.evidence().observedValue());
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeRawDouble(out,
                value.evidence().baselineValue());
        out.writeInt(value.evidence().sampleCount());
    }

    private static MarketSignal readMarketSignal(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return new MarketSignal(readEnum(in, MarketSignalType.class, budget), in.readLong(),
                in.readLong(), in.readLong(), in.readLong(),
                readEnum(in, SignalFreshness.class, budget), readEnum(in, MarketSignalBias.class, budget),
                readEnum(in, MarketSignalCondition.class, budget), readEnum(in, SignalStrength.class, budget),
                readEnum(in, SignalEvidenceQuality.class, budget),
                readEnum(in, SignalExplanationKey.class, budget),
                new SignalEvidence(CareerPublicIntelligenceTickInputHistoryBinaryCodec.readRawDouble(in),
                        CareerPublicIntelligenceTickInputHistoryBinaryCodec.readRawDouble(in), in.readInt()));
    }

    private static void writeActivitySignal(DataOutputStream out, ParticipantActivitySignal value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnum(out, value.activityType(), budget);
        writeEnum(out, value.bias(), budget);
        writeEnum(out, value.strength(), budget);
        writeEnum(out, value.evidenceQuality(), budget);
        writeEnum(out, value.attributionLevel(), budget);
        out.writeLong(value.firstObservedTick());
        out.writeLong(value.lastObservedTick());
        out.writeLong(value.expiresTick());
        writeEnum(out, value.freshness(), budget);
        writeList(out, value.evidenceRefs(), budget, (stream, ref, b) -> {
            writeEnum(stream, ref.signalType(), b);
            stream.writeLong(ref.observedTick());
            writeEnum(stream, ref.signalBias(), b);
            writeEnum(stream, ref.condition(), b);
            writeEnum(stream, ref.strength(), b);
            writeEnum(stream, ref.quality(), b);
        });
        writeEnum(out, value.explanationKey(), budget);
    }

    private static ParticipantActivitySignal readActivitySignal(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        ParticipantActivityType type = readEnum(in, ParticipantActivityType.class, budget);
        ParticipantActivityBias bias = readEnum(in, ParticipantActivityBias.class, budget);
        SignalStrength strength = readEnum(in, SignalStrength.class, budget);
        SignalEvidenceQuality quality = readEnum(in, SignalEvidenceQuality.class, budget);
        ParticipantAttributionLevel attribution = readEnum(in, ParticipantAttributionLevel.class, budget);
        long first = in.readLong();
        long last = in.readLong();
        long expires = in.readLong();
        SignalFreshness freshness = readEnum(in, SignalFreshness.class, budget);
        List<ParticipantActivityEvidenceRef> refs = readList(in, budget, (stream, b) ->
                new ParticipantActivityEvidenceRef(readEnum(stream, MarketSignalType.class, b),
                        stream.readLong(), readEnum(stream, MarketSignalBias.class, b),
                        readEnum(stream, MarketSignalCondition.class, b),
                        readEnum(stream, SignalStrength.class, b),
                        readEnum(stream, SignalEvidenceQuality.class, b)));
        ParticipantActivityExplanationKey explanation =
                readEnum(in, ParticipantActivityExplanationKey.class, budget);
        return new ParticipantActivitySignal(type, bias, strength, quality, attribution,
                first, last, expires, freshness, refs, explanation);
    }

    private static void writeObservation(DataOutputStream out,
            ParticipantActivityEngine.ActivityObservation value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeEnum(out, value.activityType(), budget);
        out.writeLong(value.observedTick());
        writeEnum(out, value.bias(), budget);
        writeEnum(out, value.strength(), budget);
        writeEnum(out, value.evidenceQuality(), budget);
        writeEnum(out, value.attributionLevel(), budget);
        writeList(out, value.evidenceRefs(), budget, (stream, ref, b) -> {
            writeEnum(stream, ref.signalType(), b);
            stream.writeLong(ref.observedTick());
            writeEnum(stream, ref.signalBias(), b);
            writeEnum(stream, ref.condition(), b);
            writeEnum(stream, ref.strength(), b);
            writeEnum(stream, ref.quality(), b);
        });
        writeEnum(out, value.explanationKey(), budget);
    }

    private static ParticipantActivityEngine.ActivityObservation readObservation(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        ParticipantActivityType type = readEnum(in, ParticipantActivityType.class, budget);
        long tick = in.readLong();
        ParticipantActivityBias bias = readEnum(in, ParticipantActivityBias.class, budget);
        SignalStrength strength = readEnum(in, SignalStrength.class, budget);
        SignalEvidenceQuality quality = readEnum(in, SignalEvidenceQuality.class, budget);
        ParticipantAttributionLevel attribution = readEnum(in, ParticipantAttributionLevel.class, budget);
        List<ParticipantActivityEvidenceRef> refs = readList(in, budget, (stream, b) ->
                new ParticipantActivityEvidenceRef(readEnum(stream, MarketSignalType.class, b),
                        stream.readLong(), readEnum(stream, MarketSignalBias.class, b),
                        readEnum(stream, MarketSignalCondition.class, b),
                        readEnum(stream, SignalStrength.class, b),
                        readEnum(stream, SignalEvidenceQuality.class, b)));
        return new ParticipantActivityEngine.ActivityObservation(type, tick, bias, strength,
                quality, attribution, refs,
                readEnum(in, ParticipantActivityExplanationKey.class, budget));
    }

    private static <E extends Enum<E>> void writeEnumSet(DataOutputStream out, Class<E> type,
            java.util.Set<E> values,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeCount(out, values.size(), budget);
        for (E value : enumSet(type, values)) writeEnum(out, value, budget);
    }

    private static <E extends Enum<E>> java.util.Set<E> readEnumSet(DataInputStream in,
            Class<E> type, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        int count = readCount(in, budget, 4);
        EnumSet<E> result = EnumSet.noneOf(type);
        for (int i = 0; i < count; i++) {
            if (!result.add(readEnum(in, type, budget))) {
                throw new IllegalArgumentException("Career enum set contains duplicates");
            }
        }
        return result;
    }

    private static <E extends Enum<E>> void writeEnumList(DataOutputStream out,
            List<E> values, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        writeList(out, values, budget, CareerPublicIntelligenceOwnerSnapshotBinaryCodec::writeEnum);
    }

    private static <E extends Enum<E>> List<E> readEnumList(DataInputStream in, Class<E> type,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return readList(in, budget, (stream, b) -> readEnum(stream, type, b));
    }

    private static <E extends Enum<E>, V> void writeEnumValueMap(DataOutputStream out,
            Class<E> type, Map<E, V> values,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget,
            ValueWriter<V> writer) throws IOException {
        writeCount(out, values.size(), budget);
        for (Map.Entry<E, V> entry : enumEntries(type, values)) {
            writeEnum(out, entry.getKey(), budget);
            writer.write(out, entry.getValue(), budget);
        }
    }

    private static <E extends Enum<E>, V> Map<E, V> readEnumValueMap(DataInputStream in,
            Class<E> type, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget,
            ValueReader<V> reader) throws IOException {
        int count = readCount(in, budget, 4);
        EnumMap<E, V> values = new EnumMap<>(type);
        for (int i = 0; i < count; i++) {
            E key = readEnum(in, type, budget);
            V value = reader.read(in, budget);
            if (values.put(key, value) != null) {
                throw new IllegalArgumentException("Career enum map contains duplicate keys");
            }
        }
        return values;
    }

    private static <E extends Enum<E>> void writeEnumLongMap(DataOutputStream out,
            Class<E> type, Map<E, Long> values,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        writeCount(out, values.size(), budget);
        for (Map.Entry<E, Long> entry : enumEntries(type, values)) {
            writeEnum(out, entry.getKey(), budget);
            out.writeLong(entry.getValue());
        }
    }

    private static <E extends Enum<E>> Map<E, Long> readEnumLongMap(DataInputStream in,
            Class<E> type, CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget)
            throws IOException {
        int count = readCount(in, budget, 12);
        EnumMap<E, Long> values = new EnumMap<>(type);
        for (int i = 0; i < count; i++) {
            E key = readEnum(in, type, budget);
            Long value = in.readLong();
            if (values.put(key, value) != null) {
                throw new IllegalArgumentException("Career enum count map contains duplicate keys");
            }
        }
        return values;
    }

    private static <E extends Enum<E>, V> List<Map.Entry<E, V>> enumEntries(Class<E> type,
            Map<E, V> values) {
        EnumMap<E, V> ordered = new EnumMap<>(type);
        ordered.putAll(values);
        return List.copyOf(ordered.entrySet());
    }

    private static <E extends Enum<E>> List<E> enumSet(Class<E> type,
            java.util.Set<E> values) {
        EnumSet<E> ordered = EnumSet.noneOf(type);
        ordered.addAll(values);
        return List.copyOf(ordered);
    }

    @FunctionalInterface private interface ValueWriter<T> {
        void write(DataOutputStream out, T value,
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException;
    }
    @FunctionalInterface private interface ValueReader<T> {
        T read(DataInputStream in,
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException;
    }
    @FunctionalInterface private interface RowWriter<T> {
        void write(DataOutputStream out, T value,
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException;
    }
    @FunctionalInterface private interface RowReader<T> {
        T read(DataInputStream in,
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException;
    }

    private static <T> void writeList(DataOutputStream out, List<T> values,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget,
            RowWriter<T> writer) throws IOException {
        writeCount(out, values.size(), budget);
        for (T value : values) writer.write(out, value, budget);
    }

    private static <T> List<T> readList(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget,
            RowReader<T> reader) throws IOException {
        int count = readCount(in, budget, 1);
        List<T> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) rows.add(reader.read(in, budget));
        return List.copyOf(rows);
    }

    private static void writeCount(DataOutputStream out, int count,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        if (count < 0 || count > MAX_ROWS) {
            throw new IllegalArgumentException("Career public-intelligence row count is invalid");
        }
        budget.add(24L + 8L * count);
        out.writeInt(count);
    }

    private static int readCount(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget,
            int minimumWireBytes) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_ROWS || minimumWireBytes < 1
                || count > in.available() / minimumWireBytes) {
            throw new IllegalArgumentException("Career public-intelligence row count is invalid");
        }
        budget.add(24L + 8L * count);
        return count;
    }

    private static void writeText(DataOutputStream out, String value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeText(out, value, budget);
    }
    private static String readText(DataInputStream in,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return CareerPublicIntelligenceTickInputHistoryBinaryCodec.readText(in, budget);
    }
    private static void writeEnum(DataOutputStream out, Enum<?> value,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeEnum(out, value, budget);
    }
    private static <E extends Enum<E>> E readEnum(DataInputStream in, Class<E> type,
            CareerPublicIntelligenceTickInputHistoryBinaryCodec.Budget budget) throws IOException {
        return CareerPublicIntelligenceTickInputHistoryBinaryCodec.readEnum(in, type, budget);
    }
    private static void writeCareerId(DataOutputStream out, CareerId value) throws IOException {
        CareerPublicIntelligenceTickInputHistoryBinaryCodec.writeCareerId(out, value);
    }
    private static CareerId readCareerId(DataInputStream in) throws IOException {
        return CareerPublicIntelligenceTickInputHistoryBinaryCodec.readCareerId(in);
    }
    private static void writeNullableCareerId(DataOutputStream out, CareerId value)
            throws IOException {
        out.writeBoolean(value != null);
        if (value != null) writeCareerId(out, value);
    }
    private static CareerId readNullableCareerId(DataInputStream in) throws IOException {
        return readBoolean(in) ? readCareerId(in) : null;
    }
    private static boolean readBoolean(DataInputStream in) throws IOException {
        return CareerPublicIntelligenceTickInputHistoryBinaryCodec.readBoolean(in);
    }

    private static final class BoundedOutputStream extends ByteArrayOutputStream {
        @Override public synchronized void write(int value) {
            requireCapacity(1);
            super.write(value);
        }
        @Override public synchronized void write(byte[] value, int offset, int length) {
            requireCapacity(length);
            super.write(value, offset, length);
        }
        private void requireCapacity(int addition) {
            if (addition < 0 || (long) count + addition > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career public-intelligence payload exceeds limit");
            }
        }
    }

    private static final class ComparingOutputStream extends java.io.OutputStream {
        private final byte[] expected;
        private long count;
        private boolean equal = true;

        private ComparingOutputStream(byte[] expected) {
            this.expected = Objects.requireNonNull(expected, "expected");
        }

        @Override public void write(int value) {
            requireCapacity(1);
            if (count >= expected.length || expected[(int) count] != (byte) value) {
                equal = false;
            }
            count++;
        }

        @Override public void write(byte[] values, int offset, int length) {
            Objects.requireNonNull(values, "values");
            if (offset < 0 || length < 0 || length > values.length - offset) {
                throw new IndexOutOfBoundsException();
            }
            requireCapacity(length);
            int comparableLength = (int) Math.min((long) length,
                    Math.max(0L, (long) expected.length - count));
            for (int index = 0; index < comparableLength; index++) {
                if (expected[(int) count + index] != values[offset + index]) equal = false;
            }
            if (comparableLength != length) equal = false;
            count += length;
        }

        private boolean matches() {
            return equal && count == expected.length;
        }

        private void requireCapacity(int addition) {
            if (addition < 0 || count + (long) addition > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException(
                        "Career public-intelligence payload exceeds limit");
            }
        }
    }
}
