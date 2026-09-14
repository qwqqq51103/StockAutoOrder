package StockMainAction.devtools.workflow.domain;

import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record EvidenceConflict(String subject, String evidenceA, String evidenceB,
                               ConflictType conflictType, ConflictResolutionStatus resolutionStatus) {
    public EvidenceConflict {
        subject = Objects.requireNonNull(subject, "subject");
        evidenceA = Objects.requireNonNull(evidenceA, "evidenceA");
        evidenceB = Objects.requireNonNull(evidenceB, "evidenceB");
        conflictType = Objects.requireNonNull(conflictType, "conflictType");
        resolutionStatus = Objects.requireNonNull(resolutionStatus, "resolutionStatus");
    }
}
