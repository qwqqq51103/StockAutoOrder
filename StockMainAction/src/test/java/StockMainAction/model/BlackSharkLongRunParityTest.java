package StockMainAction.model;

import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.strategy.OrderIntent;
import StockMainAction.model.strategy.StrategyExecutionResult;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Phase 2B.4C-C formal Black Shark legacy/candidate parity gate.
 *
 * <p>The harness creates fresh worlds for every pair, uses the same seed and
 * fixed clock, and compares actor-scoped decisions plus the shared market,
 * order, transaction, account, and inventory truth. UUIDs and process-global
 * order ids are deliberately excluded; owned orders use a run-local stable
 * canonical key derived from the production order sequence.</p>
 */
public class BlackSharkLongRunParityTest {
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_HORIZON = 1_500;
    private static final int SOAK_HORIZON = 5_000;
    private static final int STABILITY_HORIZON = 10_000;

    @Test
    public void formalFourSeedMatrixHasFullActorAndWorldParity() {
        for (long seed : FORMAL_SEEDS) {
            PairTrace pair = runPair(seed, FORMAL_HORIZON);
            assertPairParity("seed=" + seed + " horizon=" + FORMAL_HORIZON, pair);
            printSummary("FORMAL", pair.legacy(), pair.candidate());
        }
    }

    @Test
    public void fiveThousandTickBlackSharkSoakHasFullParity() {
        PairTrace pair = runPair(987654L, SOAK_HORIZON);
        assertPairParity("seed=987654 horizon=5000", pair);
        printSummary("SOAK", pair.legacy(), pair.candidate());
    }

    @Test
    public void candidateReplayIsDeterministicAcrossFreshRuns() {
        TraceRun first = runSingle(42L, FORMAL_HORIZON, true);
        TraceRun second = runSingle(42L, FORMAL_HORIZON, true);
        assertTraceEquals("candidate deterministic replay", first, second);
        printSummary("REPLAY", first, second);
    }

    @Test
    public void tenThousandTickCandidateCheckpointRemainsStable() {
        TraceRun candidate = runSingle(987654L, STABILITY_HORIZON, true);
        assertStable(candidate, "candidate seed=987654 horizon=10000");
        printSummary("STABILITY", candidate, candidate);
    }

    private static PairTrace runPair(long seed, int horizon) {
        try (StockMarketModel legacy = new StockMarketModel(seed, CLOCK);
                StockMarketModel candidate = new StockMarketModel(seed, CLOCK)) {
            candidate.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            InstitutionalTraderAI legacyActor = blackSharkActor(legacy);
            InstitutionalTraderAI candidateActor = blackSharkActor(candidate);
            TraceCollector legacyCollector = new TraceCollector(
                    seed, legacy, legacyActor, false);
            TraceCollector candidateCollector = new TraceCollector(
                    seed, candidate, candidateActor, true);
            for (int tick = 0; tick < horizon; tick++) {
                legacy.runSimulationTick();
                candidate.runSimulationTick();
                legacyCollector.capture();
                candidateCollector.capture();
            }
            return new PairTrace(legacyCollector.finish(), candidateCollector.finish());
        }
    }

    private static TraceRun runSingle(long seed, int horizon, boolean candidate) {
        try (StockMarketModel model = new StockMarketModel(seed, CLOCK)) {
            if (candidate) model.setBlackSharkRuntimeMode(BlackSharkRuntimeMode.CANDIDATE);
            TraceCollector collector = new TraceCollector(
                    seed, model, blackSharkActor(model), candidate);
            for (int tick = 0; tick < horizon; tick++) {
                model.runSimulationTick();
                collector.capture();
            }
            return collector.finish();
        }
    }

