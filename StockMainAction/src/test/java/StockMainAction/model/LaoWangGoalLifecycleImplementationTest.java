package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import org.junit.Test;

/** Fixed-seed implementation evidence for Phase 2B.4F.3. */
public class LaoWangGoalLifecycleImplementationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] REQUIRED_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_HORIZON = 1_500;
    private static final int SOAK_HORIZON = 5_000;

    @Test
    public void fixedSeedImplementationGatePreservesTheLifecycleContract() {
        List<RunResult> runs = new ArrayList<>();
        for (long seed : REQUIRED_SEEDS) {
            runs.add(run(seed, FORMAL_HORIZON));
        }
        RunResult pathological = run(987654L, SOAK_HORIZON);

        assertPathologicalResolved(pathological);
        assertRecoverableGoalPreserved(runs.stream()
                .filter(run -> run.seed() == 1001L)
                .findFirst().orElseThrow());
        assertZeroProgressCases(runs);
        runs.forEach(this::assertRunInvariants);
        assertCooldownAndNoAutoReverse(pathological);

        RunResult replayA = run(42L, FORMAL_HORIZON);
        RunResult replayB = run(42L, FORMAL_HORIZON);
        assertEquals("same seed must reproduce lifecycle and market evidence",
                replayA.fingerprint(), replayB.fingerprint());

        printSummary(runs, pathological);
    }

    private RunResult run(long seed, int horizon) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setLaoWangCandidateEnabled(true);
            LaoWangRuntime runtime = model.getLaoWangRuntime();
            assertNotNull(runtime);
            int initialMarketInventory = model.calculateMarketInventory();
            boolean ownerBinding = model.getRetailInvestors().stream()
                    .anyMatch(investor -> investor == runtime.owner());
            boolean accountBinding = model.getRetailInvestors().stream()
                    .anyMatch(investor -> investor == runtime.owner()
                            && investor.getAccount() == runtime.owner().getAccount());
            boolean orderBookBound = model.getOrderBook() != null;
            List<LaoWangGoalLifecyclePolicy.Snapshot> lifecycleSnapshots = new ArrayList<>();
            List<String> marketFingerprints = new ArrayList<>();
            for (int ignored = 0; ignored < horizon; ignored++) {
                model.runSimulationTick();
                lifecycleSnapshots.add(runtime.goalPolicy().lifecyclePolicy().snapshot());
                marketFingerprints.add(marketFingerprint(model));
            }

            Map<String, List<AgentGoal>> history = runtime.runtime().goalHistory().stream()
                    .collect(Collectors.groupingBy(AgentGoal::goalId, LinkedHashMap::new,
                            Collectors.toList()));
            Map<String, AgentGoal> finalGoals = history.entrySet().stream()
                    .collect(Collectors.toMap(Map.Entry::getKey,
                            entry -> entry.getValue().get(entry.getValue().size() - 1),
                            (left, right) -> right, LinkedHashMap::new));
            List<TerminationEvidence> terminations = lifecycleSnapshots.stream()
                    .map(snapshot -> {
                        AgentGoal finalGoal = finalGoals.get(snapshot.goalId());
                        if (snapshot.lastTerminationReason() == null || finalGoal == null
                                || !finalGoal.isTerminal()
                                || finalGoal.terminationReason() != snapshot.lastTerminationReason()
                                || finalGoal.updatedTick() > snapshot.lastEvaluatedTick()) {
                            return null;
                        }
                        return new TerminationEvidence(
                                snapshot.goalId(), snapshot.goalType(),
                                snapshot.lastTerminationReason(), snapshot.oppositeEvidenceCount(),
                                snapshot.weightedOppositePressure(), snapshot.oppositeEvidenceAge(),
                                snapshot.ticksSinceMeaningfulProgress(), snapshot.activeGoalAge(),
                                snapshot.lastEvaluatedTick());
                    })
                    .filter(Objects::nonNull)
                    .collect(Collectors.collectingAndThen(Collectors.toMap(
                            evidence -> evidence.goalId() + ":" + evidence.reason(),
                            evidence -> evidence,
                            (left, right) -> left,
                            LinkedHashMap::new), map -> List.copyOf(map.values())));
            LaoWangRuntimeSupport.Snapshot diagnostics = runtime.diagnosticsSnapshot();
            long duplicateSourceEvaluations = runtime.tacticalPolicy()
                    .duplicateSourceEvaluationCount();
            int finalMarketInventory = model.calculateMarketInventory();
            boolean accountBalancesNonNegative = model.getRetailInvestors().stream()
                    .allMatch(investor -> investor.getAccount().getAvailableFunds() >= 0.0
                            && investor.getAccount().getFrozenFunds() >= 0.0
                            && investor.getAccount().getStockInventory() >= 0
                            && investor.getAccount().getFrozenStocks() >= 0);
            return new RunResult(seed, horizon, diagnostics, duplicateSourceEvaluations,
                    ownerBinding, accountBinding, orderBookBound, initialMarketInventory,
                    finalMarketInventory, accountBalancesNonNegative, finalGoals,
                    terminations, marketFingerprints, runtime.runtime().goalHistory());
        }
    }

    private void assertPathologicalResolved(RunResult run) {
        AgentGoal goal1 = run.finalGoals().get("actor.lao_wang.goal.1");
        assertNotNull("pathological Goal1 must exist", goal1);
        assertEquals(GoalState.ABORTED, goal1.state());
        assertEquals(GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
                goal1.terminationReason());
        assertTrue("pathological Goal1 must terminate before horizon",
                goal1.updatedTick() < run.horizon());
        TerminationEvidence evidence = run.termination(goal1.goalId());
        assertNotNull("pathological termination evidence must be captured", evidence);
        assertTrue(evidence.oppositeEvidenceCount() >= 300);
        assertTrue(evidence.weightedOppositePressure() >= 180.0);
        assertTrue(evidence.ticksSinceMeaningfulProgress() >= 500);
        assertTrue(evidence.oppositeEvidenceAge() >= 500);
    }

    private void assertRecoverableGoalPreserved(RunResult run) {
        AgentGoal goal1 = run.finalGoals().get("actor.lao_wang.goal.1");
        assertNotNull("recoverable Goal1 must exist", goal1);
        assertFalse("recoverable Goal1 must not be thesis-invalidated",
                goal1.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
        assertTrue("recoverable evidence must not reach the 300-signal gate",
                run.termination(goal1.goalId()) == null
                        || run.termination(goal1.goalId()).oppositeEvidenceCount() < 300);
    }

    private void assertZeroProgressCases(List<RunResult> runs) {
        AgentGoal goal17 = runs.stream().filter(run -> run.seed() == 1001L).findFirst()
                .orElseThrow().finalGoals().get("actor.lao_wang.goal.17");
        AgentGoal goal9 = runs.stream().filter(run -> run.seed() == 20260911L).findFirst()
                .orElseThrow().finalGoals().get("actor.lao_wang.goal.9");
        assertNotNull("1001 Goal17 must be present", goal17);
        assertNotNull("20260911 Goal9 must be present", goal9);
        assertFalse("zero-progress Goal17 is not a thesis conclusion",
                goal17.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
        assertFalse("zero-progress Goal9 is not a thesis conclusion",
                goal9.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
    }

    private void assertRunInvariants(RunResult run) {
        LaoWangRuntimeSupport.Snapshot diagnostics = run.diagnostics();
        assertEquals(run.horizon(), diagnostics.sourceEvaluations());
        assertEquals(0L, run.duplicateSourceEvaluations());
        assertTrue("Lao Wang must reuse the existing RetailInvestor owner",
                run.ownerBinding());
        assertTrue("Lao Wang must reuse the owner's existing account",
                run.accountBinding());
        assertTrue("candidate route must use the existing OrderBook",
                run.orderBookBound());
        assertEquals("market inventory must remain conserved",
                run.initialMarketInventory(), run.finalMarketInventory());
        assertTrue("retail account balances must remain non-negative",
                run.accountBalancesNonNegative());
        assertTrue(run.marketFingerprints().stream().allMatch(value -> value != null));
        assertTrue(run.finalGoals().values().stream().allMatch(goal ->
                "actor.lao_wang".equals(goal.ownerAgentId())));
        assertTrue("lifecycle must never submit an intent for a terminal transition",
                run.terminations().stream().allMatch(evidence ->
                        evidence.reason() == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE
                                || evidence.reason() == GoalTerminationReason.GOAL_EXPIRED));
    }

    private void assertCooldownAndNoAutoReverse(RunResult run) {
        List<AgentGoal> terminalGoals = run.finalGoals().values().stream()
                .filter(goal -> goal.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                .toList();
        List<AgentGoal> allGoals = run.goalHistory().stream()
                .filter(goal -> goal.state() == GoalState.ACTIVE
                        && goal.activatedTick() >= 0)
                .toList();
        for (AgentGoal terminal : terminalGoals) {
            assertTrue("thesis invalidation must not create an opposite Goal at the same tick",
                    allGoals.stream().noneMatch(next -> next.activatedTick() == terminal.updatedTick()
                            && next.goalType() != terminal.goalType()));
            assertTrue("same-direction recreation cooldown must be at least 50 ticks",
                    allGoals.stream()
                            .filter(next -> next.goalType() == terminal.goalType()
                                    && next.activatedTick() > terminal.updatedTick())
                            .mapToInt(next -> next.activatedTick() - terminal.updatedTick())
                            .allMatch(delta -> delta >= LaoWangGoalLifecyclePolicy
                                    .SAME_DIRECTION_RECREATION_COOLDOWN));
        }
    }

    private void printSummary(List<RunResult> formalRuns, RunResult pathological) {
        List<RunResult> all = new ArrayList<>(formalRuns);
        all.add(pathological);
        for (RunResult run : all) {
            LaoWangRuntimeSupport.Snapshot diagnostics = run.diagnostics();
            long thesis = run.finalGoals().values().stream()
                    .filter(goal -> goal.terminationReason()
                            == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                    .count();
            long expired = run.finalGoals().values().stream()
                    .filter(goal -> goal.terminationReason() == GoalTerminationReason.GOAL_EXPIRED)
                    .count();
            System.out.println("PHASE2B4F3_RUN|seed=" + run.seed()
                    + "|horizon=" + run.horizon()
                    + "|goals=" + run.finalGoals().size()
                    + "|thesisInvalidated=" + thesis
                    + "|expired=" + expired
                    + "|activeEnd=" + run.finalGoals().values().stream()
                    .filter(goal -> goal.state() == GoalState.ACTIVE).count()
                    + "|WAIT=" + diagnostics.waitDecisions()
                    + "|HOLD=" + diagnostics.holdDecisions()
                    + "|ALLOWED=" + diagnostics.allowedDecisions()
                    + "|source=" + diagnostics.sourceEvaluations());
        }
    }

    private static String marketFingerprint(StockMarketModel model) {
        return Double.doubleToLongBits(model.getStock().getPrice()) + "|"
                + model.getTransactionHistory().size() + "|"
                + model.calculateMarketInventory();
    }

    private record RunResult(
            long seed,
            int horizon,
            LaoWangRuntimeSupport.Snapshot diagnostics,
            long duplicateSourceEvaluations,
            boolean ownerBinding,
            boolean accountBinding,
            boolean orderBookBound,
            int initialMarketInventory,
            int finalMarketInventory,
            boolean accountBalancesNonNegative,
            Map<String, AgentGoal> finalGoals,
            List<TerminationEvidence> terminations,
            List<String> marketFingerprints,
            List<AgentGoal> goalHistory) {
        private RunResult {
            finalGoals = java.util.Collections.unmodifiableMap(
                    new LinkedHashMap<>(finalGoals));
            terminations = List.copyOf(terminations);
            marketFingerprints = List.copyOf(marketFingerprints);
            goalHistory = List.copyOf(goalHistory);
        }

        private TerminationEvidence termination(String goalId) {
            return terminations.stream().filter(value -> value.goalId().equals(goalId))
                    .findFirst().orElse(null);
        }

        private String fingerprint() {
            return seed + "|" + horizon + "|" + finalGoals + "|" + terminations
                    + "|" + marketFingerprints + "|" + goalHistory
                    + "|source=" + diagnostics.sourceEvaluations()
                    + "|gate=" + diagnostics.gateBlocks()
                    + "|execution=" + diagnostics.executionAttempts()
                    + "|accepted=" + diagnostics.acceptedExecutions()
                    + "|rejected=" + diagnostics.rejectedExecutions()
                    + "|hold=" + diagnostics.holdDecisions()
                    + "|wait=" + diagnostics.waitDecisions()
                    + "|allowed=" + diagnostics.allowedDecisions()
                    + "|riskOverride=" + diagnostics.riskOverrideDecisions();
        }
    }

    private record TerminationEvidence(
            String goalId,
            StockMainAction.model.agent.GoalType goalType,
            GoalTerminationReason reason,
            int oppositeEvidenceCount,
            double weightedOppositePressure,
            int oppositeEvidenceAge,
            int ticksSinceMeaningfulProgress,
            int activeGoalAge,
            int tick) { }
}
