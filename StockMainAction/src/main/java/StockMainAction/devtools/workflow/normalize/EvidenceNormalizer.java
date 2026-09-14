package StockMainAction.devtools.workflow.normalize;

import StockMainAction.devtools.workflow.domain.EvidenceConflict;
import StockMainAction.devtools.workflow.domain.EvidenceRecord;
import StockMainAction.devtools.workflow.domain.SnapshotWarning;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class EvidenceNormalizer {
    public NormalizationResult normalize(List<EvidenceRecord> input) {
        Map<String, EvidenceRecord> firstById = new LinkedHashMap<>();
        Map<String, Integer> occurrences = new LinkedHashMap<>();
        List<EvidenceRecord> evidence = new ArrayList<>();
        List<SnapshotWarning> warnings = new ArrayList<>();
        for (EvidenceRecord raw : input == null ? List.<EvidenceRecord>of() : input) {
            EvidenceRecord normalized = redacted(raw);
            int occurrence = occurrences.merge(normalized.id(), 1, Integer::sum);
            EvidenceRecord previous = firstById.putIfAbsent(normalized.id(), normalized);
            if (previous == null) {
                evidence.add(normalized);
            } else if (!previous.equals(normalized)) {
                EvidenceRecord retained = withId(normalized, normalized.id() + "#duplicate-" + occurrence);
                evidence.add(retained);
                warnings.add(new SnapshotWarning(WarningSeverity.WARNING, "DUPLICATE_EVIDENCE_ID",
                        "Duplicate evidence id retained with a disambiguated id", List.of(previous.id(), retained.id())));
            }
        }
        List<EvidenceConflict> conflicts = new ArrayList<>();
        for (EvidenceRecord item : evidence) {
            if (!temporalContradiction(item)) continue;
            conflicts.add(new EvidenceConflict(subject(item), item.id(), item.id(),
                    ConflictType.TEMPORAL_CONFLICT, ConflictResolutionStatus.UNRESOLVED));
            warnings.add(new SnapshotWarning(WarningSeverity.BLOCKING, "INVALID_EVIDENCE_TIME",
                    "Evidence effective time is later than its observation time", List.of(item.id())));
        }
        for (int i = 0; i < evidence.size(); i++) for (int j = i + 1; j < evidence.size(); j++) {
            EvidenceRecord a = evidence.get(i); EvidenceRecord b = evidence.get(j);
            if (!subject(a).equals(subject(b))) continue;
            if (a.provenance() != EvidenceProvenance.CURRENT || b.provenance() != EvidenceProvenance.CURRENT) continue;
            if (!a.sourceKind().equals(b.sourceKind())) addConflict(conflicts, warnings, subject(a), a, b,
                    ConflictType.OWNERSHIP_CONFLICT, "Conflicting Current evidence owners remain unresolved");
            if (differentStatus(a, b)) addConflict(conflicts, warnings, subject(a), a, b,
                    ConflictType.STATUS_CONFLICT, "Conflicting Current evidence statuses remain unresolved");
            else if (differentValue(a, b)) addConflict(conflicts, warnings, subject(a), a, b,
                    ConflictType.VALUE_CONFLICT, "Conflicting Current evidence remains unresolved");
        }
        return new NormalizationResult(evidence, conflicts, warnings);
    }

    private static String subject(EvidenceRecord evidence) {
        return String.join("|", evidence.semanticSubject(), evidence.phaseId(), evidence.field(), evidence.scope());
    }
    private static boolean differentValue(EvidenceRecord a, EvidenceRecord b) {
        return !a.summary().equals(b.summary()) || !a.details().equals(b.details());
    }
    private static boolean differentStatus(EvidenceRecord a, EvidenceRecord b) {
        return a.parseStatus() != b.parseStatus() || a.verificationStatus() != b.verificationStatus();
    }
    private static boolean temporalContradiction(EvidenceRecord evidence) {
        return evidence.effectiveAt() != null && evidence.observedAt() != null
                && evidence.effectiveAt().isAfter(evidence.observedAt());
    }
    private static void addConflict(List<EvidenceConflict> conflicts, List<SnapshotWarning> warnings,
                                    String subject, EvidenceRecord a, EvidenceRecord b,
                                    ConflictType type, String message) {
        conflicts.add(new EvidenceConflict(subject, a.id(), b.id(), type, ConflictResolutionStatus.UNRESOLVED));
        warnings.add(new SnapshotWarning(WarningSeverity.BLOCKING, "UNRESOLVED_EVIDENCE_CONFLICT", message,
                List.of(a.id(), b.id())));
    }
    private static EvidenceRecord redacted(EvidenceRecord source) {
        return new EvidenceRecord(SecretRedactor.redact(source.id()), SecretRedactor.redact(source.type()),
                source.sourceKind(), SecretRedactor.redact(source.sourcePath()),
                SecretRedactor.redact(source.artifactId()), source.provenance(), source.parseStatus(), source.verificationStatus(),
                source.observedAt(), source.effectiveAt(), SecretRedactor.redact(source.supersededBy()),
                SecretRedactor.redact(source.summary()), source.details().stream().map(SecretRedactor::redact).toList(),
                SecretRedactor.redact(source.semanticSubject()), SecretRedactor.redact(source.phaseId()),
                SecretRedactor.redact(source.field()), SecretRedactor.redact(source.scope()));
    }
    private static EvidenceRecord withId(EvidenceRecord source, String id) {
        return new EvidenceRecord(id, source.type(), source.sourceKind(), source.sourcePath(), source.artifactId(),
                source.provenance(), source.parseStatus(), source.verificationStatus(), source.observedAt(),
                source.effectiveAt(), source.supersededBy(), source.summary(), source.details(), source.semanticSubject(),
                source.phaseId(), source.field(), source.scope());
    }

    public record NormalizationResult(List<EvidenceRecord> evidence, List<EvidenceConflict> conflicts,
                                      List<SnapshotWarning> warnings) {
        public NormalizationResult {
            evidence = List.copyOf(evidence); conflicts = List.copyOf(conflicts); warnings = List.copyOf(warnings);
        }
    }
}
