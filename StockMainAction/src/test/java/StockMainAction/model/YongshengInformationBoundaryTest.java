package StockMainAction.model;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Ensures the institutional observation boundary carries only permitted data. */
public class YongshengInformationBoundaryTest {
    @Test
    public void inputAndExecutionContextDoNotCarryGlobalTruthOrMutableOwners() {
        Set<String> inputComponents = Arrays.stream(
                        InstitutionalRuntimeInput.class.getRecordComponents())
                .map(component -> component.getName())
                .collect(Collectors.toSet());
        Set<String> executionComponents = Arrays.stream(
                        InstitutionalExecutionContext.class.getRecordComponents())
                .map(component -> component.getName())
                .collect(Collectors.toSet());

        assertTrue(inputComponents.containsAll(Set.of(
                "ownerAgentId", "marketSnapshot", "accountSnapshot", "eventEffect",
                "tick", "openOrders", "tickSizeProvider", "priceNormalizer")));
        assertFalse(inputComponents.contains("otherActors"));
        assertFalse(inputComponents.contains("fullPortfolio"));
        assertFalse(inputComponents.contains("random"));
        assertFalse(inputComponents.contains("orderBook"));
        assertFalse(inputComponents.contains("goal"));

        assertTrue(executionComponents.containsAll(Set.of(
                "ownerAgentId", "marketSnapshot", "accountSnapshot", "goal",
                "goalProgress", "eventEffect", "tick", "openOrders")));
        assertFalse(executionComponents.contains("orderBook"));
        assertFalse(executionComponents.contains("random"));
        assertFalse(executionComponents.contains("otherActors"));

        for (Field field : InstitutionalRuntimeInput.class.getDeclaredFields()) {
            assertTrue("input fields must remain private/final",
                    Modifier.isPrivate(field.getModifiers())
                            && Modifier.isFinal(field.getModifiers()));
        }
        for (Field field : InstitutionalExecutionContext.class.getDeclaredFields()) {
            assertTrue("execution fields must remain private/final",
                    Modifier.isPrivate(field.getModifiers())
                            && Modifier.isFinal(field.getModifiers()));
        }

        Clock clock = Clock.fixed(Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
        try (StockMarketModel model = new StockMarketModel(42L, clock)) {
            model.setYongshengRuntimeMode(YongshengRuntimeMode.CANDIDATE);
            model.runSimulationTick();
            assertTrue(model.getYongshengRuntimeDiagnostics().actorAgentId()
                    .equals("actor.yongsheng_investment"));
            assertFalse(model.getNamedActors().stream()
                    .anyMatch(actor -> actor.getAgentId().equals("actor.yongsheng_investment")
                            && actor.getDelegate() == null));
        }
    }
}
