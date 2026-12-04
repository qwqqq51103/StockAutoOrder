package StockMainAction.model.intelligence.activity;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

/** Static and detached-shape boundary checks for the L2 activity package. */
public class ParticipantActivityBoundaryTest {
    private static final List<String> FORBIDDEN_TOKENS = List.of(
            "ActorBeliefState", "BeliefView", "AgentGoal", "GoalDecision", "GoalThesis",
            "RiskAssessment", "TacticalAssessment", "ExecutionProposal", "OrderIntent",
            "UserAccount", "AccountLedger", "Trader", "ActorRegistry", "NamedAgentRuntime",
            "TransactionAttributionIndex", "Black Shark", "Kevin", "老王", "永盛", "Alpha Trading",
            "林國雄");

    @Test
    public void activityPackageDoesNotImportPrivateTruthOrNamedActorTypes() throws IOException {
        Path source = Path.of("src", "main", "java", "StockMainAction", "model", "intelligence", "activity");
        try (var files = Files.list(source)) {
            files.filter(path -> path.toString().endsWith(".java")).forEach(this::assertSafeSource);
        }
    }

    @Test
    public void activityModelIsAnonymousByConstruction() {
        assertEquals(ParticipantAttributionLevel.UNKNOWN,
                ParticipantAttributionLevel.valueOf("UNKNOWN"));
        ParticipantActivityView view = new ParticipantActivityView(
                0L, List.of(), List.of(), List.of(), List.of(), 0);
        String text = view.toString();
        for (String token : FORBIDDEN_TOKENS) assertFalse(text.contains(token));
    }

    private void assertSafeSource(Path path) {
        try {
            String source = Files.readString(path);
            for (String token : FORBIDDEN_TOKENS) {
                assertFalse(path.getFileName() + " contains forbidden token " + token,
                        source.contains(token));
            }
        } catch (IOException exception) {
            throw new AssertionError(exception);
        }
    }
}
