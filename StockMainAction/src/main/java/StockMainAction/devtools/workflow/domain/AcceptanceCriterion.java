package StockMainAction.devtools.workflow.domain;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.AcceptanceVerificationStatus;

public record AcceptanceCriterion(String id, String category, String description,
                                  AcceptanceVerificationStatus verificationStatus,
                                  List<String> evidenceRefs, Instant lastVerifiedAt,
                                  String verificationReason) {
    public AcceptanceCriterion {
        id = Objects.requireNonNull(id, "id"); category = Objects.requireNonNull(category, "category");
        description = Objects.requireNonNull(description, "description");
        verificationStatus = Objects.requireNonNull(verificationStatus, "verificationStatus");
        evidenceRefs = List.copyOf(evidenceRefs == null ? List.of() : evidenceRefs);
        verificationReason = verificationReason == null ? "" : verificationReason;
    }
}
