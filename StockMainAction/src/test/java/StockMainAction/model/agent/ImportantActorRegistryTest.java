package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.StockMarketModel;

import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

public class ImportantActorRegistryTest {
    private static final ImportantActorRegistry LEGACY_MODEL_REGISTRY = createLegacyModelRegistry();

    @Test
    public void defaultsContainSixUniquePublicIdentitiesAndBindings() {
        ImportantActorRegistry registry = LEGACY_MODEL_REGISTRY;

        assertEquals(6, registry.descriptors().size());
        assertEquals(6, registry.descriptors().stream()
                .map(descriptor -> descriptor.identity().agentId())
                .collect(Collectors.toSet()).size());
        assertEquals(6, registry.descriptors().stream()
                .map(descriptor -> descriptor.identity().displayName())
                .collect(Collectors.toSet()).size());
        assertEquals(6, registry.descriptors().stream()
                .map(ImportantActorRegistry.Descriptor::binding)
                .collect(Collectors.toSet()).size());

        assertEquals("FOREIGN_1",
                registry.findByAgentId("actor.black_shark_capital").orElseThrow()
                        .binding().legacyTraderId());
        assertEquals("RetailInvestor4",
                registry.findByAgentId("actor.kevin").orElseThrow()
                        .identity().legacyTraderId());
        assertTrue(registry.findByLegacyTraderId("RetailInvestor3").isPresent());
    }

    @Test(expected = IllegalArgumentException.class)
    public void duplicateAgentIdsAreRejected() {
        ImportantActorRegistry.Descriptor first = LEGACY_MODEL_REGISTRY.descriptors().get(0);
        new ImportantActorRegistry(java.util.List.of(first, first, first, first, first, first));
    }

    @Test
    public void identityHasNoRuntimeAccountState() {
        AgentIdentity identity = LEGACY_MODEL_REGISTRY.descriptors().get(0).identity();

        assertNotNull(identity.agentId());
        assertNotNull(identity.publicDescription());
        Set<String> fieldNames = java.util.Arrays.stream(AgentIdentity.class.getDeclaredFields())
                .map(java.lang.reflect.Field::getName)
                .collect(Collectors.toSet());
        assertTrue(fieldNames.contains("agentId"));
        assertTrue(!fieldNames.contains("account"));
        assertTrue(!fieldNames.contains("cash"));
        assertTrue(!fieldNames.contains("shares"));
    }

    private static ImportantActorRegistry createLegacyModelRegistry() {
        try (StockMarketModel model = new StockMarketModel()) {
            return model.getImportantActorRegistry();
        }
    }
}
