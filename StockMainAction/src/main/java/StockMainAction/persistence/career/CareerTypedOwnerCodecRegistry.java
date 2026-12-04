package StockMainAction.persistence.career;

import StockMainAction.application.intelligence.CareerPlayerNamedActorInferenceOwnerBinaryCodec;
import StockMainAction.application.research.CareerPlayerResearchOwnerBinaryCodec;
import StockMainAction.model.core.CareerOrderBookPublicActivityHistoryBinaryCodec;
import StockMainAction.model.core.CareerOrderBookQuoteDepthHistoryBinaryCodec;
import StockMainAction.model.intelligence.player.CareerAnonymousPlayerActivityOwnerBinaryCodec;
import StockMainAction.persistence.session.CareerContinuationSessionOwnerCodecBridge;
import StockMainAction.persistence.session.CareerPublicIntelligenceOwnerSnapshotBinaryCodec;
import java.util.Arrays;
import java.util.Objects;

/** Fixed slot-to-codec dispatch for the 37 Career owner payloads. */
final class CareerTypedOwnerCodecRegistry {
    private CareerTypedOwnerCodecRegistry() { }

    static Object decodeAndValidate(int slot, int codecRevision, byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        Object decoded = decode(slot, codecRevision, encoded);
        if (!Arrays.equals(encoded, encode(slot, codecRevision, decoded))) {
            throw new IllegalArgumentException(
                    "Career envelope owner payload failed its typed codec readback");
        }
        return decoded;
    }

    private static Object decode(int slot, int codecRevision, byte[] encoded) {
        if (slot == 0) {
            if (codecRevision != 2) {
                throw new IllegalArgumentException(
                        "Career public-intelligence tick-input codec revision is unsupported");
            }
            return CareerContinuationSessionOwnerCodecBridge.decode(slot, encoded);
        }
        if (slot == 36) {
            if (codecRevision != CareerTransactionHistoryEnvelopePayloadCodec.CODEC_REVISION) {
                throw new IllegalArgumentException(
                        "Career transaction-history envelope codec revision is unsupported");
            }
            return CareerTransactionHistoryEnvelopePayloadCodec.decode(encoded);
        }
        if (slot == 4) {
            if (codecRevision != 2) {
                throw new IllegalArgumentException(
                        "Career committed player-trade envelope codec revision is unsupported");
            }
            return StockMainAction.model.CareerContinuationOwnerCodecBridge
                    .decode(slot, encoded);
        }
        if (slot == 9) {
            if (codecRevision != 5) {
                throw new IllegalArgumentException(
                        "Career quote/depth envelope codec revision is unsupported");
            }
            return CareerOrderBookQuoteDepthHistoryBinaryCodec.decode(encoded);
        }
        if (slot == 5) {
            if (codecRevision != 3) {
                throw new IllegalArgumentException(
                        "Career participant-account envelope codec revision is unsupported");
            }
            return StockMainAction.model.CareerContinuationOwnerCodecBridge
                    .decode(slot, encoded);
        }
        if (slot == 7) {
            if (codecRevision != 2) {
                throw new IllegalArgumentException(
                        "Career player LIMIT envelope codec revision is unsupported");
            }
            return StockMainAction.model.CareerContinuationOwnerCodecBridge
                    .decode(slot, encoded);
        }
        if (codecRevision != 1) {
            throw new IllegalArgumentException("Career envelope owner codec revision is unsupported");
        }
        return switch (slot) {
            case 17 -> CareerContinuationSessionOwnerCodecBridge.decode(slot, encoded);
            case 1 -> CareerPlayerNamedActorInferenceOwnerBinaryCodec.decode(encoded);
            case 2 -> CareerPlayerResearchOwnerBinaryCodec.decode(encoded);
            case 3 -> CareerPublicIntelligenceOwnerSnapshotBinaryCodec.decodeValues(encoded);
            case 4, 5, 6, 7, 11, 12, 13, 14, 15, 16, 18, 19, 20, 21, 22, 23, 24, 25,
                    26, 27, 28, 29, 32, 33, 34, 35 ->
                    StockMainAction.model.CareerContinuationOwnerCodecBridge
                            .decode(slot, encoded);
            case 8 -> CareerOrderBookPublicActivityHistoryBinaryCodec.decode(encoded);
            case 10 -> CareerAnonymousPlayerActivityOwnerBinaryCodec.decode(encoded);
            case 30, 31 -> StockMainAction.model.agent.CareerContinuationAgentOwnerCodecBridge
                    .decode(slot, encoded);
            default -> throw new IllegalArgumentException(
                    "Unsupported Career envelope owner slot: " + slot);
        };
    }

