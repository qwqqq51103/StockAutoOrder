package StockMainAction.model.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.game.CareerId;
import StockMainAction.model.game.CareerTradingDaySnapshot;
import StockMainAction.model.game.CareerTradingPhase;
import StockMainAction.model.intelligence.PublicMarketOrderBookFacts;
import java.util.List;
import java.util.UUID;
import org.junit.Test;

public class CareerOrderBookQuoteDepthHistoryCompactCodecTest {
    @Test
    public void decoderReservesValidationScratchBeforeNestedQueryDecode() {
        CareerOrderBookQuoteDepthHistorySnapshot source = scratchHeavySnapshot();
        byte[] encoded = CareerOrderBookQuoteDepthHistoryBinaryCodec.encode(source);
        long queryBytes = CareerOrderBookQueryHistoryBinaryCodec.decodedCost(
                source.queryHistory());
        long validationScratch = source.compactValidationScratchBytes();
        assertTrue("fixture must exercise the scratch peak",
                validationScratch > queryBytes);

        long requiredBudget = CareerOrderBookQuoteDepthHistoryBinaryCodec.decodedCost(source);
        assertTrue("scratch must determine the minimum decode budget",
                requiredBudget > validationScratch);
        long minimumBudget = minimumPassingBudget(encoded, requiredBudget - 1);
        assertTrue("minimum must exceed permanent plus nested-query cost",
                minimumBudget > requiredBudget - validationScratch + queryBytes);
        assertRejected(() -> CareerOrderBookQuoteDepthHistoryBinaryCodec
                .decodeWithinBudget(encoded, minimumBudget - 1));

        CareerOrderBookQuoteDepthHistorySnapshot decoded =
                CareerOrderBookQuoteDepthHistoryBinaryCodec.decodeWithinBudget(
                        encoded, minimumBudget);
        assertTrue(source.compactRowsEqual(decoded));
    }

