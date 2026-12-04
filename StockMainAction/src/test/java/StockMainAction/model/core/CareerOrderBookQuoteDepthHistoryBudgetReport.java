package StockMainAction.model.core;

/** Test-only report for the adopted slot-9 logical decoded-byte budget. */
public final class CareerOrderBookQuoteDepthHistoryBudgetReport {
    private CareerOrderBookQuoteDepthHistoryBudgetReport() { }

    public record Report(long nestedQueryDecodedBytes,
            long quoteDepthAndOuterBytes,
            long nestedEncodedQueryCopyBytes,
            long primitiveColumnsAndStringBlobBytes,
            long decodedStringViewBytes,
            long canonicalLookupBytes,
            long requiredScratchBytes,
            long fixedOverheadBytes,
            long totalBytes) { }

    public static Report capture(CareerOrderBookQuoteDepthHistorySnapshot snapshot) {
        CareerOrderBookQueryHistorySoA columns = snapshot.queryHistory().columns();
        CareerOrderBookQueryHistorySoA.EstimatedCostBreakdown query =
                columns.estimatedCostBreakdown();
        long countBasedQueryBytes = CareerOrderBookQueryHistorySoA.estimateDecodedBytes(
                columns.passCount(), columns.manifestCount(), columns.manifestKindStringIds.length,
                columns.consumerCount(), columns.consumerPayloadCount(), columns.queryCount(),
                columns.queryPayloadCount(), columns.orderCount(), columns.vectorCount(),
                columns.resultOrderIndexes.length, columns.stringOffsets.length - 1,
                columns.stringUtf8.length);
        if (query.totalBytes() != countBasedQueryBytes) {
            throw new IllegalStateException("slot-9 query component costs do not sum to codec estimate");
        }

        long totalBytes = CareerOrderBookQuoteDepthHistoryBinaryCodec.decodedCost(snapshot);
        long nestedEncodedQueryCopy = 0L;
        long quoteDepthAndOuter = totalBytes - query.totalBytes();
        if (quoteDepthAndOuter < 0) {
            throw new IllegalStateException("slot-9 quote/depth cost is negative");
        }
        if (totalBytes != query.totalBytes() + quoteDepthAndOuter + nestedEncodedQueryCopy) {
            throw new IllegalStateException("slot-9 decoder costs do not sum to the budget");
        }
        return new Report(query.totalBytes(), quoteDepthAndOuter, nestedEncodedQueryCopy,
                query.primitiveColumnsAndStringBlobBytes(), query.decodedStringViewBytes(),
                query.canonicalLookupBytes(), query.requiredScratchBytes(),
                query.fixedOverheadBytes(), totalBytes);
    }
}
