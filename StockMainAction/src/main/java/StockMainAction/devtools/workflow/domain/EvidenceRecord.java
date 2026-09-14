package StockMainAction.devtools.workflow.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record EvidenceRecord(String id, String type, String sourceKind, String sourcePath,
                             String artifactId, EvidenceProvenance provenance, ParseStatus parseStatus,
                             EvidenceVerificationStatus verificationStatus, Instant observedAt,
                             Instant effectiveAt, String supersededBy, String summary, List<String> details,
                             String semanticSubject, String phaseId, String field, String scope) {
    public EvidenceRecord(String id, String type, String sourceKind, String sourcePath,
                          String artifactId, EvidenceProvenance provenance, ParseStatus parseStatus,
                          EvidenceVerificationStatus verificationStatus, Instant observedAt,
                          Instant effectiveAt, String supersededBy, String summary, List<String> details) {
        this(id, type, sourceKind, sourcePath, artifactId, provenance, parseStatus, verificationStatus,
                observedAt, effectiveAt, supersededBy, summary, details, artifactId, "", type, "UNKNOWN");
    }

    public EvidenceRecord {
        id = Objects.requireNonNull(id, "id");
        type = Objects.requireNonNull(type, "type");
        sourceKind = Objects.requireNonNull(sourceKind, "sourceKind");
        sourcePath = Objects.requireNonNull(sourcePath, "sourcePath");
        artifactId = Objects.requireNonNull(artifactId, "artifactId");
        provenance = Objects.requireNonNull(provenance, "provenance");
        parseStatus = Objects.requireNonNull(parseStatus, "parseStatus");
        verificationStatus = Objects.requireNonNull(verificationStatus, "verificationStatus");
        supersededBy = supersededBy == null ? "" : supersededBy;
        summary = Objects.requireNonNull(summary, "summary");
        details = List.copyOf(details == null ? List.of() : details);
        semanticSubject = safe(semanticSubject, artifactId);
        phaseId = safe(phaseId, "");
        field = safe(field, type);
        scope = safe(scope, "UNKNOWN");
    }

    private static String safe(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
