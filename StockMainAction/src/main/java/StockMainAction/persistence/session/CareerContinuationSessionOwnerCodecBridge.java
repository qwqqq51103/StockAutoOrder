package StockMainAction.persistence.session;

import java.util.Objects;

/** Package bridge for the fixed Career continuation history codecs. */
public final class CareerContinuationSessionOwnerCodecBridge {
    private CareerContinuationSessionOwnerCodecBridge() { }

    public static Object decode(int slot, byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        return switch (slot) {
            case 0 -> decodeCanonicalTickInputHistory(encoded);
            case 17 -> CareerDailyCloseSummaryHistoryBinaryCodec.decode(encoded);
            default -> throw new IllegalArgumentException(
                    "Unsupported Career session owner slot: " + slot);
        };
    }

    private static CareerPublicIntelligenceTickInputHistorySnapshot
            decodeCanonicalTickInputHistory(byte[] encoded) {
        CareerPublicIntelligenceTickInputHistorySnapshot snapshot =
                CareerPublicIntelligenceTickInputHistoryBinaryCodec.decode(encoded);
        if (!CareerPublicIntelligenceTickInputHistoryBinaryCodec.hasSameEncoding(
                snapshot, encoded)) {
            throw new IllegalArgumentException(
                    "Career tick-input payload is not canonically encoded");
        }
        return snapshot;
    }

    public static byte[] encode(int slot, Object snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return switch (slot) {
            case 0 -> CareerPublicIntelligenceTickInputHistoryBinaryCodec.encode(
                    (CareerPublicIntelligenceTickInputHistorySnapshot) snapshot);
            case 17 -> CareerDailyCloseSummaryHistoryBinaryCodec.encode(
                    (CareerDailyCloseSummaryHistoryOwner.Snapshot) snapshot);
            default -> throw new IllegalArgumentException(
                    "Unsupported Career session owner slot: " + slot);
        };
    }
}
