package StockMainAction.model;

import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.KevinActionabilityTrace;
import StockMainAction.model.agent.KevinAcceptedOrderTrace;
import StockMainAction.model.agent.KevinCadencePolicy;
import StockMainAction.model.agent.KevinCadenceProfile;
import StockMainAction.model.agent.KevinCadenceTrace;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinGoalDiagnosticsSnapshot;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.agent.KevinReentryAttributionTrace;
import StockMainAction.model.agent.KevinReentryDelayCause;
import StockMainAction.model.agent.KevinRiskTrace;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.RiskPauseInterval;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.ExecutionProposal;
import StockMainAction.model.strategy.TacticalBias;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import javax.swing.SwingUtilities;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * Phase 2B.3.2D controlled Kevin tactical re-check tuning and re-validation.
 *
 * <p>This is an evidence-producing support gate, not the final activation
 * gate.  Every variant uses a fresh model and the same KevinCadencePolicy;
 * only its tactical re-check interval changes.  The test intentionally keeps
 * the product default at LEGACY and never mutates a shared model between
 * variants.</p>
 */
public class KevinControlledCadenceTuningTest {
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_TICKS = 1500;
    private static final int SOAK_TICKS = 5000;
    private static final int KEVIN_INDEX = 3;

    private enum Variant {
        B0("B0", false, 0),
        V6("V6", true, 6),
        V4("V4", true, 4),
        V3("V3", true, 3),
        V2("V2", true, 2);

        private final String label;
        private final boolean candidate;
        private final int interval;

        Variant(String label, boolean candidate, int interval) {
            this.label = label;
            this.candidate = candidate;
            this.interval = interval;
        }

        private KevinCadenceProfile profile() {
            return candidate
                    ? KevinCadenceProfile.experimentalCandidate(interval)
                    : KevinCadenceProfile.disabled();
        }
    }

    @Test
    public void controlledCadenceVariantsPassCorrectnessAndProduceDecisionEvidence() throws Exception {
        EnumMap<Variant, List<RunResult>> formal = new EnumMap<>(Variant.class);
        EnumMap<Variant, RunResult> soak = new EnumMap<>(Variant.class);
        for (Variant variant : Variant.values()) {
            List<RunResult> formalRuns = new ArrayList<>();
            for (long seed : FORMAL_SEEDS) {
                RunResult result = run(seed, FORMAL_TICKS, variant);
                assertHealthyRun(result);
                formalRuns.add(result);
                printRun("FORMAL", result);
            }
            formal.put(variant, List.copyOf(formalRuns));

            RunResult soakRun = run(987654L, SOAK_TICKS, variant);
            assertHealthyRun(soakRun);
            soak.put(variant, soakRun);
            printRun("SOAK", soakRun);
            printFormalSummary(variant, formalRuns);
        }

        // The current 2B.3.2C candidate is a hard reproduction guard.  These
        // are the old support harness's canonical actionability/state hashes;
        // a mismatch means the V6 control changed before tuning is compared.
        RunResult v6Seed42 = formal.get(Variant.V6).get(0);
        assertEquals("V6 actionability trace must reproduce 2B.3.2C",
                "05cda0f20a54218c", digest(canonicalTrace(v6Seed42)));
        assertEquals("V6 state sequence must reproduce 2B.3.2C",
                "277d5c34fca33bdb", digest(String.join("\n", v6Seed42.stateSequence())));
        assertEquals("V6 seed42 source count must reproduce 2B.3.2C",
                1053L, v6Seed42.diagnostics().sourceEvaluations());
        System.out.println("PHASE2B32D_V6_REPRODUCTION|result=PASS|seed=42|ticks=1500"
                + "|trace=05cda0f20a54218c|state=277d5c34fca33bdb|source=1053");

        for (Variant variant : Variant.values()) {
            RunResult replayA = run(42L, FORMAL_TICKS, variant);
            RunResult replayB = run(42L, FORMAL_TICKS, variant);
            assertHealthyRun(replayA);
            assertHealthyRun(replayB);
            Fingerprint first = fingerprint(replayA);
            Fingerprint second = fingerprint(replayB);
            assertEquals("deterministic market/account state: " + variant,
                    first.stateHash(), second.stateHash());
            assertEquals("deterministic Goal/actionability trace: " + variant,
                    first.traceHash(), second.traceHash());
            assertEquals("deterministic cadence/risk/re-entry trace: " + variant,
                    first.diagnosticsHash(), second.diagnosticsHash());
            assertEquals("deterministic transaction fingerprint: " + variant,
                    first.transactionHash(), second.transactionHash());
            System.out.println(String.format(Locale.ROOT,
                    "PHASE2B32D_DETERMINISM|variant=%s|seed=42|ticks=1500|result=PASS"
                            + "|trace=%s|state=%s|diagnostics=%s|transactions=%s",
                    variant.label, first.traceHash(), first.stateHash(),
                    first.diagnosticsHash(), first.transactionHash()));
        }

        printDecisionMatrix(formal, soak);
        System.out.println("PHASE2B32D_SUPPORT_GATE|result=PASS|matrix=5x4x1500+5x987654x5000"
                + "|v6Reproduction=PASS|activationGate=NOT_STARTED|default=LEGACY|phase2c=NOT_STARTED");
    }

