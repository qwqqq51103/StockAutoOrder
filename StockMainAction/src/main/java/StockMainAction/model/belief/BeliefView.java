package StockMainAction.model.belief;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/** Immutable observation view. It intentionally has no update/remove/raw-state API. */
public final class BeliefView {
    private final String ownerActorId;
    private final long observedTick;
    private final Map<BeliefKey, BeliefSnapshot> snapshots;

    public BeliefView(String ownerActorId, long observedTick,
            Map<BeliefKey, BeliefSnapshot> snapshots) {
        this.ownerActorId = requireNonBlank(ownerActorId, "ownerActorId");
        if (observedTick < -1) throw new IllegalArgumentException("observedTick must be >= -1");
        this.observedTick = observedTick;
        Map<BeliefKey, BeliefSnapshot> ordered = new java.util.TreeMap<>(
                java.util.Comparator.comparing(BeliefKey::qualifiedId));
        if (snapshots != null) ordered.putAll(snapshots);
        this.snapshots = Map.copyOf(ordered);
    }

    public static BeliefView empty(String ownerActorId) {
        return new BeliefView(ownerActorId, -1, Map.of());
    }

    public String ownerActorId() { return ownerActorId; }
    public long observedTick() { return observedTick; }
    public Map<BeliefKey, BeliefSnapshot> snapshots() { return snapshots; }
    public Collection<BeliefSnapshot> entries() { return List.copyOf(snapshots.values()); }
    public Optional<BeliefSnapshot> find(BeliefKey key) {
        return Optional.ofNullable(snapshots.get(Objects.requireNonNull(key, "key")));
    }
    public BeliefRead read(BeliefKey key) {
        return find(key).map(value -> new BeliefRead(value.stance(), value.confidence(), value.lifecycle()))
                .orElseGet(BeliefRead::unknown);
    }
    public List<BeliefSnapshot> boundedSnapshots(int limit) {
        if (limit < 0) throw new IllegalArgumentException("limit must not be negative");
        return snapshots.values().stream().limit(limit).toList();
    }
    public boolean isUnknown(BeliefKey key) {
        return find(key).map(BeliefSnapshot::isUnknown).orElse(true);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof BeliefView value)) return false;
        return observedTick == value.observedTick
                && ownerActorId.equals(value.ownerActorId)
                && snapshots.equals(value.snapshots);
    }

    @Override
    public int hashCode() {
        return Objects.hash(ownerActorId, observedTick, snapshots);
    }

    /** Stable diagnostic fingerprint; it does not use random, object identity, or UUIDs. */
    public String fingerprint() {
        StringBuilder value = new StringBuilder(ownerActorId).append('|').append(observedTick);
        snapshots.entrySet().stream()
                .sorted(Map.Entry.comparingByKey(java.util.Comparator.comparing(BeliefKey::qualifiedId)))
                .forEach(entry -> {
                    BeliefSnapshot snapshot = entry.getValue();
                    value.append('|').append(entry.getKey().qualifiedId())
                            .append(':').append(snapshot.stance())
                            .append(':').append(String.format(java.util.Locale.ROOT, "%.6f", snapshot.confidence()))
                            .append(':').append(snapshot.lifecycle())
                            .append(':').append(snapshot.lastEvidenceTick());
                });
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static String requireNonBlank(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