    private static byte[] encode(int slot, int codecRevision, Object decoded) {
        Objects.requireNonNull(decoded, "decoded");
        if (slot == 0) {
            if (codecRevision != 2) {
                throw new IllegalArgumentException(
                        "Career public-intelligence tick-input codec revision is unsupported");
            }
            return CareerContinuationSessionOwnerCodecBridge.encode(slot, decoded);
        }
        if (slot == 36) {
            if (codecRevision != CareerTransactionHistoryEnvelopePayloadCodec.CODEC_REVISION
                    || !(decoded instanceof CareerTransactionHistoryEnvelopePayloadCodec
                            .DecodedPayload payload)) {
                throw new IllegalArgumentException(
                        "Career transaction-history envelope value is unsupported");
            }
            return CareerTransactionHistoryEnvelopePayloadCodec.encode(payload);
        }
        if (slot == 4) {
            if (codecRevision != 2) {
                throw new IllegalArgumentException(
                        "Career committed player-trade envelope value is unsupported");
            }
            return StockMainAction.model.CareerContinuationOwnerCodecBridge.encode(decoded);
        }
        if (slot == 9) {
            if (codecRevision != 5 || !(decoded instanceof
                    StockMainAction.model.core.CareerOrderBookQuoteDepthHistorySnapshot snapshot)) {
                throw new IllegalArgumentException(
                        "Career quote/depth envelope value is unsupported");
            }
            return CareerOrderBookQuoteDepthHistoryBinaryCodec.encode(snapshot);
        }
        if (slot == 5) {
            if (codecRevision != 3 || !(decoded instanceof
                    StockMainAction.model.CareerParticipantAccountOwnerSnapshot snapshot)) {
                throw new IllegalArgumentException(
                        "Career participant-account envelope value is unsupported");
            }
            return StockMainAction.model.CareerContinuationOwnerCodecBridge.encode(snapshot);
        }
        if (slot == 7) {
            if (codecRevision != 2 || !(decoded instanceof
                    StockMainAction.model.CareerPlayerLimitOrderContinuationOwnerSnapshot)) {
                throw new IllegalArgumentException(
                        "Career player LIMIT envelope value is unsupported");
            }
            return StockMainAction.model.CareerContinuationOwnerCodecBridge.encode(decoded);
        }
        if (codecRevision != 1) {
            throw new IllegalArgumentException("Career envelope owner codec revision is unsupported");
        }
        return switch (slot) {
            case 0, 17 -> CareerContinuationSessionOwnerCodecBridge.encode(slot, decoded);
            case 1 -> CareerPlayerNamedActorInferenceOwnerBinaryCodec.encode(
                    (StockMainAction.application.intelligence
                            .CareerPlayerNamedActorInferenceOwnerSnapshot) decoded);
            case 2 -> CareerPlayerResearchOwnerBinaryCodec.encode(
                    (StockMainAction.application.research.CareerPlayerResearchOwnerSnapshot)
                            decoded);
            case 3 -> CareerPublicIntelligenceOwnerSnapshotBinaryCodec.encodeValues(
                    (StockMainAction.application.intelligence.CareerPublicIntelligenceOwnerSnapshot
                            .DecodedValues) decoded);
            case 4, 5, 6, 7, 11, 12, 13, 14, 15, 16, 18, 19, 20, 21, 22, 23, 24, 25,
                    26, 27, 28, 29, 32, 33, 34, 35 ->
                    StockMainAction.model.CareerContinuationOwnerCodecBridge.encode(decoded);
            case 8 -> CareerOrderBookPublicActivityHistoryBinaryCodec.encode(
                    (StockMainAction.model.core.CareerOrderBookPublicActivityHistorySnapshot)
                            decoded);
            case 10 -> CareerAnonymousPlayerActivityOwnerBinaryCodec.encode(
                    (StockMainAction.model.intelligence.player
                            .CareerAnonymousPlayerActivityOwnerSnapshot) decoded);
            case 30, 31 -> StockMainAction.model.agent.CareerContinuationAgentOwnerCodecBridge
                    .encode(decoded);
            default -> throw new IllegalArgumentException(
                    "Unsupported Career envelope owner slot: " + slot);
        };
    }
}
