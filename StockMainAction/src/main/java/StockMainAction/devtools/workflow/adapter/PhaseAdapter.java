package StockMainAction.devtools.workflow.adapter;

import StockMainAction.devtools.workflow.domain.*;
import StockMainAction.devtools.workflow.parser.ParsedMarkdown;
import StockMainAction.devtools.workflow.registry.ArtifactType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public final class PhaseAdapter {
    private static final Pattern PHASE_ID = Pattern.compile("(?i)\\b(?:phase\\s*)?([A-Z]?\\d+(?:[.-][A-Z0-9]+)*)\\b");

    public PhaseProjection adapt(ProjectArtifactAdapter.ProjectProjection project,
                                 String expectedPhaseId, ExecutionPath executionPath) {
        List<EvidenceRecord> evidence = new ArrayList<>();
        ParsedArtifact phaseArtifact = select(project, ArtifactType.PHASE_SPEC, expectedPhaseId, "phase-spec", evidence);
        String architectureRef = phaseArtifact == null || phaseArtifact.markdown() == null
                ? "" : field(phaseArtifact.markdown(), "adr", "architecture decision");
        ParsedArtifact adrArtifact = select(project, ArtifactType.ADR, expectedPhaseId, "architecture-decision",
                evidence, architectureRef);
        ParsedArtifact implementationArtifact = select(project, ArtifactType.IMPLEMENTATION_REPORT, expectedPhaseId,
                "implementation-status", evidence);
        ParsedArtifact reviewArtifact = select(project, ArtifactType.REVIEW_REPORT, expectedPhaseId, "review-status", evidence);
        List<ParsedArtifact> verificationArtifacts = selectMany(project, expectedPhaseId,
                Set.of(ArtifactType.BUILD_REPORT, ArtifactType.TEST_REPORT, ArtifactType.WORKFLOW_VALIDATION),
                evidence, "verification");
        addMissingEvidenceIfAbsent(evidence, phaseArtifact, expectedPhaseId, "phase-spec");
        addMissingEvidenceIfAbsent(evidence, adrArtifact, expectedPhaseId, "architecture-decision");
        addMissingEvidenceIfAbsent(evidence, implementationArtifact, expectedPhaseId, "implementation-status");
        addMissingEvidenceIfAbsent(evidence, reviewArtifact, expectedPhaseId, "review-status");
        List<AcceptanceCriterion> criteria = phaseArtifact == null || phaseArtifact.markdown() == null
                ? List.of() : criteria(phaseArtifact, verificationArtifacts);
        PhaseRecord phase = phaseArtifact == null || phaseArtifact.markdown() == null
                ? PhaseRecord.missing(expectedPhaseId, executionPath, "evidence:phase-spec")
                : phaseRecord(phaseArtifact, expectedPhaseId, executionPath, implementationArtifact, reviewArtifact, criteria);
        ArchitectureDecisionRecord architecture = architectureRecord(adrArtifact);
        ReviewRecord review = reviewRecord(reviewArtifact);
        LifecycleStatus verificationEvidence = verificationEvidenceStatus(implementationArtifact, verificationArtifacts,
                criteria);
        RoutingRecord implementationRouting = new RoutingRecord(AgentRole.IMPLEMENTER, "Unknown", "Unknown",
                "Unknown", "Unknown", "Unknown", "Unknown", "Unknown", "Unknown",
                ExecutorRecord.unknown(AgentRole.IMPLEMENTER), RoutingStatus.MISSING_TERMINAL_RESULT, List.of());
        StageResolution explicitStage = explicitStage(phaseArtifact, implementationArtifact, reviewArtifact,
                verificationArtifacts, expectedPhaseId, evidence);
        List<WorkflowNode> workflow = architectureWorkflow(phase, architecture, review, verificationEvidence,
                criteria, implementationRouting, explicitStage);
        return new PhaseProjection(phase, architecture, criteria, review, workflow, List.of(implementationRouting), evidence);
    }

    private static PhaseRecord phaseRecord(ParsedArtifact artifact, String expectedId, ExecutionPath path,
                                           ParsedArtifact implementation, ParsedArtifact review,
                                           List<AcceptanceCriterion> criteria) {
        ParsedMarkdown markdown = artifact.markdown();
        String id = extractPhaseId(markdown.title(), expectedId);
        LifecycleStatus implementationStatus = implementation == null ? LifecycleStatus.INCOMPLETE
                : statusFrom(implementation.markdown(), LifecycleStatus.INCOMPLETE,
                "implementation status", "status", "狀態");
        return new PhaseRecord(id, markdown.title(), field(markdown, "goal", "objective", "目標"), path,
                implementationStatus, markdown.parseStatus(), field(markdown, "adr", "architecture decision"),
                section(markdown, "in scope"), section(markdown, "out of scope"), section(markdown, "dependencies"),
                section(markdown, "affected files"), section(markdown, "affected modules"),
                section(markdown, "affected contracts"), field(markdown, "implementer boundary"),
                criteria.stream().map(AcceptanceCriterion::id).toList(),
                section(markdown, "test strategy"), section(markdown, "risks"), section(markdown, "rollback"),
                section(markdown, "open questions"), section(markdown, "residual risks"),
                review == null ? ReviewStatus.NOT_REVIEWED : reviewStatusFrom(review.markdown()),
                List.of("evidence:" + artifact.reference().id()));
    }

    private static ArchitectureDecisionRecord architectureRecord(ParsedArtifact artifact) {
        if (artifact == null || artifact.markdown() == null)
            return new ArchitectureDecisionRecord("Unknown", "Unknown", ArchitectureStatus.MISSING, "Unknown",
                    List.of(), List.of(), List.of(), EvidenceProvenance.PENDING, "evidence:adr");
        ParsedMarkdown markdown = artifact.markdown();
        String status = field(markdown, "status", "狀態");
        ArchitectureStatus architectureStatus = parseArchitectureStatus(status);
        return new ArchitectureDecisionRecord(extractAdrId(markdown.title()), markdown.title(), architectureStatus,
                join(section(markdown, "decision")), section(markdown, "constraints"), section(markdown, "consequences"),
                section(markdown, "reopen triggers"), artifact.reference().provenance(),
                "evidence:" + artifact.reference().id());
    }

    private static ReviewRecord reviewRecord(ParsedArtifact artifact) {
        if (artifact == null || artifact.markdown() == null)
            return new ReviewRecord(true, AgentRole.REVIEWER, ExecutorRecord.unknown(AgentRole.REVIEWER),
                    ReviewStatus.NOT_REVIEWED, ReviewStatus.UNKNOWN, null, List.of(), false, List.of());
        ReviewStatus status = reviewStatusFrom(artifact.markdown());
        List<ReviewFinding> findings = reviewFindings(artifact);
        boolean findingsComplete = !findings.isEmpty() || explicitZeroFindingEvidence(artifact.markdown(), findings);
        ReviewStatus lastAttempt = lastAttemptFrom(artifact.markdown(), status);
        return new ReviewRecord(true, AgentRole.REVIEWER, ExecutorRecord.unknown(AgentRole.REVIEWER), status,
                lastAttempt, null, findings, status != ReviewStatus.COMPLETED
                        || !findingsComplete || hasUnresolvedBlockingFindings(findings),
                List.of("evidence:" + artifact.reference().id()), findingsComplete);
    }

    private static List<AcceptanceCriterion> criteria(ParsedArtifact artifact, List<ParsedArtifact> verificationArtifacts) {
        List<AcceptanceCriterion> result = new ArrayList<>();
        Set<String> ids = new java.util.LinkedHashSet<>();
        for (ParsedMarkdown.ChecklistItem item : artifact.markdown().checklist()) {
            if (!isAcceptanceCriterion(item)) continue;
            String id = acceptanceId(item);
            if (ids.add(id)) result.add(criterion(artifact, id, item.text(), verificationArtifacts));
        }
        for (ParsedMarkdown.MarkdownTable table : artifact.markdown().tables()) {
            if (!isAcceptanceCriteriaSection(table.section())) continue;
            int identifierColumn = identifierColumn(table);
            int descriptionColumn = descriptionColumn(table);
            if (identifierColumn < 0 || descriptionColumn < 0) continue;
            for (List<String> row : table.rows()) {
                String id = acceptanceId(cell(row, identifierColumn), "");
                if (id.isBlank() || !ids.add(id)) continue;
                result.add(criterion(artifact, id, cell(row, descriptionColumn), verificationArtifacts));
            }
        }
        return List.copyOf(result);
    }

    private static boolean isAcceptanceCriteriaSection(String section) {
        String normalized = section == null ? "" : section.toLowerCase(Locale.ROOT).trim();
        return normalized.equals("acceptance") || normalized.contains("acceptance criteria");
    }

    private static AcceptanceCriterion criterion(ParsedArtifact artifact, String id, String description,
                                                  List<ParsedArtifact> verificationArtifacts) {
        VerificationResult verification = verificationFor(id, description, verificationArtifacts);
        return new AcceptanceCriterion(id, "Acceptance Criteria", description, verification.status(),
                verification.evidenceRefs().isEmpty() ? List.of("evidence:" + artifact.reference().id())
                        : verification.evidenceRefs(), verification.verifiedAt(), verification.reason());
    }

    private static boolean isAcceptanceCriterion(ParsedMarkdown.ChecklistItem item) {
        return item.section().contains("acceptance criteria") || item.section().equals("acceptance");
    }

    private static String acceptanceId(ParsedMarkdown.ChecklistItem item) {
        return acceptanceId(item.text(), "AC-" + item.line());
    }

    private static String acceptanceId(String text, String fallback) {
        Matcher matcher = Pattern.compile("(?i)\\bAC[-_ ]?[A-Z0-9.-]+\\b").matcher(text == null ? "" : text);
        return matcher.find() ? matcher.group().replace('_', '-').replace(' ', '-').toUpperCase(Locale.ROOT)
                : fallback;
    }

    private static VerificationResult verificationFor(String id, String description,
                                                       List<ParsedArtifact> verificationArtifacts) {
        AcceptanceVerificationStatus status = AcceptanceVerificationStatus.NOT_VERIFIED;
        List<String> refs = new ArrayList<>();
        java.time.Instant verifiedAt = null;
        boolean conflict = false;
        boolean hasExplicitStatus = false;
        for (ParsedArtifact artifact : verificationArtifacts) {
            AcceptanceStatusResolution candidate = acceptanceStatusFor(id, artifact.markdown());
            if (!candidate.matched()) continue;
            refs.add("evidence:" + artifact.reference().id());
            if (verifiedAt == null || artifact.raw().observedAt().isAfter(verifiedAt)) verifiedAt = artifact.raw().observedAt();
            if (candidate.conflict() || (hasExplicitStatus && status != candidate.status())) {
                conflict = true;
            }
            if (!hasExplicitStatus) status = candidate.status();
            else if (!conflict) status = combineVerificationStatus(status, candidate.status());
            if (conflict) status = AcceptanceVerificationStatus.BLOCKED;
            hasExplicitStatus = true;
        }
        String reason = conflict ? "Conflicting explicit verification evidence matched " + id : switch (status) {
            case PASS -> "Explicit verification evidence matched " + id;
            case FAIL -> "Verification evidence reported failure for " + id;
            case BLOCKED -> "Verification evidence is blocked for " + id;
            case NOT_VERIFIED -> description.isBlank()
                    ? "No explicit verification evidence" : "No explicit verification evidence matched " + id;
        };
        return new VerificationResult(status, refs, verifiedAt, reason);
    }

    private static AcceptanceVerificationStatus combineVerificationStatus(AcceptanceVerificationStatus current,
                                                                           AcceptanceVerificationStatus next) {
        if (current == AcceptanceVerificationStatus.FAIL || next == AcceptanceVerificationStatus.FAIL)
            return AcceptanceVerificationStatus.FAIL;
        if (current == AcceptanceVerificationStatus.BLOCKED || next == AcceptanceVerificationStatus.BLOCKED)
            return AcceptanceVerificationStatus.BLOCKED;
        if (current == AcceptanceVerificationStatus.PASS || next == AcceptanceVerificationStatus.PASS)
            return AcceptanceVerificationStatus.PASS;
        return AcceptanceVerificationStatus.NOT_VERIFIED;
    }

    private static AcceptanceStatusResolution acceptanceStatusFor(String id, ParsedMarkdown markdown) {
        if (markdown == null) return new AcceptanceStatusResolution(AcceptanceVerificationStatus.NOT_VERIFIED,
                false, false);
        List<AcceptanceVerificationStatus> statuses = new ArrayList<>();
        for (ParsedMarkdown.MarkdownTable table : markdown.tables()) {
            int identifierColumn = identifierColumn(table);
            int statusColumn = statusColumn(table);
            if (identifierColumn < 0 || statusColumn < 0) continue;
            for (List<String> row : table.rows()) {
                if (!hasIdentifier(cell(row, identifierColumn), id)) continue;
                AcceptanceStatusToken token = parseAcceptanceStatus(cell(row, statusColumn));
                if (token.recognized()) statuses.add(token.status());
            }
        }
        for (Map.Entry<String, String> entry : markdown.metadata().entrySet()) {
            if (!hasIdentifier(entry.getKey(), id)) continue;
            AcceptanceStatusToken token = parseAcceptanceStatus(entry.getValue());
            if (token.recognized()) statuses.add(token.status());
        }
        for (List<String> lines : markdown.sections().values()) {
            for (String line : lines) {
                AcceptanceStatusToken token = parseAcceptanceStatusLine(id, line);
                if (token.recognized()) statuses.add(token.status());
            }
        }
        return aggregateAcceptanceStatuses(statuses);
    }

    private static boolean hasIdentifier(String text, String identifier) {
        return Pattern.compile("(?i)(?<![A-Z0-9_.-])" + Pattern.quote(identifier)
                + "(?![A-Z0-9_.-])").matcher(text == null ? "" : text).find();
    }

    private static int identifierColumn(ParsedMarkdown.MarkdownTable table) {
        for (int i = 0; i < table.headers().size(); i++) {
            String header = normalizeHeader(table.headers().get(i));
            if (header.equals("acceptancecriteria") || header.equals("acceptancecriterion")
                    || header.equals("criterion") || header.equals("criteria") || header.equals("acid")
                    || header.equals("id")) return i;
        }
        return -1;
    }

    private static int statusColumn(ParsedMarkdown.MarkdownTable table) {
        for (int i = 0; i < table.headers().size(); i++) {
            String header = normalizeHeader(table.headers().get(i));
            if (header.equals("status") || header.equals("result") || header.equals("acceptancestatus")
                    || header.equals("verificationstatus")) return i;
        }
        return -1;
    }

    private static int descriptionColumn(ParsedMarkdown.MarkdownTable table) {
        for (int i = 0; i < table.headers().size(); i++) {
            String header = normalizeHeader(table.headers().get(i));
            if (header.equals("acceptancecriteria") || header.equals("acceptancecriterion")
                    || header.equals("criterion") || header.equals("description")
                    || header.equals("requirement")) return i;
        }
        return -1;
    }

    private static String normalizeHeader(String value) {
        return (value == null ? "" : value).toLowerCase(Locale.ROOT)
                .replaceAll("[\\s_-]+", "");
    }

    private static AcceptanceStatusToken parseAcceptanceStatusLine(String id, String line) {
        if (!hasIdentifier(line, id)) return AcceptanceStatusToken.unrecognized();
        Matcher matcher = Pattern.compile("(?i)(?<![A-Z0-9_.-])" + Pattern.quote(id)
                + "(?![A-Z0-9_.-])\\s*(?::|=|\\||-|–|—)?\\s*(.*)$").matcher(line);
        if (!matcher.find()) return AcceptanceStatusToken.unrecognized();
        return parseAcceptanceStatus(matcher.group(1));
    }

    private static AcceptanceStatusToken parseAcceptanceStatus(String value) {
        String normalized = value == null ? "" : value.trim().toUpperCase(Locale.ROOT)
                .replace('-', '_').replaceAll("\\s+", "_");
        return switch (normalized) {
            case "PASS" -> new AcceptanceStatusToken(AcceptanceVerificationStatus.PASS, true);
            case "FAIL" -> new AcceptanceStatusToken(AcceptanceVerificationStatus.FAIL, true);
            case "BLOCKED" -> new AcceptanceStatusToken(AcceptanceVerificationStatus.BLOCKED, true);
            case "NOT_VERIFIED" -> new AcceptanceStatusToken(AcceptanceVerificationStatus.NOT_VERIFIED, true);
            default -> AcceptanceStatusToken.unrecognized();
        };
    }

    private static AcceptanceStatusResolution aggregateAcceptanceStatuses(List<AcceptanceVerificationStatus> statuses) {
        List<AcceptanceVerificationStatus> distinct = statuses.stream().distinct().toList();
        if (distinct.isEmpty()) return new AcceptanceStatusResolution(AcceptanceVerificationStatus.NOT_VERIFIED,
                false, false);
        if (distinct.size() > 1) return new AcceptanceStatusResolution(AcceptanceVerificationStatus.BLOCKED,
                true, true);
        return new AcceptanceStatusResolution(distinct.get(0), true, false);
    }

    private record VerificationResult(AcceptanceVerificationStatus status, List<String> evidenceRefs,
                                      java.time.Instant verifiedAt, String reason) {
        private VerificationResult {
            evidenceRefs = List.copyOf(evidenceRefs);
        }
    }

    private record AcceptanceStatusResolution(AcceptanceVerificationStatus status, boolean matched,
                                              boolean conflict) { }

    private record AcceptanceStatusToken(AcceptanceVerificationStatus status, boolean recognized) {
        private static AcceptanceStatusToken unrecognized() {
            return new AcceptanceStatusToken(AcceptanceVerificationStatus.NOT_VERIFIED, false);
        }
    }

    private static List<WorkflowNode> architectureWorkflow(PhaseRecord phase, ArchitectureDecisionRecord architecture,
                                                            ReviewRecord review, LifecycleStatus verificationEvidence,
                                                            List<AcceptanceCriterion> criteria, RoutingRecord routing,
                                                            StageResolution stageResolution) {
        ExecutorRecord unknownArchitect = ExecutorRecord.unknown(AgentRole.ARCHITECT);
        ExecutorRecord unknownPlanner = ExecutorRecord.unknown(AgentRole.PLANNER);
        WorkflowStage requestedStage = stageResolution.conflicted() ? WorkflowStage.UNKNOWN : stageResolution.stage();
        boolean invalidDoneRequest = requestedStage == WorkflowStage.DONE
                && !doneGateSatisfied(phase, architecture, verificationEvidence, review, criteria);
        WorkflowStage currentStage = stageResolution.conflicted() || invalidDoneRequest
                ? WorkflowStage.UNKNOWN
                : requestedStage == WorkflowStage.UNKNOWN
                ? derivedStage(phase, review, verificationEvidence) : requestedStage;
        List<WorkflowNode> nodes = new ArrayList<>(List.of(
                node(WorkflowStage.ARCHITECTURE_GATE, architectureGateStatus(architecture.status()), unknownArchitect, null,
                        currentStage == WorkflowStage.ARCHITECTURE_GATE),
                node(WorkflowStage.ARCHITECT, architectureGateStatus(architecture.status()), unknownArchitect, null,
                        currentStage == WorkflowStage.ARCHITECT),
                node(WorkflowStage.ARCHITECTURE_DECISION,
                        architectureDecisionStatus(architecture.status()),
                        unknownArchitect, null, currentStage == WorkflowStage.ARCHITECTURE_DECISION),
                node(WorkflowStage.PLANNER, phase.artifactStatus() == ParseStatus.PARSED
                        ? LifecycleStatus.PASSED : LifecycleStatus.PENDING, unknownPlanner, null,
                        currentStage == WorkflowStage.PLANNER),
                node(WorkflowStage.PHASE_SPECIFICATION,
                        phase.artifactStatus() == ParseStatus.PARSED ? LifecycleStatus.PASSED : LifecycleStatus.INCOMPLETE,
                        unknownPlanner, null, currentStage == WorkflowStage.PHASE_SPECIFICATION),
                node(WorkflowStage.IMPLEMENTATION, phase.lifecycleStatus(), routing.executor(), routing,
                        currentStage == WorkflowStage.IMPLEMENTATION),
                node(WorkflowStage.VERIFICATION, verificationStatus(phase, verificationEvidence), routing.executor(), routing,
                        currentStage == WorkflowStage.VERIFICATION),
                node(WorkflowStage.REVIEW, reviewLifecycleStatus(review),
                        review.executor(), null, currentStage == WorkflowStage.REVIEW),
                node(WorkflowStage.REWORK, currentStage == WorkflowStage.REWORK ? LifecycleStatus.REWORK : LifecycleStatus.PENDING,
                        routing.executor(), routing, currentStage == WorkflowStage.REWORK),
                node(WorkflowStage.RE_REVIEW, currentStage == WorkflowStage.RE_REVIEW ? LifecycleStatus.RUNNING : LifecycleStatus.PENDING,
                        review.executor(), null, currentStage == WorkflowStage.RE_REVIEW),
                node(WorkflowStage.DONE, currentStage == WorkflowStage.DONE ? LifecycleStatus.DONE : LifecycleStatus.PENDING,
                        review.executor(), null, currentStage == WorkflowStage.DONE)));
        if (currentStage == WorkflowStage.UNKNOWN)
            nodes.add(node(WorkflowStage.UNKNOWN, LifecycleStatus.UNKNOWN, ExecutorRecord.unknown(AgentRole.MAIN), null, true));
        return List.copyOf(nodes);
    }

    private static WorkflowStage derivedStage(PhaseRecord phase, ReviewRecord review,
                                              LifecycleStatus verificationEvidence) {
        if (phase.artifactStatus() != ParseStatus.PARSED) return WorkflowStage.UNKNOWN;
        if (phase.lifecycleStatus() == LifecycleStatus.REWORK) return WorkflowStage.REWORK;
        if (phase.lifecycleStatus() != LifecycleStatus.PASSED && phase.lifecycleStatus() != LifecycleStatus.DONE)
            return WorkflowStage.IMPLEMENTATION;
        if (verificationEvidence != LifecycleStatus.PASSED && verificationEvidence != LifecycleStatus.DONE)
            return WorkflowStage.VERIFICATION;
        if (review.status() == ReviewStatus.COMPLETED) return WorkflowStage.UNKNOWN;
        return WorkflowStage.REVIEW;
    }

    private static boolean doneGateSatisfied(PhaseRecord phase, ArchitectureDecisionRecord architecture,
                                             LifecycleStatus verificationEvidence, ReviewRecord review,
                                             List<AcceptanceCriterion> criteria) {
        if (!architectureGateSatisfied(phase, architecture)) return false;
        return (phase.lifecycleStatus() == LifecycleStatus.PASSED || phase.lifecycleStatus() == LifecycleStatus.DONE)
                && (verificationEvidence == LifecycleStatus.PASSED || verificationEvidence == LifecycleStatus.DONE)
                && review.status() == ReviewStatus.COMPLETED && review.findingsComplete()
                && !review.hasUnresolvedBlockingFindings() && !criteria.isEmpty()
                && criteria.stream().allMatch(item -> item.verificationStatus() == AcceptanceVerificationStatus.PASS);
    }

    private static boolean architectureGateSatisfied(PhaseRecord phase, ArchitectureDecisionRecord architecture) {
        if (phase.executionPath() == ExecutionPath.UNKNOWN) return false;
        if (architecture.status() == ArchitectureStatus.REJECTED) return false;
        if (phase.executionPath() != ExecutionPath.ARCHITECTURE) return true;
        return architecture.status() == ArchitectureStatus.ACCEPTED
                || architecture.status() == ArchitectureStatus.CONDITIONALLY_ACCEPTED;
    }

    private static boolean hasUnresolvedBlockingFindings(List<ReviewFinding> findings) {
        return findings.stream().anyMatch(finding ->
                (finding.severity() == FindingSeverity.P0 || finding.severity() == FindingSeverity.P1)
                        && (finding.status() == FindingStatus.OPEN || finding.status() == FindingStatus.UNKNOWN));
    }

    private static LifecycleStatus architectureGateStatus(ArchitectureStatus status) {
        return switch (status) {
            case ACCEPTED, CONDITIONALLY_ACCEPTED -> LifecycleStatus.PASSED;
            case REJECTED -> LifecycleStatus.FAILED;
            case NOT_REQUIRED -> LifecycleStatus.SKIPPED;
            default -> LifecycleStatus.PENDING;
        };
    }

    private static LifecycleStatus architectureDecisionStatus(ArchitectureStatus status) {
        return switch (status) {
            case ACCEPTED, CONDITIONALLY_ACCEPTED -> LifecycleStatus.PASSED;
            case REJECTED -> LifecycleStatus.FAILED;
            default -> LifecycleStatus.PENDING;
        };
    }

    private static LifecycleStatus verificationStatus(PhaseRecord phase, LifecycleStatus verificationEvidence) {
        if (phase.lifecycleStatus() != LifecycleStatus.PASSED && phase.lifecycleStatus() != LifecycleStatus.DONE)
            return LifecycleStatus.BLOCKED;
        return verificationEvidence;
    }

    private static LifecycleStatus reviewLifecycleStatus(ReviewRecord review) {
        if (review.status() == ReviewStatus.COMPLETED && review.findingsComplete()
                && !review.hasUnresolvedBlockingFindings()) return LifecycleStatus.PASSED;
        return switch (review.status()) {
            case COMPLETED -> review.hasUnresolvedBlockingFindings() ? LifecycleStatus.BLOCKED : LifecycleStatus.PENDING;
            case FAILED, BLOCKED -> LifecycleStatus.FAILED;
            case NOT_REQUIRED -> LifecycleStatus.SKIPPED;
            default -> LifecycleStatus.PENDING;
        };
    }

    private static WorkflowNode node(WorkflowStage stage, LifecycleStatus status, ExecutorRecord executor,
                                     RoutingRecord routing, boolean current) {
        return new WorkflowNode(stage, stage.name().replace('_', ' '), status, executor, routing,
                List.of(), null, null, current, "");
    }
    private static ParsedArtifact select(ProjectArtifactAdapter.ProjectProjection project, ArtifactType type,
                                         String phaseId, String field, List<EvidenceRecord> evidence) {
        return select(project, type, phaseId, field, evidence, "");
    }

    private static ParsedArtifact select(ProjectArtifactAdapter.ProjectProjection project, ArtifactType type,
                                         String phaseId, String field, List<EvidenceRecord> evidence,
                                         String relatedReference) {
        List<ParsedArtifact> matches = project.artifacts().stream()
                .filter(item -> item.reference().artifactType() == type).toList();
        for (ParsedArtifact match : matches) evidence.add(fieldEvidence(match, phaseId, field));
        List<ParsedArtifact> current = matches.stream()
                .filter(item -> item.reference().provenance() == EvidenceProvenance.CURRENT)
                .filter(item -> phaseMatches(item, type, phaseId, relatedReference)).toList();
        if (current.isEmpty()) return null;
        int bestRank = current.stream().mapToInt(item -> provenanceRank(item.reference().provenance())).max().orElse(0);
        List<ParsedArtifact> best = current.stream()
                .filter(item -> provenanceRank(item.reference().provenance()) == bestRank).toList();
        if (best.size() > 1 && best.stream().map(item -> item.raw().text()).distinct().count() > 1) return null;
        return best.stream().max(Comparator.comparing(item -> item.raw().observedAt())).orElse(null);
    }

    private static List<ParsedArtifact> selectMany(ProjectArtifactAdapter.ProjectProjection project, String phaseId,
                                                   Set<ArtifactType> types, List<EvidenceRecord> evidence,
                                                   String fieldPrefix) {
        List<ParsedArtifact> matches = project.artifacts().stream()
                .filter(item -> types.contains(item.reference().artifactType())).toList();
        for (ParsedArtifact match : matches)
            evidence.add(fieldEvidence(match, phaseId,
                    fieldPrefix + "-" + match.reference().artifactType().name().toLowerCase(Locale.ROOT)));
        return matches.stream()
                .filter(item -> item.reference().provenance() == EvidenceProvenance.CURRENT)
                .filter(item -> phaseMatches(item, item.reference().artifactType(), phaseId, ""))
                .toList();
    }

    private static boolean phaseMatches(ParsedArtifact artifact, ArtifactType type, String phaseId,
                                        String relatedReference) {
        if (type == ArtifactType.ADR && relatedReference != null && !relatedReference.isBlank()
                && !"Unknown".equalsIgnoreCase(relatedReference)) {
            return adrMatches(artifact.reference().logicalName(), relatedReference)
                    || adrMatches(artifact.markdown() == null ? "" : artifact.markdown().title(), relatedReference);
        }
        if (type == ArtifactType.ADR) return false;
        String expected = canonicalPhaseId(phaseId);
        if (expected.isBlank()) return false;
        List<String> candidates = new ArrayList<>();
        candidates.add(artifact.reference().logicalName());
        if (artifact.markdown() != null) {
            candidates.add(artifact.markdown().title());
            candidates.addAll(artifact.markdown().metadata().values());
        }
        return candidates.stream().map(value -> extractPhaseId(value, ""))
                .map(PhaseAdapter::canonicalPhaseId).anyMatch(expected::equals);
    }

    private static boolean adrMatches(String candidate, String expected) {
        String actualId = extractAdrId(candidate);
        String expectedId = extractAdrId(expected);
        return !"Unknown".equals(actualId) && actualId.equals(expectedId);
    }

    private static String canonicalPhaseId(String value) {
        if (value == null) return "";
        String normalized = value.toUpperCase(Locale.ROOT).replaceAll("\\s+", "").trim();
        if (normalized.startsWith("PHASE") && normalized.length() > 5) normalized = normalized.substring(5);
        if (normalized.startsWith("P") && normalized.length() > 1 && Character.isDigit(normalized.charAt(1)))
            normalized = normalized.substring(1);
        return normalized;
    }

    private static int provenanceRank(EvidenceProvenance provenance) {
        return switch (provenance) {
            case CURRENT -> 5;
            case PENDING -> 4;
            case HISTORICAL -> 3;
            case UNKNOWN -> 2;
            case SUPERSEDED -> 1;
        };
    }

    private static EvidenceRecord fieldEvidence(ParsedArtifact artifact, String phaseId, String field) {
        String subject = evidenceSubject(artifact);
        String evidencePhase = artifactPhaseId(artifact);
        return new EvidenceRecord("evidence:phase-field:" + field + ":" + artifact.reference().id(), "PHASE_FIELD",
                "PHASE_ADAPTER", artifact.raw().sourcePath().toString(), artifact.reference().id(),
                artifact.reference().provenance(), artifact.markdown() == null
                        ? artifact.toml().parseStatus() : artifact.markdown().parseStatus(),
                EvidenceVerificationStatus.NOT_VERIFIED, artifact.raw().observedAt(), null, "",
                "Observed " + field + " artifact", List.of("contentSha256=" + sha256(artifact.raw().text())),
                subject, evidencePhase, field, "PROJECT");
    }

    private static String evidenceSubject(ParsedArtifact artifact) {
        if (artifact.reference().artifactType() == ArtifactType.ADR) {
            String adrId = extractAdrId(artifact.reference().logicalName());
            if ("Unknown".equals(adrId) && artifact.markdown() != null)
                adrId = extractAdrId(artifact.markdown().title());
            return "adr:" + ("Unknown".equals(adrId) ? artifact.reference().id() : adrId);
        }
        String ownPhaseId = artifactPhaseId(artifact);
        return ownPhaseId.isBlank() ? "artifact:" + artifact.reference().id() : "phase:" + ownPhaseId;
    }

    private static String artifactPhaseId(ParsedArtifact artifact) {
        List<String> candidates = new ArrayList<>();
        candidates.add(artifact.reference().logicalName());
        if (artifact.markdown() != null) {
            candidates.add(artifact.markdown().title());
            candidates.addAll(artifact.markdown().metadata().values());
        }
        for (String candidate : candidates) {
            String phase = canonicalPhaseId(extractPhaseId(candidate, ""));
            if (!phase.isBlank()) return phase;
        }
        return "";
    }

    private static void addMissingEvidenceIfAbsent(List<EvidenceRecord> evidence, ParsedArtifact artifact,
                                                   String phaseId, String field) {
        if (artifact != null) return;
        evidence.add(new EvidenceRecord("evidence:phase-field:" + field + ":missing", "PHASE_FIELD",
                "PHASE_ADAPTER", "registered artifact", field, EvidenceProvenance.PENDING, ParseStatus.MISSING,
                EvidenceVerificationStatus.NOT_VERIFIED, null, null, "", "Missing " + field + " artifact", List.of(),
                "phase:" + phaseId, phaseId, field, "PROJECT"));
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            return "UNAVAILABLE";
        }
    }
    private static List<String> section(ParsedMarkdown markdown, String wanted) {
        String normalized = wanted.toLowerCase(Locale.ROOT);
        for (Map.Entry<String, List<String>> entry : markdown.sections().entrySet())
            if (entry.getKey().contains(normalized)) return entry.getValue();
        return List.of();
    }
    private static String field(ParsedMarkdown markdown, String... names) {
        for (String name : names) {
            String direct = markdown.metadata().get(name.toLowerCase(Locale.ROOT));
            if (direct != null) return direct;
            List<String> values = section(markdown, name);
            if (!values.isEmpty()) return join(values);
        }
        return "Unknown";
    }
    private static String join(List<String> values) { return values.isEmpty() ? "Unknown" : String.join(" ", values); }
    private static String extractPhaseId(String title, String fallback) {
        Matcher matcher = PHASE_ID.matcher(title); return matcher.find() ? matcher.group(1).toUpperCase(Locale.ROOT) : fallback;
    }
    private static String extractAdrId(String title) {
        Matcher matcher = Pattern.compile("(?i)ADR[- ]?\\d+").matcher(title); return matcher.find() ? matcher.group().replace(' ', '-').toUpperCase(Locale.ROOT) : "Unknown";
    }
    private static LifecycleStatus statusFrom(ParsedMarkdown markdown, LifecycleStatus fallback, String... names) {
        String status = field(markdown, names).toUpperCase(Locale.ROOT).replace(' ', '_');
        try { return LifecycleStatus.valueOf(status); } catch (IllegalArgumentException ex) { return fallback; }
    }

    private static LifecycleStatus verificationEvidenceStatus(ParsedArtifact implementation,
                                                               List<ParsedArtifact> verificationArtifacts,
                                                               List<AcceptanceCriterion> criteria) {
        List<LifecycleStatus> statuses = new ArrayList<>();
        for (ParsedArtifact artifact : verificationArtifacts)
            statuses.add(verificationStatusFrom(artifact.markdown(), true));
        if (implementation != null && implementation.markdown() != null)
            statuses.add(verificationStatusFrom(implementation.markdown(), false));
        if (criteria.stream().anyMatch(item -> item.verificationStatus() == AcceptanceVerificationStatus.FAIL))
            return LifecycleStatus.FAILED;
        if (criteria.stream().anyMatch(item -> item.verificationStatus() == AcceptanceVerificationStatus.BLOCKED))
            return LifecycleStatus.BLOCKED;
        if (statuses.stream().anyMatch(item -> item == LifecycleStatus.FAILED)) return LifecycleStatus.FAILED;
        if (statuses.stream().anyMatch(item -> item == LifecycleStatus.BLOCKED)) return LifecycleStatus.BLOCKED;
        if (!criteria.isEmpty() && criteria.stream()
                .anyMatch(item -> item.verificationStatus() != AcceptanceVerificationStatus.PASS))
            return LifecycleStatus.UNKNOWN;
        if (!criteria.isEmpty()) return LifecycleStatus.PASSED;
        if (!statuses.isEmpty() && statuses.stream().anyMatch(item -> item == LifecycleStatus.PASSED))
            return LifecycleStatus.PASSED;
        return LifecycleStatus.UNKNOWN;
    }

    private static LifecycleStatus verificationStatusFrom(ParsedMarkdown markdown, boolean allowGenericStatus) {
        if (markdown == null) return LifecycleStatus.UNKNOWN;
        String raw = allowGenericStatus
                ? field(markdown, "verification status", "verification", "test status", "build status", "result", "status")
                : field(markdown, "verification status", "verification", "test status", "build status", "result");
        String normalized = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT)
                .replace('-', ' ').replaceAll("\\s+", " ");
        return switch (normalized) {
            case "BLOCKED", "BLOCKED BY EVIDENCE" -> LifecycleStatus.BLOCKED;
            case "FAIL", "FAILED", "ERROR" -> LifecycleStatus.FAILED;
            case "PASS", "PASSED", "SUCCESS", "GREEN", "OK" -> LifecycleStatus.PASSED;
            default -> LifecycleStatus.UNKNOWN;
        };
    }

    private static List<ReviewFinding> reviewFindings(ParsedArtifact artifact) {
        List<ReviewFinding> findings = new ArrayList<>();
        for (ParsedMarkdown.MarkdownTable table : artifact.markdown().tables()) {
            int severity = header(table, "severity", "嚴重度");
            if (severity < 0) continue;
            int title = header(table, "title", "finding", "問題");
            int description = header(table, "description", "impact", "說明");
            int file = header(table, "file", "path", "檔案");
            int symbol = header(table, "symbol", "符號");
            int status = header(table, "status", "狀態");
            for (int row = 0; row < table.rows().size(); row++) {
                List<String> cells = table.rows().get(row);
                FindingSeverity findingSeverity = parseSeverity(cell(cells, severity));
                if (findingSeverity == null) continue;
                String findingTitle = cell(cells, title);
                if (findingTitle.isBlank()) findingTitle = "Review finding";
                String findingDescription = cell(cells, description);
                FindingStatus findingStatus = parseFindingStatus(cell(cells, status));
                findings.add(new ReviewFinding("finding:" + artifact.reference().id() + ":" + row,
                        findingSeverity, findingTitle, findingDescription, cell(cells, file), cell(cells, symbol),
                        findingStatus, List.of("evidence:" + artifact.reference().id())));
            }
        }
        return List.copyOf(findings);
    }

    private static int header(ParsedMarkdown.MarkdownTable table, String... names) {
        for (int i = 0; i < table.headers().size(); i++) {
            String header = table.headers().get(i).toLowerCase(Locale.ROOT);
            for (String name : names) if (header.contains(name.toLowerCase(Locale.ROOT))) return i;
        }
        return -1;
    }

    private static String cell(List<String> cells, int index) {
        return index >= 0 && index < cells.size() ? cells.get(index).trim() : "";
    }

    private static StageResolution explicitStage(ParsedArtifact phase, ParsedArtifact implementation,
                                                 ParsedArtifact review, List<ParsedArtifact> verification,
                                                 String phaseId, List<EvidenceRecord> evidence) {
        List<ParsedArtifact> artifacts = new ArrayList<>();
        if (phase != null) artifacts.add(phase);
        if (implementation != null) artifacts.add(implementation);
        artifacts.addAll(verification);
        if (review != null) artifacts.add(review);
        List<WorkflowStage> stages = new ArrayList<>();
        for (ParsedArtifact artifact : artifacts) {
            if (artifact.markdown() == null) continue;
            String value = field(artifact.markdown(), "current stage", "workflow stage",
                    "current workflow stage", "stage", "目前階段", "目前 stage", "current status");
            WorkflowStage stage = parseStage(value);
            if (stage == WorkflowStage.UNKNOWN) continue;
            stages.add(stage);
            evidence.add(new EvidenceRecord("evidence:phase-stage:" + artifact.reference().id(), "PHASE_STAGE",
                    "PHASE_ADAPTER", artifact.raw().sourcePath().toString(), artifact.reference().id(),
                    artifact.reference().provenance(), ParseStatus.PARSED, EvidenceVerificationStatus.NOT_VERIFIED,
                    artifact.raw().observedAt(), null, "", "Observed current stage: " + stage, List.of(),
                    "phase:" + phaseId, phaseId, "current-stage", "PROJECT"));
        }
        List<WorkflowStage> distinct = stages.stream().distinct().toList();
        return new StageResolution(distinct.size() == 1 ? distinct.get(0) : WorkflowStage.UNKNOWN,
                distinct.size() > 1);
    }

    private static WorkflowStage parseStage(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
        if (normalized.isBlank() || normalized.equals("unknown")) return WorkflowStage.UNKNOWN;
        if (normalized.contains("re review") || normalized.contains("rereview")) return WorkflowStage.RE_REVIEW;
        if (normalized.contains("rework")) return WorkflowStage.REWORK;
        if (normalized.equals("done") || normalized.equals("completed")
                || normalized.contains("phase done") || normalized.contains("workflow done"))
            return WorkflowStage.DONE;
        if (normalized.contains("architecture decision")) return WorkflowStage.ARCHITECTURE_DECISION;
        if (normalized.contains("architecture gate")) return WorkflowStage.ARCHITECTURE_GATE;
        if (normalized.equals("architect") || normalized.contains("architecture")) return WorkflowStage.ARCHITECT;
        if (normalized.contains("phase specification")) return WorkflowStage.PHASE_SPECIFICATION;
        if (normalized.contains("planner") || normalized.contains("planning")) return WorkflowStage.PLANNER;
        if (normalized.contains("verification") || normalized.contains("test")) return WorkflowStage.VERIFICATION;
        if (normalized.contains("review")) return WorkflowStage.REVIEW;
        if (normalized.contains("implementation") || normalized.contains("implementer"))
            return WorkflowStage.IMPLEMENTATION;
        if (normalized.contains("requirement")) return WorkflowStage.REQUIREMENT;
        return WorkflowStage.UNKNOWN;
    }

    private static FindingSeverity parseSeverity(String value) {
        try { return FindingSeverity.valueOf(value.trim().toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException ex) { return null; }
    }

    private static ArchitectureStatus parseArchitectureStatus(String value) {
        String normalized = value == null ? "" : value.toLowerCase(Locale.ROOT)
                .replace('_', ' ').replace('-', ' ').replaceAll("\\s+", " ").trim();
        if (normalized.equals("accepted") || normalized.startsWith("accepted with ")
                || normalized.startsWith("accepted,") || normalized.startsWith("accepted;"))
            return ArchitectureStatus.ACCEPTED;
        if (normalized.equals("已採用") || normalized.startsWith("已採用，")
                || normalized.startsWith("已採用 ")) return ArchitectureStatus.ACCEPTED;
        return switch (normalized) {
            case "conditional", "conditional accepted", "conditionally accepted", "條件接受" ->
                    ArchitectureStatus.CONDITIONALLY_ACCEPTED;
            case "accept", "接受" -> ArchitectureStatus.ACCEPTED;
            case "pending", "等待", "待定" -> ArchitectureStatus.PENDING;
            case "rejected", "reject", "已拒絕", "拒絕", "駁回" -> ArchitectureStatus.REJECTED;
            case "not required", "不需要" -> ArchitectureStatus.NOT_REQUIRED;
            case "superseded", "已取代" -> ArchitectureStatus.SUPERSEDED;
            default -> ArchitectureStatus.UNKNOWN;
        };
    }

    private static FindingStatus parseFindingStatus(String value) {
        if (value.isBlank()) return FindingStatus.UNKNOWN;
        try { return FindingStatus.valueOf(value.trim().toUpperCase(Locale.ROOT).replace(' ', '_')); }
        catch (IllegalArgumentException ex) { return FindingStatus.UNKNOWN; }
    }

    private static boolean explicitZeroFindingEvidence(ParsedMarkdown markdown, List<ReviewFinding> findings) {
        if (!findings.isEmpty()) return false;
        String text = String.join(" ", markdown.metadata().values()) + " "
                + String.join(" ", markdown.sections().values().stream().flatMap(List::stream).toList());
        String normalized = text.toLowerCase(Locale.ROOT);
        if (normalized.contains("no findings") || normalized.contains("zero findings")) return true;
        return hasZeroSeverity(normalized, "p0") && hasZeroSeverity(normalized, "p1")
                && hasZeroSeverity(normalized, "p2") && hasZeroSeverity(normalized, "p3");
    }

    private static boolean hasZeroSeverity(String text, String severity) {
        return Pattern.compile("\\b" + severity + "\\s*[:=]\\s*0\\b").matcher(text).find();
    }
    private static ReviewStatus reviewStatusFrom(ParsedMarkdown markdown) {
        return parseReviewStatus(field(markdown, "status", "review status", "狀態"));
    }

    private static ReviewStatus lastAttemptFrom(ParsedMarkdown markdown, ReviewStatus current) {
        ReviewStatus parsed = parseReviewStatus(field(markdown, "last attempt", "last review attempt",
                "previous review attempt", "上次嘗試"));
        if (parsed != ReviewStatus.UNKNOWN) return parsed;
        return current == ReviewStatus.TIMEOUT || current == ReviewStatus.FAILED || current == ReviewStatus.BLOCKED
                ? current : ReviewStatus.UNKNOWN;
    }

    private static ReviewStatus parseReviewStatus(String value) {
        String status = value == null ? "" : value.toUpperCase(Locale.ROOT)
                .replace('-', '_').replace(' ', '_');
        try { return ReviewStatus.valueOf(status); } catch (IllegalArgumentException ex) { return ReviewStatus.UNKNOWN; }
    }

    private record StageResolution(WorkflowStage stage, boolean conflicted) { }

    public record PhaseProjection(PhaseRecord phase, ArchitectureDecisionRecord architecture,
                                  List<AcceptanceCriterion> criteria, ReviewRecord review,
                                  List<WorkflowNode> workflow, List<RoutingRecord> routing,
                                  List<EvidenceRecord> evidence) {
        public PhaseProjection {
            criteria = List.copyOf(criteria); workflow = List.copyOf(workflow); routing = List.copyOf(routing);
            evidence = List.copyOf(evidence);
        }
    }
}
