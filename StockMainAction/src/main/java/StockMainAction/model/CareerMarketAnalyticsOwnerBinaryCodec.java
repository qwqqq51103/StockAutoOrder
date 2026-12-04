package StockMainAction.model;

import StockMainAction.controller.TechnicalIndicatorsCalculator;
import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.FactAvailability;
import StockMainAction.model.intelligence.TechnicalIndicatorSampleFacts;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Explicit bounded binary schema for Career analyzer, indicator and candle state. */
final class CareerMarketAnalyticsOwnerBinaryCodec {
    private static final int MAGIC = 0x434d4131; // CMA1
    private static final int SCHEMA_REVISION = 1;
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final long MAX_DECODED_BYTES = 256L * 1024 * 1024;
    private static final int MAX_TEXT_BYTES = 512;
    private static final int MAX_LIST_ENTRIES = 1_000_000;

    private CareerMarketAnalyticsOwnerBinaryCodec() { }

    static byte[] encode(CareerMarketAnalyticsOwnerSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        requireSupportedSnapshot(snapshot);
        try {
            BoundedByteArrayOutputStream buffer = new BoundedByteArrayOutputStream();
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(SCHEMA_REVISION);
                writeEnum(output, snapshot.ownerKind());
                writeText(output, snapshot.stableInstanceId());
                output.writeInt(snapshot.revision());
                writeEnum(output, snapshot.capability());
                writeEnum(output, snapshot.productionContinuity());
                writeEnum(output, snapshot.historyCoverage());
                writeIdentity(output, snapshot.captureIdentity());
                writeMarketAnalyzerState(output, snapshot.marketAnalyzerState());
                writeTechnicalState(output, snapshot.technicalIndicatorsState());
                writeSample(output, snapshot.macdHistogramSample());
                writeSample(output, snapshot.kSample());
                writeDouble(output, snapshot.lastMacdHist());
                writeDouble(output, snapshot.lastK());
                writeCandleState(output, snapshot.candlePatternState());
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career market-analytics encode failed", impossible);
        }
    }

