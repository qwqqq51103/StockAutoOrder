package StockMainAction.devtools.workflow.registry;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.EvidenceProvenance;

public record ArtifactRegistryEntry(String id, ArtifactType artifactType, String logicalName,
                                    RootScope rootScope, SearchPolicy searchPolicy,
                                    List<Path> expectedPaths, boolean required,
                                    EvidenceProvenance provenancePolicy, int resultLimit, String globPattern) {
    public enum RootScope { PROJECT, GLOBAL_CODEX, WORKFLOW_OUTPUT }

    public ArtifactRegistryEntry(String id, ArtifactType artifactType, String logicalName,
                                 RootScope rootScope, SearchPolicy searchPolicy,
                                 List<Path> expectedPaths, boolean required,
                                 EvidenceProvenance provenancePolicy, int resultLimit) {
        this(id, artifactType, logicalName, rootScope, searchPolicy, expectedPaths, required,
                provenancePolicy, resultLimit, null);
    }

    public ArtifactRegistryEntry {
        id = Objects.requireNonNull(id, "id"); artifactType = Objects.requireNonNull(artifactType, "artifactType");
        logicalName = Objects.requireNonNull(logicalName, "logicalName"); rootScope = Objects.requireNonNull(rootScope, "rootScope");
        searchPolicy = Objects.requireNonNull(searchPolicy, "searchPolicy");
        expectedPaths = List.copyOf(expectedPaths == null ? List.of() : expectedPaths);
        provenancePolicy = Objects.requireNonNull(provenancePolicy, "provenancePolicy");
        if (resultLimit < 1) throw new IllegalArgumentException("resultLimit must be positive");
        if (expectedPaths.isEmpty() && artifactType != ArtifactType.GIT_STATE) throw new IllegalArgumentException("expectedPaths required");
        globPattern = globPattern == null || globPattern.isBlank() ? null : globPattern;
        if (searchPolicy == SearchPolicy.GLOB_WITH_LIMIT
                && (globPattern != null && (globPattern.contains("/") || globPattern.contains("\\"))))
            throw new IllegalArgumentException("globPattern must stay within the registered directory");
    }
}