    private static RunResult run(long seed, int ticks, Variant variant) throws Exception {
        TickClock clock = new TickClock();
        try (StockMarketModel model = new StockMarketModel(seed, clock)) {
            String defaultMode = model.getKevinGoalStrategyMode().name();
            model.setKevinGoalStrategyMode(KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
            model.setKevinCadenceProfile(variant.profile());

            RetailInvestorAI kevin = model.getRetailInvestors().get(KEVIN_INDEX);
            List<Transaction> pendingTransactions = new ArrayList<>();
            model.addTransactionListener(pendingTransactions::add);
            List<TransactionObservation> transactions = new ArrayList<>();
            List<String> stateSequence = new ArrayList<>();
            List<GoalProgressObservation> progressObservations = new ArrayList<>();
            List<String> hardViolations = new ArrayList<>();
            checkIdentity(model, kevin, hardViolations);
            int initialInventory = model.calculateMarketInventory();
            double initialCash = totalCash(model);
            double previousPrice = model.getStock().getPrice();
            long maxCyclesInOneTick = 0;

            for (int tick = 1; tick <= ticks; tick++) {
                KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
                long beforeCycles = coordinator.decisionCycleCount();
                clock.millis += 1000L;
                model.runSimulationTick();
                SwingUtilities.invokeAndWait(() -> { });
                long afterCycles = coordinator.decisionCycleCount();
                long cyclesThisTick = afterCycles - beforeCycles;
                maxCyclesInOneTick = Math.max(maxCyclesInOneTick, cyclesThisTick);
                if (cyclesThisTick > 1) {
                    hardViolations.add("multiple Kevin strategy cycles at tick " + tick);
                }

                List<Transaction> committedThisTick = new ArrayList<>(pendingTransactions);
                pendingTransactions.clear();
                int positiveTransactionsThisTick = 0;
                for (Transaction transaction : committedThisTick) {
                    int volume = transaction == null ? 0
                            : transaction.isMarketOrder()
                                    ? transaction.getActualVolume() : transaction.getVolume();
                    if (transaction != null && volume > 0) {
                        positiveTransactionsThisTick++;
                        boolean kevinBuyer = transaction.getBuyer() == kevin;
                        boolean kevinSeller = transaction.getSeller() == kevin;
                        boolean otherRetail = !transaction.isMarketOrder()
                                && ((transaction.getBuyer() instanceof RetailInvestorAI buyer
                                        && buyer != kevin)
                                || (transaction.getSeller() instanceof RetailInvestorAI seller
                                        && seller != kevin));
                        transactions.add(new TransactionObservation(
                                tick, volume, transaction.getBuyerName(), transaction.getSellerName(),
                                transaction.isMarketOrder(), transaction.getOrderType(),
                                transaction.isBuyerInitiated(), kevinBuyer, kevinSeller, otherRetail,
                                transaction.getPrice()));
                    }
                }

                double currentPrice = model.getStock().getPrice();
                if (Math.abs(currentPrice - previousPrice) > 1.0e-9
                        && positiveTransactionsThisTick == 0) {
                    hardViolations.add("price changed without a committed transaction at tick " + tick);
                }
                previousPrice = currentPrice;

                if (model.calculateMarketInventory() != initialInventory) {
                    hardViolations.add("inventory changed at tick " + tick);
                }
                if (Math.abs(totalCash(model) - initialCash) > 0.01) {
                    hardViolations.add("cash changed at tick " + tick);
                }
                checkAccountsAndOrders(model, hardViolations, tick);
                int observationTick = tick;
                coordinator.currentGoal().ifPresent(goal -> coordinator.lastProgress().ifPresent(progress ->
                        progressObservations.add(new GoalProgressObservation(
                                observationTick, goal.goalId(), progress.progressShares(), progress.completed()))));
                stateSequence.add(canonicalState(model, tick));
            }

            SwingUtilities.invokeAndWait(() -> { });
            KevinGoalDiagnosticsSnapshot diagnostics = model.getKevinGoalDiagnostics();
            KevinGoalCoordinator coordinator = model.getKevinGoalCoordinator().orElseThrow();
            return new RunResult(seed, ticks, variant, defaultMode, diagnostics,
                    List.copyOf(transactions), List.copyOf(stateSequence),
                    List.copyOf(progressObservations), List.copyOf(hardViolations),
                    maxCyclesInOneTick, coordinator.decisionCycleCount(), initialInventory,
                    initialCash, model.getStock().getPrice(), totalCash(model),
                    kevin.getAccount().getStockInventory(), coordinator.goalHistory());
        }
    }

    private static void assertHealthyRun(RunResult result) {
        assertTrue("hard invariant failure: " + result.hardViolations(),
                result.hardViolations().isEmpty());
        assertEquals("product default must remain LEGACY", "LEGACY", result.defaultMode());
        assertTrue("market must produce transactions", result.transactions().size() > 0);
        assertTrue("market must produce positive volume", result.transactions().stream()
                .mapToInt(TransactionObservation::volume).sum() > 0);
        assertTrue("ending price must be finite and positive",
                Double.isFinite(result.endingPrice()) && result.endingPrice() > 0.0);
        assertTrue("Kevin must create at least one Goal",
                result.diagnostics().goalsCreated() > 0);
        assertEquals("one coordinator decision observation per tick",
                result.ticks(), result.diagnostics().decisionTicks());
        assertEquals("coordinator cycles must match diagnostics",
                result.coordinatorCycles(), result.diagnostics().strategyCycles());
        assertEquals("one actionability trace per decision tick", result.ticks(),
                result.diagnostics().actionabilityTrace().size());
        assertEquals("source trace count must match coordinator strategy cycles",
                result.coordinatorCycles(), result.diagnostics().actionabilityTrace().stream()
                        .filter(KevinActionabilityTrace::sourceEvaluated).count());
        assertTrue("no tick may contain more than one coordinator cycle",
                result.maxCyclesInOneTick() <= 1);
        assertTrue("Goal history must remain bounded",
                result.diagnostics().goalHistorySize() <= 512);
        assertTrue("canonical risk pause interval trace must remain bounded",
                result.diagnostics().pauseIntervals().size() <= 512);
        assertTrue("canonical risk pause intervals must be well formed",
                result.diagnostics().pauseIntervals().stream().allMatch(interval ->
                        interval.startTick() >= 0
                                && interval.endTick() >= interval.startTick()
                                && interval.durationTicks() >= 0));
        assertTrue("ending cash must remain finite and non-negative",
                Double.isFinite(result.endingCash()) && result.endingCash() >= -0.01);
        assertTrue("ending Kevin shares must remain non-negative", result.endingKevinShares() >= 0);

        List<KevinActionabilityTrace> actionability = result.diagnostics().actionabilityTrace();
        assertTrue("WAIT must emit zero intent", actionability.stream()
                .filter(trace -> trace.disposition() == ExecutionProposal.Disposition.WAIT)
                .allMatch(trace -> trace.intentCount() == 0 && trace.intentQuantity() == 0));
        long sourceEvaluations = actionability.stream()
                .filter(KevinActionabilityTrace::sourceEvaluated).count();
        assertEquals("source evaluation must be at most once per tick", sourceEvaluations,
                actionability.stream().filter(KevinActionabilityTrace::sourceEvaluated)
                        .map(KevinActionabilityTrace::tick).distinct().count());

        if (result.variant().candidate) {
            KevinGoalDiagnosticsSnapshot d = result.diagnostics();
            assertTrue("candidate must emit bounded cadence traces", d.cadenceTrace().size() > 0);
            assertEquals("candidate source eval count must match cadence trace",
                    d.sourceEvaluations(), d.cadenceTrace().stream()
                            .filter(KevinCadenceTrace::sourceEvaluated).count());
            assertEquals("candidate cadence skip count must match trace",
                    d.sourceSkippedByCadence(), d.cadenceTrace().stream()
                            .filter(trace -> !trace.sourceAllowed()
                                    && trace.gate() == KevinCadencePolicy.Gate.TACTICAL_RECHECK_DELAY)
                            .count());
            assertEquals("candidate trade skip count must match trace",
                    d.sourceSkippedByTradeCooldown(), d.cadenceTrace().stream()
                            .filter(trace -> !trace.sourceAllowed()
                                    && trace.gate() == KevinCadencePolicy.Gate.TRADE_COOLDOWN)
                            .count());
            assertEquals("candidate source evaluations must be coordinator strategy cycles",
                    d.strategyCycles(), d.sourceEvaluations());
            assertTrue("accepted executable intent must own full cooldown",
                    d.reentryAttributionTrace().stream()
                            .filter(KevinReentryAttributionTrace::executionAccepted)
                            .filter(trace -> trace.disposition() == ExecutionProposal.Disposition.ALLOWED)
                            .allMatch(trace -> trace.tradeCooldownUntilTick() >= trace.tick()));
        } else {
            assertEquals("B0 must not emit candidate cadence traces", 0,
                    result.diagnostics().cadenceTrace().size());
            assertEquals("B0 cadence counters must remain zero", 0,
                    result.diagnostics().sourceEvaluations());
        }

        // Any unresolved pause in the 1489-tick regression class is a variant
        // failure.  Short open intervals at the run boundary remain visible in
        // the report but are not silently converted into closed intervals.
        assertTrue("1489 unresolved risk-pause regression: " + result.variant(),
                result.diagnostics().pauseIntervals().stream()
                        .noneMatch(interval -> !interval.closed() && interval.durationTicks() >= 1000));
    }

    private static void checkIdentity(StockMarketModel model, RetailInvestorAI kevin,
            List<String> violations) {
        NamedAgentAdapter adapter = model.getActorIdentityResolver().findAdapter("actor.kevin")
                .orElse(null);
        if (adapter == null || adapter.getDelegate() != kevin) {
            violations.add("actor.kevin does not reuse retail investor index 3");
        }
        if (model.getRetailInvestors().get(KEVIN_INDEX) != kevin) {
            violations.add("retail investor index 3 changed identity");
        }
        if (model.getKevinGoalCoordinator().isEmpty()
                || !"actor.kevin".equals(model.getKevinGoalCoordinator().get().ownerAgentId())) {
            violations.add("Kevin coordinator identity mismatch");
        }
    }

    private static void checkAccountsAndOrders(StockMarketModel model,
            List<String> violations, int tick) {
        for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
            if (snapshot.availableFunds < -0.01 || snapshot.frozenFunds < -0.01
                    || snapshot.availableStocks < 0 || snapshot.frozenStocks < 0) {
                violations.add("negative account state at tick " + tick + ": " + snapshot.traderType);
            }
        }
        List<Order> orders = new ArrayList<>(model.getOrderBook().getBuyOrders());
        orders.addAll(model.getOrderBook().getSellOrders());
        for (Order order : orders) {
            if (order.getVolume() <= 0 || !Double.isFinite(order.getPrice()) || order.getPrice() <= 0.0) {
                violations.add("invalid open order at tick " + tick);
            }
        }
    }

