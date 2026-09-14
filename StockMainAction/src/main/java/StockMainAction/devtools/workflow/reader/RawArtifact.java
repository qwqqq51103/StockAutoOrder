package StockMainAction.devtools.workflow.reader;

import java.nio.file.Path;
import java.time.Instant;
import java.util.Objects;

public record RawArtifact(String artifactId, Path sourcePath, String text, Instant observedAt, long byteSize) {
    public RawArtifact {
        artifactId = Objects.requireNonNull(artifactId, "artifactId");
        sourcePath = Objects.requireNonNull(sourcePath, "sourcePath").toAbsolutePath().normalize();
        text = Objects.requireNonNull(text, "text"); observedAt = Objects.requireNonNull(observedAt, "observedAt");
        if (byteSize < 0) throw new IllegalArgumentException("byteSize must be non-negative");
    }
}
