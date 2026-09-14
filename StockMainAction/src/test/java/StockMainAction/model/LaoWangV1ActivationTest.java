package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeSupport;
import StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalAction;
import StockMainAction.model.strategy.TacticalAssessment;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Phase 2B.4F.4 formal Lao Wang V1 activation gate.
 *
 * <p>This test is deliberately actor-scoped. It records private validation
 * evidence without changing the production default or exposing that evidence
 * through the public UI.</p>
 */
public class LaoWangV1ActivationTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_HORIZON = 1_500;
    private static final int SOAK_HORIZON = 5_000;
    private static final int STABILITY_HORIZON = 10_000;

    @Test
    public void formalActivationGateAndCandidateStabilityPass() {
        List<RunResult> formalRuns = new ArrayList<>();
        for (long seed : FORMAL_SEEDS) {
            formalRuns.add(run(seed, FORMAL_HORIZON));
        }
        RunResult soak = run(987654L, SOAK_HORIZON);
        RunResult stability = run(987654L, STABILITY_HORIZON);

        formalRuns.forEach(this::assertFormalRun);
        assertFormalDecisionCoverage(formalRuns);
        assertPathologicalReference(soak);
        assertRecoverableReference(formalRuns);
        assertZeroProgressReferences(formalRuns);
        assertStableCandidate(stability);
        assertAllTerminationEvidence(formalRuns, soak, stability);
        assertNoSuspiciousActiveEnd(formalRuns, soak, stability);
        assertNoThrashOrReverse(formalRuns, soak, stability);
        assertContrarianCoverage(formalRuns, soak, stability);

        RunResult replay = run(42L, FORMAL_HORIZON);
        assertEquals("candidate full fingerprint must be deterministic",
                formalRuns.get(0).fingerprint(), replay.fingerprint());
        assertEquals("candidate replay must preserve source count",
                formalRuns.get(0).sourceEvaluations(), replay.sourceEvaluations());

        printSummary("FORMAL", formalRuns);
        printSummary("SOAK", List.of(soak));
        printSummary("STABILITY", List.of(stability));
        System.out.println("LAO_V1_ACTIVATION|decision=ACCEPT_V1"
                + "|formalRuns=" + formalRuns.size()
                + "|stabilityHorizon=" + STABILITY_HORIZON
                + "|suspiciousActiveEnd=" + suspiciousActiveEnd(formalRuns, soak, stability)
                + "|sameDirectionCooldownViolations="
                + cooldownViolations(formalRuns, soak, stability)
                + "|autoReverse=" + autoReverseCount(formalRuns, soak, stability)
                + "|invalidationTickIntents="
                + invalidationTickIntentCount(formalRuns, soak, stability));
    }

    private RunResult run(long seed, int horizon) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            model.setLaoWangCandidateEnabled(true);
            LaoWangRuntime runtime = model.getLaoWangRuntime();
            assertNotNull("candidate Lao Wang runtime must exist", runtime);
            NamedAgentAdapter actor = model.getNamedActor(LaoWangRuntime.ACTOR_ID).orElseThrow();
            assertEquals(LaoWangRuntime.ACTOR_ID, actor.getAgentId());
            assertEquals(LaoWangRuntime.LEGACY_TRADER_ID, actor.getLegacyTraderId());
            assertSame(model.getRetailInvestors().get(2), actor.getDelegate());
            assertSame(model.getRetailInvestors().get(2).getAccount(), actor.getAccount());
            assertSame(model.getRetailInvestors().get(2), runtime.owner());

            int initialInventory = model.calculateMarketInventory();
            Fingerprint fingerprint = new Fingerprint();
            List<DecisionObservation> decisions = new ArrayList<>();
            List<LifecycleSample> lifecycleSamples = new ArrayList<>();
            EnumMap<TacticalAction, Long> actionCounts = new EnumMap<>(TacticalAction.class);
            long waitTicks = 0;
            long waitEpisodes = 0;
            long holdTicks = 0;
            long allowedTicks = 0;
            long blockedTicks = 0;
            long riskOverrideTicks = 0;
            int lastCapturedDecisionTick = -1;
            int previousWaitTick = -2;
            int lastTransactionCount = 0;
            int maxNoProgress = 0;
            int maxOppositeWindow = 0;
            int maxOppositeEvidenceCount = 0;

            for (int ignored = 0; ignored < horizon; ignored++) {
                model.runSimulationTick();
                int tick = model.getTimeStep();
                LaoWangRuntimeSupport.Snapshot diagnostics =
                        runtime.diagnosticsSnapshot();
                LaoWangRuntimeSupport.DecisionTrace trace = diagnostics.lastDecision();
                boolean freshDecision = trace != null
                        && trace.tick() > lastCapturedDecisionTick
                        && trace.tick() <= tick;
                TacticalAssessment tactical = null;
                ExecutionProposal proposal = null;
                if (freshDecision) {
                    assertTrue("decision must be source-evaluated", trace.sourceEvaluated());
                    assertTrue("decision must use the goal-aware path", trace.goalAwarePath());

                    tactical = trace.tacticalAssessment();
                    TacticalAction sourceAction = tactical == null
                            ? TacticalAction.HOLD : tactical.sourceAction();
                    actionCounts.merge(sourceAction, 1L, Long::sum);
                    proposal = trace.proposal();
                    switch (proposal.disposition()) {
                        case WAIT -> {
                            waitTicks++;
                            if (previousWaitTick != trace.tick() - 1) waitEpisodes++;
                            previousWaitTick = trace.tick();
                            assertTrue("WAIT must carry actionable tactical evidence",
                                    tactical != null && tactical.actionable());
                            assertNotNull("WAIT must retain its Goal", trace.goal());
                            assertEquals("WAIT Goal must remain active",
                                    GoalState.ACTIVE, trace.goal().state());
                            assertTrue("WAIT must be directionally opposite to Goal",
                                    isOpposite(trace.goal().goalType(), tactical));
                        }
                        case HOLD -> {
                            holdTicks++;
                            previousWaitTick = -2;
                            assertTrue("HOLD must not contain an intent",
                                    proposal.intents().isEmpty());
                        }
                        case ALLOWED -> {
                            allowedTicks++;
                            previousWaitTick = -2;
                            assertFalse("ALLOWED must contain an intent",
                                    proposal.intents().isEmpty());
                            if (trace.goal() != null && tactical != null
                                    && tactical.actionable()
                                    && trace.goal().state() == GoalState.ACTIVE) {
                                assertTrue("ALLOWED must be compatible with Goal",
                                        isCompatible(trace.goal().goalType(), tactical));
                            }
                        }
                        case BLOCKED_BY_GOAL -> {
                            blockedTicks++;
                            previousWaitTick = -2;
                        }
                        case RISK_OVERRIDE -> {
                            riskOverrideTicks++;
                            previousWaitTick = -2;
                        }
                    }
                    lastCapturedDecisionTick = trace.tick();
                } else {
                    // lastDecision is a cache. A terminal/no-active tick may
                    // legitimately leave it unchanged; do not double-count
                    // the previous decision as a new activation observation.
                    previousWaitTick = -2;
                }

                LaoWangGoalLifecyclePolicy.Snapshot lifecycle =
                        runtime.goalPolicy().lifecyclePolicy().snapshot();
                GoalProgress progress = runtime.runtime().lastProgress().orElse(null);
                lifecycleSamples.add(new LifecycleSample(tick, lifecycle, progress));
                maxNoProgress = Math.max(maxNoProgress,
                        lifecycle.ticksSinceMeaningfulProgress());
                maxOppositeWindow = Math.max(maxOppositeWindow,
                        Math.min(lifecycle.oppositeEvidenceAge(),
                                lifecycle.ticksSinceMeaningfulProgress()));
                maxOppositeEvidenceCount = Math.max(maxOppositeEvidenceCount,
                        lifecycle.oppositeEvidenceCount());

                fingerprint.add("tick", Integer.toString(tick));
                fingerprint.add("decision", freshDecision
                        ? canonicalDecision(trace)
                        : "STALE_OR_NONE:" + (trace == null ? "NONE" : trace.tick()));
                fingerprint.add("lifecycle", canonicalLifecycle(lifecycle));
                fingerprint.add("progress", canonicalProgress(progress));
                fingerprint.add("goals", canonicalGoals(runtime.runtime().goalHistory()));
                fingerprint.add("accounts", canonicalAccounts(model));
                fingerprint.add("orders", canonicalOrders(model));
                fingerprint.add("market", Double.toString(model.getStock().getPrice())
                        + "|" + model.calculateMarketInventory()
                        + "|" + model.getTransactionHistory().size());
                List<Transaction> transactions = model.getTransactionHistory();
                for (int index = lastTransactionCount; index < transactions.size(); index++) {
                    fingerprint.add("transaction", canonicalTransaction(transactions.get(index)));
                }
                lastTransactionCount = transactions.size();

                if (freshDecision) {
                    decisions.add(new DecisionObservation(
                            trace.tick(), trace.goal(), tactical, proposal));
                }
                assertAllAccountsNonNegative(model);
                assertOpenOrdersWellFormed(model);
                assertTrue("price must remain finite and positive",
                        model.getStock().getPrice() > 0.0
                                && Double.isFinite(model.getStock().getPrice()));
            }

            List<AgentGoal> history = runtime.runtime().goalHistory();
            LinkedHashMap<String, AgentGoal> finalGoals = new LinkedHashMap<>();
            for (AgentGoal goal : history) finalGoals.put(goal.goalId(), goal);
            List<TerminationEvidence> terminations = terminationEvidence(
                    finalGoals, lifecycleSamples);
            Map<String, String> activeEndClassifications = activeEndClassifications(
                    finalGoals, lifecycleSamples);
            long sameDirectionCooldownViolations =
                    sameDirectionCooldownViolations(history, terminations);
            long sameTickReplacement = sameTickReplacementCount(history, terminations);
            long autoReverse = autoReverseCount(history, terminations);
            long invalidationTickIntents =
                    invalidationTickIntentCount(terminations, decisions);
            boolean terminalNonRevival = terminalNonRevival(history);
            int finalInventory = model.calculateMarketInventory();
            LaoWangRuntimeSupport.Snapshot diagnostics = runtime.diagnosticsSnapshot();
            return new RunResult(
                    seed,
                    horizon,
                    finalGoals,
                    history,
                    terminations,
                    activeEndClassifications,
                    decisions,
                    actionCounts,
                    waitTicks,
                    waitEpisodes,
                    holdTicks,
                    allowedTicks,
                    blockedTicks,
                    riskOverrideTicks,
                    maxNoProgress,
                    maxOppositeWindow,
                    maxOppositeEvidenceCount,
                    sameDirectionCooldownViolations,
                    sameTickReplacement,
                    autoReverse,
                    invalidationTickIntents,
                    terminalNonRevival,
                    diagnostics.sourceEvaluations(),
                    runtime.tacticalPolicy().duplicateSourceEvaluationCount(),
                    initialInventory,
                    finalInventory,
                    fingerprint.finish());
        }
    }

    private void assertFormalRun(RunResult run) {
        assertEquals("formal source count seed=" + run.seed(),
                run.horizon(), run.sourceEvaluations());
        assertEquals("formal duplicate source count seed=" + run.seed(),
                0L, run.duplicateSourceEvaluations());
        assertEquals("formal blocked decisions seed=" + run.seed(),
                0L, run.blockedTicks());
        assertEquals("formal risk overrides seed=" + run.seed(),
                0L, run.riskOverrideTicks());
        assertEquals("market inventory seed=" + run.seed(),
                run.initialInventory(), run.finalInventory());
        assertEquals("candidate must use an actor-owned Goal history",
                run.finalGoals().values().stream()
                        .map(AgentGoal::ownerAgentId)
                        .distinct()
                        .toList(), List.of(LaoWangRuntime.ACTOR_ID));
        assertTrue("WAIT must occur in every formal seed", run.waitTicks() > 0);
        assertTrue("HOLD must occur in every formal seed", run.holdTicks() > 0);
        assertTrue("ALLOWED must occur in every formal seed", run.allowedTicks() > 0);
        assertTrue("formal run must retain terminal history integrity",
                run.terminalNonRevival());
        assertTrue("formal run must keep all accounts non-negative",
                run.finalInventory() >= 0);
    }

    private void assertFormalDecisionCoverage(List<RunResult> formalRuns) {
        long wait = formalRuns.stream().mapToLong(RunResult::waitTicks).sum();
        long hold = formalRuns.stream().mapToLong(RunResult::holdTicks).sum();
        long allowed = formalRuns.stream().mapToLong(RunResult::allowedTicks).sum();
        assertTrue("formal WAIT evidence is required", wait > 0);
        assertTrue("formal HOLD evidence is required", hold > 0);
        assertTrue("formal ALLOWED evidence is required", allowed > 0);
    }

    private void assertPathologicalReference(RunResult soak) {
        AgentGoal goal = soak.finalGoals().get("actor.lao_wang.goal.1");
        assertNotNull("pathological Goal1 must exist", goal);
        assertEquals(GoalState.ABORTED, goal.state());
        assertEquals(GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE,
                goal.terminationReason());
        assertTrue("pathological Goal1 must terminate before horizon",
                goal.updatedTick() < soak.horizon());
        TerminationEvidence evidence = termination(soak, goal.goalId());
        assertNotNull("pathological termination evidence must exist", evidence);
        assertTrue(evidence.oppositeEvidenceCount()
                >= LaoWangGoalLifecyclePolicy.OPPOSITE_EVIDENCE_THRESHOLD);
        assertTrue(evidence.weightedOppositePressure()
                >= LaoWangGoalLifecyclePolicy.WEIGHTED_OPPOSITE_PRESSURE_THRESHOLD);
        assertTrue(evidence.ticksSinceMeaningfulProgress()
                >= LaoWangGoalLifecyclePolicy.NO_PROGRESS_THRESHOLD);
        assertTrue(evidence.oppositeEvidenceAge()
                >= LaoWangGoalLifecyclePolicy.OPPOSITE_EVIDENCE_AGE_THRESHOLD);
    }

    private void assertRecoverableReference(List<RunResult> formalRuns) {
        RunResult run = formalRuns.stream()
                .filter(value -> value.seed() == 1001L)
                .findFirst().orElseThrow();
        AgentGoal goal = run.finalGoals().get("actor.lao_wang.goal.1");
        assertNotNull("recoverable Goal1 must exist", goal);
        assertFalse("recoverable Goal1 must not be thesis-invalidated",
                goal.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
        TerminationEvidence evidence = termination(run, goal.goalId());
        assertTrue("recoverable Goal1 must stay below the primary count gate",
                evidence == null || evidence.oppositeEvidenceCount()
                        < LaoWangGoalLifecyclePolicy.OPPOSITE_EVIDENCE_THRESHOLD);
    }

    private void assertZeroProgressReferences(List<RunResult> formalRuns) {
        AgentGoal goal17 = formalRuns.stream()
                .filter(value -> value.seed() == 1001L)
                .findFirst().orElseThrow().finalGoals()
                .get("actor.lao_wang.goal.17");
        AgentGoal goal9 = formalRuns.stream()
                .filter(value -> value.seed() == 20260911L)
                .findFirst().orElseThrow().finalGoals()
                .get("actor.lao_wang.goal.9");
        assertNotNull("1001 Goal17 must exist", goal17);
        assertNotNull("20260911 Goal9 must exist", goal9);
        assertFalse("1001 Goal17 must not be forced into thesis failure",
                goal17.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
        assertFalse("20260911 Goal9 must not be forced into thesis failure",
                goal9.terminationReason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
    }

    private void assertStableCandidate(RunResult stability) {
        assertEquals(STABILITY_HORIZON, stability.sourceEvaluations());
        assertEquals(0L, stability.duplicateSourceEvaluations());
        assertEquals(stability.initialInventory(), stability.finalInventory());
        assertEquals(0L, stability.sameDirectionCooldownViolations());
        assertEquals(0L, stability.sameTickReplacement());
        assertEquals(0L, stability.autoReverse());
        assertEquals(0L, stability.invalidationTickIntents());
        assertEquals(0L, stability.blockedTicks());
        assertEquals(0L, stability.riskOverrideTicks());
        assertEquals(0, stability.suspiciousActiveEndCount());
        assertTrue("10000 tick stability must retain WAIT", stability.waitTicks() > 0);
        assertTrue("10000 tick stability must retain HOLD", stability.holdTicks() > 0);
        assertTrue("10000 tick stability must retain ALLOWED", stability.allowedTicks() > 0);
        assertTrue("10000 tick stability must preserve terminal non-revival",
                stability.terminalNonRevival());
    }

    private void assertAllTerminationEvidence(List<RunResult> formalRuns,
            RunResult soak, RunResult stability) {
        Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                Stream.of(stability)).forEach(run -> {
                    for (TerminationEvidence evidence : run.terminations()) {
                        if (evidence.reason()
                                == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE) {
                            assertTrue(evidence.oppositeEvidenceCount()
                                    >= LaoWangGoalLifecyclePolicy.OPPOSITE_EVIDENCE_THRESHOLD);
                            assertTrue(evidence.weightedOppositePressure()
                                    >= LaoWangGoalLifecyclePolicy
                                    .WEIGHTED_OPPOSITE_PRESSURE_THRESHOLD);
                            assertTrue(evidence.ticksSinceMeaningfulProgress()
                                    >= LaoWangGoalLifecyclePolicy.NO_PROGRESS_THRESHOLD);
                            assertTrue(evidence.oppositeEvidenceAge()
                                    >= LaoWangGoalLifecyclePolicy
                                    .OPPOSITE_EVIDENCE_AGE_THRESHOLD);
                            assertFalse("thesis invalidation requires incomplete progress",
                                    evidence.progress() != null && evidence.progress().completed());
                        }
                        if (evidence.reason() == GoalTerminationReason.GOAL_EXPIRED) {
                            assertTrue("expiry must use active logical age",
                                    evidence.activeGoalAge()
                                            >= LaoWangGoalLifecyclePolicy.MAX_ACTIVE_GOAL_AGE);
                            assertFalse("expiry must not substitute thesis reason",
                                    evidence.reason()
                                            == GoalTerminationReason
                                            .THESIS_INVALIDATED_OPPOSITE_EVIDENCE);
                            assertFalse("expiry must not complete a Goal",
                                    evidence.progress() != null
                                            && evidence.progress().completed());
                        }
                    }
                });
    }

    private void assertNoSuspiciousActiveEnd(List<RunResult> formalRuns,
            RunResult soak, RunResult stability) {
        Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                Stream.of(stability)).forEach(run -> {
                    assertEquals("suspicious active-end lock-in seed=" + run.seed()
                                    + " horizon=" + run.horizon(),
                            0, run.suspiciousActiveEndCount());
                });
    }

    private void assertNoThrashOrReverse(List<RunResult> formalRuns,
            RunResult soak, RunResult stability) {
        Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                Stream.of(stability)).forEach(run -> {
                    assertEquals("same-direction cooldown violation", 0L,
                            run.sameDirectionCooldownViolations());
                    assertEquals("same-tick replacement after invalidation", 0L,
                            run.sameTickReplacement());
                    assertEquals("auto reverse", 0L, run.autoReverse());
                    assertEquals("invalidation-tick intents", 0L,
                            run.invalidationTickIntents());
                });
    }

    private void assertContrarianCoverage(List<RunResult> formalRuns,
            RunResult soak, RunResult stability) {
        EnumMap<TacticalAction, Long> counts = new EnumMap<>(TacticalAction.class);
        Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                Stream.of(stability)).forEach(run -> run.actionCounts().forEach(
                        (action, count) -> counts.merge(action, count, Long::sum)));
        assertTrue("CONTRARIAN source must produce BUY evidence",
                counts.getOrDefault(TacticalAction.BUY, 0L) > 0);
        assertTrue("CONTRARIAN source must produce SELL evidence",
                counts.getOrDefault(TacticalAction.SELL, 0L) > 0);
        assertTrue("neutral source must remain observable as HOLD",
                counts.getOrDefault(TacticalAction.HOLD, 0L) > 0);
    }

    private List<TerminationEvidence> terminationEvidence(
            Map<String, AgentGoal> finalGoals, List<LifecycleSample> samples) {
        List<TerminationEvidence> result = new ArrayList<>();
        for (AgentGoal goal : finalGoals.values()) {
            if (!goal.isTerminal()) continue;
            assertNotNull("terminal Goal must have a structured reason", goal.terminationReason());
            if (goal.state() == GoalState.COMPLETED) {
                assertEquals(GoalTerminationReason.TARGET_REACHED,
                        goal.terminationReason());
                continue;
            }
            assertEquals("ABORTED Goal must not use TARGET_REACHED",
                    false, goal.terminationReason()
                            == GoalTerminationReason.TARGET_REACHED);
            if (goal.terminationReason() != GoalTerminationReason
                    .THESIS_INVALIDATED_OPPOSITE_EVIDENCE
                    && goal.terminationReason() != GoalTerminationReason.GOAL_EXPIRED) {
                continue;
            }
            LifecycleSample sample = samples.stream()
                    .filter(value -> value.snapshot().goalId().equals(goal.goalId()))
                    .filter(value -> value.snapshot().lastTerminationReason()
                            == goal.terminationReason())
                    .filter(value -> value.snapshot().lastEvaluatedTick()
                            <= goal.updatedTick())
                    .max(Comparator.comparingInt(LifecycleSample::tick))
                    .orElse(null);
            assertNotNull("terminal reason must have lifecycle evidence for "
                    + goal.goalId(), sample);
            result.add(new TerminationEvidence(
                    goal.goalId(),
                    goal.goalType(),
                    goal.updatedTick(),
                    goal.terminationReason(),
                    sample.snapshot().oppositeEvidenceCount(),
                    sample.snapshot().weightedOppositePressure(),
                    sample.snapshot().oppositeEvidenceAge(),
                    sample.snapshot().ticksSinceMeaningfulProgress(),
                    sample.snapshot().activeGoalAge(),
                    sample.progress()));
        }
        return List.copyOf(result);
    }

    private Map<String, String> activeEndClassifications(
            Map<String, AgentGoal> finalGoals, List<LifecycleSample> samples) {
        Map<String, LifecycleSample> latest = new LinkedHashMap<>();
        for (LifecycleSample sample : samples) {
            if (!sample.snapshot().goalId().isBlank()) latest.put(
                    sample.snapshot().goalId(), sample);
        }
        Map<String, String> result = new LinkedHashMap<>();
        for (AgentGoal goal : finalGoals.values()) {
            if (goal.state() != GoalState.ACTIVE && goal.state() != GoalState.PAUSED) continue;
            LifecycleSample sample = latest.get(goal.goalId());
            if (sample == null) {
                result.put(goal.goalId(), "SUSPICIOUS_LOCKIN");
                continue;
            }
            LaoWangGoalLifecyclePolicy.Snapshot snapshot = sample.snapshot();
            String classification;
            if (passesPrimaryGate(snapshot)) {
                classification = "SUSPICIOUS_LOCKIN";
            } else if (snapshot.activeGoalAge()
                    >= LaoWangGoalLifecyclePolicy.MAX_ACTIVE_GOAL_AGE) {
                classification = "NEAR_EXPIRY";
            } else if (snapshot.oppositeEvidenceCount() > 0
                    && snapshot.ticksSinceMeaningfulProgress()
                    >= LaoWangGoalLifecyclePolicy.NO_PROGRESS_THRESHOLD) {
                classification = "NEAR_INVALIDATION";
            } else if (snapshot.ticksSinceMeaningfulProgress() > 0) {
                classification = "PENDING_PROGRESS";
            } else {
                classification = "HEALTHY_ACTIVE";
            }
            result.put(goal.goalId(), classification);
        }
        return Map.copyOf(result);
    }

    private static boolean passesPrimaryGate(
            LaoWangGoalLifecyclePolicy.Snapshot snapshot) {
        return snapshot.oppositeEvidenceCount()
                >= LaoWangGoalLifecyclePolicy.OPPOSITE_EVIDENCE_THRESHOLD
                && snapshot.weightedOppositePressure()
                >= LaoWangGoalLifecyclePolicy.WEIGHTED_OPPOSITE_PRESSURE_THRESHOLD
                && snapshot.ticksSinceMeaningfulProgress()
                >= LaoWangGoalLifecyclePolicy.NO_PROGRESS_THRESHOLD
                && snapshot.oppositeEvidenceAge()
                >= LaoWangGoalLifecyclePolicy.OPPOSITE_EVIDENCE_AGE_THRESHOLD;
    }

    private long sameDirectionCooldownViolations(
            List<AgentGoal> history, List<TerminationEvidence> terminations) {
        return terminations.stream()
                .filter(value -> value.reason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                .mapToLong(termination -> history.stream()
                        .filter(goal -> !goal.goalId().equals(termination.goalId()))
                        .filter(goal -> goal.state() == GoalState.ACTIVE)
                        .filter(goal -> goal.goalType() == termination.goalType())
                        .filter(goal -> goal.activatedTick() > termination.tick())
                        .filter(goal -> goal.activatedTick() < termination.tick()
                                + LaoWangGoalLifecyclePolicy
                                .SAME_DIRECTION_RECREATION_COOLDOWN)
                        .map(AgentGoal::goalId)
                        .distinct()
                        .count())
                .sum();
    }

    private long sameTickReplacementCount(
            List<AgentGoal> history, List<TerminationEvidence> terminations) {
        return terminations.stream()
                .filter(value -> value.reason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                .mapToLong(termination -> history.stream()
                        .filter(goal -> !goal.goalId().equals(termination.goalId()))
                        .filter(goal -> goal.state() == GoalState.ACTIVE)
                        .filter(goal -> goal.activatedTick() == termination.tick())
                        .map(AgentGoal::goalId)
                        .distinct()
                        .count())
                .sum();
    }

    private long autoReverseCount(
            List<AgentGoal> history, List<TerminationEvidence> terminations) {
        return terminations.stream()
                .filter(value -> value.reason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                .mapToLong(termination -> history.stream()
                        .filter(goal -> !goal.goalId().equals(termination.goalId()))
                        .filter(goal -> goal.state() == GoalState.ACTIVE)
                        .filter(goal -> goal.activatedTick() == termination.tick())
                        .filter(goal -> goal.goalType()
                                != termination.goalType())
                        .map(AgentGoal::goalId)
                        .distinct()
                        .count())
                .sum();
    }

    private long invalidationTickIntentCount(
            List<TerminationEvidence> terminations,
            List<DecisionObservation> decisions) {
        Map<Integer, DecisionObservation> byTick = decisions.stream()
                .collect(Collectors.toMap(DecisionObservation::tick,
                        value -> value, (left, right) -> right));
        return terminations.stream()
                .filter(value -> value.reason()
                        == GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                .filter(value -> {
                    DecisionObservation decision = byTick.get(value.tick());
                    return decision == null
                            || decision.proposal().disposition()
                            != ExecutionProposal.Disposition.HOLD
                            || !decision.proposal().intents().isEmpty();
                })
                .count();
    }

    private boolean terminalNonRevival(List<AgentGoal> history) {
        Map<String, Boolean> terminalSeen = new LinkedHashMap<>();
        for (AgentGoal goal : history) {
            if (terminalSeen.getOrDefault(goal.goalId(), false)) {
                if (!goal.isTerminal()) return false;
            } else if (goal.isTerminal()) {
                terminalSeen.put(goal.goalId(), true);
            }
        }
        return true;
    }

    private TerminationEvidence termination(RunResult run, String goalId) {
        return run.terminations().stream()
                .filter(value -> value.goalId().equals(goalId))
                .findFirst().orElse(null);
    }

    private static boolean isOpposite(GoalType goalType, TacticalAssessment tactical) {
        return tactical != null && tactical.actionable()
                && ((goalType == GoalType.BUILD_POSITION
                        && tactical.sourceAction() == TacticalAction.SELL)
                    || (goalType == GoalType.REDUCE_POSITION
                        && tactical.sourceAction() == TacticalAction.BUY));
    }

    private static boolean isCompatible(GoalType goalType, TacticalAssessment tactical) {
        return tactical != null && tactical.actionable()
                && ((goalType == GoalType.BUILD_POSITION
                        && tactical.sourceAction() == TacticalAction.BUY)
                    || (goalType == GoalType.REDUCE_POSITION
                        && tactical.sourceAction() == TacticalAction.SELL));
    }

    private static void assertAllAccountsNonNegative(StockMarketModel model) {
        model.getRetailInvestors().forEach(actor ->
                assertAccountNonNegative(actor.getAccount().snapshot()));
        model.getInstitutionalInvestors().forEach(actor ->
                assertAccountNonNegative(actor.getAccount().snapshot()));
        assertAccountNonNegative(model.getMainForce().getAccount().snapshot());
    }

    private static void assertAccountNonNegative(AccountSnapshot account) {
        assertTrue("available cash must be non-negative", account.availableCashCents() >= 0);
        assertTrue("frozen cash must be non-negative", account.frozenCashCents() >= 0);
        assertTrue("available stocks must be non-negative", account.availableStocks() >= 0);
        assertTrue("frozen stocks must be non-negative", account.frozenStocks() >= 0);
    }

    private static void assertOpenOrdersWellFormed(StockMarketModel model) {
        Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                .forEach(order -> {
                    assertTrue("open order volume must be positive", order.getVolume() > 0);
                    assertTrue("open order price must be finite",
                            Double.isFinite(order.getPrice()));
                    assertNotNull("open order trader must exist", order.getTrader());
                    assertNotNull("open order account must exist", order.getTraderAccount());
                });
    }

    private static String canonicalDecision(
            LaoWangRuntimeSupport.DecisionTrace trace) {
        return canonicalGoal(trace.goal()) + "|"
                + canonicalTactical(trace.tacticalAssessment()) + "|"
                + canonicalProposal(trace.proposal()) + "|"
                + trace.sourceEvaluated() + "|" + trace.goalAwarePath();
    }

    private static String canonicalGoal(AgentGoal goal) {
        if (goal == null) return "NONE";
        return goal.goalId() + ":" + goal.ownerAgentId() + ":" + goal.symbol() + ":"
                + goal.goalType() + ":" + goal.baselineSettledShares() + ":"
                + goal.targetDeltaShares() + ":" + goal.state() + ":"
                + goal.createdTick() + ":" + goal.activatedTick() + ":"
                + goal.updatedTick() + ":" + goal.terminationReason();
    }

    private static String canonicalTactical(TacticalAssessment tactical) {
        if (tactical == null) return "NONE";
        return tactical.bias() + ":" + tactical.actionable() + ":"
                + Double.doubleToLongBits(tactical.confidence()) + ":"
                + tactical.sourceAction() + ":" + tactical.sourceReason() + ":"
                + tactical.orderType() + ":"
                + Double.doubleToLongBits(tactical.quantityRatio()) + ":"
                + tactical.priceOffsetTicks() + ":" + tactical.observedTick();
    }

    private static String canonicalProposal(ExecutionProposal proposal) {
        return proposal.disposition() + ":" + proposal.sourceAction() + ":"
                + proposal.urgency() + ":" + proposal.style() + ":"
                + proposal.reasonCode() + ":" + proposal.reason() + ":"
                + proposal.intents().stream()
                .map(LaoWangV1ActivationTest::canonicalIntent)
                .collect(Collectors.joining(","));
    }

    private static String canonicalIntent(
            StockMainAction.model.strategy.OrderIntent intent) {
        return intent.side() + ":" + intent.type() + ":" + intent.quantity() + ":"
                + Double.doubleToLongBits(intent.price()) + ":" + intent.reason();
    }

    private static String canonicalLifecycle(
            LaoWangGoalLifecyclePolicy.Snapshot snapshot) {
        return snapshot.goalId() + ":" + snapshot.goalType() + ":"
                + snapshot.oppositeEvidenceCount() + ":"
                + Double.doubleToLongBits(snapshot.weightedOppositePressure()) + ":"
                + snapshot.oppositeEvidenceAge() + ":"
                + snapshot.ticksSinceMeaningfulProgress() + ":"
                + snapshot.activeGoalAge() + ":"
                + snapshot.lastMeaningfulProgressShares() + ":"
                + snapshot.lastTerminationReason() + ":"
                + snapshot.lastEvaluatedTick() + ":"
                + snapshot.sameDirectionCooldownUntil();
    }

    private static String canonicalProgress(GoalProgress progress) {
        return progress == null ? "NONE" : progress.currentSettledShares() + ":"
                + progress.progressShares() + ":" + progress.remainingShares() + ":"
                + progress.targetDeltaShares() + ":" + progress.completed();
    }

    private static String canonicalGoals(List<AgentGoal> goals) {
        return goals.stream().map(LaoWangV1ActivationTest::canonicalGoal)
                .collect(Collectors.joining(";"));
    }

    private static String canonicalAccounts(StockMarketModel model) {
        StringBuilder value = new StringBuilder();
        model.getRetailInvestors().forEach(actor -> value.append("R:")
                .append(actor.getTraderID()).append(':')
                .append(actor.getAccount().snapshot()).append(';'));
        model.getInstitutionalInvestors().forEach(actor -> value.append("I:")
                .append(actor.getDisplayName()).append(':')
                .append(actor.getAccount().snapshot()).append(';'));
        value.append("M:").append(model.getMainForce().getAccount().snapshot());
        return value.toString();
    }

    private static String canonicalOrders(StockMarketModel model) {
        return Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                .sorted(Comparator
                        .comparing((Order order) -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(Order::getPrice)
                        .thenComparingInt(Order::getOriginalVolume)
                        .thenComparingInt(Order::getVolume)
                        .thenComparing(order -> order.getStatus().name()))
                .map(order -> order.getTrader().getDisplayName() + ":"
                        + order.getSide() + ":" + order.getOrderType() + ":"
                        + Double.doubleToLongBits(order.getPrice()) + ":"
                        + order.getOriginalVolume() + ":" + order.getVolume() + ":"
                        + order.getStatus())
                .collect(Collectors.joining(";"));
    }

    private static String canonicalTransaction(Transaction transaction) {
        return transaction.getBuyerName() + ":" + transaction.getSellerName() + ":"
                + Double.doubleToLongBits(transaction.getPrice()) + ":"
                + transaction.getVolume() + ":" + transaction.getActualVolume() + ":"
                + transaction.getTransactionType() + ":" + transaction.getOrderType();
    }

    private void printSummary(String kind, List<RunResult> runs) {
        for (RunResult run : runs) {
            System.out.println("LAO_V1_" + kind
                    + "|seed=" + run.seed()
                    + "|horizon=" + run.horizon()
                    + "|goals=" + run.finalGoals().size()
                    + "|completed=" + countReasons(run, GoalTerminationReason.TARGET_REACHED)
                    + "|thesisInvalidated="
                    + countReasons(run,
                    GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE)
                    + "|expired=" + countReasons(run, GoalTerminationReason.GOAL_EXPIRED)
                    + "|replaced=" + countReasons(run, GoalTerminationReason.REPLACED)
                    + "|activeEnd=" + run.activeEndCount()
                    + "|pausedEnd=" + run.pausedEndCount()
                    + "|WAIT=" + run.waitTicks()
                    + "|WAITepisodes=" + run.waitEpisodes()
                    + "|HOLD=" + run.holdTicks()
                    + "|ALLOWED=" + run.allowedTicks()
                    + "|actions=BUY:"
                    + run.actionCounts().getOrDefault(TacticalAction.BUY, 0L)
                    + ",SELL:" + run.actionCounts().getOrDefault(TacticalAction.SELL, 0L)
                    + ",HOLD:" + run.actionCounts().getOrDefault(TacticalAction.HOLD, 0L)
                    + "|maxNoProgress=" + run.maxNoProgress()
                    + "|maxOppositeWindow=" + run.maxOppositeWindow()
                    + "|maxOppositeCount=" + run.maxOppositeEvidenceCount()
                    + "|activeEndClasses=" + run.activeEndClassifications()
                    + "|source=" + run.sourceEvaluations()
                    + "|duplicate=" + run.duplicateSourceEvaluations());
        }
    }

    private static long countReasons(RunResult run, GoalTerminationReason reason) {
        return run.finalGoals().values().stream()
                .filter(goal -> goal.terminationReason() == reason)
                .count();
    }

    private static int suspiciousActiveEnd(
            List<RunResult> formalRuns, RunResult soak, RunResult stability) {
        return Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                        Stream.of(stability))
                .mapToInt(RunResult::suspiciousActiveEndCount)
                .sum();
    }

    private static long cooldownViolations(
            List<RunResult> formalRuns, RunResult soak, RunResult stability) {
        return Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                        Stream.of(stability))
                .mapToLong(RunResult::sameDirectionCooldownViolations)
                .sum();
    }

    private static long autoReverseCount(
            List<RunResult> formalRuns, RunResult soak, RunResult stability) {
        return Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                        Stream.of(stability))
                .mapToLong(RunResult::autoReverse)
                .sum();
    }

    private static long invalidationTickIntentCount(
            List<RunResult> formalRuns, RunResult soak, RunResult stability) {
        return Stream.concat(Stream.concat(formalRuns.stream(), Stream.of(soak)),
                        Stream.of(stability))
                .mapToLong(RunResult::invalidationTickIntents)
                .sum();
    }

    private record DecisionObservation(
            int tick,
            AgentGoal goal,
            TacticalAssessment tactical,
            ExecutionProposal proposal) { }

    private record LifecycleSample(
            int tick,
            LaoWangGoalLifecyclePolicy.Snapshot snapshot,
            GoalProgress progress) { }

    private record TerminationEvidence(
            String goalId,
            GoalType goalType,
            int tick,
            GoalTerminationReason reason,
            int oppositeEvidenceCount,
            double weightedOppositePressure,
            int oppositeEvidenceAge,
            int ticksSinceMeaningfulProgress,
            int activeGoalAge,
            GoalProgress progress) { }

    private record RunResult(
            long seed,
            int horizon,
            Map<String, AgentGoal> finalGoals,
            List<AgentGoal> goalHistory,
            List<TerminationEvidence> terminations,
            Map<String, String> activeEndClassifications,
            List<DecisionObservation> decisions,
            Map<TacticalAction, Long> actionCounts,
            long waitTicks,
            long waitEpisodes,
            long holdTicks,
            long allowedTicks,
            long blockedTicks,
            long riskOverrideTicks,
            int maxNoProgress,
            int maxOppositeWindow,
            int maxOppositeEvidenceCount,
            long sameDirectionCooldownViolations,
            long sameTickReplacement,
            long autoReverse,
            long invalidationTickIntents,
            boolean terminalNonRevival,
            long sourceEvaluations,
            long duplicateSourceEvaluations,
            int initialInventory,
            int finalInventory,
            String fingerprint) {
        private RunResult {
            finalGoals = Collections.unmodifiableMap(new LinkedHashMap<>(finalGoals));
            goalHistory = List.copyOf(goalHistory);
            terminations = List.copyOf(terminations);
            activeEndClassifications = Map.copyOf(activeEndClassifications);
            decisions = List.copyOf(decisions);
            actionCounts = Map.copyOf(new EnumMap<>(actionCounts));
        }

        private int activeEndCount() {
            return (int) finalGoals.values().stream()
                    .filter(goal -> goal.state() == GoalState.ACTIVE)
                    .count();
        }

        private int pausedEndCount() {
            return (int) finalGoals.values().stream()
                    .filter(goal -> goal.state() == GoalState.PAUSED)
                    .count();
        }

        private int suspiciousActiveEndCount() {
            return (int) activeEndClassifications.values().stream()
                    .filter("SUSPICIOUS_LOCKIN"::equals)
                    .count();
        }
    }

    private static final class Fingerprint {
        private final MessageDigest digest;

        private Fingerprint() {
            try {
                digest = MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException exception) {
                throw new AssertionError("SHA-256 is unavailable", exception);
            }
        }

        private void add(String label, String value) {
            byte[] bytes = (label + "=" + value + "\u0000")
                    .getBytes(StandardCharsets.UTF_8);
            digest.update(bytes);
        }

        private String finish() {
            StringBuilder result = new StringBuilder();
            for (byte value : digest.digest()) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        }
    }
}
