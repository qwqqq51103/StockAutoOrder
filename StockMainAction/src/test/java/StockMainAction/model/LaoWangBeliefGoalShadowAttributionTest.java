package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.GoalAttributionReason;
import StockMainAction.model.agent.GoalDecisionAttribution;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalShadowAttributionSnapshot;
import StockMainAction.model.agent.GoalShadowDiagnosticsSnapshot;
import StockMainAction.model.agent.GoalShadowTrace;
import StockMainAction.model.belief.BeliefRuntimeMode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashSet;
import java.util.Set;
import org.junit.Test;

/**
 * Phase2C.5.1 focused checks for typed shadow-decision attribution.
 *
 * <p>The assertions intentionally cover diagnostics contracts only.  They do
 * not promote shadow state into the production Goal or execution path.</p>
 */
public class LaoWangBeliefGoalShadowAttributionTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);

    @Test
    public void everyNoGoalHasOneTypedPrimaryReasonAndBoundedSecondaryReasons() {
        try (StockMarketModel model = new StockMarketModel(42L, CLOCK)) {
            model.setLaoWangBeliefRuntimeMode(BeliefRuntimeMode.GOAL_SHADOW);
            for (int tick = 0; tick < 300; tick++) model.runSimulationTick();

            GoalShadowDiagnosticsSnapshot diagnostics =
                    model.getLaoWangGoalShadowDiagnostics();
            GoalShadowAttributionSnapshot attribution = diagnostics.attribution();
            assertNotNull(attribution);
            assertTrue(diagnostics.trace().size() <= 128);
            assertTrue(attribution.opportunityEpisodes().size() <= 256);
            assertTrue(attribution.goalLifetimes().size() <= 256);
            assertTrue(attribution.noGoalDurations().size() <= 256);
            assertTrue(attribution.candidateNoGoalDurations().size() <= 256);
            assertTrue(attribution.primaryNoGoalReasonCounts().values().stream()
                    .allMatch(value -> value != null && value > 0));
            assertTrue(attribution.secondaryNoGoalReasonCounts().values().stream()
                    .allMatch(value -> value != null && value > 0));
            assertEquals(diagnostics.noGoalDecisions(), attribution.noGoalAllTicks());
            assertEquals(attribution.noGoalAllTicks(),
                    attribution.primaryNoGoalReasonCounts().values().stream()
                            .mapToLong(Long::longValue).sum());

            for (GoalShadowTrace trace : diagnostics.trace()) {
                GoalDecisionAttribution point = trace.attribution();
                assertNotNull(point);
                if (trace.decision().operation() == GoalDecisionOperation.NO_GOAL) {
                    assertFalse("NO_GOAL must have a typed primary reason",
                            point.primaryReason() == GoalAttributionReason.NONE);
                    assertTrue(point.secondaryReasons().size() <= 8);
                    assertFalse(point.secondaryReasons().contains(GoalAttributionReason.NONE));
                    assertEquals(point.secondaryReasons().size(),
                            new HashSet<>(point.secondaryReasons()).size());
                } else {
                    assertEquals(GoalAttributionReason.NONE, point.primaryReason());
                    assertTrue(point.secondaryReasons().isEmpty());
                }
            }

            // These are exact-zero safety gates from the Phase2C.5 contract.
            assertEquals(0L, attribution.saturatedPressureSoleGoalDecision());
            assertEquals(0L, attribution.liquidityUnknownBlockedCreateTicks());
            assertEquals(0L, attribution.liquidityUnknownBlockedInvalidateTicks());
            assertEquals(0L, diagnostics.staleSoleCreate());
            assertEquals(0L, diagnostics.staleSoleInvalidate());
            assertEquals(0L, diagnostics.retiredContribution());
            assertEquals(0L, diagnostics.sameTickOppositeGoal());
            assertEquals(0L, diagnostics.duplicateGoalEvaluationCount());
            assertEquals(0L, model.getLaoWangBeliefDiagnostics().duplicateUpdateCount());

            System.out.println("PHASE2C51_ATTRIBUTION|seed=42|ticks=300"
                    + "|noGoal=" + attribution.noGoalAllTicks()
                    + "|candidateNoGoal=" + attribution.noGoalCandidateTicks()
                    + "|topReason=" + topReason(attribution)
                    + "|uncertainty=" + attribution.uncertaintyTicks()
                    + "|decisionRelevant=" + attribution.decisionRelevantUncertaintyTicks()
                    + "|blocked=" + attribution.uncertaintyBlockedDecisionTicks()
                    + "|trace=" + diagnostics.trace().size());
        }
    }

    private static String topReason(GoalShadowAttributionSnapshot attribution) {
        return attribution.primaryNoGoalReasonCounts().entrySet().stream()
                .max(java.util.Map.Entry.comparingByValue())
                .map(entry -> entry.getKey() + ":" + entry.getValue())
                .orElse("NONE:0");
    }
}