    private static String canonicalState(StockMarketModel model, int tick) {
        StringBuilder value = new StringBuilder();
        value.append(tick).append('|')
                .append(String.format(Locale.ROOT, "%.10f", model.getStock().getPrice()));
        for (StockMarketModel.TraderSnapshot snapshot : model.getTraderSnapshots()) {
            value.append('|').append(snapshot.agentId == null ? snapshot.traderType : snapshot.agentId)
                    .append(':').append(String.format(Locale.ROOT, "%.4f:%.4f",
                            snapshot.availableFunds, snapshot.frozenFunds))
                    .append(':').append(snapshot.availableStocks).append(':').append(snapshot.frozenStocks);
        }
        List<String> orders = new ArrayList<>();
        model.getOrderBook().getBuyOrders().forEach(order -> orders.add(canonicalOrder(order)));
        model.getOrderBook().getSellOrders().forEach(order -> orders.add(canonicalOrder(order)));
        orders.sort(Comparator.naturalOrder());
        orders.forEach(order -> value.append('|').append(order));
        return value.toString();
    }

    private static String canonicalOrder(Order order) {
        return order.getSide() + ":" + String.format(Locale.ROOT, "%.10f", order.getPrice())
                + ":" + order.getVolume() + ":"
                + (order.getTrader() == null ? "-" : order.getTrader().getDisplayName());
    }

    private static Metrics metrics(RunResult result) {
        KevinGoalDiagnosticsSnapshot diagnostics = result.diagnostics();
        List<KevinActionabilityTrace> source = diagnostics.actionabilityTrace().stream()
                .filter(KevinActionabilityTrace::sourceEvaluated)
                .sorted(Comparator.comparingInt(KevinActionabilityTrace::tick)).toList();
        AttributionSummary attribution = attribution(result);
        SourceSummary sourceSummary = sourceSummary(result, source, attribution);
        SameSignalMetrics sameSignal = sameSignal(source, diagnostics);
        OrderSummary orders = orderSummary(result, diagnostics);
        GoalSummary goals = goalSummary(result);
        RiskSummary risk = riskSummary(diagnostics);
        MarketSummary market = marketSummary(result, source, diagnostics);
        return new Metrics(attribution, sourceSummary, sameSignal, orders, goals, risk, market,
                diagnostics.endingTotalCash(), diagnostics.endingAssets(),
                diagnostics.endingShares(), diagnostics.maxDrawdown());
    }

    private static SourceSummary sourceSummary(RunResult result,
            List<KevinActionabilityTrace> source, AttributionSummary attribution) {
        long eligible = attribution.sourceEligibleTicks();
        return new SourceSummary(source.size(), result.ticks(), eligible,
                source.size() * 1000.0 / Math.max(1, result.ticks()),
                source.size() * 100.0 / Math.max(1, result.ticks()),
                source.size() * 100.0 / Math.max(1L, eligible),
                maxConsecutiveSourceEvaluation(source), attribution.minimumGapAfterWait());
    }

    private static SameSignalMetrics sameSignal(List<KevinActionabilityTrace> source,
            KevinGoalDiagnosticsSnapshot diagnostics) {
        int sameFingerprintEvaluations = 0;
        String previousFingerprint = "";
        for (KevinActionabilityTrace trace : source) {
            String fingerprint = KevinCadencePolicy.fingerprint(trace, trace.goalId()).hash();
            if (!previousFingerprint.isEmpty() && previousFingerprint.equals(fingerprint)) {
                sameFingerprintEvaluations++;
            }
            previousFingerprint = fingerprint;
        }

        List<KevinActionabilityTrace> attempts = diagnostics.actionabilityTrace().stream()
                .filter(trace -> trace.executionAttempted() && trace.intentQuantity() > 0)
                .sorted(Comparator.comparingInt(KevinActionabilityTrace::tick)).toList();
        int sameFingerprintAttempts = 0;
        int sameDirectionAttempts = 0;
        String previousAttemptFingerprint = "";
        String previousDirection = "";
        for (KevinActionabilityTrace trace : attempts) {
            String fingerprint = KevinCadencePolicy.fingerprint(trace, trace.goalId()).hash();
            String direction = trace.intentSide() == null ? "" : trace.intentSide().name();
            if (!previousAttemptFingerprint.isEmpty() && previousAttemptFingerprint.equals(fingerprint)) {
                sameFingerprintAttempts++;
            }
            if (!previousDirection.isEmpty() && previousDirection.equals(direction)) {
                sameDirectionAttempts++;
            }
            previousAttemptFingerprint = fingerprint;
            previousDirection = direction;
        }
        int sourceSamples = source.size();
        int attemptSamples = attempts.size();
        return new SameSignalMetrics(sourceSamples, attemptSamples, sameFingerprintEvaluations,
                sameFingerprintAttempts, sameDirectionAttempts,
                ratio(sameFingerprintEvaluations, sourceSamples),
                ratio(sameFingerprintAttempts, attemptSamples),
                ratio(sameDirectionAttempts, attemptSamples),
                maxConsecutiveSourceEvaluation(source));
    }

