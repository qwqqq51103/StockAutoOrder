package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.domain.EvidenceRecord;
import StockMainAction.devtools.workflow.normalize.EvidenceNormalizer;
import org.junit.Test;

import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;
import static org.junit.Assert.*;

public class EvidenceNormalizerTest {
    @Test
    public void keepsConflictingCurrentEvidenceAndRedactsDetails() {
        EvidenceRecord first = evidence("one", "PASS", "token=abc123");
        EvidenceRecord second = evidence("two", "BLOCKED", "password=hunter2");
        EvidenceNormalizer.NormalizationResult result = new EvidenceNormalizer().normalize(List.of(first, second));
        assertEquals(2, result.evidence().size());
        assertEquals(1, result.conflicts().size());
        assertEquals(ConflictResolutionStatus.UNRESOLVED, result.conflicts().get(0).resolutionStatus());
        assertTrue(result.warnings().stream().anyMatch(item -> item.severity() == WarningSeverity.BLOCKING));
        assertFalse(result.evidence().toString().contains("abc123"));
        assertFalse(result.evidence().toString().contains("hunter2"));
    }

    @Test
    public void keepsHistoricalPendingAndSupersededEvidenceWithoutTreatingItAsCurrentConflict() {
        EvidenceRecord current = evidence("current", "PASS", "detail");
        EvidenceRecord historical = new EvidenceRecord("historical", "PHASE_STATUS", "PROJECT", "phase.md", "P9.4",
                EvidenceProvenance.HISTORICAL, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW.minusSeconds(10), null, "", "PASS", List.of("detail"));
        EvidenceRecord pending = new EvidenceRecord("pending", "PHASE_STATUS", "PROJECT", "phase.md", "P9.4",
                EvidenceProvenance.PENDING, ParseStatus.MISSING, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW, null, "", "Unknown", List.of());
        EvidenceRecord superseded = new EvidenceRecord("superseded", "PHASE_STATUS", "PROJECT", "phase.md", "P9.4",
                EvidenceProvenance.SUPERSEDED, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW.minusSeconds(20), null, "current", "BLOCKED", List.of());
        EvidenceNormalizer.NormalizationResult result = new EvidenceNormalizer()
                .normalize(List.of(current, historical, pending, superseded));
        assertEquals(4, result.evidence().size());
        assertTrue(result.conflicts().isEmpty());
    }

    @Test
    public void preservesOwnershipConflictForSameCurrentSubject() {
        EvidenceRecord project = evidence("project-owner", "PASS", "detail");
        EvidenceRecord global = new EvidenceRecord("global-owner", "PHASE_STATUS", "GLOBAL", "phase.md", "P9.4",
                EvidenceProvenance.CURRENT, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW, null, "", "PASS", List.of("detail"));
        EvidenceNormalizer.NormalizationResult result = new EvidenceNormalizer().normalize(List.of(project, global));
        assertTrue(result.conflicts().stream().anyMatch(item -> item.conflictType() == ConflictType.OWNERSHIP_CONFLICT));
    }

    @Test
    public void classifiesStatusConflictAndRejectsInvalidEvidenceTime() {
        EvidenceRecord first = new EvidenceRecord("status-one", "PHASE_STATUS", "PROJECT", "phase.md", "P9.4",
                EvidenceProvenance.CURRENT, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW, null, "", "value", List.of());
        EvidenceRecord second = new EvidenceRecord("status-two", "PHASE_STATUS", "PROJECT", "phase.md", "P9.4",
                EvidenceProvenance.CURRENT, ParseStatus.PARSE_ERROR, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW, null, "", "value", List.of());
        EvidenceRecord timeInvalid = new EvidenceRecord("time-invalid", "OTHER", "PROJECT", "other.md", "other",
                EvidenceProvenance.CURRENT, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW, P7C1Fixture.NOW.plusSeconds(1), "", "value", List.of());
        EvidenceNormalizer.NormalizationResult result = new EvidenceNormalizer()
                .normalize(List.of(first, second, timeInvalid));
        assertTrue(result.conflicts().stream().anyMatch(item -> item.conflictType() == ConflictType.STATUS_CONFLICT));
        assertTrue(result.conflicts().stream().anyMatch(item -> item.conflictType() == ConflictType.TEMPORAL_CONFLICT));
        assertTrue(result.warnings().stream().anyMatch(item -> "INVALID_EVIDENCE_TIME".equals(item.code())));
    }

    private static EvidenceRecord evidence(String id, String summary, String detail) {
        return new EvidenceRecord(id, "PHASE_STATUS", "PROJECT", "phase.md", "P9.4",
                EvidenceProvenance.CURRENT, ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                P7C1Fixture.NOW, null, "", summary, List.of(detail));
    }
}
