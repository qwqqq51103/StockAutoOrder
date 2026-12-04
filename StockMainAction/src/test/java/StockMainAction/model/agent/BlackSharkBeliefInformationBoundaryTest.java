package StockMainAction.model.agent;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

/** Static targeted audit for the Phase2D.2 Belief information boundary. */
public class BlackSharkBeliefInformationBoundaryTest {
    @Test
    public void beliefProductionClassesDoNotImportGoalExecutionOrOtherActorTruth() throws IOException {
        for (String file : List.of(
                "BlackSharkBeliefRuntime.java",
                "BlackSharkBeliefExtractor.java",
                "BlackSharkObservationAdapter.java")) {
            String source = Files.readString(sourcePath(file));
            assertFalse(file + " must not import Goal lifecycle",
                    source.contains("import StockMainAction.model.agent.AgentGoal"));
            assertFalse(file + " must not import OrderIntent",
                    source.contains("import StockMainAction.model.strategy.OrderIntent"));
            assertFalse(file + " must not import OrderBook",
                    source.contains("import StockMainAction.model.core.OrderBook"));
            assertFalse(file + " must not depend on Lao Wang private cognition",
                    source.contains("LaoWangBeliefRuntime") || source.contains("LaoWangBeliefExtractor")
                            || source.contains("LaoWangBeliefGoalInterpreter")
                            || source.contains("LaoWangGoalDecisionCoordinator"));
            assertFalse(file + " must not add a random source",
                    source.contains("new Random") || source.contains("Math.random")
                            || source.contains("ThreadLocalRandom") || source.contains("UUID.randomUUID"));
        }
    }

    private static Path sourcePath(String file) {
        List<Path> candidates = List.of(
                Path.of("src/main/java/StockMainAction/model/agent", file),
                Path.of("StockMainAction/src/main/java/StockMainAction/model/agent", file));
        return candidates.stream().filter(Files::isRegularFile).findFirst().orElseThrow(
                () -> new AssertionError("production source not found for boundary audit: " + file));
    }
}