    private static int maxConsecutiveSourceEvaluation(List<KevinActionabilityTrace> source) {
        int max = 0;
        int consecutive = 0;
        int previousTick = Integer.MIN_VALUE;
        for (KevinActionabilityTrace trace : source) {
            if (trace.tick() == previousTick + 1) consecutive++;
            else consecutive = 1;
            max = Math.max(max, consecutive);
            previousTick = trace.tick();
        }
        return max;
    }

    private static OrderSummary orderSummary(RunResult result,
            KevinGoalDiagnosticsSnapshot diagnostics) {
        long[] attemptsByTick = new long[Math.max(1, result.ticks() + 1)];
        long[] acceptedByTick = new long[attemptsByTick.length];
        for (KevinActionabilityTrace trace : diagnostics.actionabilityTrace()) {
            if (trace.tick() < 0 || trace.tick() >= attemptsByTick.length) continue;
            if (trace.executionAttempted()) attemptsByTick[trace.tick()]++;
            if (trace.executionAccepted()) acceptedByTick[trace.tick()]++;
        }
        return new OrderSummary(
                diagnostics.orderAttempts(), diagnostics.submittedOrders(),
                diagnostics.committedKevinTransactions(),
                diagnostics.orderAttempts() * 1000.0 / Math.max(1, result.ticks()),
                diagnostics.submittedOrders() * 1000.0 / Math.max(1, result.ticks()),
                diagnostics.committedKevinTransactions() * 1000.0 / Math.max(1, result.ticks()),
                rollingMax(attemptsByTick, 10), rollingMax(attemptsByTick, 20),
                rollingMax(acceptedByTick, 10), rollingMax(acceptedByTick, 20),
                openOrderSummary(diagnostics), cancellationSummary(diagnostics));
    }

    private static long rollingMax(long[] values, int window) {
        long max = 0;
        long sum = 0;
        for (int tick = 0; tick < values.length; tick++) {
            sum += values[tick];
            if (tick >= window) sum -= values[tick - window];
            max = Math.max(max, sum);
        }
        return max;
    }

    private static OpenOrderSummary openOrderSummary(KevinGoalDiagnosticsSnapshot diagnostics) {
        List<Long> values = diagnostics.actionabilityTrace().stream()
                .map(trace -> (long) trace.openOrderCount()).toList();
        Distribution distribution = distribution(values);
        return new OpenOrderSummary(distribution.mean(), distribution.p95(), distribution.max());
    }

    private static CancellationSummary cancellationSummary(KevinGoalDiagnosticsSnapshot diagnostics) {
        List<KevinAcceptedOrderTrace> orders = diagnostics.acceptedOrderTrace().stream()
                .filter(order -> order.orderType() == OrderType.LIMIT).toList();
        List<Long> lifetimes = orders.stream()
                .filter(order -> order.terminalTick() >= order.acceptedTick())
                .map(order -> (long) order.terminalTick() - order.acceptedTick()).toList();
        long cancelled = orders.stream().filter(order -> "CANCELLED".equals(order.terminalState())).count();
        Distribution lifetime = distribution(lifetimes);
        return new CancellationSummary(orders.size(), cancelled,
                ratio(cancelled, orders.size()), lifetime, orders.stream()
                        .filter(order -> order.terminalTick() < 0).count());
    }

    private static GoalSummary goalSummary(RunResult result) {
        Map<String, List<AgentGoal>> grouped = result.goalHistory().stream()
                .collect(Collectors.groupingBy(AgentGoal::goalId, LinkedHashMap::new, Collectors.toList()));
        Map<String, Long> progressByGoal = new LinkedHashMap<>();
        for (GoalProgressObservation observation : result.progressObservations()) {
            progressByGoal.merge(observation.goalId(), observation.progressShares(), Math::max);
        }
        List<Long> durations = new ArrayList<>();
        int zeroProgress = 0;
        for (Map.Entry<String, List<AgentGoal>> entry : grouped.entrySet()) {
            AgentGoal active = entry.getValue().stream()
                    .filter(goal -> goal.state() == GoalState.ACTIVE)
                    .findFirst().orElse(null);
            AgentGoal terminal = entry.getValue().stream()
                    .filter(AgentGoal::isTerminal)
                    .max(Comparator.comparingInt(AgentGoal::updatedTick)).orElse(null);
            if (active != null && terminal != null) {
                durations.add(Math.max(0L, (long) terminal.updatedTick() - active.activatedTick()));
            }
            if (progressByGoal.getOrDefault(entry.getKey(), 0L) <= 0L) zeroProgress++;
        }
        return new GoalSummary(result.diagnostics().goalsCreated(), result.diagnostics().completedGoals(),
                result.diagnostics().abortedGoals(), result.diagnostics().failedGoals(),
                result.diagnostics().pausedGoals(), result.diagnostics().resumedGoals(),
                distribution(durations), result.diagnostics().maxActiveNoProgressTicks(),
                result.diagnostics().stalledGoalWarnings(), result.diagnostics().deadGoalWarnings(),
                result.diagnostics().abortedGoals(), result.diagnostics().buildToReduceTransitions(),
                result.diagnostics().reduceToBuildTransitions(), zeroProgress, progressByGoal);
    }

    private static RiskSummary riskSummary(KevinGoalDiagnosticsSnapshot diagnostics) {
        List<RiskPauseInterval> intervals = diagnostics.pauseIntervals();
        List<Long> durations = intervals.stream().map(RiskPauseInterval::durationTicks).toList();
        long open = intervals.stream().filter(interval -> !interval.closed()).count();
        long longUnresolved = intervals.stream()
                .filter(interval -> !interval.closed() && interval.durationTicks() >= 1000).count();
        return new RiskSummary(diagnostics.riskPauseCount(), diagnostics.resumedGoals(), distribution(durations),
                open, diagnostics.riskFallbackDecisions(), diagnostics.defensiveOrders(),
                diagnostics.defensiveFills(), longUnresolved, intervals);
    }

    private static MarketSummary marketSummary(RunResult result,
            List<KevinActionabilityTrace> source, KevinGoalDiagnosticsSnapshot diagnostics) {
        List<Double> spreads = source.stream().map(KevinActionabilityTrace::spreadRatio)
                .filter(Double::isFinite).toList();
        List<Long> liquidity = source.stream()
                .map(trace -> (long) Math.max(0, trace.bidVolume()) + Math.max(0, trace.askVolume()))
                .toList();
        Distribution spread = distribution(spreads.stream().map(Double::doubleValue)
                .map(value -> Math.round(value * 1_000_000_000L)).toList());
        Distribution depth = distribution(liquidity);
        return new MarketSummary(diagnostics.marketTransactions(), diagnostics.marketVolume(),
                diagnostics.marketMinPrice(), diagnostics.marketMaxPrice(), diagnostics.endingPrice(),
                spread.mean() / 1_000_000_000.0, spread.p95() / 1_000_000_000.0,
                depth.mean(), depth.p95(), depth.min(),
                result.transactions().stream().filter(TransactionObservation::otherRetail).count());
    }