    static CareerMarketAnalyticsOwnerSnapshot decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length == 0 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career market-analytics payload length is invalid");
        }
        DecodeBudget budget = new DecodeBudget();
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != SCHEMA_REVISION) {
                throw new IllegalArgumentException(
                        "Career market-analytics schema is unsupported");
            }
            CareerMarketAnalyticsOwnerSnapshot.OwnerKind ownerKind = readEnum(input,
                    CareerMarketAnalyticsOwnerSnapshot.OwnerKind.class, budget);
            String stableInstanceId = readText(input, budget);
            int revision = input.readInt();
            CareerMarketAnalyticsOwnerSnapshot.Capability capability = readEnum(input,
                    CareerMarketAnalyticsOwnerSnapshot.Capability.class, budget);
            CareerMarketAnalyticsOwnerSnapshot.ProductionContinuity continuity = readEnum(input,
                    CareerMarketAnalyticsOwnerSnapshot.ProductionContinuity.class, budget);
            CareerMarketAnalyticsOwnerSnapshot.HistoryCoverage history = readEnum(input,
                    CareerMarketAnalyticsOwnerSnapshot.HistoryCoverage.class, budget);
            CareerMarketAnalyticsOwnerSnapshot.CaptureIdentity identity =
                    readIdentity(input, budget);
            MarketAnalyzer.State marketState = readMarketAnalyzerState(input, budget);
            TechnicalIndicatorsCalculator.State technicalState = readTechnicalState(input,
                    budget);
            TechnicalIndicatorSampleFacts macdSample = readSample(input, budget);
            TechnicalIndicatorSampleFacts kSample = readSample(input, budget);
            double lastMacdHist = readDouble(input);
            double lastK = readDouble(input);
            CandlePatternTracker.State candleState = readCandleState(input, budget);
            if (input.available() != 0) {
                throw new IllegalArgumentException(
                        "Career market-analytics payload has trailing bytes");
            }
            if (ownerKind != CareerMarketAnalyticsOwnerSnapshot.OwnerKind
                            .CAREER_MODEL_MARKET_ANALYTICS
                    || !CareerMarketAnalyticsOwnerSnapshot.STABLE_INSTANCE_ID
                            .equals(stableInstanceId)
                    || revision != CareerMarketAnalyticsOwnerSnapshot.REVISION
                    || capability != CareerMarketAnalyticsOwnerSnapshot.Capability.PRESENT
                    || continuity != CareerMarketAnalyticsOwnerSnapshot.ProductionContinuity
                            .UNKNOWN_UNPROVEN
                    || history != CareerMarketAnalyticsOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
                throw new IllegalArgumentException(
                        "Career market-analytics owner identity is unsupported");
            }
            CareerMarketAnalyticsOwnerSnapshot snapshot =
                    new CareerMarketAnalyticsOwnerSnapshot(identity, marketState, technicalState,
                            macdSample, kSample, lastMacdHist, lastK, candleState);
            requireSupportedSnapshot(snapshot);
            return snapshot;
        } catch (IOException | RuntimeException failure) {
            if (failure instanceof IllegalArgumentException invalid) throw invalid;
            throw new IllegalArgumentException(
                    "Career market-analytics payload is malformed", failure);
        }
    }

    static CareerMarketAnalyticsOwnerSnapshot roundTrip(
            CareerMarketAnalyticsOwnerSnapshot snapshot) {
        return decode(encode(snapshot));
    }

    static boolean hasSameEncoding(CareerMarketAnalyticsOwnerSnapshot left,
            CareerMarketAnalyticsOwnerSnapshot right) {
        return Arrays.equals(encode(left), encode(right));
    }

    private static void requireSupportedSnapshot(CareerMarketAnalyticsOwnerSnapshot snapshot) {
        if (snapshot.ownerKind()
                        != CareerMarketAnalyticsOwnerSnapshot.OwnerKind
                                .CAREER_MODEL_MARKET_ANALYTICS
                || !CareerMarketAnalyticsOwnerSnapshot.STABLE_INSTANCE_ID.equals(
                        snapshot.stableInstanceId())
                || snapshot.revision() != CareerMarketAnalyticsOwnerSnapshot.REVISION
                || snapshot.capability()
                        != CareerMarketAnalyticsOwnerSnapshot.Capability.PRESENT
                || snapshot.productionContinuity()
                        != CareerMarketAnalyticsOwnerSnapshot.ProductionContinuity
                                .UNKNOWN_UNPROVEN
                || snapshot.historyCoverage()
                        != CareerMarketAnalyticsOwnerSnapshot.HistoryCoverage.INCOMPLETE) {
            throw new IllegalArgumentException(
                    "Career market-analytics owner metadata is unsupported");
        }
    }

    private static void writeIdentity(DataOutputStream output,
            CareerMarketAnalyticsOwnerSnapshot.CaptureIdentity identity) throws IOException {
        writeCareerId(output, identity.careerId());
        output.writeLong(identity.generation());
        output.writeInt(identity.day());
        writeEnum(output, identity.phase());
        output.writeInt(identity.tradingTicksCompleted());
        output.writeLong(identity.phaseEpoch());
        output.writeLong(identity.simulationTick());
        writeText(output, identity.symbol());
    }

    private static CareerMarketAnalyticsOwnerSnapshot.CaptureIdentity readIdentity(
            DataInputStream input, DecodeBudget budget) throws IOException {
        return new CareerMarketAnalyticsOwnerSnapshot.CaptureIdentity(readCareerId(input),
                input.readLong(), input.readInt(), readEnum(input, CareerTradingPhase.class, budget),
                input.readInt(), input.readLong(), input.readLong(), readText(input, budget));
    }

    private static void writeMarketAnalyzerState(DataOutputStream output,
            MarketAnalyzer.State state) throws IOException {
        Objects.requireNonNull(state, "marketAnalyzerState");
        output.writeInt(state.smaPeriod());
        output.writeInt(state.priceHistoryCapacity());
        writeDoubleList(output, state.recentPriceData());
        writeDoubleList(output, state.recentTransactionPrices());
        writeIntList(output, state.recentVolumes());
        writeDouble(output, state.volatility());
        writeDouble(output, state.sumPriceVolume());
        output.writeInt(state.sumVolume());
        output.writeInt(state.rsiPeriod());
        writeDoubleList(output, state.gainHistory());
        writeDoubleList(output, state.lossHistory());
        writeDouble(output, state.averageGain());
        writeDouble(output, state.averageLoss());
        output.writeBoolean(state.rsiInitialized());
        output.writeBoolean(state.previousClose() != null);
        if (state.previousClose() != null) writeDouble(output, state.previousClose());
    }

    private static MarketAnalyzer.State readMarketAnalyzerState(DataInputStream input,
            DecodeBudget budget) throws IOException {
        int smaPeriod = input.readInt();
        int historyCapacity = input.readInt();
        List<Double> recentPrices = readDoubleList(input, budget);
        List<Double> recentTransactions = readDoubleList(input, budget);
        List<Integer> recentVolumes = readIntList(input, budget);
        double volatility = readDouble(input);
        double sumPriceVolume = readDouble(input);
        int sumVolume = input.readInt();
        int rsiPeriod = input.readInt();
        List<Double> gains = readDoubleList(input, budget);
        List<Double> losses = readDoubleList(input, budget);
        double averageGain = readDouble(input);
        double averageLoss = readDouble(input);
        boolean rsiInitialized = readBoolean(input);
        Double previousClose = readBoolean(input) ? readDouble(input) : null;
        if (smaPeriod <= 0 || historyCapacity < smaPeriod || rsiPeriod <= 0
                || recentPrices.size() > historyCapacity
                || recentTransactions.size() > smaPeriod
                || recentVolumes.size() > smaPeriod
                || gains.size() > rsiPeriod || losses.size() > rsiPeriod
                || recentTransactions.size() != recentVolumes.size()
                || recentVolumes.stream().anyMatch(volume -> volume < 0)
                || !finitePositive(recentPrices) || !finitePositive(recentTransactions)
                || !finiteNonnegative(gains) || !finiteNonnegative(losses)
                || !Double.isFinite(volatility) || volatility < 0
                || !Double.isFinite(sumPriceVolume)
                || sumVolume > 0 && sumPriceVolume < 0
                || sumVolume < 0 || !Double.isFinite(averageGain) || averageGain < 0
                || !Double.isFinite(averageLoss) || averageLoss < 0
                || previousClose != null
                        && (!Double.isFinite(previousClose) || previousClose <= 0)
                || recentVolumes.stream().mapToLong(Integer::longValue).sum() != sumVolume) {
            throw new IllegalArgumentException("Career market analyzer history is invalid");
        }
        if (gains.size() != losses.size()
                || rsiInitialized != (gains.size() == rsiPeriod)
                || (previousClose == null) != recentPrices.isEmpty()
                || previousClose != null && Double.compare(previousClose,
                        recentPrices.get(recentPrices.size() - 1)) != 0) {
            throw new IllegalArgumentException("Career market analyzer state is inconsistent");
        }
        double expectedPriceVolume = 0;
        for (int index = 0; index < recentVolumes.size(); index++) {
            expectedPriceVolume += recentTransactions.get(index) * recentVolumes.get(index);
        }
        double priceVolumeTolerance = Math.max(1.0, Math.abs(expectedPriceVolume)) * 1e-9;
        if (!Double.isFinite(expectedPriceVolume)
                || sumVolume > 0
                        && Math.abs(expectedPriceVolume - sumPriceVolume) > priceVolumeTolerance) {
            throw new IllegalArgumentException(
                    "Career market analyzer price-volume aggregate is inconsistent");
        }
        return new MarketAnalyzer.State(smaPeriod, historyCapacity, recentPrices,
                recentTransactions, recentVolumes, volatility, sumPriceVolume, sumVolume,
                rsiPeriod, gains, losses, averageGain, averageLoss, rsiInitialized,
                previousClose);
    }

    private static void writeTechnicalState(DataOutputStream output,
            TechnicalIndicatorsCalculator.State state) throws IOException {
        Objects.requireNonNull(state, "technicalIndicatorsState");
        writeDoubleList(output, state.priceHistory());
        writeDoubleList(output, state.highHistory());
        writeDoubleList(output, state.lowHistory());
        output.writeInt(state.macdShortPeriod());
        output.writeInt(state.macdLongPeriod());
        output.writeInt(state.macdSignalPeriod());
        output.writeLong(state.validPriceSamples());
        writeDouble(output, state.shortEmaSeedSum());
        writeDouble(output, state.longEmaSeedSum());
        writeDouble(output, state.shortEma());
        writeDouble(output, state.longEma());
        output.writeInt(state.macdSamples());
        writeDouble(output, state.signalEmaSeedSum());
        writeDouble(output, state.macdLine());
        writeDouble(output, state.signalLine());
        output.writeInt(state.bollingerPeriod());
        writeDouble(output, state.bollingerStdDevMultiplier());
        output.writeInt(state.kdjPeriod());
        output.writeInt(state.kPeriod());
        output.writeInt(state.dPeriod());
    }

    private static TechnicalIndicatorsCalculator.State readTechnicalState(
            DataInputStream input, DecodeBudget budget) throws IOException {
        List<Double> prices = readDoubleList(input, budget);
        List<Double> highs = readDoubleList(input, budget);
        List<Double> lows = readDoubleList(input, budget);
        return new TechnicalIndicatorsCalculator.State(prices, highs, lows,
                input.readInt(), input.readInt(), input.readInt(), input.readLong(),
                readDouble(input), readDouble(input), readDouble(input), readDouble(input),
                input.readInt(), readDouble(input), readDouble(input), readDouble(input),
                input.readInt(), readDouble(input), input.readInt(), input.readInt(),
                input.readInt());
    }

    private static void writeSample(DataOutputStream output,
            TechnicalIndicatorSampleFacts sample) throws IOException {
        Objects.requireNonNull(sample, "sample");
        writeEnum(output, sample.availability());
        output.writeBoolean(sample.value().isPresent());
        if (sample.value().isPresent()) writeDouble(output, sample.value().getAsDouble());
        output.writeBoolean(sample.sourceTick().isPresent());
        if (sample.sourceTick().isPresent()) output.writeLong(sample.sourceTick().getAsLong());
    }

    private static TechnicalIndicatorSampleFacts readSample(DataInputStream input,
            DecodeBudget budget) throws IOException {
        FactAvailability availability = readEnum(input, FactAvailability.class, budget);
        boolean hasValue = readBoolean(input);
        double value = hasValue ? readDouble(input) : 0.0;
        boolean hasTick = readBoolean(input);
        long tick = hasTick ? input.readLong() : 0L;
        return new TechnicalIndicatorSampleFacts(availability,
                hasValue ? java.util.OptionalDouble.of(value)
                        : java.util.OptionalDouble.empty(),
                hasTick ? java.util.OptionalLong.of(tick)
                        : java.util.OptionalLong.empty());
    }

    private static void writeCandleState(DataOutputStream output,
            CandlePatternTracker.State state) throws IOException {
        Objects.requireNonNull(state, "candlePatternState");
        output.writeInt(state.ticksPerCandle());
        output.writeInt(state.bucket());
        writeDouble(output, state.open());
        writeDouble(output, state.high());
        writeDouble(output, state.low());
        writeDouble(output, state.close());
        output.writeLong(state.volume());
        writeSignal(output, state.signal());
        List<CandlePatternAnalyzer.Candle> candles = state.closedCandles();
        if (candles.size() > 20) {
            throw new IllegalArgumentException("Career candle history exceeds source capacity");
        }
        output.writeInt(candles.size());
        for (CandlePatternAnalyzer.Candle candle : candles) {
            Objects.requireNonNull(candle, "candle");
            writeDouble(output, candle.open());
            writeDouble(output, candle.high());
            writeDouble(output, candle.low());
            writeDouble(output, candle.close());
            writeDouble(output, candle.volume());
        }
    }

    private static CandlePatternTracker.State readCandleState(DataInputStream input,
            DecodeBudget budget) throws IOException {
        int ticksPerCandle = input.readInt();
        int bucket = input.readInt();
        double open = readDouble(input);
        double high = readDouble(input);
        double low = readDouble(input);
        double close = readDouble(input);
        long volume = input.readLong();
        CandlePatternAnalyzer.Signal signal = readSignal(input, budget);
        int count = input.readInt();
        if (count < 0 || count > 20 || count > input.available() / 40) {
            throw new IllegalArgumentException("Career closed-candle count is invalid");
        }
        budget.consume(Math.multiplyExact(64L, count));
        List<CandlePatternAnalyzer.Candle> candles = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            candles.add(new CandlePatternAnalyzer.Candle(readDouble(input), readDouble(input),
                    readDouble(input), readDouble(input), readDouble(input)));
        }
        for (CandlePatternAnalyzer.Candle candle : candles) {
            if (!Double.isFinite(candle.open()) || !Double.isFinite(candle.high())
                    || !Double.isFinite(candle.low()) || !Double.isFinite(candle.close())
                    || !Double.isFinite(candle.volume()) || candle.low() <= 0
                    || candle.high() < candle.low() || candle.open() < candle.low()
                    || candle.open() > candle.high() || candle.close() < candle.low()
                    || candle.close() > candle.high() || candle.volume() < 0) {
                throw new IllegalArgumentException("Career closed candle value is invalid");
            }
        }
        if (ticksPerCandle <= 0 || bucket < -1 || volume < 0
                || !Double.isFinite(open) || !Double.isFinite(high) || !Double.isFinite(low)
                || !Double.isFinite(close)
                || bucket >= 0 && (low <= 0 || high < low || open < low || open > high
                        || close < low || close > high)) {
            throw new IllegalArgumentException("Career current candle value is invalid");
        }
        if (signal.pattern() == null || !Double.isFinite(signal.score())
                || Math.abs(signal.score()) > 1 || !Double.isFinite(signal.confidence())
                || signal.confidence() < 0 || signal.confidence() > 1) {
            throw new IllegalArgumentException("Career candle signal value is invalid");
        }
        int direction = signal.pattern().direction();
        if (direction == 0 ? signal.score() != 0.0
                : Math.signum(signal.score()) != direction
                        || Double.compare(Math.abs(signal.score()), signal.confidence()) != 0) {
            throw new IllegalArgumentException("Career candle signal conflicts with its pattern");
        }
        return new CandlePatternTracker.State(ticksPerCandle, bucket, open, high, low,
                close, volume, signal, candles);
    }

    private static void writeSignal(DataOutputStream output,
            CandlePatternAnalyzer.Signal signal) throws IOException {
        CandlePatternAnalyzer.Signal checked = Objects.requireNonNull(signal, "signal");
        writeEnum(output, checked.pattern());
        writeDouble(output, checked.score());
        writeDouble(output, checked.confidence());
    }

    private static CandlePatternAnalyzer.Signal readSignal(DataInputStream input,
            DecodeBudget budget) throws IOException {
        CandlePatternAnalyzer.Pattern pattern = readEnum(input,
                CandlePatternAnalyzer.Pattern.class, budget);
        return new CandlePatternAnalyzer.Signal(pattern, readDouble(input), readDouble(input));
    }

    private static void writeDoubleList(DataOutputStream output, List<Double> values)
            throws IOException {
        List<Double> checked = Objects.requireNonNull(values, "double list");
        if (checked.size() > MAX_LIST_ENTRIES) {
            throw new IllegalArgumentException("Career analytics list exceeds limit");
        }
        output.writeInt(checked.size());
        for (Double value : checked) writeDouble(output, Objects.requireNonNull(value, "value"));
    }

    private static List<Double> readDoubleList(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int count = input.readInt();
        if (count < 0 || count > MAX_LIST_ENTRIES || count > input.available() / 8) {
            throw new IllegalArgumentException("Career analytics list count is invalid");
        }
        budget.consume(Math.multiplyExact(40L, count));
        List<Double> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) values.add(readDouble(input));
        return List.copyOf(values);
    }

    private static void writeIntList(DataOutputStream output, List<Integer> values)
            throws IOException {
        List<Integer> checked = Objects.requireNonNull(values, "integer list");
        if (checked.size() > MAX_LIST_ENTRIES) {
            throw new IllegalArgumentException("Career analytics list exceeds limit");
        }
        output.writeInt(checked.size());
        for (Integer value : checked) output.writeInt(Objects.requireNonNull(value, "value"));
    }

    private static List<Integer> readIntList(DataInputStream input, DecodeBudget budget)
            throws IOException {
        int count = input.readInt();
        if (count < 0 || count > MAX_LIST_ENTRIES || count > input.available() / 4) {
            throw new IllegalArgumentException("Career analytics integer-list count is invalid");
        }
        budget.consume(Math.multiplyExact(40L, count));
        List<Integer> values = new ArrayList<>(count);
        for (int index = 0; index < count; index++) values.add(input.readInt());
        return List.copyOf(values);
    }

    private static void writeCareerId(DataOutputStream output, CareerId careerId)
            throws IOException {
        UUID value = Objects.requireNonNull(careerId, "careerId").value();
        output.writeLong(value.getMostSignificantBits());
        output.writeLong(value.getLeastSignificantBits());
    }

    private static CareerId readCareerId(DataInputStream input) throws IOException {
        return new CareerId(new UUID(input.readLong(), input.readLong()));
    }

    private static void writeDouble(DataOutputStream output, double value) throws IOException {
        output.writeLong(Double.doubleToRawLongBits(value));
    }

    private static double readDouble(DataInputStream input) throws IOException {
        return Double.longBitsToDouble(input.readLong());
    }

    private static boolean finitePositive(List<Double> values) {
        return values.stream().allMatch(value -> Double.isFinite(value) && value > 0);
    }

    private static boolean finiteNonnegative(List<Double> values) {
        return values.stream().allMatch(value -> Double.isFinite(value) && value >= 0);
    }

    private static void writeEnum(DataOutputStream output, Enum<?> value) throws IOException {
        writeText(output, Objects.requireNonNull(value, "enum").name());
    }

    private static <T extends Enum<T>> T readEnum(DataInputStream input, Class<T> type,
            DecodeBudget budget) throws IOException {
        String value = readText(input, budget);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException unknown) {
            throw new IllegalArgumentException("Career analytics enum is unsupported", unknown);
        }
    }

    private static void writeText(DataOutputStream output, String value) throws IOException {
        try {
            ByteBuffer encoded = StandardCharsets.UTF_8.newEncoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .encode(java.nio.CharBuffer.wrap(Objects.requireNonNull(value, "text")));
            if (encoded.remaining() == 0 || encoded.remaining() > MAX_TEXT_BYTES) {
                throw new IllegalArgumentException("Career analytics text length is invalid");
            }
            byte[] bytes = new byte[encoded.remaining()];
            encoded.get(bytes);
            output.writeInt(bytes.length);
            output.write(bytes);
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career analytics text is malformed", malformed);
        }
    }

    private static String readText(DataInputStream input, DecodeBudget budget) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > MAX_TEXT_BYTES || length > input.available()) {
            throw new IllegalArgumentException("Career analytics text length is invalid");
        }
        budget.consume(64L + 2L * length);
        byte[] bytes = input.readNBytes(length);
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException malformed) {
            throw new IllegalArgumentException("Career analytics text is malformed", malformed);
        }
    }

    private static boolean readBoolean(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value > 1) throw new IllegalArgumentException("Career analytics boolean is malformed");
        return value == 1;
    }

    private static final class DecodeBudget {
        private long remaining = MAX_DECODED_BYTES;

        private void consume(long bytes) {
            if (bytes < 0 || bytes > remaining) {
                throw new IllegalArgumentException(
                        "Career analytics decoded content exceeds limit");
            }
            remaining -= bytes;
        }
    }

    private static final class BoundedByteArrayOutputStream extends ByteArrayOutputStream {
        private BoundedByteArrayOutputStream() { super(16 * 1024); }

        @Override
        public synchronized void write(int value) {
            ensureCapacityFor(1);
            super.write(value);
        }

        @Override
        public synchronized void write(byte[] bytes, int offset, int length) {
            Objects.checkFromIndexSize(offset, length, bytes.length);
            ensureCapacityFor(length);
            super.write(bytes, offset, length);
        }

        private void ensureCapacityFor(int additionalBytes) {
            if (additionalBytes < 0 || (long) count + additionalBytes > MAX_ENCODED_BYTES) {
                throw new IllegalArgumentException("Career analytics payload exceeds limit");
            }
        }
    }
}
