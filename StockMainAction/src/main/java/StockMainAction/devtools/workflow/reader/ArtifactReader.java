package StockMainAction.devtools.workflow.reader;

import StockMainAction.devtools.workflow.domain.AdapterResult;
import StockMainAction.devtools.workflow.domain.EvidenceRecord;
import StockMainAction.devtools.workflow.domain.SnapshotWarning;
import StockMainAction.devtools.workflow.registry.ArtifactReference;

import java.io.IOException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.*;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class ArtifactReader {
    private final Set<Path> allowedRoots;
    private final long maxBytes;
    private final Duration timeout;
    private final Clock clock;

    public ArtifactReader(Set<Path> allowedRoots, long maxBytes, Duration timeout, Clock clock) {
        this.allowedRoots = Set.copyOf(Objects.requireNonNull(allowedRoots, "allowedRoots").stream()
                .map(path -> path.toAbsolutePath().normalize()).toList());
        if (maxBytes < 1) throw new IllegalArgumentException("maxBytes must be positive");
        this.maxBytes = maxBytes; this.timeout = Objects.requireNonNull(timeout, "timeout");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public AdapterResult<RawArtifact> read(ArtifactReference reference) {
        Objects.requireNonNull(reference, "reference");
        if (reference.parseStatus() == ParseStatus.UNAVAILABLE)
            return failure(reference, ParseStatus.UNAVAILABLE, "REGISTERED_ARTIFACT_UNAVAILABLE", WarningSeverity.BLOCKING);
        if (!reference.exists() || reference.resolvedPath() == null) return failure(reference, ParseStatus.MISSING, "ARTIFACT_MISSING", WarningSeverity.WARNING);
        Path path = reference.resolvedPath().toAbsolutePath().normalize();
        if (!isContained(path)) return failure(reference, ParseStatus.UNAVAILABLE, "PATH_OUTSIDE_ALLOWED_ROOT", WarningSeverity.BLOCKING);
        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "pdcc-artifact-reader"); thread.setDaemon(true); return thread;
        });
        Future<RawArtifact> future = null;
        try {
            future = executor.submit(() -> readStrict(reference.id(), path));
            RawArtifact raw = future.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
            EvidenceRecord evidence = evidence(reference, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                    raw.observedAt(), "Artifact decoded as strict UTF-8");
            return new AdapterResult<>(raw, List.of(evidence), List.of(), ParseStatus.PARSED);
        } catch (TimeoutException ex) {
            if (future != null) future.cancel(true);
            return failure(reference, ParseStatus.UNAVAILABLE, "READ_TIMEOUT", WarningSeverity.WARNING);
        } catch (ExecutionException ex) {
            Throwable cause = ex.getCause();
            ParseStatus status = cause instanceof CharacterCodingException ? ParseStatus.PARSE_ERROR
                    : cause instanceof FileTooLargeException ? ParseStatus.UNSUPPORTED : ParseStatus.UNAVAILABLE;
            return failure(reference, status, cause instanceof FileTooLargeException ? "ARTIFACT_TOO_LARGE" :
                    cause instanceof CharacterCodingException ? "INVALID_UTF8" : "READ_UNAVAILABLE", WarningSeverity.WARNING);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return failure(reference, ParseStatus.UNAVAILABLE, "READ_INTERRUPTED", WarningSeverity.WARNING);
        } finally {
            executor.shutdownNow();
        }
    }

    private RawArtifact readStrict(String id, Path path) throws IOException {
        long size = Files.size(path);
        if (size > maxBytes) throw new FileTooLargeException();
        byte[] bytes;
        try (InputStream input = Files.newInputStream(path);
             ByteArrayOutputStream output = new ByteArrayOutputStream((int) Math.min(maxBytes, 8192))) {
            byte[] buffer = new byte[8192];
            for (int read; (read = input.read(buffer)) >= 0; ) {
                if (read > maxBytes - output.size()) throw new FileTooLargeException();
                output.write(buffer, 0, read);
            }
            bytes = output.toByteArray();
        }
        String text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
        return new RawArtifact(id, path, text, clock.instant(), bytes.length);
    }

    private boolean isContained(Path path) {
        try {
            Path real = path.toRealPath();
            for (Path root : allowedRoots) {
                Path realRoot = Files.exists(root) ? root.toRealPath() : root;
                if (real.startsWith(realRoot)) return true;
            }
        } catch (IOException ignored) {
            return false;
        }
        return false;
    }

    private AdapterResult<RawArtifact> failure(ArtifactReference ref, ParseStatus status, String code, WarningSeverity severity) {
        Instant now = clock.instant();
        EvidenceRecord evidence = evidence(ref, status, EvidenceVerificationStatus.NOT_VERIFIED, now, code);
        WarningSeverity effectiveSeverity = ref.required() && status != ParseStatus.PARSED
                ? WarningSeverity.BLOCKING : severity;
        SnapshotWarning warning = new SnapshotWarning(effectiveSeverity, code, code.replace('_', ' '), List.of(evidence.id()));
        return new AdapterResult<>(null, List.of(evidence), List.of(warning), status);
    }

    private EvidenceRecord evidence(ArtifactReference ref, ParseStatus status,
                                    EvidenceVerificationStatus verification, Instant observedAt, String summary) {
        Path source = ref.resolvedPath() != null ? ref.resolvedPath() : ref.expectedPath();
        return new EvidenceRecord("evidence:" + ref.id(), "ARTIFACT_READ", "FILE",
                source == null ? "Unknown" : source.toString(), ref.id(), ref.provenance(), status,
                verification, observedAt, null, "", summary, List.of());
    }

    private static final class FileTooLargeException extends IOException { }
}
