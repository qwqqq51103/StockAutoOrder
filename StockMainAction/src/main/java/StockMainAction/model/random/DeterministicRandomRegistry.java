package StockMainAction.model.random;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Objects;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Canonically ordered owner registry for all gameplay RNG streams in a model.
 * Restore is two-phase: every stream is validated before any stream is mutated.
 */
public final class DeterministicRandomRegistry {
    public static final int SNAPSHOT_FORMAT_VERSION = 1;

    private final NavigableMap<String, StatefulRandom> streams = new TreeMap<>();

    public synchronized void register(String streamId, StatefulRandom stream) {
        String id = requireStreamId(streamId);
        Objects.requireNonNull(stream, "stream");
        if (streams.containsKey(id)) {
            throw new IllegalArgumentException("duplicate RNG stream id: " + id);
        }
        for (Map.Entry<String, StatefulRandom> entry : streams.entrySet()) {
            if (entry.getValue() == stream) {
                throw new IllegalArgumentException(
                        "RNG stream is already registered as " + entry.getKey());
            }
        }
        streams.put(id, stream);
    }

    /** Registers a legacy Random only when it already implements the project contract. */
    public synchronized boolean registerIfStateful(String streamId, Random random) {
        Objects.requireNonNull(random, "random");
        if (!(random instanceof StatefulRandom stateful)) {
            return false;
        }
        register(streamId, stateful);
        return true;
    }

    public synchronized boolean unregister(String streamId) {
        return streams.remove(requireStreamId(streamId)) != null;
    }

    public synchronized List<String> streamIds() {
        return List.copyOf(streams.navigableKeySet());
    }

    public synchronized int size() {
        return streams.size();
    }

    /** Captures streams in stable lexicographic stream-id order without drawing. */
    public synchronized RngSnapshot captureAllRngStates() {
        List<RngStreamState> states = new ArrayList<>(streams.size());
        for (Map.Entry<String, StatefulRandom> entry : streams.entrySet()) {
            RngStreamState state = entry.getValue().captureState(entry.getKey());
            if (state == null || !entry.getKey().equals(state.streamId())) {
                throw new RngSnapshotValidationException(
                        "RNG stream returned state for an unexpected stream id: " + entry.getKey());
            }
            entry.getValue().validateState(state);
            states.add(state);
        }
        return new RngSnapshot(SNAPSHOT_FORMAT_VERSION, states);
    }

    /**
     * Strictly restores a complete registry snapshot. Missing, extra, duplicate,
     * algorithm and version mismatches are rejected before mutation.
     */
    public synchronized void restoreAllRngStates(RngSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        if (snapshot.formatVersion() != SNAPSHOT_FORMAT_VERSION) {
            throw new RngSnapshotValidationException(
                    "unsupported RNG snapshot format version: " + snapshot.formatVersion());
        }

        Map<String, RngStreamState> incoming = new HashMap<>();
        for (RngStreamState state : snapshot.streams()) {
            if (state == null) {
                throw new RngSnapshotValidationException("RNG snapshot contains null state");
            }
            if (incoming.putIfAbsent(state.streamId(), state) != null) {
                throw new RngSnapshotValidationException(
                        "duplicate RNG stream id in snapshot: " + state.streamId());
            }
        }

        Set<String> expected = new TreeSet<>(streams.keySet());
        Set<String> actual = new TreeSet<>(incoming.keySet());
        if (!expected.equals(actual)) {
            Set<String> missing = new TreeSet<>(expected);
            missing.removeAll(actual);
            Set<String> extra = new TreeSet<>(actual);
            extra.removeAll(expected);
            throw new RngSnapshotValidationException(
                    "RNG snapshot stream set mismatch; missing=" + missing + ", extra=" + extra);
        }

        // Validate the complete snapshot first. No stream may be changed before this loop finishes.
        for (Map.Entry<String, StatefulRandom> entry : streams.entrySet()) {
            RngStreamState state = incoming.get(entry.getKey());
            if (!entry.getValue().algorithmId().equals(state.algorithmId())) {
                throw new RngSnapshotValidationException(
                        "RNG algorithm mismatch for " + entry.getKey()
                                + ": expected " + entry.getValue().algorithmId()
                                + " but was " + state.algorithmId());
            }
            if (entry.getValue().algorithmVersion() != state.algorithmVersion()) {
                throw new RngSnapshotValidationException(
                        "RNG algorithm version mismatch for " + entry.getKey());
            }
            entry.getValue().validateState(state);
        }

        for (Map.Entry<String, StatefulRandom> entry : streams.entrySet()) {
            entry.getValue().restoreState(incoming.get(entry.getKey()));
        }
    }

    private static String requireStreamId(String streamId) {
        Objects.requireNonNull(streamId, "streamId");
        if (streamId.isBlank()) {
            throw new IllegalArgumentException("streamId must not be blank");
        }
        return streamId;
    }
}