    private static AttributionSummary attribution(RunResult result) {
        List<WaitEpisode> episodes = waitEpisodes(result);
        List<Long> reentry = new ArrayList<>();
        List<Long> firstSourceEvaluation = new ArrayList<>();
        List<Long> firstCompatible = new ArrayList<>();
        Map<Integer, Integer> horizon = new LinkedHashMap<>();
        for (int value : new int[]{1, 3, 5, 10, 20}) horizon.put(value, 0);
        Map<KevinReentryDelayCause, Integer> causes = new EnumMap<>(KevinReentryDelayCause.class);
        int completed = 0;
        int minimumGap = Integer.MAX_VALUE;
        for (WaitEpisode episode : episodes) {
            if (episode.firstSourceEvaluationTick() >= 0) {
                firstSourceEvaluation.add((long) episode.firstSourceEvaluationTick() - episode.waitTick());
                minimumGap = Math.min(minimumGap,
                        episode.firstSourceEvaluationTick() - episode.waitTick());
            }
            if (episode.firstCompatibleTacticalTick() >= 0) {
                firstCompatible.add((long) episode.firstCompatibleTacticalTick() - episode.waitTick());
            }
            if (episode.firstAllowedTick() >= 0) {
                long latency = (long) episode.firstAllowedTick() - episode.waitTick();
                reentry.add(latency);
                completed++;
                for (int value : horizon.keySet()) {
                    if (latency <= value) horizon.merge(value, 1, Integer::sum);
                }
            }
            // Pareto is over the complete canonical WAIT timeline, including
            // episodes that have not re-entered by the run boundary.  For a
            // completed episode, stop at the first normal ALLOWED tick.
            int causeEndTick = episode.firstAllowedTick() >= 0
                    ? episode.firstAllowedTick()
                    : episode.timeline().isEmpty()
                            ? episode.waitTick() : episode.timeline().get(episode.timeline().size() - 1).tick() + 1;
            for (KevinReentryAttributionTrace trace : episode.timeline()) {
                if (trace.tick() < episode.waitTick() || trace.tick() >= causeEndTick) continue;
                causes.merge(trace.primaryDelayCause(), 1, Integer::sum);
            }
        }
        long sourceEligible = result.diagnostics().reentryAttributionTrace().stream()
                .filter(KevinReentryAttributionTrace::sourceEligible).count();
        long sourceEvaluations = result.diagnostics().reentryAttributionTrace().stream()
                .filter(KevinReentryAttributionTrace::sourceEvaluated).count();
        return new AttributionSummary(List.copyOf(episodes), completed, distribution(reentry),
                distribution(firstSourceEvaluation), distribution(firstCompatible), horizon,
                causes, sourceEligible, sourceEvaluations,
                minimumGap == Integer.MAX_VALUE ? -1 : minimumGap);
    }

    private static List<WaitEpisode> waitEpisodes(RunResult result) {
        List<KevinReentryAttributionTrace> traces = result.diagnostics().reentryAttributionTrace().stream()
                .sorted(Comparator.comparingInt(KevinReentryAttributionTrace::tick)).toList();
        List<WaitEpisode> episodes = new ArrayList<>();
        for (int index = 0; index < traces.size(); index++) {
            KevinReentryAttributionTrace start = traces.get(index);
            if (!isWaitStart(start)) continue;
            List<KevinReentryAttributionTrace> timeline = new ArrayList<>();
            timeline.add(start);
            int endIndex = index;
            for (int next = index + 1; next < traces.size(); next++) {
                KevinReentryAttributionTrace trace = traces.get(next);
                if (!start.goalId().equals(trace.goalId())) break;
                if (trace.goalState() == GoalState.PAUSED) break;
                timeline.add(trace);
                endIndex = next;
                if (isNormalAllowed(trace)) break;
                if (trace.goalTerminalTick() >= 0 && trace.tick() >= trace.goalTerminalTick()) break;
            }
            int firstSourceEligible = firstAfter(timeline, start.tick(),
                    KevinReentryAttributionTrace::sourceEligible);
            int firstSourceEvaluation = firstAfter(timeline, start.tick(),
                    KevinReentryAttributionTrace::sourceEvaluated);
            int firstCompatible = firstAfter(timeline, start.tick(),
                    KevinControlledCadenceTuningTest::isCompatibleActionable);
            int firstAllowed = firstAfter(timeline, start.tick(),
                    KevinControlledCadenceTuningTest::isNormalAllowed);
            int firstIntent = firstAfter(timeline, start.tick(), trace -> trace.intentQuantity() > 0);
            int firstAccepted = firstAfter(timeline, start.tick(), trace -> trace.executionAccepted()
                    && trace.disposition() == ExecutionProposal.Disposition.ALLOWED);
            int firstFill = firstFillTick(result, start, timeline, firstAccepted);
            episodes.add(new WaitEpisode(start.goalId(), start.goalType(), start.tick(),
                    firstSourceEligible, firstSourceEvaluation, firstCompatible, firstAllowed,
                    firstIntent, firstAccepted, firstFill, List.copyOf(timeline)));
            index = endIndex;
        }
        return episodes;
    }

    private static boolean isWaitStart(KevinReentryAttributionTrace trace) {
        return trace.sourceEvaluated()
                && trace.disposition() == ExecutionProposal.Disposition.WAIT
                && trace.goalState() == GoalState.ACTIVE;
    }

    private static boolean isNormalAllowed(KevinReentryAttributionTrace trace) {
        return trace.disposition() == ExecutionProposal.Disposition.ALLOWED
                && trace.goalState() == GoalState.ACTIVE;
    }

    private static boolean isCompatibleActionable(KevinReentryAttributionTrace trace) {
        if (!trace.sourceEvaluated() || !trace.tacticalActionable()) return false;
        if (trace.goalType() == GoalType.BUILD_POSITION) {
            return trace.tacticalBias() == TacticalBias.BULLISH;
        }
        if (trace.goalType() == GoalType.REDUCE_POSITION) {
            return trace.tacticalBias() == TacticalBias.BEARISH;
        }
        return false;
    }

    private static int firstAfter(List<KevinReentryAttributionTrace> timeline,
            int startTick, Predicate<KevinReentryAttributionTrace> predicate) {
        for (KevinReentryAttributionTrace trace : timeline) {
            if (trace.tick() > startTick && predicate.test(trace)) return trace.tick();
        }
        return -1;
    }

    private static int firstFillTick(RunResult result, KevinReentryAttributionTrace start,
            List<KevinReentryAttributionTrace> timeline, int firstAcceptedTick) {
        if (firstAcceptedTick < 0) return -1;
        int first = -1;
        for (KevinReentryAttributionTrace trace : timeline) {
            if (trace.tick() < firstAcceptedTick) continue;
            if (trace.tick() == firstAcceptedTick
                    && (trace.immediateFilled()
                    || (trace.submittedOrderId().isBlank() && trace.committedFillVolume() > 0))) {
                first = first < 0 ? trace.tick() : Math.min(first, trace.tick());
            }
        }
        for (KevinAcceptedOrderTrace order : result.diagnostics().acceptedOrderTrace()) {
            if (start.goalId().equals(order.goalId()) && order.acceptedTick() == firstAcceptedTick
                    && order.firstFillTick() >= 0) {
                first = first < 0 ? order.firstFillTick() : Math.min(first, order.firstFillTick());
            }
        }
        return first;
    }

