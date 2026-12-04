package StockMainAction.persistence.career;

import StockMainAction.model.CareerContinuationOwnerCodecBridge;
import StockMainAction.model.CareerTransactionHistoryOwnerSnapshot;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Slot-36 revision-4 payload for immutable facts and retained live aliases. */
public final class CareerTransactionHistoryEnvelopePayloadCodec {
    public static final int CODEC_REVISION = 4;
    private static final int MAGIC = 0x43544845; // CTHE
    private static final int MAX_ENCODED_BYTES = 128 * 1024 * 1024;
    private static final int MAX_TRANSACTIONS = 1_000;
    private static final int MAX_IDENTITY_POSITIONS = MAX_TRANSACTIONS * 2;

    private CareerTransactionHistoryEnvelopePayloadCodec() { }

    public static byte[] encode(CareerTransactionHistoryOwnerSnapshot ownerSnapshot,
            List<Integer> groupIdsByOrderPosition, Set<Integer> activeBookGroupIds,
            int groupCount) {
        DecodedPayload value = new DecodedPayload(ownerSnapshot, groupIdsByOrderPosition,
                activeBookGroupIds, groupCount);
        byte[] ownerBytes = CareerContinuationOwnerCodecBridge.encode(ownerSnapshot);
        List<Integer> sortedActiveGroups = value.sortedActiveBookGroupIds();
        long encodedLength = 24L + ownerBytes.length
                + 4L * value.groupIdsByOrderPosition().size()
                + 4L * sortedActiveGroups.size();
        if (encodedLength > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career transaction identity payload exceeds its encoded budget");
        }

        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream((int) encodedLength);
            try (DataOutputStream output = new DataOutputStream(buffer)) {
                output.writeInt(MAGIC);
                output.writeInt(CODEC_REVISION);
                output.writeInt(ownerBytes.length);
                output.write(ownerBytes);
                output.writeInt(groupCount);
                output.writeInt(value.groupIdsByOrderPosition().size());
                for (int groupId : value.groupIdsByOrderPosition()) {
                    output.writeInt(groupId);
                }
                output.writeInt(sortedActiveGroups.size());
                for (int groupId : sortedActiveGroups) output.writeInt(groupId);
            }
            return buffer.toByteArray();
        } catch (IOException impossible) {
            throw new IllegalStateException(
                    "in-memory Career transaction identity encode failed", impossible);
        }
    }

    static DecodedPayload decode(byte[] encoded) {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length < 24 || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException(
                    "Career transaction identity payload length is invalid");
        }
        try (DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded))) {
            if (input.readInt() != MAGIC || input.readInt() != CODEC_REVISION) {
                throw new IllegalArgumentException(
                        "Career transaction identity payload revision is unsupported");
            }
            int ownerLength = input.readInt();
            if (ownerLength <= 0 || ownerLength > MAX_ENCODED_BYTES
                    || ownerLength > input.available() - 12) {
                throw new IllegalArgumentException(
                        "Career transaction identity owner payload length is invalid");
            }
            byte[] ownerBytes = input.readNBytes(ownerLength);
            if (ownerBytes.length != ownerLength) {
                throw new IllegalArgumentException(
                        "Career transaction identity owner payload is truncated");
            }
            Object decodedOwner = CareerContinuationOwnerCodecBridge.decode(36, ownerBytes);
            if (!(decodedOwner instanceof CareerTransactionHistoryOwnerSnapshot ownerSnapshot)) {
                throw new IllegalArgumentException(
                        "Career transaction identity owner type is unsupported");
            }

            int groupCount = input.readInt();
            int groupIdCount = input.readInt();
            int expectedPositions = Math.multiplyExact(ownerSnapshot.transactions().size(), 2);
            if (ownerSnapshot.transactions().size() > MAX_TRANSACTIONS
                    || groupIdCount != expectedPositions
                    || groupIdCount > MAX_IDENTITY_POSITIONS
                    || groupCount < 0 || groupCount > groupIdCount
                    || (long) groupIdCount * Integer.BYTES + Integer.BYTES
                            > input.available()) {
                throw new IllegalArgumentException(
                        "Career transaction identity group vector is invalid");
            }
            List<Integer> groupIds = new ArrayList<>(groupIdCount);
            for (int index = 0; index < groupIdCount; index++) {
                groupIds.add(input.readInt());
            }

            int activeCount = input.readInt();
            if (activeCount < 0 || activeCount > groupCount
                    || (long) activeCount * Integer.BYTES != input.available()) {
                throw new IllegalArgumentException(
                        "Career active OrderBook identity groups are invalid");
            }
            Set<Integer> activeGroups = new HashSet<>(activeCount);
            int previous = -1;
            for (int index = 0; index < activeCount; index++) {
                int groupId = input.readInt();
                if (groupId <= previous || !activeGroups.add(groupId)) {
                    throw new IllegalArgumentException(
                            "Career active OrderBook identity groups are not canonical");
                }
                previous = groupId;
            }
            if (input.read() != -1) {
                throw new IllegalArgumentException(
                        "Career transaction identity payload has trailing bytes");
            }
            return new DecodedPayload(ownerSnapshot, groupIds, activeGroups, groupCount);
        } catch (IOException | ArithmeticException failure) {
            throw new IllegalArgumentException(
                    "Career transaction identity payload is malformed", failure);
        }
    }

    static byte[] encode(DecodedPayload payload) {
        Objects.requireNonNull(payload, "payload");
        return encode(payload.ownerSnapshot(), payload.groupIdsByOrderPosition(),
                payload.activeBookGroupIds(), payload.groupCount());
    }

    public static final class DecodedPayload {
        private final CareerTransactionHistoryOwnerSnapshot ownerSnapshot;
        private final List<Integer> groupIdsByOrderPosition;
        private final Set<Integer> activeBookGroupIds;
        private final int groupCount;

        private DecodedPayload(CareerTransactionHistoryOwnerSnapshot ownerSnapshot,
                List<Integer> groupIdsByOrderPosition, Set<Integer> activeBookGroupIds,
                int groupCount) {
            this.ownerSnapshot = Objects.requireNonNull(ownerSnapshot, "ownerSnapshot");
            this.groupIdsByOrderPosition = List.copyOf(Objects.requireNonNull(
                    groupIdsByOrderPosition, "groupIdsByOrderPosition"));
            this.activeBookGroupIds = Set.copyOf(Objects.requireNonNull(
                    activeBookGroupIds, "activeBookGroupIds"));
            this.groupCount = groupCount;

            int expectedPositions = Math.multiplyExact(ownerSnapshot.transactions().size(), 2);
            if (ownerSnapshot.transactions().size() > MAX_TRANSACTIONS
                    || groupCount < 0 || groupCount > expectedPositions
                    || this.groupIdsByOrderPosition.size() != expectedPositions) {
                throw new IllegalArgumentException(
                        "Career transaction identity evidence is incomplete");
            }
            Set<Integer> presentGroups = new HashSet<>();
            int nextFirstAppearance = 0;
            for (Integer groupId : this.groupIdsByOrderPosition) {
                if (groupId == null || groupId < 0 || groupId >= groupCount) {
                    throw new IllegalArgumentException(
                            "Career transaction identity group is out of range");
                }
                if (presentGroups.add(groupId)) {
                    if (groupId != nextFirstAppearance) {
                        throw new IllegalArgumentException(
                                "Career transaction identity groups are not first-appearance ordered");
                    }
                    nextFirstAppearance++;
                }
            }
            if (nextFirstAppearance != groupCount
                    || this.activeBookGroupIds.size() > groupCount
                    || this.activeBookGroupIds.stream().anyMatch(groupId ->
                            groupId == null || groupId < 0 || groupId >= groupCount
                                    || !presentGroups.contains(groupId))) {
                throw new IllegalArgumentException(
                        "Career active OrderBook identity evidence is inconsistent");
            }
        }

        public CareerTransactionHistoryOwnerSnapshot ownerSnapshot() {
            return ownerSnapshot;
        }

        public List<Integer> groupIdsByOrderPosition() {
            return groupIdsByOrderPosition;
        }

        public Set<Integer> activeBookGroupIds() {
            return activeBookGroupIds;
        }

        public int groupCount() {
            return groupCount;
        }

        private List<Integer> sortedActiveBookGroupIds() {
            return activeBookGroupIds.stream().sorted().toList();
        }
    }
}
