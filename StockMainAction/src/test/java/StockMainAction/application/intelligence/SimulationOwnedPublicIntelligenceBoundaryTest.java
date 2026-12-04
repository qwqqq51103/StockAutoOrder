package StockMainAction.application.intelligence;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.Test;

/** Static ownership guard for the Phase 3B.3.4A.1 migration. */
public class SimulationOwnedPublicIntelligenceBoundaryTest {
    private static final List<String> QUERY_FILES = List.of(
            "src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java",
            "src/main/java/StockMainAction/application/intelligence/PublicMarketIntelligenceRuntime.java",
            "src/main/java/StockMainAction/application/intelligence/ParticipantActivityRuntime.java");
    private static final List<String> FORBIDDEN_QUERY_SYMBOLS = List.of(
            "PublicMarketSignalEngine", "BoundedMarketSignalState",
            "ParticipantActivityEngine", "BoundedParticipantActivityState",
            "PublicMarketFactProvider");

    @Test
    public void queryAndCompatibilityAdaptersContainNoEvaluatorOrProvider() throws Exception {
        for (String file : QUERY_FILES) {
            String source = Files.readString(Path.of(file));
            for (String forbidden : FORBIDDEN_QUERY_SYMBOLS) {
                assertFalse(file + " retains production evaluator symbol " + forbidden,
                        source.contains(forbidden));
            }
        }
    }

    @Test
    public void journalProducerIsAttachedToOneAuthoritativeTickRoute() throws Exception {
        String runtimeSource = Files.readString(Path.of(
                "src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java"));
        String journalSource = Files.readString(Path.of(
                "src/main/java/StockMainAction/application/intelligence/"
                        + "SimulationOwnedPublicIntelligenceJournal.java"));
        assertTrue(runtimeSource.contains("publicIntelligenceJournal.produce(model)"));
        assertTrue(journalSource.contains("l1Engine.evaluate(frame)"));
        assertTrue(journalSource.contains("l2Engine.evaluate(l1View)"));
        assertTrue(journalSource.contains("if (tick == lastProducedSimulationTick) return"));
    }

    @Test
    public void publicFactProviderReadsDetachedTradeFactsInsteadOfRawTransactions() throws Exception {
        String providerSource = Files.readString(Path.of(
                "src/main/java/StockMainAction/application/intelligence/"
                        + "PublicMarketFactProvider.java"));
        assertTrue(providerSource.contains("capturePublicMarketTradeFacts()"));
        assertFalse(providerSource.contains("getTransactionHistory("));
        assertFalse(providerSource.contains("model.core.Transaction"));
    }
}
