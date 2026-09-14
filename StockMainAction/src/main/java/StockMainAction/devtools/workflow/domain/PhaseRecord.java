package StockMainAction.devtools.workflow.domain;

import java.util.List;
import java.util.Objects;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

public record PhaseRecord(String id, String title, String goal, ExecutionPath executionPath,
                          LifecycleStatus lifecycleStatus, ParseStatus artifactStatus,
                          String architectureDecisionRef, List<String> inScope, List<String> outOfScope,
                          List<String> dependencies, List<String> affectedFiles, List<String> affectedModules,
                          List<String> affectedContracts, String implementerBoundary,
                          List<String> acceptanceCriteriaRefs, List<String> testStrategy, List<String> risks,
                          List<String> rollback, List<String> openQuestions, List<String> residualRisks,
                          ReviewStatus reviewStatus, List<String> evidenceRefs) {
    public PhaseRecord {
        id = safe(id); title = safe(title); goal = safe(goal);
        executionPath = Objects.requireNonNull(executionPath, "executionPath");
        lifecycleStatus = Objects.requireNonNull(lifecycleStatus, "lifecycleStatus");
        artifactStatus = Objects.requireNonNull(artifactStatus, "artifactStatus");
        architectureDecisionRef = safe(architectureDecisionRef);
        inScope = copy(inScope); outOfScope = copy(outOfScope); dependencies = copy(dependencies);
        affectedFiles = copy(affectedFiles); affectedModules = copy(affectedModules);
        affectedContracts = copy(affectedContracts); implementerBoundary = safe(implementerBoundary);
        acceptanceCriteriaRefs = copy(acceptanceCriteriaRefs); testStrategy = copy(testStrategy);
        risks = copy(risks); rollback = copy(rollback); openQuestions = copy(openQuestions);
        residualRisks = copy(residualRisks); reviewStatus = Objects.requireNonNull(reviewStatus, "reviewStatus");
        evidenceRefs = copy(evidenceRefs);
    }

    public static PhaseRecord missing(String id, ExecutionPath path, String evidenceRef) {
        return new PhaseRecord(id, "Unknown", "Unknown", path, LifecycleStatus.INCOMPLETE,
                ParseStatus.MISSING, "Unknown", List.of(), List.of(), List.of(), List.of(), List.of(),
                List.of(), "Unknown", List.of(), List.of(), List.of(), List.of(), List.of(), List.of(),
                ReviewStatus.NOT_REVIEWED, List.of(evidenceRef));
    }

    private static String safe(String value) { return value == null || value.isBlank() ? "Unknown" : value; }
    private static List<String> copy(List<String> value) { return List.copyOf(value == null ? List.of() : value); }
}