    private static InstitutionalTraderAI blackSharkActor(StockMarketModel model) {
        return model.getInstitutionalInvestors().stream()
                .filter(actor -> actor.getInstitutionType() == InstitutionalTraderAI.Type.FOREIGN)
                .filter(actor -> "外資 1".equals(actor.getDisplayName()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("FOREIGN_1 / 外資 1 actor is missing"));
    }

    private static void assertPairParity(String label, PairTrace pair) {
        assertEquals(label + " tick count", pair.legacy().ticks().size(),
                pair.candidate().ticks().size());
        assertEquals(label + " stable identity", pair.legacy().actorIdentity(),
                pair.candidate().actorIdentity());
        assertEquals(label + " legacy event binding", "FOREIGN_1",
                pair.legacy().legacyActorType());
        assertEquals(label + " candidate event binding", "FOREIGN_1",
                pair.candidate().legacyActorType());
        assertEquals(label + " initial inventory", pair.legacy().initialInventory(),
                pair.candidate().initialInventory());

        for (int i = 0; i < pair.legacy().ticks().size(); i++) {
            TickTrace left = pair.legacy().ticks().get(i);
            TickTrace right = pair.candidate().ticks().get(i);
            assertEquals(label + " tick", left.tick(), right.tick());
            assertEquals(label + " decision fingerprint tick=" + left.tick(),
                    left.decisionFingerprint(), right.decisionFingerprint());
            assertEquals(label + " cadence fingerprint tick=" + left.tick(),
                    left.cadenceFingerprint(), right.cadenceFingerprint());
            assertEquals(label + " cancellation fingerprint tick=" + left.tick(),
                    left.cancellationFingerprint(), right.cancellationFingerprint());
            assertEquals(label + " order intent fingerprint tick=" + left.tick(),
                    left.orderIntentFingerprint(), right.orderIntentFingerprint());
            assertEquals(label + " owned open orders tick=" + left.tick(),
                    left.ownedOpenOrdersFingerprint(), right.ownedOpenOrdersFingerprint());
            assertEquals(label + " transaction fingerprint tick=" + left.tick(),
                    left.transactionFingerprint(), right.transactionFingerprint());
            assertEquals(label + " account tick=" + left.tick(),
                    left.account(), right.account());
            assertEquals(label + " market fingerprint tick=" + left.tick(),
                    left.marketFingerprint(), right.marketFingerprint());
            assertEquals(label + " other institutional actors tick=" + left.tick(),
                    left.otherInstitutionalFingerprint(), right.otherInstitutionalFingerprint());
            assertEquals(label + " market inventory tick=" + left.tick(),
                    left.marketInventory(), right.marketInventory());
            assertStableTick(left, label + " legacy tick=" + left.tick());
            assertStableTick(right, label + " candidate tick=" + right.tick());
        }

        assertEquals(label + " decision hash", pair.legacy().decisionHash(),
                pair.candidate().decisionHash());
        assertEquals(label + " order hash", pair.legacy().orderIntentHash(),
                pair.candidate().orderIntentHash());
        assertEquals(label + " cancellation hash", pair.legacy().cancellationHash(),
                pair.candidate().cancellationHash());
        assertEquals(label + " cadence hash", pair.legacy().cadenceHash(),
                pair.candidate().cadenceHash());
        assertEquals(label + " transaction hash", pair.legacy().transactionHash(),
                pair.candidate().transactionHash());
        assertEquals(label + " account hash", pair.legacy().accountHash(),
                pair.candidate().accountHash());
        assertEquals(label + " market hash", pair.legacy().marketHash(),
                pair.candidate().marketHash());
        assertEquals(label + " source evaluation count", pair.legacy().sourceEvaluations(),
                pair.candidate().sourceEvaluations());
        assertEquals(label + " decision count", pair.legacy().decisionCount(),
                pair.candidate().decisionCount());
        assertEquals(label + " execution attempt count", pair.legacy().executionAttempts(),
                pair.candidate().executionAttempts());
        assertEquals(label + " accepted execution count", pair.legacy().acceptedExecutions(),
                pair.candidate().acceptedExecutions());
        assertEquals(label + " rejected execution count", pair.legacy().rejectedExecutions(),
                pair.candidate().rejectedExecutions());
        assertEquals(label + " cancellation attempt count", pair.legacy().cancellationAttempts(),
                pair.candidate().cancellationAttempts());
        assertEquals(label + " actual cancellation count", pair.legacy().actualCancellations(),
                pair.candidate().actualCancellations());
        assertEquals(label + " partial execution count", pair.legacy().partialExecutions(),
                pair.candidate().partialExecutions());
        assertEquals(label + " full execution count", pair.legacy().fullExecutions(),
                pair.candidate().fullExecutions());
    }

    private static void assertTraceEquals(String label, TraceRun first, TraceRun second) {
        assertEquals(label + " decision hash", first.decisionHash(), second.decisionHash());
        assertEquals(label + " cadence hash", first.cadenceHash(), second.cadenceHash());
        assertEquals(label + " cancellation hash", first.cancellationHash(), second.cancellationHash());
        assertEquals(label + " order hash", first.orderIntentHash(), second.orderIntentHash());
        assertEquals(label + " transaction hash", first.transactionHash(), second.transactionHash());
        assertEquals(label + " account hash", first.accountHash(), second.accountHash());
        assertEquals(label + " market hash", first.marketHash(), second.marketHash());
        assertEquals(label + " tick count", first.ticks().size(), second.ticks().size());
        for (int i = 0; i < first.ticks().size(); i++) {
            TickTrace left = first.ticks().get(i);
            TickTrace right = second.ticks().get(i);
            assertEquals(label + " tick=" + left.tick(), left.fullFingerprint(),
                    right.fullFingerprint());
        }
        assertStable(first, label);
        assertStable(second, label);
    }

    private static void assertStable(TraceRun run, String label) {
        assertTrue(label + " must contain ticks", !run.ticks().isEmpty());
        for (TickTrace tick : run.ticks()) assertStableTick(tick, label);
    }

    private static void assertStableTick(TickTrace tick, String label) {
        assertTrue(label + " price must be finite and positive", tick.price() > 0.0
                && Double.isFinite(tick.price()));
        AccountSnapshot account = tick.account();
        assertTrue(label + " available cash must be non-negative", account.availableCashCents() >= 0);
        assertTrue(label + " frozen cash must be non-negative", account.frozenCashCents() >= 0);
        assertTrue(label + " available shares must be non-negative", account.availableStocks() >= 0);
        assertTrue(label + " frozen shares must be non-negative", account.frozenStocks() >= 0);
        assertTrue(label + " owned orders must remain positive", tick.ownedOrderStateValid());
        assertTrue(label + " transaction count must be non-negative", tick.transactionCount() >= 0);
    }

    private static void printSummary(String kind, TraceRun first, TraceRun second) {
        TickTrace ending = first.ticks().get(first.ticks().size() - 1);
        AccountSnapshot account = ending.account();
        double endingCash = account.totalCashCents() / 100.0;
        int endingShares = account.totalStocks();
        double endingAssets = endingCash + endingShares * ending.price();
        System.out.println("BLACK_SHARK_" + kind
                + " seed=" + first.seed()
                + " horizon=" + first.horizon()
                + " decisionHash=" + first.decisionHash()
                + " cadenceHash=" + first.cadenceHash()
                + " orderHash=" + first.orderIntentHash()
                + " cancellationHash=" + first.cancellationHash()
                + " transactionHash=" + first.transactionHash()
                + " accountHash=" + first.accountHash()
                + " marketHash=" + first.marketHash()
                + " sourceEvaluations=" + first.sourceEvaluations()
                + " decisions=" + first.decisionCount()
                + " actions=" + decisionActionCounts(first)
                + " noOps=" + decisionNoOpCount(first)
                + " executions=" + first.executionAttempts()
                + " intentSides=" + intentSideCounts(first)
                + " intentTypes=" + intentTypeCounts(first)
                + " accepted=" + first.acceptedExecutions()
                + " rejected=" + first.rejectedExecutions()
                + " cancelAttempts=" + first.cancellationAttempts()
                + " cancelled=" + first.actualCancellations()
                + " partialExecutions=" + first.partialExecutions()
                + " fullExecutions=" + first.fullExecutions()
                + " fillResults=" + (first.partialExecutions() + first.fullExecutions())
                + " endingCash=" + format(endingCash)
                + " endingAvailableCash=" + format(account.availableCashCents() / 100.0)
                + " endingFrozenCash=" + format(account.frozenCashCents() / 100.0)
                + " endingShares=" + endingShares
                + " endingAvailableShares=" + account.availableStocks()
                + " endingFrozenShares=" + account.frozenStocks()
                + " endingAssets=" + format(endingAssets)
                + " finalPrice=" + format(first.ticks().get(first.ticks().size() - 1).price())
                + " finalTransactions=" + second.ticks().get(second.ticks().size() - 1).transactionCount());
    }

    private static String decisionActionCounts(TraceRun run) {
        return "BUY=" + countDecisionAction(run, "BUY")
                + ",SELL=" + countDecisionAction(run, "SELL")
                + ",HOLD=" + countDecisionAction(run, "HOLD");
    }

    private static long countDecisionAction(TraceRun run, String action) {
        return run.ticks().stream()
                .map(TickTrace::decisionFingerprint)
                .filter(fingerprint -> !"NONE".equals(fingerprint))
                .map(fingerprint -> fingerprint.split(":", 4))
                .filter(tokens -> tokens.length > 1 && action.equals(tokens[1]))
                .count();
    }

    private static long decisionNoOpCount(TraceRun run) {
        return run.ticks().stream()
                .map(TickTrace::decisionFingerprint)
                .filter(fingerprint -> !"NONE".equals(fingerprint))
                .map(fingerprint -> fingerprint.split(":", 4))
                .filter(tokens -> tokens.length > 2 && "false".equals(tokens[2]))
                .count();
    }

    private static String intentSideCounts(TraceRun run) {
        return "BUY=" + countIntentToken(run, 0, "BUY")
                + ",SELL=" + countIntentToken(run, 0, "SELL");
    }

    private static String intentTypeCounts(TraceRun run) {
        return "MARKET=" + countIntentToken(run, 1, "MARKET")
                + ",LIMIT=" + countIntentToken(run, 1, "LIMIT")
                + ",FOK=" + countIntentToken(run, 1, "FOK");
    }

    private static long countIntentToken(TraceRun run, int index, String expected) {
        return run.ticks().stream()
                .map(TickTrace::orderIntentFingerprint)
                .filter(fingerprint -> !"NONE".equals(fingerprint))
                .map(fingerprint -> fingerprint.split(":", 4))
                .filter(tokens -> tokens.length > index && expected.equals(tokens[index]))
                .count();
    }

    private record PairTrace(TraceRun legacy, TraceRun candidate) { }

    private static final class TraceCollector {
        private final long seed;
        private final StockMarketModel model;
        private final InstitutionalTraderAI actor;
        private final boolean candidate;
        private final int initialInventory;
        private final Map<Long, Integer> canonicalOrderKeys = new HashMap<>();
        private final List<TickTrace> ticks = new ArrayList<>();
        private int nextOrderKey = 1;
        private long cancellationAttempts;
        private long actualCancellations;
        private long partialExecutions;
        private long fullExecutions;

        private TraceCollector(long seed, StockMarketModel model,
                InstitutionalTraderAI actor, boolean candidate) {
            this.seed = seed;
            this.model = Objects.requireNonNull(model, "model");
            this.actor = Objects.requireNonNull(actor, "actor");
            this.candidate = candidate;
            this.initialInventory = model.calculateMarketInventory();
        }

        private void capture() {
            InstitutionalTraderAI.RuntimeTrace trace = actor.runtimeTrace();
            InstitutionalLegacyCadenceAdapter.Gate gate = trace.cadenceGate();
            if (gate != null) {
                cancellationAttempts += gate.cancellationAttempts().size();
                actualCancellations += gate.cancellationAttempts().stream()
                        .filter(InstitutionalLegacyCadenceAdapter.CancellationTrace::cancelResult)
                        .count();
            }
            if (trace.executionResult() != null && trace.executionResult().execution() != null) {
                if (trace.executionResult().execution().isPartiallyFilled()) partialExecutions++;
                if (trace.executionResult().execution().isFilled()) fullExecutions++;
            }
            InstitutionalOpenOrderSnapshot openOrders =
                    InstitutionalOpenOrderSnapshot.ownedBy(model.getOrderBook(), actor);
            String ownedOrders = ownedOrderFingerprint(openOrders);
            String transactions = transactionFingerprint(model.getTransactionHistory(), actor);
            String otherActors = otherInstitutionalFingerprint();
            AccountSnapshot account = actor.getAccount().snapshot();
            ticks.add(new TickTrace(
                    model.getTimeStep(),
                    trace.sourceEvaluated(),
                    trace.decision() == null ? "NONE" : decisionFingerprint(trace.decision()),
                    gate == null ? "NONE" : gateFingerprint(gate),
                    gate == null ? "NONE" : cancellationFingerprint(gate),
                    trace.intent() == null ? "NONE" : orderIntentFingerprint(trace.intent(), trace.executionResult()),
                    ownedOrders,
                    transactions,
                    account,
                    marketFingerprint(model),
                    otherActors,
                    model.getStock().getPrice(),
                    model.getTransactionHistory().size(),
                    ownedOrderStateValid(openOrders),
                    model.calculateMarketInventory()));
        }

        private String ownedOrderFingerprint(InstitutionalOpenOrderSnapshot snapshot) {
            return snapshot.allOrders().stream()
                    .map(order -> canonicalOrderKey(order.sequence()) + ":" + order.side()
                            + ":" + order.type() + ":" + format(order.price())
                            + ":" + order.originalVolume() + ":" + order.remainingVolume()
                            + ":" + order.status())
                    .sorted()
                    .reduce((left, right) -> left + ";" + right)
                    .orElse("");
        }

        private String canonicalOrderKey(long sequence) {
            return "BS-ORDER-" + canonicalOrderKeys.computeIfAbsent(sequence,
                    ignored -> nextOrderKey++);
        }

        private String cancellationFingerprint(InstitutionalLegacyCadenceAdapter.Gate gate) {
            return gate.cancellationAttempts().stream()
                    .map(attempt -> canonicalOrderKey(attempt.orderSequence()) + ":"
                            + attempt.tick() + ":" + attempt.side() + ":" + attempt.orderType()
                            + ":" + attempt.ageTicks() + ":" + format(attempt.priceDistance())
                            + ":eligible=" + attempt.eligible()
                            + ":gate=" + attempt.cancellationGateOpened()
                            + ":result=" + attempt.cancelResult()
                            + ":remaining=" + attempt.remainingVolume())
                    .reduce((left, right) -> left + ";" + right)
                    .orElse("");
        }

        private String otherInstitutionalFingerprint() {
            return model.getInstitutionalInvestors().stream()
                    .filter(investor -> investor != actor)
                    .map(investor -> investor.getInstitutionType() + ":"
                            + investor.getDisplayName() + ":"
                            + accountFingerprint(investor.getAccount().snapshot()) + ":"
                            + investor.getStatus())
                    .reduce((left, right) -> left + ";" + right)
                    .orElse("");
        }

        private TraceRun finish() {
            long sourceEvaluations = ticks.stream().filter(TickTrace::sourceEvaluated).count();
            long decisions = ticks.stream().filter(tick -> !"NONE".equals(tick.decisionFingerprint())).count();
            long executions = ticks.stream().filter(tick -> !"NONE".equals(tick.orderIntentFingerprint())).count();
            long accepted = ticks.stream().filter(tick -> tick.orderIntentFingerprint().contains("accepted=true")).count();
            long rejected = ticks.stream().filter(tick -> tick.orderIntentFingerprint().contains("accepted=false")).count();
            return new TraceRun(
                    candidate ? "CANDIDATE" : "LEGACY",
                    seed,
                    ticks.size(),
                    actor.getDisplayName(),
                    actor.getTraderType().equals("FOREIGN") ? "FOREIGN_1" : actor.getTraderType(),
                    initialInventory,
                    List.copyOf(ticks),
                    sourceEvaluations,
                    decisions,
                    executions,
                    accepted,
                    rejected,
                    cancellationAttempts,
                    actualCancellations,
                    partialExecutions,
                    fullExecutions,
                    hash(ticks, TickTrace::decisionFingerprint),
                    hash(ticks, TickTrace::cadenceFingerprint),
                    hash(ticks, TickTrace::cancellationFingerprint),
                    hash(ticks, TickTrace::orderIntentFingerprint),
                    hash(ticks, TickTrace::transactionFingerprint),
                    hash(ticks, tick -> accountFingerprint(tick.account())),
                    hash(ticks, TickTrace::marketFingerprint));
        }

    }

    private record TraceRun(
            String mode,
            long seed,
            int horizon,
            String actorIdentity,
            String legacyActorType,
            int initialInventory,
            List<TickTrace> ticks,
            long sourceEvaluations,
            long decisionCount,
            long executionAttempts,
            long acceptedExecutions,
            long rejectedExecutions,
            long cancellationAttempts,
            long actualCancellations,
            long partialExecutions,
            long fullExecutions,
            String decisionHash,
            String cadenceHash,
            String cancellationHash,
            String orderIntentHash,
            String transactionHash,
            String accountHash,
            String marketHash) { }

    private record TickTrace(
            int tick,
            boolean sourceEvaluated,
            String decisionFingerprint,
            String cadenceFingerprint,
            String cancellationFingerprint,
            String orderIntentFingerprint,
            String ownedOpenOrdersFingerprint,
            String transactionFingerprint,
            AccountSnapshot account,
            String marketFingerprint,
            String otherInstitutionalFingerprint,
            double price,
            int transactionCount,
            boolean ownedOrderStateValid,
            int marketInventory) {
        private String fullFingerprint() {
            return tick + "|" + sourceEvaluated + "|" + decisionFingerprint + "|"
                    + cadenceFingerprint + "|" + cancellationFingerprint + "|"
                    + orderIntentFingerprint + "|" + ownedOpenOrdersFingerprint + "|"
                    + transactionFingerprint + "|" + accountFingerprint(account) + "|"
                    + marketFingerprint + "|" + otherInstitutionalFingerprint + "|"
                    + format(price) + "|" + transactionCount + "|" + ownedOrderStateValid
                    + "|" + marketInventory;
        }
    }

    private static String gateFingerprint(InstitutionalLegacyCadenceAdapter.Gate gate) {
        return gate.sourceAllowed() + ":" + gate.reasonCode() + ":"
                + gate.cooldownBefore() + ":" + gate.cooldownAfterEntry() + ":"
                + gate.cancellationGateOpened() + ":" + gate.cancelledOrderCount()
                + ":randomDraws=" + gate.randomDrawCount();
    }

    private static String decisionFingerprint(InstitutionalDecision decision) {
        return decision.scoredDirection() + ":" + decision.action() + ":"
                + decision.actionable() + ":score=" + format(decision.score())
                + ":quantity=" + decision.quantity() + ":ratio=" + format(decision.quantityRatio())
                + ":order=" + decision.orderType() + ":price=" + format(decision.price())
                + ":offset=" + decision.priceOffsetTicks() + ":cooldown="
                + decision.cooldownTicks() + ":commit=" + decision.cooldownCommit()
                + ":eventSuppressed=" + decision.eventSuppressed()
                + ":draws=" + decision.randomDrawCount() + ":reason=" + decision.reason();
    }

    private static String orderIntentFingerprint(OrderIntent intent, StrategyExecutionResult result) {
        StringBuilder fingerprint = new StringBuilder()
                .append(intent.side()).append(':').append(intent.type()).append(':')
                .append(intent.quantity()).append(':').append(format(intent.price()))
                .append(":accepted=").append(result != null && result.accepted())
                .append(":failure=").append(result == null ? "" : result.failureReason());
        if (result != null && result.submission() != null) {
            fingerprint.append(":submissionAccepted=").append(result.submission().accepted())
                    .append(":submissionFailure=").append(result.submission().failureReason());
        }
        if (result != null && result.execution() != null) {
            fingerprint.append(":filled=").append(result.execution().filledVolume())
                    .append(":requested=").append(result.execution().requestedVolume())
                    .append(":avgPrice=").append(format(result.execution().averagePrice()))
                    .append(":executionFailure=").append(result.execution().failureReason());
        }
        return fingerprint.toString();
    }

    private static String transactionFingerprint(List<Transaction> transactions,
            InstitutionalTraderAI actor) {
        StringBuilder raw = new StringBuilder();
        for (Transaction transaction : transactions) {
            if (raw.length() > 0) raw.append(';');
            raw.append(transaction.getBuyerName()).append(':').append(transaction.getSellerName())
                    .append(':').append(transaction.getOrderType()).append(':')
                    .append(format(transaction.getPrice())).append(':').append(transaction.getVolume())
                    .append(":buyerInitiated=").append(transaction.isBuyerInitiated())
                    .append(":blackShark=")
                    .append(isActor(transaction.getBuyer(), actor)
                            || isActor(transaction.getSeller(), actor));
        }
        return hashText(raw.toString());
    }

    private static boolean isActor(StockMainAction.model.core.Trader trader,
            InstitutionalTraderAI actor) {
        return trader == actor || (trader != null && actor.getDisplayName().equals(trader.getDisplayName()));
    }

    private static String marketFingerprint(StockMarketModel model) {
        List<Transaction> transactions = model.getTransactionHistory();
        Transaction last = transactions.isEmpty() ? null : transactions.get(transactions.size() - 1);
        return format(model.getStock().getPrice()) + ":transactions=" + transactions.size()
                + ":last=" + (last == null ? "NONE" : format(last.getPrice()) + ":" + last.getVolume())
                + ":inventory=" + model.calculateMarketInventory();
    }

    private static boolean ownedOrderStateValid(InstitutionalOpenOrderSnapshot snapshot) {
        return snapshot.allOrders().stream().allMatch(order ->
                order.originalVolume() > 0
                        && order.remainingVolume() > 0
                        && order.remainingVolume() <= order.originalVolume()
                        && Double.isFinite(order.price()) && order.price() > 0.0);
    }

    private static String accountFingerprint(AccountSnapshot account) {
        return account.availableCashCents() + ":" + account.frozenCashCents() + ":"
                + account.availableStocks() + ":" + account.frozenStocks();
    }

    private static String hash(List<TickTrace> ticks,
            java.util.function.Function<TickTrace, String> projection) {
        StringBuilder input = new StringBuilder();
        for (TickTrace tick : ticks) input.append(projection.apply(tick)).append('\n');
        return hashText(input.toString());
    }

    private static String hashText(String input) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(digest.length * 2);
            for (byte value : digest) result.append(String.format(Locale.ROOT, "%02x", value));
            return result.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError("SHA-256 is unavailable", e);
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.10f", value);
    }
}