    @Test
    public void compactColumnsRoundTripAndMalformedPayloadsFailClosed() {
        CareerOrderBookQuoteDepthHistorySnapshot snapshot = snapshot();
        assertEquals(3, snapshot.compactRowCount());
        assertEquals(1, snapshot.compactStampCount());
        assertEquals(1, snapshot.compactDisplayCount());
        assertEquals(2, snapshot.compactDisplayTable().factVectors.length);
        assertEquals(2, snapshot.compactDisplayTable().retailVectors.length);
        assertEquals(3, snapshot.records().size());

        byte[] encoded = CareerOrderBookQuoteDepthHistoryBinaryCodec.encode(snapshot);
        CareerOrderBookQuoteDepthHistorySnapshot decoded =
                CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(encoded);
        assertTrue(snapshot.compactRowsEqual(decoded));
        assertTrue(CareerOrderBookQuoteDepthHistoryBinaryCodec.hasSameEncoding(
                snapshot, decoded));
        assertEquals(Double.doubleToRawLongBits(100.125),
                Double.doubleToRawLongBits(decoded.records().get(2).quotePrice()));
        assertEquals(PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED,
                decoded.records().get(2).activityKinds().get(0));
        assertEquals(99.75, decoded.records().get(2).facts().bids().levels().get(0).price(), 0.0);
        assertEquals(2, decoded.records().get(2).facts().bids().levels().get(0).orderCount());

        CareerOrderBookQuoteDepthHistorySnapshot summarized = summarizedSnapshot(snapshot);
        CareerOrderBookQuoteDepthHistorySnapshot decodedSummary =
                CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(
                        CareerOrderBookQuoteDepthHistoryBinaryCodec.encode(summarized));
        assertTrue(summarized.compactRowsEqual(decodedSummary));
        assertEquals(2, decodedSummary.records().size());
        assertEquals(1, decodedSummary.summaries().size());
        assertEquals(4, decodedSummary.activityLinks().size());
        assertEquals(2, decodedSummary.summaryContaining(2).count());

        byte[] obsoleteSchema = encoded.clone();
        obsoleteSchema[7] = 4;
        assertRejected(() -> CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(obsoleteSchema));
        assertRejected(() -> CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(
                java.util.Arrays.copyOf(encoded, encoded.length - 1)));
        byte[] trailing = java.util.Arrays.copyOf(encoded, encoded.length + 1);
        assertRejected(() -> CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(trailing));
        assertRejected(() -> CareerOrderBookQuoteDepthHistoryBinaryCodec
                .decodeWithinBudget(encoded, 1));

        assertRejected(() -> decodePayload(snapshot, payload(snapshot, rowCount(snapshot) + 1)));

        var invalidIndex = payload(snapshot, snapshot.compactRowCount());
        invalidIndex.stampIndexes[1] = invalidIndex.stamps.length;
        assertRejected(() -> decodePayload(snapshot, invalidIndex));

        var invalidEnum = payload(snapshot, snapshot.compactRowCount());
        invalidEnum.operationKinds[1] = Byte.MAX_VALUE;
        assertRejected(() -> decodePayload(snapshot, invalidEnum));

        var invalidSourceSequence = payload(snapshot, snapshot.compactRowCount());
        invalidSourceSequence.sequences[1] = 7;
        assertRejected(() -> decodePayload(snapshot, invalidSourceSequence));

        var invalidOffset = payload(snapshot, snapshot.compactRowCount());
        invalidOffset.activityOffsets[1] = -1;
        assertRejected(() -> decodePayload(snapshot, invalidOffset));

        var displaySource = payload(snapshot, snapshot.compactRowCount());
        var duplicateDisplay = new CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload(
                displaySource.rowCount, displaySource.sequences, displaySource.stampIndexes,
                displaySource.operationKinds, displaySource.firstActivitySequences,
                displaySource.lastActivitySequences, displaySource.displayIndexes,
                displaySource.summaryIndexes, displaySource.activityOffsets,
                displaySource.activityKinds, displaySource.stamps,
                duplicateFirstDisplay(displaySource.displays), displaySource.summaries);
        assertRejected(() -> decodePayload(snapshot, duplicateDisplay));

        var duplicateFactTable = payload(snapshot, snapshot.compactRowCount());
        var duplicateFactVector = new CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable(
                duplicateFactTable.displays.quotePriceBits,
                duplicateFactTable.displays.tickAvailability,
                duplicateFactTable.displays.tickValueBits,
                duplicateFactTable.displays.bidSides,
                duplicateFactTable.displays.bidAvailability,
                duplicateFactTable.displays.bidVisibleDepth,
                duplicateFactTable.displays.bidFactVectorIndexes,
                duplicateFactTable.displays.bidRetailVectorIndexes,
                duplicateFactTable.displays.askSides,
                duplicateFactTable.displays.askAvailability,
                duplicateFactTable.displays.askVisibleDepth,
                duplicateFactTable.displays.askFactVectorIndexes,
                duplicateFactTable.displays.askRetailVectorIndexes,
                append(duplicateFactTable.displays.factVectors[0],
                        duplicateFactTable.displays.factVectors),
                duplicateFactTable.displays.retailVectors);
        var duplicateFactPayload = new CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload(
                duplicateFactTable.rowCount, duplicateFactTable.sequences,
                duplicateFactTable.stampIndexes, duplicateFactTable.operationKinds,
                duplicateFactTable.firstActivitySequences, duplicateFactTable.lastActivitySequences,
                duplicateFactTable.displayIndexes, duplicateFactTable.summaryIndexes,
                duplicateFactTable.activityOffsets, duplicateFactTable.activityKinds,
                duplicateFactTable.stamps, duplicateFactVector, duplicateFactTable.summaries);
        assertRejected(() -> decodePayload(snapshot, duplicateFactPayload));

        var sequenceSource = payload(snapshot, snapshot.compactRowCount());
        sequenceSource.summaryIndexes[1] = 0;
        var invalidSequence = new CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload(
                sequenceSource.rowCount, sequenceSource.sequences, sequenceSource.stampIndexes,
                sequenceSource.operationKinds, sequenceSource.firstActivitySequences,
                sequenceSource.lastActivitySequences, sequenceSource.displayIndexes,
                sequenceSource.summaryIndexes, sequenceSource.activityOffsets,
                sequenceSource.activityKinds, sequenceSource.stamps, sequenceSource.displays,
                new CareerOrderBookQuoteDepthHistorySnapshot.CompactSummaryMeta[] {
            new CareerOrderBookQuoteDepthHistorySnapshot.CompactSummaryMeta(
                    2, 3, 1, 20, 1_200, 1_200, 2,
                    CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE, 0)
        });
        assertRejected(() -> decodePayload(snapshot, invalidSequence));
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot snapshot() {
        CareerId careerId = new CareerId(UUID.randomUUID());
        CareerPublicActivityLifecycleStamp stamp = new CareerPublicActivityLifecycleStamp(
                1, CareerTradingPhase.AFTER_MARKET, 1_200, 1, 1_200);
        CareerTradingDaySnapshot day = new CareerTradingDaySnapshot(1,
                CareerTradingPhase.AFTER_MARKET, 1_200, 1, false, "");
        CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth retail =
                new CareerOrderBookQuoteDepthHistorySnapshot.RetailQuoteDepth(
                        List.of(new CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth(
                                100.0, 40)),
                        List.of(new CareerOrderBookQuoteDepthHistorySnapshot.TopOrderDepth(
                                100.5, 60)));
        PublicMarketOrderBookFacts facts = new PublicMarketOrderBookFacts(
                new PublicMarketOrderBookFacts.TickSizeFacts(
                        StockMainAction.model.intelligence.FactAvailability.AVAILABLE, 0.25),
                new PublicMarketOrderBookFacts.SideFacts(OrderSide.BUY,
                        StockMainAction.model.intelligence.FactAvailability.AVAILABLE,
                        List.of(new PublicMarketOrderBookFacts.Level(99.75, 40, 2)), 40),
                new PublicMarketOrderBookFacts.SideFacts(OrderSide.SELL,
                        StockMainAction.model.intelligence.FactAvailability.AVAILABLE,
                        List.of(new PublicMarketOrderBookFacts.Level(100.5, 60, 3)), 60));
        List<CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord> rows = List.of(
                new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(0, stamp,
                        CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.BASELINE,
                        0, 0, List.of(), 100.125, facts, retail),
                new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(1, stamp,
                        CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE,
                        1, 1, List.of(PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED),
                        100.125, facts, retail),
                new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(2, stamp,
                        CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE,
                        2, 2, List.of(PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED),
                        100.125, facts, retail));
        CareerOrderBookQueryHistorySnapshot query = new CareerOrderBookQueryHistorySnapshot(
                careerId, 1, day, 1_200, 2, List.of(), List.of(), List.of());
        return new CareerOrderBookQuoteDepthHistorySnapshot(careerId, 1, stamp,
                1_200, 0, day, 1_200, 2, 2, 0, rows, List.of(), query);
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot scratchHeavySnapshot() {
        CareerOrderBookQuoteDepthHistorySnapshot base = snapshot();
        CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord baseline =
                base.rawRecord(0);
        int rowCount = 20_000;
        java.util.ArrayList<CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord> rows =
                new java.util.ArrayList<>(rowCount);
        rows.add(baseline);
        for (int sequence = 1; sequence < rowCount; sequence++) {
            rows.add(new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(
                    sequence, baseline.lifecycleStamp(),
                    CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE,
                    sequence, sequence,
                    List.of(PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED),
                    100.125 + sequence, baseline.facts(), baseline.retailQuoteDepth()));
        }
        long highWater = rowCount - 1L;
        CareerTradingDaySnapshot day = new CareerTradingDaySnapshot(1,
                CareerTradingPhase.AFTER_MARKET, 1_200, 1, false, "");
        CareerOrderBookQueryHistorySnapshot query = new CareerOrderBookQueryHistorySnapshot(
                base.careerId(), base.generation(), day, 1_200,
                highWater, List.of(), List.of(), List.of());
        return new CareerOrderBookQuoteDepthHistorySnapshot(base.careerId(),
                base.generation(), baseline.lifecycleStamp(), 1_200, 0, day, 1_200,
                highWater, highWater, 0, rows, List.of(), query);
    }

    private static int rowCount(CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        return snapshot.compactRowCount();
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot summarizedSnapshot(
            CareerOrderBookQuoteDepthHistorySnapshot source) {
        var first = source.rawRecord(1);
        var last = source.rawRecord(2);
        var stamp = last.lifecycleStamp();
        var finalRaw = new CareerOrderBookQuoteDepthHistorySnapshot.QuoteDepthRecord(
                3, stamp,
                CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE,
                3, 3, List.of(PublicMarketActivityEvent.Kind.LIMIT_ORDER_ACCEPTED),
                last.quotePrice(), last.facts(), last.retailQuoteDepth());
        var summary = new CareerOrderBookQuoteDepthHistorySnapshot.SummarySegment(
                1, 2, 1, 20, 1_200, 1_200, 2,
                CareerOrderBookQuoteDepthHistorySnapshot.OperationKind.ORDER_ACCEPTANCE,
                CareerOrderBookQuoteDepthHistorySnapshot.DisplayValue.from(first),
                List.of(CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink.from(first),
                        CareerOrderBookQuoteDepthHistorySnapshot.ActivityLink.from(last)));
        CareerOrderBookQueryHistorySnapshot query = new CareerOrderBookQueryHistorySnapshot(
                source.careerId(), source.generation(), new CareerTradingDaySnapshot(
                        source.day(), source.phase(), source.tradingTicksCompleted(),
                        source.phaseEpoch(), false, ""), source.simulationTick(),
                3, List.of(), List.of(), List.of());
        return new CareerOrderBookQuoteDepthHistorySnapshot(source.careerId(),
                source.generation(), new CareerPublicActivityLifecycleStamp(
                        source.installDay(), source.installPhase(),
                        source.installTradingTicksCompleted(), source.installPhaseEpoch(),
                        source.installSimulationTick()), source.installSimulationTick(),
                source.baselineActivitySequence(), new CareerTradingDaySnapshot(source.day(),
                        source.phase(), source.tradingTicksCompleted(), source.phaseEpoch(),
                        false, ""), source.simulationTick(), 3,
                3, source.pendingCount(), List.of(source.rawRecord(0), finalRaw),
                List.of(summary), query);
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload payload(
            CareerOrderBookQuoteDepthHistorySnapshot snapshot, int rowCount) {
        int rows = snapshot.compactRowCount();
        long[] sequences = new long[rows];
        int[] stampIndexes = new int[rows];
        byte[] operations = new byte[rows];
        long[] firstActivity = new long[rows];
        long[] lastActivity = new long[rows];
        int[] displayIndexes = new int[rows];
        int[] summaryIndexes = new int[rows];
        int[] offsets = new int[rows + 1];
        for (int sequence = 0; sequence < rows; sequence++) {
            sequences[sequence] = snapshot.compactSequenceAt(sequence);
            stampIndexes[sequence] = snapshot.compactStampIndexAt(sequence);
            operations[sequence] = (byte) snapshot.compactOperationCodeAt(sequence);
            firstActivity[sequence] = snapshot.compactFirstActivityAt(sequence);
            lastActivity[sequence] = snapshot.compactLastActivityAt(sequence);
            displayIndexes[sequence] = snapshot.compactDisplayIndexAt(sequence);
            summaryIndexes[sequence] = snapshot.compactSummaryIndexAt(sequence);
            offsets[sequence] = snapshot.compactActivityOffsetAt(sequence);
        }
        offsets[rows] = snapshot.compactActivityOffsetAt(rows);
        byte[] kinds = new byte[snapshot.compactActivityKindCount()];
        for (int index = 0; index < kinds.length; index++) {
            kinds[index] = (byte) snapshot.compactActivityKindCodeAt(index);
        }
        CareerPublicActivityLifecycleStamp[] stamps = new CareerPublicActivityLifecycleStamp[
                snapshot.compactStampCount()];
        for (int index = 0; index < stamps.length; index++) {
            stamps[index] = snapshot.compactStampAt(index);
        }
        return new CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload(rowCount, sequences,
                stampIndexes, operations, firstActivity, lastActivity, displayIndexes,
                summaryIndexes, offsets, kinds, stamps, snapshot.compactDisplayTable(),
                new CareerOrderBookQuoteDepthHistorySnapshot.CompactSummaryMeta[0]);
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable
            duplicateFirstDisplay(CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable table) {
        return new CareerOrderBookQuoteDepthHistorySnapshot.CompactDisplayTable(
                append(table.quotePriceBits), append(table.tickAvailability), append(table.tickValueBits),
                append(table.bidSides), append(table.bidAvailability), append(table.bidVisibleDepth),
                append(table.bidFactVectorIndexes), append(table.bidRetailVectorIndexes),
                append(table.askSides), append(table.askAvailability), append(table.askVisibleDepth),
                append(table.askFactVectorIndexes), append(table.askRetailVectorIndexes),
                table.factVectors, table.retailVectors);
    }

    private static long[] append(long[] values) {
        long[] result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = values[0];
        return result;
    }

    private static int[] append(int[] values) {
        int[] result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = values[0];
        return result;
    }

    private static byte[] append(byte[] values) {
        byte[] result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = values[0];
        return result;
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot.FactVector[] append(
            CareerOrderBookQuoteDepthHistorySnapshot.FactVector first,
            CareerOrderBookQuoteDepthHistorySnapshot.FactVector[] values) {
        var result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = first;
        return result;
    }

    private static CareerOrderBookQuoteDepthHistorySnapshot decodePayload(
            CareerOrderBookQuoteDepthHistorySnapshot source,
            CareerOrderBookQuoteDepthHistorySnapshot.CompactPayload payload) {
        return CareerOrderBookQuoteDepthHistorySnapshot.fromCompactPayload(
                source.careerId(), source.generation(),
                new CareerPublicActivityLifecycleStamp(source.installDay(),
                        source.installPhase(), source.installTradingTicksCompleted(),
                        source.installPhaseEpoch(), source.installSimulationTick()),
                source.installSimulationTick(), source.baselineActivitySequence(),
                new CareerTradingDaySnapshot(source.day(), source.phase(),
                        source.tradingTicksCompleted(), source.phaseEpoch(), false, ""),
                source.simulationTick(), source.activityHighWater(), source.ownerHighWater(),
                source.pendingCount(), payload, source.queryHistory());
    }

    private static void assertRejected(Runnable action) {
        boolean rejected = false;
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            rejected = true;
        }
        assertTrue("malformed compact quote/depth input must fail closed", rejected);
    }

    private static long minimumPassingBudget(byte[] encoded, long knownPassingBudget) {
        long low = 0;
        long high = knownPassingBudget;
        while (low < high) {
            long middle = low + (high - low) / 2;
            if (decodesWithinBudget(encoded, middle)) high = middle;
            else low = middle + 1;
        }
        return low;
    }

    private static boolean decodesWithinBudget(byte[] encoded, long budget) {
        try {
            CareerOrderBookQuoteDepthHistoryBinaryCodec.decodeWithinBudget(encoded, budget);
            return true;
        } catch (IllegalArgumentException rejected) {
            return false;
        }
    }
}
