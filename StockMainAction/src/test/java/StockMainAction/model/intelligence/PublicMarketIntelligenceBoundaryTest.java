package StockMainAction.model.intelligence;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

/** Static guard that the detached intelligence domain does not import private truth. */
public class PublicMarketIntelligenceBoundaryTest {
    private static final List<String> FORBIDDEN = List.of(
            "ActorBeliefState", "BeliefView", "AgentGoal", "GoalDecision", "GoalThesis",
            "RiskAssessment", "TacticalAssessment", "ExecutionProposal", "OrderIntent",
            "UserAccount", "AccountLedger", "TransactionAttributionIndex");

    @Test
    public void detachedProjectionTypesDoNotCarryLiveCoreOrPrivateCognition() {
        for (Class<?> type : List.of(
                PublicMarketFactFrame.class,
                MarketSignal.class,
                PublicMarketIntelligenceView.class,
                PublicMarketSignalEngine.class,
                BoundedMarketSignalState.class)) {
            for (Field field : type.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) continue;
                String fieldType = field.getGenericType().getTypeName();
                for (String forbidden : FORBIDDEN) {
                    assertFalse(type.getName() + "." + field.getName(),
                            fieldType.contains(forbidden));
                }
            }
        }
    }

    @Test
    public void detachedDomainSourceDoesNotReferenceForbiddenTruthTypes() throws Exception {
        Path sourceRoot = Path.of("src", "main", "java", "StockMainAction", "model", "intelligence");
        assertTrue("intelligence source directory missing", Files.isDirectory(sourceRoot));
        try (var paths = Files.walk(sourceRoot)) {
            paths.filter(path -> path.toString().endsWith(".java")).forEach(path -> {
                try {
                    String source = Files.readString(path);
                    for (String forbidden : FORBIDDEN) {
                        assertFalse(path + " imports/exposes " + forbidden,
                                source.contains(forbidden));
                    }
                } catch (Exception exception) {
                    throw new AssertionError(exception);
                }
            });
        }
    }
}

