package StockMainAction.persistence.session;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.CareerNamedActorInferenceEvidenceFrame;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.PublicMarketFactFrame;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for Career public-intelligence tick inputs. */
final class CareerPublicIntelligenceTickInputHistoryBinaryCodec {
    private static final int MAGIC = 0x43544931; // CTI1
    private static final int SCHEMA_REVISION = 2;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 1024 * 1024;
    private static final int MAX_ROWS = 1_000_000;

    private CareerPublicIntelligenceTickInputHistoryBinaryCodec() { }

    static byte[] encode(CareerPublicIntelligenceTickInputHistorySnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
        Budget budget = new Budget();
        budget.add(256);
        try {
            BoundedOutputStream buffer = new BoundedOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                writeSnapshot(snapshot, output, budget);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory Career tick-input encode failed", impossible);
        }
    }

    static CareerPublicIntelligenceTickInputHistorySnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("Career tick-input payload length is invalid");
        }
        Budget budget = new Budget();
        budget.add(256);
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException("Career tick-input binary schema is unsupported");
            }
            int revision = input.readInt();
            String ownerKind = readText(input, budget);
            String instanceId = readText(input, budget);
            String origin = readText(input, budget);
            String coverage = readText(input, budget);
            CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata facts =
                    readMetadata(input, budget);
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata pre =
                    readMetadata(input, budget);
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata post =
                    readMetadata(input, budget);
            List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore> cores =
                    readList(input, 1, budget, in -> readDepthSourceCore(in, budget));
            List<PublicMarketFactFrame.DepthSample> sampleTable =
                    readList(input, 20, budget, in -> readDepthSample(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput> factRows =
                    readList(input, 96, budget, in ->
                            readFactInput(in, budget, cores, sampleTable));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput> preRows =
                    readList(input, 80, budget, in -> readPreTickInput(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput> postRows =
                    readList(input, 80, budget, in -> readPostPassInput(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery> kevinRows =
                    readList(input, 64, budget, in -> readKevinPrepare(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery> preflightRows =
                    readList(input, 64, budget, in -> readKevinPreflight(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery> retailRows =
                    readList(input, 64, budget, in -> readRetailActorDelivery(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery> opportunityRows =
                    readList(input, 64, budget, in -> readRetailOpportunityDelivery(in, budget));
            List<CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass> passRows =
                    readList(input, Long.BYTES * 2 + 1 + Integer.BYTES,
                            budget, in -> readRetailOpportunityPass(in, budget));
            if (input.available() != 0) {
                throw new IllegalArgumentException("Career tick-input payload has trailing bytes");
            }
            CareerPublicIntelligenceTickInputHistorySnapshot snapshot =
                    new CareerPublicIntelligenceTickInputHistorySnapshot(identity, facts, pre, post,
                            factRows, preRows, postRows, kevinRows, preflightRows,
                            retailRows, opportunityRows, passRows);
            if (!cores.equals(snapshot.depthSourceCoreTable())
                    || !sampleTable.equals(snapshot.depthSampleTable())) {
                throw new IllegalArgumentException(
                        "Career tick-input compact tables are not canonical or fully referenced");
            }
            if (revision != snapshot.revision()
                    || !snapshot.ownerKind().name().equals(ownerKind)
                    || !snapshot.stableInstanceId().equals(instanceId)
                    || !snapshot.origin().name().equals(origin)
                    || !snapshot.coverage().name().equals(coverage)) {
                throw new IllegalArgumentException("Career tick-input owner identity is unsupported");
            }
            requireSupported(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException("Career tick-input payload is malformed", failure);
        }
    }

    static CareerPublicIntelligenceTickInputHistorySnapshot roundTrip(
            CareerPublicIntelligenceTickInputHistorySnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerPublicIntelligenceTickInputHistorySnapshot left,
            CareerPublicIntelligenceTickInputHistorySnapshot right) {
        byte[] expected = encode(left);
        try {
            Objects.requireNonNull(right, "right");
            requireSupported(right);
            Budget budget = new Budget();
            budget.add(256);
            ComparingOutputStream comparison = new ComparingOutputStream(expected);
            try (DataOutputStream output = new DataOutputStream(comparison)) {
                writeSnapshot(right, output, budget);
            } catch (IOException impossible) {
                throw new IllegalStateException(
                        "in-memory Career tick-input comparison failed", impossible);
            }
            return comparison.matches();
        } finally {
            Arrays.fill(expected, (byte) 0);
        }
    }

    static boolean hasSameEncoding(CareerPublicIntelligenceTickInputHistorySnapshot snapshot,
            byte[] expected) {
        Objects.requireNonNull(expected, "expected");
        if (expected.length == 0 || expected.length > MAX_ENCODED_BYTES) return false;
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupported(snapshot);
        Budget budget = new Budget();
        budget.add(256);
        ComparingOutputStream comparison = new ComparingOutputStream(expected);
        try (DataOutputStream output = new DataOutputStream(comparison)) {
            writeSnapshot(snapshot, output, budget);
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career tick-input comparison failed", impossible);
        }
        return comparison.matches();
    }

    private static void writeSnapshot(CareerPublicIntelligenceTickInputHistorySnapshot snapshot,
            DataOutputStream output, Budget budget) throws IOException {
        output.writeInt(MAGIC);
        output.writeInt(SCHEMA_REVISION);
        output.writeInt(snapshot.revision());
        writeText(output, snapshot.ownerKind().name(), budget);
        writeText(output, snapshot.stableInstanceId(), budget);
        writeText(output, snapshot.origin().name(), budget);
        writeText(output, snapshot.coverage().name(), budget);
        writeIdentity(output, snapshot.identity(), budget);
        writeMetadata(output, snapshot.publicMarketFacts(), budget);
        writeMetadata(output, snapshot.modelPreTickInference(), budget);
        writeMetadata(output, snapshot.playerPostPassInference(), budget);
        writeListSize(output, snapshot.depthSourceCoreTable().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore core
                : snapshot.depthSourceCoreTable()) writeDepthSourceCore(output, core, budget);
        writeListSize(output, snapshot.depthSampleTable().size(), budget);
        for (PublicMarketFactFrame.DepthSample sample : snapshot.depthSampleTable()) {
            writeDepthSample(output, sample, budget);
        }
        writeListSize(output, snapshot.publicMarketFactInputs().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput row
                : snapshot.publicMarketFactInputs()) writeFactInput(output, row, budget, snapshot);
        writeListSize(output, snapshot.modelPreTickInferenceInputs().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput row
                : snapshot.modelPreTickInferenceInputs()) writePreTickInput(output, row, budget);
        writeListSize(output, snapshot.playerPostPassInferenceInputs().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput row
                : snapshot.playerPostPassInferenceInputs()) writePostPassInput(output, row, budget);
        writeListSize(output, snapshot.kevinPrepareDepthDeliveries().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery row
                : snapshot.kevinPrepareDepthDeliveries()) writeKevinPrepare(output, row, budget);
        writeListSize(output, snapshot.kevinGoalPreflightDepthDeliveries().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery row
                : snapshot.kevinGoalPreflightDepthDeliveries()) writeKevinPreflight(output, row, budget);
        writeListSize(output, snapshot.retailActorDepthDeliveries().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery row
                : snapshot.retailActorDepthDeliveries()) writeRetailActorDelivery(output, row, budget);
        writeListSize(output, snapshot.retailOpportunityDepthDeliveries().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery row
                : snapshot.retailOpportunityDepthDeliveries()) writeRetailOpportunityDelivery(output, row, budget);
        writeListSize(output, snapshot.retailOpportunityPasses().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass row
                : snapshot.retailOpportunityPasses()) writeRetailOpportunityPass(output, row, budget);
    }

    private static void requireSupported(CareerPublicIntelligenceTickInputHistorySnapshot snapshot) {
        if (snapshot.revision() != CareerPublicIntelligenceTickInputHistorySnapshot.REVISION
                || snapshot.ownerKind()
                        != CareerPublicIntelligenceTickInputHistorySnapshot.OwnerKind
                                .CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY
                || !CareerPublicIntelligenceTickInputHistorySnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.origin() != CareerPublicIntelligenceTickInputHistorySnapshot.Origin.TRUSTED_FACTORY
                || snapshot.coverage() != CareerPublicIntelligenceTickInputHistorySnapshot.Coverage
                        .POST_INSTALL_TICK_INPUTS_COMPLETE) {
            throw new IllegalArgumentException("Career tick-input owner identity or revision is unsupported");
        }
    }

    @FunctionalInterface
    private interface Reader<T> { T read(DataInputStream input) throws IOException; }

    private static <T> List<T> readList(DataInputStream input, int minimumWireBytes,
            Budget budget, Reader<T> reader) throws IOException {
        return readList(input, minimumWireBytes, MAX_ROWS, budget, reader);
    }

    private static <T> List<T> readList(DataInputStream input, int minimumWireBytes,
            int maximumRows, Budget budget, Reader<T> reader) throws IOException {
        int count = input.readInt();
        if (count < 0 || count > maximumRows
                || count > input.available() / minimumWireBytes) {
            throw new IllegalArgumentException("Career tick-input list count is invalid");
        }
        budget.add(24L + 8L * count);
        List<T> rows = new ArrayList<>(count);
        for (int index = 0; index < count; index++) rows.add(reader.read(input));
        return List.copyOf(rows);
    }

    private static void writeListSize(DataOutputStream output, int count, Budget budget)
            throws IOException {
        if (count < 0 || count > MAX_ROWS) {
            throw new IllegalArgumentException("Career tick-input list count is invalid");
        }
        budget.add(24L + 8L * count);
        output.writeInt(count);
    }

    private static void writeIdentity(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity value,
            Budget budget) throws IOException {
        budget.add(96);
        writeCareerId(out, value.careerId());
        out.writeLong(value.generation());
        writeEnum(out, value.origin(), budget);
        out.writeInt(value.day());
        writeEnum(out, value.phase(), budget);
        out.writeInt(value.tradingTicksCompleted());
        out.writeLong(value.phaseEpoch());
        out.writeLong(value.simulationTick());
        writeText(out, value.symbol(), budget);
        out.writeLong(value.journalGeneration());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity readIdentity(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(96);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.CaptureIdentity(
                readCareerId(in), in.readLong(),
                readEnum(in, CareerPublicIntelligenceTickInputHistorySnapshot.Origin.class, budget),
                in.readInt(), readEnum(in, CareerTradingPhase.class, budget), in.readInt(),
                in.readLong(), in.readLong(), readText(in, budget), in.readLong());
    }

    private static void writeMetadata(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata value,
            Budget budget) throws IOException {
        budget.add(112);
        writeEnum(out, value.producerKind(), budget);
        writeText(out, value.stableInstanceId(), budget);
        out.writeLong(value.baselineSequence());
        out.writeLong(value.confirmedHighWater());
        out.writeLong(value.eventCount());
        out.writeLong(value.installBaselineDay());
        out.writeLong(value.installBaselineSimulationTick());
        out.writeLong(value.completedPassCount());
        out.writeLong(value.preventedPassCount());
        writeListSize(out, value.preventedPassStamps().size(), budget);
        for (long stamp : value.preventedPassStamps()) out.writeLong(stamp);
        out.writeLong(value.lastPassStamp());
        writeEnum(out, value.lastPassOutcome(), budget);
        out.writeLong(value.pendingCount());
        out.writeBoolean(value.inDoubt());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata readMetadata(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(112);
        CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind kind = readEnum(in,
                CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind.class, budget);
        String instance = readText(in, budget);
        long baseline = in.readLong();
        long highWater = in.readLong();
        long eventCount = in.readLong();
        long baselineDay = in.readLong();
        long baselineTick = in.readLong();
        long completed = in.readLong();
        long prevented = in.readLong();
        List<Long> stamps = readLongList(in, budget);
        long lastPass = in.readLong();
        CareerPublicIntelligenceTickInputHistorySnapshot.PassOutcome outcome = readEnum(in,
                CareerPublicIntelligenceTickInputHistorySnapshot.PassOutcome.class, budget);
        long pending = in.readLong();
        boolean inDoubt = readBoolean(in);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.StreamMetadata(kind,
                instance, baseline, highWater, eventCount, baselineDay, baselineTick,
                completed, prevented, stamps, lastPass, outcome, pending, inDoubt);
    }

    private static List<Long> readLongList(DataInputStream in, Budget budget) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_ROWS || count > in.available() / Long.BYTES) {
            throw new IllegalArgumentException("Career tick-input long list count is invalid");
        }
        budget.add(24L + 8L * count);
        List<Long> result = new ArrayList<>(count);
        for (int index = 0; index < count; index++) result.add(in.readLong());
        return List.copyOf(result);
    }

    private static void writeEventKey(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.EventKey value,
            Budget budget) throws IOException {
        budget.add(48);
        writeCareerId(out, value.careerId());
        writeEnum(out, value.producerKind(), budget);
        writeText(out, value.stableInstanceId(), budget);
        out.writeLong(value.producerSequence());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.EventKey readEventKey(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(48);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.EventKey(readCareerId(in),
                readEnum(in, CareerPublicIntelligenceTickInputHistorySnapshot.ProducerKind.class, budget),
                readText(in, budget), in.readLong());
    }

    private static void writeDepthSourceCore(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore value,
            Budget budget) throws IOException {
        budget.add(120); // shared core plus its compact index lookup entry
        writeEnum(out, value.status(), budget);
        writeNullableCareerId(out, value.sourceCareerId());
        out.writeLong(value.sourceGeneration());
        writeText(out, value.sourceProducerKind(), budget);
        writeText(out, value.sourceProducerInstance(), budget);
        out.writeLong(value.sourceOwnerSequence());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore
            readDepthSourceCore(DataInputStream in, Budget budget) throws IOException {
        budget.add(120);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore(
                readEnum(in, CareerPublicIntelligenceTickInputHistorySnapshot
                        .QuoteDepthSourceStatus.class, budget),
                readNullableCareerId(in), in.readLong(), readText(in, budget),
                readText(in, budget), in.readLong());
    }

    private static void writeDepthSample(DataOutputStream out,
            PublicMarketFactFrame.DepthSample sample, Budget budget) throws IOException {
        budget.add(88); // shared sample plus its compact index lookup entry
        out.writeLong(sample.bidDepth());
        out.writeLong(sample.askDepth());
        writeEnum(out, sample.bidAvailability(), budget);
        writeEnum(out, sample.askAvailability(), budget);
    }

    private static PublicMarketFactFrame.DepthSample readDepthSample(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(88);
        return new PublicMarketFactFrame.DepthSample(in.readLong(), in.readLong(),
                readEnum(in, FactAvailability.class, budget),
                readEnum(in, FactAvailability.class, budget));
    }

    private static int readTableIndex(DataInputStream in, int tableSize, String name)
            throws IOException {
        int index = in.readInt();
        if (index < 0 || index >= tableSize) {
            throw new IllegalArgumentException("Career tick-input " + name + " index is invalid");
        }
        return index;
    }

    private static void writeQuoteReceipt(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt value,
            Budget budget) throws IOException {
        budget.add(112);
        writeEventKey(out, value.factInputKey(), budget);
        out.writeLong(value.generation());
        out.writeLong(value.sourceTick());
        out.writeLong(value.passStamp());
        writeText(out, value.sourceKind(), budget);
        writeText(out, value.sourceInstance(), budget);
        writeNullableText(out, value.sourceName(), budget);
        out.writeLong(value.currentPriceBits());
        out.writeLong(value.previousPriceBits());
        writeEnum(out, value.status(), budget);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt
            readQuoteReceipt(DataInputStream in, Budget budget) throws IOException {
        budget.add(112);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.L1FactQuoteSourceReceipt(
                readEventKey(in, budget), in.readLong(), in.readLong(), in.readLong(),
                readText(in, budget), readText(in, budget), readNullableText(in, budget),
                in.readLong(), in.readLong(), readEnum(in,
                        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteSourceStatus.class, budget));
    }

    private static void writeVolumeReceipt(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.L1FactLastTradeVolumeSourceReceipt value,
            Budget budget) throws IOException {
        budget.add(96);
        writeEventKey(out, value.factInputKey(), budget);
        out.writeLong(value.generation());
        out.writeLong(value.sourceTick());
        out.writeLong(value.passStamp());
        out.writeInt(value.rawValue());
        writeText(out, value.sourceKind(), budget);
        writeText(out, value.sourceInstance(), budget);
        writeEnum(out, value.status(), budget);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.L1FactLastTradeVolumeSourceReceipt
            readVolumeReceipt(DataInputStream in, Budget budget) throws IOException {
        budget.add(96);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.L1FactLastTradeVolumeSourceReceipt(
                readEventKey(in, budget), in.readLong(), in.readLong(), in.readLong(), in.readInt(),
                readText(in, budget), readText(in, budget), readEnum(in,
                        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteSourceStatus.class, budget));
    }

    private static void writeFactInput(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput value,
            Budget budget, CareerPublicIntelligenceTickInputHistorySnapshot snapshot)
            throws IOException {
        budget.add(192);
        writeEventKey(out, value.key(), budget);
        out.writeLong(value.generation());
        out.writeInt(value.tradingDay());
        writeEnum(out, value.phase(), budget);
        out.writeInt(value.tradingTicksCompleted());
        out.writeLong(value.phaseEpoch());
        writeText(out, value.symbol(), budget);
        out.writeLong(value.consumerTick());
        out.writeLong(value.sourceTick());
        out.writeLong(value.passStamp());
        writeText(out, value.sourceStatus(), budget);
        writeEnum(out, value.coverage(), budget);
        writeMarketFrame(out, value.frame(), budget, snapshot);
        budget.add(4);
        out.writeInt(snapshot.depthSourceCoreIndex(value.currentDepthCore()));
        writeListSize(out, value.priorDepthLinks().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink link
                : value.priorDepthLinks()) {
            budget.add(24);
            out.writeInt(link.sampleIndex());
            out.writeInt(snapshot.depthSourceCoreIndex(link.sourceCore()));
        }
        writeQuoteReceipt(out, value.quoteSourceReceipt(), budget);
        writeVolumeReceipt(out, value.lastTradeVolumeSourceReceipt(), budget);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput
            readFactInput(DataInputStream in, Budget budget,
                    List<CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore> cores,
                    List<PublicMarketFactFrame.DepthSample> samples) throws IOException {
        budget.add(192);
        CareerPublicIntelligenceTickInputHistorySnapshot.EventKey key = readEventKey(in, budget);
        long generation = in.readLong();
        int day = in.readInt();
        CareerTradingPhase phase = readEnum(in, CareerTradingPhase.class, budget);
        int ticks = in.readInt();
        long epoch = in.readLong();
        String symbol = readText(in, budget);
        long consumerTick = in.readLong();
        long sourceTick = in.readLong();
        long passStamp = in.readLong();
        String status = readText(in, budget);
        CareerPublicIntelligenceTickInputHistorySnapshot.Coverage coverage = readEnum(in,
                CareerPublicIntelligenceTickInputHistorySnapshot.Coverage.class, budget);
        PublicMarketFactFrame frame = readMarketFrame(in, budget, samples);
        budget.add(4);
        CareerPublicIntelligenceTickInputHistorySnapshot.QuoteDepthSourceCore current =
                cores.get(readTableIndex(in, cores.size(), "depth source core"));
        List<CareerPublicIntelligenceTickInputHistorySnapshot.DepthSourceLink> prior =
                readList(in, 8, PublicMarketFactFrame.MAX_HISTORY, budget, source -> {
                    budget.add(24);
                    return new CareerPublicIntelligenceTickInputHistorySnapshot
                        .DepthSourceLink(source.readInt(),
                                cores.get(readTableIndex(source, cores.size(),
                                                "prior depth source core")));
                });
        return CareerPublicIntelligenceTickInputHistorySnapshot.PublicMarketFactInput.compact(key,
                generation, day, phase, ticks, epoch, symbol, consumerTick, sourceTick,
                passStamp, status, coverage, frame, current, prior,
                readQuoteReceipt(in, budget), readVolumeReceipt(in, budget));
    }

    private static void writePreTickInput(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput value,
            Budget budget) throws IOException {
        budget.add(160);
        writeInferenceInputFields(out, value.key(), value.generation(), value.tradingDay(),
                value.phase(), value.tradingTicksCompleted(), value.phaseEpoch(), value.symbol(),
                value.consumerTick(), value.sourceTick(), value.passStamp(), value.sourceStatus(),
                value.coverage(), budget);
        writeInferenceFrame(out, value.frame(), budget);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput
            readPreTickInput(DataInputStream in, Budget budget) throws IOException {
        budget.add(160);
        InferenceFields f = readInferenceInputFields(in, budget);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.ModelPreTickInferenceInput(
                f.key, f.generation, f.day, f.phase, f.ticks, f.epoch, f.symbol, f.consumerTick,
                f.sourceTick, f.passStamp, f.status, f.coverage, readInferenceFrame(in, budget));
    }

    private static void writePostPassInput(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput value,
            Budget budget) throws IOException {
        budget.add(160);
        writeInferenceInputFields(out, value.key(), value.generation(), value.tradingDay(),
                value.phase(), value.tradingTicksCompleted(), value.phaseEpoch(), value.symbol(),
                value.consumerTick(), value.sourceTick(), value.passStamp(), value.sourceStatus(),
                value.coverage(), budget);
        writeInferenceFrame(out, value.frame(), budget);
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput
            readPostPassInput(DataInputStream in, Budget budget) throws IOException {
        budget.add(160);
        InferenceFields f = readInferenceInputFields(in, budget);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.PlayerPostPassInferenceInput(
                f.key, f.generation, f.day, f.phase, f.ticks, f.epoch, f.symbol, f.consumerTick,
                f.sourceTick, f.passStamp, f.status, f.coverage, readInferenceFrame(in, budget));
    }

    private static void writeInferenceInputFields(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.EventKey key, long generation,
            int day, CareerTradingPhase phase, int ticks, long epoch, String symbol,
            long consumerTick, long sourceTick, long passStamp, String status,
            CareerPublicIntelligenceTickInputHistorySnapshot.Coverage coverage,
            Budget budget) throws IOException {
        writeEventKey(out, key, budget);
        out.writeLong(generation);
        out.writeInt(day);
        writeEnum(out, phase, budget);
        out.writeInt(ticks);
        out.writeLong(epoch);
        writeText(out, symbol, budget);
        out.writeLong(consumerTick);
        out.writeLong(sourceTick);
        out.writeLong(passStamp);
        writeText(out, status, budget);
        writeEnum(out, coverage, budget);
    }

    private record InferenceFields(CareerPublicIntelligenceTickInputHistorySnapshot.EventKey key,
            long generation, int day, CareerTradingPhase phase, int ticks, long epoch,
            String symbol, long consumerTick, long sourceTick, long passStamp, String status,
            CareerPublicIntelligenceTickInputHistorySnapshot.Coverage coverage) { }

    private static InferenceFields readInferenceInputFields(DataInputStream in, Budget budget)
            throws IOException {
        return new InferenceFields(readEventKey(in, budget), in.readLong(), in.readInt(),
                readEnum(in, CareerTradingPhase.class, budget), in.readInt(), in.readLong(),
                readText(in, budget), in.readLong(), in.readLong(), in.readLong(),
                readText(in, budget), readEnum(in,
                        CareerPublicIntelligenceTickInputHistorySnapshot.Coverage.class, budget));
    }

    private static void writeKevinPrepare(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery value,
            Budget budget) throws IOException {
        budget.add(128);
        out.writeLong(value.consumerTick());
        out.writeLong(value.passStamp());
        writeEnum(out, value.status(), budget);
        writeNullableCareerId(out, value.sourceCareerId());
        out.writeLong(value.sourceGeneration());
        writeText(out, value.sourceProducerKind(), budget);
        writeText(out, value.sourceProducerInstance(), budget);
        out.writeLong(value.sourceOwnerSequence());
        writeRawDouble(out, value.bestBid());
        writeRawDouble(out, value.bestAsk());
        out.writeInt(value.bidVolume());
        out.writeInt(value.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery
            readKevinPrepare(DataInputStream in, Budget budget) throws IOException {
        budget.add(128);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDelivery(
                in.readLong(), in.readLong(), readEnum(in,
                        CareerPublicIntelligenceTickInputHistorySnapshot.KevinPrepareDepthDeliveryStatus.class,
                        budget), readNullableCareerId(in), in.readLong(), readText(in, budget),
                readText(in, budget), in.readLong(), readRawDouble(in), readRawDouble(in),
                in.readInt(), in.readInt());
    }

    private static void writeKevinPreflight(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery value,
            Budget budget) throws IOException {
        budget.add(128);
        out.writeLong(value.consumerTick());
        out.writeLong(value.passStamp());
        writeEnum(out, value.status(), budget);
        writeNullableCareerId(out, value.sourceCareerId());
        out.writeLong(value.sourceGeneration());
        writeText(out, value.sourceProducerKind(), budget);
        writeText(out, value.sourceProducerInstance(), budget);
        out.writeLong(value.sourceOwnerSequence());
        writeRawDouble(out, value.bestBid());
        writeRawDouble(out, value.bestAsk());
        out.writeInt(value.bidVolume());
        out.writeInt(value.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery
            readKevinPreflight(DataInputStream in, Budget budget) throws IOException {
        budget.add(128);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDelivery(
                in.readLong(), in.readLong(), readEnum(in,
                        CareerPublicIntelligenceTickInputHistorySnapshot.KevinGoalPreflightDepthDeliveryStatus.class,
                        budget), readNullableCareerId(in), in.readLong(), readText(in, budget),
                readText(in, budget), in.readLong(), readRawDouble(in), readRawDouble(in),
                in.readInt(), in.readInt());
    }

    private static void writeRetailActorDelivery(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery value,
            Budget budget) throws IOException {
        budget.add(112);
        out.writeLong(value.consumerTick());
        out.writeLong(value.passStamp());
        out.writeInt(value.actorIndex());
        writeCareerId(out, value.sourceCareerId());
        out.writeLong(value.sourceGeneration());
        writeText(out, value.sourceProducerKind(), budget);
        writeText(out, value.sourceProducerInstance(), budget);
        out.writeLong(value.sourceOwnerSequence());
        writeRawDouble(out, value.bestBid());
        writeRawDouble(out, value.bestAsk());
        out.writeInt(value.bidVolume());
        out.writeInt(value.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery
            readRetailActorDelivery(DataInputStream in, Budget budget) throws IOException {
        budget.add(112);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.RetailActorDepthDelivery(
                in.readLong(), in.readLong(), in.readInt(), readCareerId(in), in.readLong(),
                readText(in, budget), readText(in, budget), in.readLong(), readRawDouble(in),
                readRawDouble(in), in.readInt(), in.readInt());
    }

    private static void writeRetailOpportunityDelivery(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery value,
            Budget budget) throws IOException {
        budget.add(128);
        out.writeLong(value.consumerTick());
        out.writeLong(value.passStamp());
        out.writeInt(value.invocationOrdinal());
        out.writeInt(value.actorIndex());
        writeEnum(out, value.consumerKind(), budget);
        writeCareerId(out, value.sourceCareerId());
        out.writeLong(value.sourceGeneration());
        writeText(out, value.sourceProducerKind(), budget);
        writeText(out, value.sourceProducerInstance(), budget);
        out.writeLong(value.sourceOwnerSequence());
        writeRawDouble(out, value.bestBid());
        writeRawDouble(out, value.bestAsk());
        out.writeInt(value.bidVolume());
        out.writeInt(value.askVolume());
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery
            readRetailOpportunityDelivery(DataInputStream in, Budget budget) throws IOException {
        budget.add(128);
        return new CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityDepthDelivery(
                in.readLong(), in.readLong(), in.readInt(), in.readInt(), readEnum(in,
                        CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind.class,
                        budget), readCareerId(in), in.readLong(), readText(in, budget),
                readText(in, budget), in.readLong(), readRawDouble(in), readRawDouble(in),
                in.readInt(), in.readInt());
    }

    private static void writeRetailOpportunityPass(DataOutputStream out,
            CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass value,
            Budget budget) throws IOException {
        budget.add(80);
        out.writeLong(value.consumerTick());
        out.writeLong(value.passStamp());
        out.writeBoolean(value.eligibilityTriggered());
        writeListSize(out, value.expectedCalls().size(), budget);
        for (CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall row
                : value.expectedCalls()) {
            budget.add(40);
            out.writeInt(row.invocationOrdinal());
            out.writeInt(row.actorIndex());
            writeEnum(out, row.consumerKind(), budget);
        }
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass
            readRetailOpportunityPass(DataInputStream in, Budget budget) throws IOException {
        budget.add(80);
        long consumerTick = in.readLong();
        long passStamp = in.readLong();
        boolean triggered = readBoolean(in);
        List<CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall> calls =
                readList(in, 12, budget, source -> {
                    budget.add(40);
                    return new CareerPublicIntelligenceTickInputHistorySnapshot.ExpectedRetailOpportunityCall(
                            source.readInt(), source.readInt(), readEnum(source,
                                    CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityConsumerKind.class,
                                    budget));
                });
        return new CareerPublicIntelligenceTickInputHistorySnapshot.RetailOpportunityPass(
                consumerTick, passStamp, triggered, calls);
    }

    private static void writeInferenceFrame(DataOutputStream out,
            CareerNamedActorInferenceEvidenceFrame value, Budget budget) throws IOException {
        budget.add(96);
        out.writeBoolean(value != null);
        if (value == null) return;
        out.writeLong(value.generation());
        out.writeLong(value.sourceTick());
        writeText(out, value.symbol(), budget);
        writeEnum(out, value.status(), budget);
        writeListSize(out, value.activities().size(), budget);
        for (CareerNamedActorInferenceEvidenceFrame.Activity activity : value.activities()) {
            budget.add(64);
            writeEnum(out, activity.activityType(), budget);
            writeEnum(out, activity.bias(), budget);
            writeEnum(out, activity.strength(), budget);
            writeEnum(out, activity.evidenceQuality(), budget);
            out.writeLong(activity.firstObservedTick());
        }
        out.writeBoolean(value.risingPriceTrend());
    }

    private static CareerNamedActorInferenceEvidenceFrame readInferenceFrame(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(96);
        if (!readBoolean(in)) return null;
        long generation = in.readLong();
        long sourceTick = in.readLong();
        String symbol = readText(in, budget);
        CareerNamedActorInferenceEvidenceFrame.SourceStatus status = readEnum(in,
                CareerNamedActorInferenceEvidenceFrame.SourceStatus.class, budget);
        List<CareerNamedActorInferenceEvidenceFrame.Activity> activities = readList(in, 20,
                budget, source -> {
                    budget.add(64);
                    return new CareerNamedActorInferenceEvidenceFrame.Activity(
                            readEnum(source, ParticipantActivityType.class, budget),
                            readEnum(source, ParticipantActivityBias.class, budget),
                            readEnum(source, SignalStrength.class, budget),
                            readEnum(source, SignalEvidenceQuality.class, budget), source.readLong());
                });
        return new CareerNamedActorInferenceEvidenceFrame(generation, sourceTick, symbol, status,
                activities, readBoolean(in));
    }

    static void writeMarketFrame(DataOutputStream out, PublicMarketFactFrame value,
            Budget budget) throws IOException {
        writeMarketFrame(out, value, budget, null);
    }

    private static void writeMarketFrame(DataOutputStream out, PublicMarketFactFrame value,
            Budget budget, CareerPublicIntelligenceTickInputHistorySnapshot compactTables)
            throws IOException {
        budget.add(128);
        out.writeLong(value.tick());
        writeText(out, value.symbol(), budget);
        PublicMarketFactFrame.PriceFacts price = value.price();
        budget.add(64);
        writeRawDouble(out, price.currentPrice());
        writeRawDouble(out, price.previousPrice());
        writeDoubleList(out, price.recentPrices(), budget);
        PublicMarketFactFrame.VolumeFacts volume = value.volume();
        budget.add(48);
        out.writeInt(volume.lastTradeVolume());
        writeIntList(out, volume.recentVolumes(), budget);
        writeOrderBookFacts(out, value.orderBook(), budget, compactTables);
        writeTradeFlow(out, value.tradeFlow(), budget);
        writeListSize(out, value.candles().size(), budget);
        for (PublicMarketFactFrame.CandleFacts candle : value.candles()) {
            budget.add(64);
            out.writeInt(candle.bucket());
            writeRawDouble(out, candle.open());
            writeRawDouble(out, candle.high());
            writeRawDouble(out, candle.low());
            writeRawDouble(out, candle.close());
            out.writeLong(candle.volume());
            out.writeBoolean(candle.closed());
        }
        writePublicEvents(out, value.events(), budget);
    }

    static PublicMarketFactFrame readMarketFrame(DataInputStream in, Budget budget)
            throws IOException {
        return readMarketFrame(in, budget, null);
    }

    private static PublicMarketFactFrame readMarketFrame(DataInputStream in, Budget budget,
            List<PublicMarketFactFrame.DepthSample> compactSamples) throws IOException {
        budget.add(128);
        long tick = in.readLong();
        String symbol = readText(in, budget);
        budget.add(64);
        PublicMarketFactFrame.PriceFacts price = new PublicMarketFactFrame.PriceFacts(
                readRawDouble(in), readRawDouble(in), readDoubleList(in, budget));
        budget.add(48);
        PublicMarketFactFrame.VolumeFacts volume = new PublicMarketFactFrame.VolumeFacts(
                in.readInt(), readIntList(in, budget));
        PublicMarketFactFrame.OrderBookFacts book = readOrderBookFacts(in, budget,
                compactSamples);
        PublicMarketFactFrame.TradeFlowFacts flow = readTradeFlow(in, budget);
        List<PublicMarketFactFrame.CandleFacts> candles = readList(in, 37, budget, source -> {
            budget.add(64);
            return new PublicMarketFactFrame.CandleFacts(source.readInt(), readRawDouble(source),
                    readRawDouble(source), readRawDouble(source), readRawDouble(source),
                    source.readLong(), readBoolean(source));
        });
        return new PublicMarketFactFrame(tick, symbol, price, volume, book, flow, candles,
                readPublicEvents(in, budget));
    }

    private static void writeOrderBookFacts(DataOutputStream out,
            PublicMarketFactFrame.OrderBookFacts value, Budget budget) throws IOException {
        writeOrderBookFacts(out, value, budget, null);
    }

    private static void writeOrderBookFacts(DataOutputStream out,
            PublicMarketFactFrame.OrderBookFacts value, Budget budget,
            CareerPublicIntelligenceTickInputHistorySnapshot compactTables) throws IOException {
        budget.add(96);
        writeRawDouble(out, value.bestBid());
        writeRawDouble(out, value.bestAsk());
        writeRawDouble(out, value.tickSize());
        out.writeLong(value.bidDepth());
        out.writeLong(value.askDepth());
        writeListSize(out, value.levels().size(), budget);
        for (PublicMarketFactFrame.DepthLevel level : value.levels()) {
            budget.add(48);
            writeEnum(out, level.side(), budget);
            writeRawDouble(out, level.price());
            out.writeLong(level.volume());
        }
        writeListSize(out, value.recentDepthSamples().size(), budget);
        for (PublicMarketFactFrame.DepthSample sample : value.recentDepthSamples()) {
            if (compactTables == null) {
                budget.add(48);
                out.writeLong(sample.bidDepth());
                out.writeLong(sample.askDepth());
                writeEnum(out, sample.bidAvailability(), budget);
                writeEnum(out, sample.askAvailability(), budget);
            } else {
                out.writeInt(compactTables.depthSampleIndex(sample));
            }
        }
        writeEnum(out, value.bidAvailability(), budget);
        writeEnum(out, value.askAvailability(), budget);
        writeEnum(out, value.tickSizeAvailability(), budget);
        out.writeLong(value.bestBidVolume());
        out.writeLong(value.bestAskVolume());
    }

    private static PublicMarketFactFrame.OrderBookFacts readOrderBookFacts(
            DataInputStream in, Budget budget) throws IOException {
        return readOrderBookFacts(in, budget, null);
    }

    private static PublicMarketFactFrame.OrderBookFacts readOrderBookFacts(
            DataInputStream in, Budget budget,
            List<PublicMarketFactFrame.DepthSample> compactSamples) throws IOException {
        budget.add(96);
        double bestBid = readRawDouble(in);
        double bestAsk = readRawDouble(in);
        double tickSize = readRawDouble(in);
        long bidDepth = in.readLong();
        long askDepth = in.readLong();
        List<PublicMarketFactFrame.DepthLevel> levels = readList(in, 20, budget, source -> {
            budget.add(48);
            return new PublicMarketFactFrame.DepthLevel(
                    readEnum(source, PublicMarketFactFrame.DepthSide.class, budget),
                    readRawDouble(source), source.readLong());
        });
        List<PublicMarketFactFrame.DepthSample> samples = compactSamples == null
                ? readList(in, 20, budget, source -> {
                    budget.add(48);
                    return new PublicMarketFactFrame.DepthSample(source.readLong(), source.readLong(),
                            readEnum(source, FactAvailability.class, budget),
                            readEnum(source, FactAvailability.class, budget));
                })
                : readList(in, 4, PublicMarketFactFrame.MAX_HISTORY, budget, source -> compactSamples.get(
                        readTableIndex(source, compactSamples.size(), "depth sample")));
        return new PublicMarketFactFrame.OrderBookFacts(bestBid, bestAsk, tickSize, bidDepth,
                askDepth, levels, samples,
                readEnum(in, FactAvailability.class, budget),
                readEnum(in, FactAvailability.class, budget),
                readEnum(in, FactAvailability.class, budget),
                in.readLong(), in.readLong());
    }

    private static void writeTradeFlow(DataOutputStream out,
            PublicMarketFactFrame.TradeFlowFacts value, Budget budget) throws IOException {
        budget.add(56);
        writeEnum(out, value.availability(), budget);
        writeEnum(out, value.coverage(), budget);
        writeListSize(out, value.committedSamples().size(), budget);
        for (PublicMarketFactFrame.TradeFlowSample sample : value.committedSamples()) {
            budget.add(32);
            out.writeBoolean(sample.buyerInitiated());
            out.writeInt(sample.volume());
        }
    }

    private static PublicMarketFactFrame.TradeFlowFacts readTradeFlow(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(56);
        FactAvailability availability = readEnum(in, FactAvailability.class, budget);
        PublicMarketFactFrame.FactCoverage coverage = readEnum(in,
                PublicMarketFactFrame.FactCoverage.class, budget);
        List<PublicMarketFactFrame.TradeFlowSample> samples = readList(in, 5, budget, source -> {
            budget.add(32);
            return new PublicMarketFactFrame.TradeFlowSample(readBoolean(source), source.readInt());
        });
        return new PublicMarketFactFrame.TradeFlowFacts(samples, availability, coverage);
    }

    private static void writePublicEvents(DataOutputStream out,
            PublicMarketFactFrame.PublicEventFacts value, Budget budget) throws IOException {
        budget.add(64);
        writeText(out, value.activeId(), budget);
        writeText(out, value.activeTitle(), budget);
        writeText(out, value.activeDescription(), budget);
        writeStringList(out, value.recentHistory(), budget);
        writeEnum(out, value.availability(), budget);
        out.writeBoolean(value.hasActiveEvent());
        out.writeInt(value.activeTick());
        out.writeInt(value.activePhase());
    }

    private static PublicMarketFactFrame.PublicEventFacts readPublicEvents(
            DataInputStream in, Budget budget) throws IOException {
        budget.add(64);
        return new PublicMarketFactFrame.PublicEventFacts(readText(in, budget),
                readText(in, budget), readText(in, budget), readStringList(in, 12, budget),
                readEnum(in, FactAvailability.class, budget),
                readBoolean(in), in.readInt(), in.readInt());
    }

    private static void writeDoubleList(DataOutputStream out, List<Double> values,
            Budget budget) throws IOException {
        writeListSize(out, values.size(), budget);
        for (double value : values) {
            budget.add(16);
            writeRawDouble(out, value);
        }
    }

    private static List<Double> readDoubleList(DataInputStream in, Budget budget)
            throws IOException {
        int count = readPrimitiveListCount(in, budget, Long.BYTES);
        List<Double> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            budget.add(16);
            values.add(readRawDouble(in));
        }
        return List.copyOf(values);
    }

    private static void writeIntList(DataOutputStream out, List<Integer> values,
            Budget budget) throws IOException {
        writeListSize(out, values.size(), budget);
        for (int value : values) {
            budget.add(16);
            out.writeInt(value);
        }
    }

    private static List<Integer> readIntList(DataInputStream in, Budget budget)
            throws IOException {
        int count = readPrimitiveListCount(in, budget, Integer.BYTES);
        List<Integer> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            budget.add(16);
            values.add(in.readInt());
        }
        return List.copyOf(values);
    }

    private static void writeStringList(DataOutputStream out, List<String> values,
            Budget budget) throws IOException {
        writeListSize(out, values.size(), budget);
        for (String value : values) writeText(out, value, budget);
    }

    private static List<String> readStringList(DataInputStream in, int maxCount,
            Budget budget) throws IOException {
        int count = readPrimitiveListCount(in, budget, Integer.BYTES);
        if (count > maxCount) throw new IllegalArgumentException("Career text list exceeds limit");
        List<String> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) values.add(readText(in, budget));
        return List.copyOf(values);
    }

    private static int readPrimitiveListCount(DataInputStream in, Budget budget,
            int minimumWireBytes) throws IOException {
        int count = in.readInt();
        if (count < 0 || count > MAX_ROWS || count > in.available() / minimumWireBytes) {
            throw new IllegalArgumentException("Career tick-input primitive list count is invalid");
        }
        budget.add(24L + 8L * count);
        return count;
    }

    static void writeRawDouble(DataOutputStream out, double value) throws IOException {
        out.writeLong(Double.doubleToRawLongBits(value));
    }

    static double readRawDouble(DataInputStream in) throws IOException {
        return Double.longBitsToDouble(in.readLong());
    }

    static void writeCareerId(DataOutputStream out, CareerId id) throws IOException {
        UUID value = Objects.requireNonNull(id, "careerId").value();
        out.writeLong(value.getMostSignificantBits());
        out.writeLong(value.getLeastSignificantBits());
    }

    private static void writeNullableCareerId(DataOutputStream out, CareerId id)
            throws IOException {
        out.writeBoolean(id != null);
        if (id != null) writeCareerId(out, id);
    }

    static CareerId readCareerId(DataInputStream in) throws IOException {
        return new CareerId(new UUID(in.readLong(), in.readLong()));
    }

    private static CareerId readNullableCareerId(DataInputStream in) throws IOException {
        return readBoolean(in) ? readCareerId(in) : null;
    }

    static void writeEnum(DataOutputStream out, Enum<?> value, Budget budget)
            throws IOException {
        writeText(out, Objects.requireNonNull(value, "enum").name(), budget);
    }

    static <E extends Enum<E>> E readEnum(DataInputStream in, Class<E> type,
            Budget budget) throws IOException {
        String name = readText(in, budget);
        try {
            return Enum.valueOf(type, name);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career tick-input enum value is unsupported", unknown);
        }
    }

    static void writeText(DataOutputStream out, String value, Budget budget)
            throws IOException {
        Objects.requireNonNull(value, "text");
        byte[] bytes;
        try {
            ByteBuffer buffer = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(value));
            bytes = new byte[buffer.remaining()];
            buffer.get(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException(
                    "Career tick-input text cannot be encoded as strict UTF-8", malformed);
        }
        if (bytes.length > MAX_TEXT_BYTES) {
            throw new IllegalArgumentException("Career tick-input text exceeds limit");
        }
        budget.add(32L + 2L * value.length());
        out.writeInt(bytes.length);
        out.write(bytes);
    }

    private static void writeNullableText(DataOutputStream out, String value, Budget budget)
            throws IOException {
        out.writeBoolean(value != null);
        if (value != null) writeText(out, value, budget);
        else budget.add(8);
    }

    static String readText(DataInputStream in, Budget budget) throws IOException {
        int length = in.readInt();
        if (length < 0 || length > MAX_TEXT_BYTES || length > in.available()) {
            throw new IllegalArgumentException("Career tick-input text length is invalid");
        }
        byte[] bytes = in.readNBytes(length);
        if (bytes.length != length) throw new IllegalArgumentException("Career text is truncated");
        String value;
        try {
            value = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career tick-input text is not valid UTF-8", malformed);
        }
        budget.add(32L + 2L * value.length());
        return value;
    }

    private static String readNullableText(DataInputStream in, Budget budget) throws IOException {
        if (!readBoolean(in)) {
            budget.add(8);
            return null;
        }
        return readText(in, budget);
    }

    static boolean readBoolean(DataInputStream in) throws IOException {
        int value = in.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career tick-input boolean is invalid");
        return value == 1;
    }

    static final class Budget {
        private long used;

        void add(long amount) {
            try {
                used = Math.addExact(used, amount);
            } catch (ArithmeticException overflow) {
                throw new IllegalArgumentException("Career tick-input decoded size overflow", overflow);
            }
            if (amount < 0 || used > MAX_DECODED_BYTES) {
                throw new IllegalArgumentException("Career tick-input decoded size exceeds limit");
            }
        }
    }

    private static final class BoundedOutputStream extends ByteArrayOutputStream {
        @Override public synchronized void write(int value) {
            requireCapacity(1);
            super.write(value);
        }

        @Override public synchronized void write(byte[] bytes, int offset, int length) {
            requireCapacity(length);
            super.write(bytes, offset, length);
        }

        private void requireCapacity(int addition) {
            if (addition < 0 || (long) count + addition > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career tick-input payload exceeds encoded limit");
            }
        }
    }

    private static final class ComparingOutputStream extends OutputStream {
        private final byte[] expected;
        private int count;
        private boolean equal = true;

        private ComparingOutputStream(byte[] expected) {
            this.expected = Objects.requireNonNull(expected, "expected");
        }

        @Override public void write(int value) {
            requireCapacity(1);
            if (count >= expected.length || expected[count] != (byte) value) equal = false;
            count++;
        }

        @Override public void write(byte[] bytes, int offset, int length) {
            Objects.requireNonNull(bytes, "bytes");
            if (offset < 0 || length < 0 || length > bytes.length - offset) {
                throw new IndexOutOfBoundsException();
            }
            requireCapacity(length);
            int comparableLength = Math.min(length, Math.max(0, expected.length - count));
            for (int index = 0; index < comparableLength; index++) {
                if (expected[count + index] != bytes[offset + index]) equal = false;
            }
            if (comparableLength != length) equal = false;
            count += length;
        }

        private boolean matches() {
            return equal && count == expected.length;
        }

        private void requireCapacity(int addition) {
            if (addition < 0 || (long) count + addition > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career tick-input payload exceeds encoded limit");
            }
        }
    }
}
