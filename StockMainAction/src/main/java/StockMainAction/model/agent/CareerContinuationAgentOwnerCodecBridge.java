package StockMainAction.model.agent;

import java.util.Objects;

/** Narrow package bridge for fixed Career agent-owner codecs. */
public final class CareerContinuationAgentOwnerCodecBridge {
    private CareerContinuationAgentOwnerCodecBridge() { }

    public static byte[] encode(Object snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot instanceof CareerKevinRiskRecoveryOwnerSnapshot value) {
            return CareerKevinRiskRecoveryOwnerBinaryCodec.encode(value);
        }
        if (snapshot instanceof CareerKevinNamedActorMisreadOwnerSnapshot value) {
            return CareerKevinNamedActorMisreadOwnerBinaryCodec.encode(value);
        }
        throw new IllegalArgumentException(
                "Unsupported Career agent owner snapshot: "
                        + snapshot.getClass().getName());
    }

    public static Object decode(int slot, byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        return switch (slot) {
            case 30 -> CareerKevinRiskRecoveryOwnerBinaryCodec.decode(encoded);
            case 31 -> CareerKevinNamedActorMisreadOwnerBinaryCodec.decode(encoded);
            default -> throw new IllegalArgumentException(
                    "Unsupported Career agent owner slot: " + slot);
        };
    }
}