    private static Distribution distribution(List<? extends Number> values) {
        List<Long> normalized = values == null ? List.of() : values.stream()
                .map(Number::longValue).sorted().toList();
        return new Distribution(normalized);
    }

    private static double ratio(long numerator, long denominator) {
        return denominator <= 0 ? 0.0 : (double) numerator / denominator;
    }

    private static String sameSignalRating(SameSignalMetrics metrics) {
        // Direction continuity is expected for Kevin's directional strategy;
        // it is reported separately and is not, by itself, spam.  The
        // qualitative rating therefore uses repeated tactical fingerprints
        // among actual intent attempts, with a conservative high-risk band.
        double fingerprintAttemptRatio = metrics.sameFingerprintRepeatedAttemptRatio();
        if (fingerprintAttemptRatio > 0.85) return "HIGH_RISK";
        if (fingerprintAttemptRatio > 0.70) return "REVIEW";
        return "GREEN";
    }

    private static void printRun(String label, RunResult result) {
        Metrics m = metrics(result);
        AttributionSummary a = m.attribution();
        SourceSummary s = m.source();
        SameSignalMetrics ss = m.sameSignal();
        OrderSummary o = m.orders();
        GoalSummary g = m.goals();
        RiskSummary r = m.risk();
        MarketSummary market = m.market();
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B32D_RUN|label=%s|variant=%s|seed=%d|ticks=%d"
                        + "|reentry=%s|firstSource=%s|firstCompatible=%s"
                        + "|within1=%d/%d|within3=%d/%d|within5=%d/%d|within10=%d/%d|within20=%d/%d"
                        + "|waitEpisodes=%d|completedWait=%d|causes=%s"
                        + "|sourceEval=%d/%d|sourceEligible=%d|sourceEvalPer1000=%.4f"
                        + "|sourceEvalOverAll=%.4f%%|sourceEvalOverEligible=%.4f%%"
                        + "|sameFpEval=%d/%d|sameFpAttempt=%d/%d|sameDirAttempt=%d/%d"
                        + "|sameFpEvalRatio=%.4f|sameFpAttemptRatio=%.4f|sameDirAttemptRatio=%.4f"
                        + "|sameSignalRating=%s|maxConsecutiveSource=%d|minGapAfterWait=%d"
                        + "|attempts=%d|accepted=%d|fills=%d|attemptsPer1000=%.4f|acceptedPer1000=%.4f|fillsPer1000=%.4f"
                        + "|rolling10Attempt=%d|rolling20Attempt=%d|rolling10Accepted=%d|rolling20Accepted=%d"
                        + "|openAvg=%.4f|openP95=%d|openMax=%d|limitAccepted=%d|cancelled=%d|cancelRatio=%.4f|pendingP95=%s|pendingMax=%s|openLimit=%d"
                        + "|goals=%d/%d/%d/%d|paused=%d|resumed=%d|goalDuration=%s|maxNoProgress=%d|stall=%d|dead=%d|churn=%d|b2r=%d|r2b=%d|zeroProgress=%d"
                        + "|riskPauses=%d|riskResumes=%d|riskDuration=%s|openPause=%d|fallback=%d|defensiveOrders=%d|defensiveFills=%d|longPauseRegression=%d"
                        + "|marketTx=%d|marketVolume=%d|minPrice=%.6f|maxPrice=%.6f|endPrice=%.6f|spreadAvg=%.8f|spreadP95=%.8f|depthAvg=%.2f|depthP95=%d|depthMin=%d|otherRetailFills=%d"
                        + "|kevinCash=%.2f|kevinAssets=%.2f|kevinShares=%d|drawdown=%.6f",
                label, result.variant().label, result.seed(), result.ticks(),
                compact(a.reentry()), compact(a.firstSourceEvaluation()), compact(a.firstCompatible()),
                a.horizon().get(1), a.completedWaitEpisodes(), a.horizon().get(3), a.completedWaitEpisodes(),
                a.horizon().get(5), a.completedWaitEpisodes(), a.horizon().get(10), a.completedWaitEpisodes(),
                a.horizon().get(20), a.completedWaitEpisodes(), a.episodes().size(), a.completedWaitEpisodes(),
                causes(a.causes()), s.sourceEvaluations(), s.ticks(), s.sourceEligibleTicks(),
                s.sourceEvaluationsPer1000(), s.sourceEvaluationDensityAll(), s.sourceEvaluationDensityEligible(),
                ss.sameFingerprintEvaluations(), ss.sourceSamples(), ss.sameFingerprintRepeatedAttempts(),
                ss.attemptSamples(), ss.sameDirectionRepeatedAttempts(), ss.attemptSamples(),
                ss.sameFingerprintEvaluationRatio(), ss.sameFingerprintRepeatedAttemptRatio(),
                ss.sameDirectionRepeatedAttemptRatio(), sameSignalRating(ss), ss.maxConsecutiveSourceTicks(),
                s.minimumGapAfterWait(), o.attempts(), o.accepted(), o.fills(), o.attemptsPer1000(),
                o.acceptedPer1000(), o.fillsPer1000(), o.rolling10Attempts(), o.rolling20Attempts(),
                o.rolling10Accepted(), o.rolling20Accepted(), o.openOrders().average(), o.openOrders().p95(),
                o.openOrders().max(), o.cancellations().acceptedLimitOrders(), o.cancellations().cancelled(),
                o.cancellations().cancelRatio(), compact(o.cancellations().lifetime()),
                longValue(o.cancellations().lifetime().max()), o.cancellations().openLimitOrders(),
                g.created(), g.completed(), g.aborted(), g.failed(), g.paused(), g.resumed(), compact(g.duration()),
                g.maxNoProgress(), g.stallWarnings(), g.deadWarnings(), g.churn(), g.buildToReduce(),
                g.reduceToBuild(), g.zeroProgressGoals(), r.pauseCount(), r.resumes(), compact(r.duration()),
                r.openPauses(), r.fallbacks(), r.defensiveOrders(), r.defensiveFills(), r.longUnresolvedPauses(),
                market.transactions(), market.volume(), market.minPrice(), market.maxPrice(), market.endPrice(),
                market.averageSpread(), market.p95Spread(), market.averageDepth(), market.p95Depth(), market.minDepth(),
                market.otherRetailFills(), m.endingCash(), m.endingAssets(), m.endingShares(), m.maxDrawdown()));
    }

    private static void printFormalSummary(Variant variant, List<RunResult> runs) {
        List<Metrics> metrics = runs.stream().map(KevinControlledCadenceTuningTest::metrics).toList();
        List<Long> p50 = metrics.stream().map(m -> m.attribution().reentry().p50()).toList();
        List<Long> p95 = metrics.stream().map(m -> m.attribution().reentry().p95()).toList();
        List<Long> density = metrics.stream().map(m -> Math.round(m.source().sourceEvaluationDensityAll())).toList();
        System.out.println(String.format(Locale.ROOT,
                "PHASE2B32D_FORMAL_SUMMARY|variant=%s|p50=%s|p95=%s|sourceDensityPercent=%s",
                variant.label, compact(distribution(p50)), compact(distribution(p95)), compact(distribution(density))));
    }

    private static void printDecisionMatrix(EnumMap<Variant, List<RunResult>> formal,
            EnumMap<Variant, RunResult> soak) {
        for (Variant variant : Variant.values()) {
            Metrics soakMetrics = metrics(soak.get(variant));
            List<Metrics> formalMetrics = formal.get(variant).stream()
                    .map(KevinControlledCadenceTuningTest::metrics).toList();
            String stability = formalMetrics.stream()
                    .map(m -> m.attribution().reentry().p95()).distinct().count() <= 2
                    ? "GREEN" : "REVIEW";
            String density = soakMetrics.source().sourceEvaluationDensityAll() > 90.0
                    || soakMetrics.source().sourceEvaluationDensityAll() < 55.0
                    ? "REVIEW" : "GREEN";
            System.out.println(String.format(Locale.ROOT,
                    "PHASE2B32D_MATRIX|variant=%s|responsiveness=%s|firstCompatible=%s|sourceDensity=%s"
                            + "|sameSignal=%s|orderBurst=%s|goalHealth=%s|riskHealth=%s|marketHealth=%s"
                            + "|crossSeedStability=%s|architectureSafety=GREEN",
                    variant.label, band(soakMetrics.attribution().reentry()),
                    band(soakMetrics.attribution().firstCompatible()), density,
                    sameSignalRating(soakMetrics.sameSignal()),
                    soakMetrics.orders().rolling10Attempts() <= 10 ? "GREEN" : "HIGH_RISK",
                    soakMetrics.goals().stallWarnings() == 0 ? "GREEN" : "REVIEW",
                    soakMetrics.risk().longUnresolvedPauses() == 0 ? "GREEN" : "HIGH_RISK",
                    soakMetrics.market().transactions() > 0 ? "GREEN" : "HIGH_RISK", stability));
        }
    }

    private static String band(Distribution value) {
        if (value.samples() == 0) return "NA";
        if (value.p50() >= 12 && value.p50() <= 24 && value.p95() <= 42) return "GREEN";
        if (value.p95() <= 60) return "REVIEW";
        return "HIGH_RISK";
    }

    private static String causes(Map<KevinReentryDelayCause, Integer> causes) {
        return causes.entrySet().stream()
                .sorted(Map.Entry.<KevinReentryDelayCause, Integer>comparingByValue().reversed()
                        .thenComparing(entry -> entry.getKey().name()))
                .map(entry -> entry.getKey().name() + ":" + entry.getValue())
                .collect(Collectors.joining(","));
    }

    private static String compact(Distribution value) {
        return String.format(Locale.ROOT, "%d/%.2f/%d/%d/%d/%d/%d/%d",
                value.samples(), value.mean(), value.p50(), value.p75(), value.p90(),
                value.p95(), value.max(), value.min());
    }

    private static String longValue(long value) {
        return value < 0 ? "NA" : Long.toString(value);
    }

    private static String canonicalTrace(RunResult result) {
        return result.diagnostics().actionabilityTrace().stream()
                .map(trace -> trace.tick() + ":" + trace.goalId() + ":"
                        + trace.sourceEvaluated() + ":" + trace.disposition() + ":"
                        + trace.reasonCode() + ":" + trace.intentCount() + ":"
                        + trace.executionAccepted() + ":" + trace.committedFillVolume())
                .collect(Collectors.joining("|"));
    }

    private static String canonicalDiagnostics(RunResult result) {
        StringBuilder value = new StringBuilder();
        for (KevinActionabilityTrace trace : result.diagnostics().actionabilityTrace()) {
            value.append("A|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.sourceEvaluated()).append('|').append(trace.sourceAction()).append('|')
                    .append(trace.tacticalBias()).append('|').append(trace.tacticalActionable()).append('|')
                    .append(formatDouble(trace.tacticalConfidence())).append('|').append(trace.riskState()).append('|')
                    .append(trace.riskCause()).append('|').append(trace.disposition()).append('|')
                    .append(trace.urgency()).append('|').append(trace.style()).append('|').append(trace.reasonCode())
                    .append('|').append(trace.intentType()).append('|').append(trace.intentQuantity()).append('|')
                    .append(formatDouble(trace.intentPrice())).append('|').append(trace.executionAttempted()).append('|')
                    .append(trace.executionAccepted()).append('|').append(trace.immediateFilledVolume()).append('|')
                    .append(trace.committedFillVolume()).append('|').append(trace.cancelledAfterSubmission()).append('\n');
        }
        for (KevinReentryAttributionTrace trace : result.diagnostics().reentryAttributionTrace()) {
            value.append("R|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.sourceEligible()).append('|').append(trace.sourceEvaluated()).append('|')
                    .append(trace.sourceAction()).append('|').append(trace.tacticalBias()).append('|')
                    .append(trace.disposition()).append('|').append(trace.cadenceGate()).append('|')
                    .append(trace.primaryDelayCause()).append('|').append(trace.recheckNotBeforeTick()).append('|')
                    .append(trace.tradeCooldownUntilTick()).append('|').append(trace.rejectionBackoffUntilTick())
                    .append('|').append(trace.executionAttempted()).append('|').append(trace.executionAccepted())
                    .append('|').append(trace.committedFillVolume()).append('|').append(trace.goalTerminalTick()).append('\n');
        }
        for (KevinCadenceTrace trace : result.diagnostics().cadenceTrace()) {
            value.append("C|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.gate()).append('|').append(trace.sourceAllowed()).append('|')
                    .append(trace.sourceEvaluated()).append('|').append(trace.recheckNotBeforeTick()).append('|')
                    .append(trace.tradeCooldownUntilTick()).append('|').append(trace.rejectionBackoffUntilTick())
                    .append('|').append(trace.proposalDisposition()).append('|').append(trace.executionOutcome()).append('\n');
        }
        for (KevinRiskTrace trace : result.diagnostics().riskTrace()) {
            value.append("K|").append(trace.tick()).append('|').append(trace.goalId()).append('|')
                    .append(trace.goalState()).append('|').append(trace.state()).append('|').append(trace.cause())
                    .append('|').append(trace.riskActive()).append('|').append(trace.defensiveRequired()).append('|')
                    .append(trace.recoverySafe()).append('|').append(trace.resolved()).append('|')
                    .append(trace.fallbackActive()).append('|').append(trace.stableTicks()).append('|')
                    .append(trace.pauseAgeTicks()).append('|').append(trace.totalStocks()).append('|')
                    .append(trace.openOrderCount()).append('\n');
        }
        for (RiskPauseInterval interval : result.diagnostics().pauseIntervals()) {
            value.append("P|").append(interval.goalId()).append('|').append(interval.startTick()).append('|')
                    .append(interval.endTick()).append('|').append(interval.riskCause()).append('|')
                    .append(interval.closed()).append('|').append(interval.fallbackActive()).append('\n');
        }
        for (AgentGoal goal : result.goalHistory()) {
            value.append("G|").append(goal.goalId()).append('|').append(goal.goalType()).append('|')
                    .append(goal.state()).append('|').append(goal.createdTick()).append('|')
                    .append(goal.activatedTick()).append('|').append(goal.updatedTick()).append('\n');
        }
        for (GoalProgressObservation observation : result.progressObservations()) {
            value.append("Q|").append(observation.tick()).append('|').append(observation.goalId()).append('|')
                    .append(observation.progressShares()).append('|').append(observation.completed()).append('\n');
        }
        return value.toString();
    }

    private static String transactionFingerprint(RunResult result) {
        return result.transactions().stream()
                .map(transaction -> transaction.tick() + "|" + transaction.buyerName() + "|"
                        + transaction.sellerName() + "|" + formatDouble(transaction.price()) + "|"
                        + transaction.volume() + "|" + transaction.marketOrder() + "|"
                        + transaction.orderType() + "|" + transaction.buyerInitiated())
                .collect(Collectors.joining("\n"));
    }

    private static Fingerprint fingerprint(RunResult result) {
        return new Fingerprint(
                digest(canonicalTrace(result)),
                digest(String.join("\n", result.stateSequence())),
                digest(canonicalDiagnostics(result)),
                digest(transactionFingerprint(result)));
    }

    private static String formatDouble(double value) {
        return Double.isFinite(value) ? String.format(Locale.ROOT, "%.10f", value) : "NaN";
    }

    private static long percentile(List<Long> values, double percentile) {
        if (values == null || values.isEmpty()) return 0;
        int index = Math.max(0, Math.min(values.size() - 1,
                (int) Math.ceil(percentile * values.size()) - 1));
        return values.get(index);
    }

    private static String digest(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : bytes) hex.append(String.format(Locale.ROOT, "%02x", b));
            return hex.toString().substring(0, 16);
        } catch (NoSuchAlgorithmException exception) {
            throw new AssertionError(exception);
        }
    }

    private static double totalCash(StockMarketModel model) {
        return model.getTraderSnapshots().stream()
                .mapToDouble(snapshot -> snapshot.availableFunds + snapshot.frozenFunds).sum();
    }

    private record Distribution(List<Long> values) {
        private int samples() { return values.size(); }
        private double mean() { return values.stream().mapToLong(Long::longValue).average().orElse(0.0); }
        private long min() { return values.isEmpty() ? 0 : values.get(0); }
        private long p50() { return percentile(values, .50); }
        private long p75() { return percentile(values, .75); }
        private long p90() { return percentile(values, .90); }
        private long p95() { return percentile(values, .95); }
        private long max() { return values.isEmpty() ? 0 : values.get(values.size() - 1); }
    }

    private record AttributionSummary(
            List<WaitEpisode> episodes,
            int completedWaitEpisodes,
            Distribution reentry,
            Distribution firstSourceEvaluation,
            Distribution firstCompatible,
            Map<Integer, Integer> horizon,
            Map<KevinReentryDelayCause, Integer> causes,
            long sourceEligibleTicks,
            long sourceEvaluations,
            int minimumGapAfterWait) { }

    private record SourceSummary(
            long sourceEvaluations,
            int ticks,
            long sourceEligibleTicks,
            double sourceEvaluationsPer1000,
            double sourceEvaluationDensityAll,
            double sourceEvaluationDensityEligible,
            int maxConsecutiveSourceTicks,
            int minimumGapAfterWait) { }

    private record SameSignalMetrics(
            int sourceSamples,
            int attemptSamples,
            int sameFingerprintEvaluations,
            int sameFingerprintRepeatedAttempts,
            int sameDirectionRepeatedAttempts,
            double sameFingerprintEvaluationRatio,
            double sameFingerprintRepeatedAttemptRatio,
            double sameDirectionRepeatedAttemptRatio,
            int maxConsecutiveSourceTicks) { }

    private record OpenOrderSummary(double average, long p95, long max) { }

    private record CancellationSummary(
            long acceptedLimitOrders,
            long cancelled,
            double cancelRatio,
            Distribution lifetime,
            long openLimitOrders) { }

    private record OrderSummary(
            long attempts,
            long accepted,
            long fills,
            double attemptsPer1000,
            double acceptedPer1000,
            double fillsPer1000,
            long rolling10Attempts,
            long rolling20Attempts,
            long rolling10Accepted,
            long rolling20Accepted,
            OpenOrderSummary openOrders,
            CancellationSummary cancellations) { }

    private record GoalSummary(
            long created,
            long completed,
            long aborted,
            long failed,
            long paused,
            long resumed,
            Distribution duration,
            long maxNoProgress,
            long stallWarnings,
            long deadWarnings,
            long churn,
            long buildToReduce,
            long reduceToBuild,
            int zeroProgressGoals,
            Map<String, Long> progressByGoal) { }

    private record RiskSummary(
            long pauseCount,
            long resumes,
            Distribution duration,
            long openPauses,
            long fallbacks,
            long defensiveOrders,
            long defensiveFills,
            long longUnresolvedPauses,
            List<RiskPauseInterval> intervals) { }

    private record MarketSummary(
            long transactions,
            long volume,
            double minPrice,
            double maxPrice,
            double endPrice,
            double averageSpread,
            double p95Spread,
            double averageDepth,
            long p95Depth,
            long minDepth,
            long otherRetailFills) { }

    private record Metrics(
            AttributionSummary attribution,
            SourceSummary source,
            SameSignalMetrics sameSignal,
            OrderSummary orders,
            GoalSummary goals,
            RiskSummary risk,
            MarketSummary market,
            double endingCash,
            double endingAssets,
            int endingShares,
            double maxDrawdown) { }

    private record WaitEpisode(
            String goalId,
            GoalType goalType,
            int waitTick,
            int firstSourceEligibleTick,
            int firstSourceEvaluationTick,
            int firstCompatibleTacticalTick,
            int firstAllowedTick,
            int firstIntentTick,
            int firstAcceptedTick,
            int firstFillTick,
            List<KevinReentryAttributionTrace> timeline) { }

    private record RunResult(
            long seed,
            int ticks,
            Variant variant,
            String defaultMode,
            KevinGoalDiagnosticsSnapshot diagnostics,
            List<TransactionObservation> transactions,
            List<String> stateSequence,
            List<GoalProgressObservation> progressObservations,
            List<String> hardViolations,
            long maxCyclesInOneTick,
            long coordinatorCycles,
            int initialInventory,
            double initialCash,
            double endingPrice,
            double endingCash,
            int endingKevinShares,
            List<AgentGoal> goalHistory) { }

    private record GoalProgressObservation(
            int tick, String goalId, long progressShares, boolean completed) { }

    private record TransactionObservation(
            int tick,
            int volume,
            String buyerName,
            String sellerName,
            boolean marketOrder,
            String orderType,
            boolean buyerInitiated,
            boolean kevinBuyer,
            boolean kevinSeller,
            boolean otherRetail,
            double price) { }

    private record Fingerprint(
            String traceHash,
            String stateHash,
            String diagnosticsHash,
            String transactionHash) { }

    private static final class TickClock extends Clock {
        private long millis = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli();

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(millis); }
        @Override public long millis() { return millis; }
    }
}
