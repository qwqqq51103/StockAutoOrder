package StockMainAction.devtools.workflow.registry;

import java.nio.file.Path;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record ArtifactReference(String id, ArtifactType artifactType, String logicalName,
                                Path resolvedPath, Path expectedPath, boolean exists,
                                EvidenceProvenance provenance, ParseStatus parseStatus, boolean required) {
    public ArtifactReference(String id, ArtifactType artifactType, String logicalName,
                             Path resolvedPath, Path expectedPath, boolean exists,
                             EvidenceProvenance provenance, ParseStatus parseStatus) {
        this(id, artifactType, logicalName, resolvedPath, expectedPath, exists, provenance, parseStatus, false);
    }

    public ArtifactReference {
        id = Objects.requireNonNull(id, "id"); artifactType = Objects.requireNonNull(artifactType, "artifactType");
        logicalName = Objects.requireNonNull(logicalName, "logicalName");
        resolvedPath = normalize(resolvedPath); expectedPath = normalize(expectedPath);
        provenance = Objects.requireNonNull(provenance, "provenance");
        parseStatus = Objects.requireNonNull(parseStatus, "parseStatus");
    }
    private static Path normalize(Path path) { return path == null ? null : path.toAbsolutePath().normalize(); }
}
