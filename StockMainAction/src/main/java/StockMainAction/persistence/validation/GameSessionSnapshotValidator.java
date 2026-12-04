package StockMainAction.persistence.validation;

import StockMainAction.model.account.AccountOperation;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.ShadowGoalState;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalDecisionReason;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.BeliefRuntimeMode;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.random.RngStreamState;
import StockMainAction.persistence.capture.SnapshotCaptureException;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Cross-section validation for the detached Phase 2F.2A snapshot schema.
 *
 * <p>This validator is deliberately DTO-only. It never consults a live model,
 * repairs a value, evaluates a policy, or changes a snapshot. A malformed
 * capture therefore fails explicitly instead of being converted into a
 * partial or default snapshot.</p>
 */
public final class GameSessionSnapshotValidator {
    private static final String BOUNDARY = "POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY";
    private static final Set<String> ACTIVE_ORDER_STATUSES = Set.of(
            OrderStatus.NEW.name(), OrderStatus.OPEN.name(), OrderStatus.PARTIALLY_FILLED.name());
    private static final Set<String> IMPORTANT_ACTORS = Set.of(
            "actor.lin_guo_xiong",
            "actor.black_shark_capital",
            "actor.yongsheng_investment",
            "actor.alpha_trading",
            "actor.kevin",
            "actor.lao_wang");

    private GameSessionSnapshotValidator() { }

    /** Validates one complete, immutable continuation snapshot. */
    public static void validate(GameSessionSnapshot snapshot) {
        if (snapshot == null) fail("snapshot", "snapshot is null");
        check(snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION
                        || snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2,
                "schemaVersion", "unsupported schema version " + snapshot.schemaVersion());
        check((snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2)
                        == (snapshot.laoWangDepthV2Continuation() != null),
                "laoWangDepthV2Continuation", "extension is required exactly for schema 2");

        validateSession(snapshot);
        validateWorldAndAnalytics(snapshot);
        IdentityIndex index = validateIdentitiesAndAccounts(snapshot);
        if (snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            validateLaoWangDepthV2(snapshot, index);
        }
        validateOrders(snapshot, index);
        validateJournal(snapshot, index);
        validateRng(snapshot);
        validateEvents(snapshot);
        validateActorRuntimes(snapshot, index);
        validateGoalsBeliefsRisk(snapshot, index);
        validatePending(snapshot, index);
    }

    /** Checks the exact actor bundle without consulting or changing a live model. */
    private static void validateLaoWangDepthV2(GameSessionSnapshot snapshot, IdentityIndex index) {
        var extension = snapshot.laoWangDepthV2Continuation();
        var state = extension.state();
        var belief = state.beliefState();
        var engine = belief.engineContinuation();
        var compatibility = state.compatibilityState();
        var aware = state.goalAwareState();
        var coordinator = aware.coordinatorState();
        long tick = snapshot.session().tick();
        String actorId = extension.actorId();
        String symbol = extension.symbol();
        GameSessionSnapshot.AccountSnapshot account = snapshot.accounts().stream()
                .filter(item -> actorId.equals(item.ownerId())).findFirst().orElse(null);
        check(account != null, "accounts.actor.lao_wang", "actor account is required");
        if (account != null) {
            AccountSnapshot progressAccount = new AccountSnapshot(account.availableCashCents(),
                    account.frozenCashCents(), account.availableShares(), account.frozenShares());
            validateGoalProgressAgainstAccount(compatibility.currentGoal(), compatibility.progress(),
                    progressAccount, "laoWangDepthV2Continuation.compatibilityState.progress");
            validateGoalProgressAgainstAccount(aware.currentGoal(), aware.lastProgress(),
                    progressAccount, "laoWangDepthV2Continuation.goalAwareState.lastProgress");
        }
        check(extension.version() == GameSessionSnapshot.LaoWangDepthV2Continuation.CURRENT_VERSION,
                "laoWangDepthV2Continuation.version", "unsupported extension version");
        check(state.version() == LaoWangRuntime.ContinuationState.CURRENT_VERSION,
                "laoWangDepthV2Continuation.state.version", "unsupported actor continuation version");
        check(LaoWangRuntime.ACTOR_ID.equals(actorId),
                "laoWangDepthV2Continuation.actorId", "unexpected actor");
        knownActor(actorId, index, "laoWangDepthV2Continuation.actorId");
        check(symbol.equals(snapshot.world().symbol()),
                "laoWangDepthV2Continuation.symbol", "symbol differs from world");
        check(state.simulationTick() == tick,
                "laoWangDepthV2Continuation.state.simulationTick", "tick differs from session");
        check(state.actorDepthV2EverRequested() && belief.depthV2EverRequested(),
                "laoWangDepthV2Continuation.state.actorDepthV2EverRequested",
                "schema 2 requires the actor and belief V2 sticky latches");
        check(state.actorDepthV2EverRequested() == belief.depthV2EverRequested(),
                "laoWangDepthV2Continuation.state.actorDepthV2EverRequested", "actor latches differ");
        check(!state.loadedV1OriginGuarded() && !state.goalShadowActive(),
                "laoWangDepthV2Continuation.state", "V1 origin or active Goal shadow is not supported");
        check(allowedDepthV2Mode(belief.activeMode()) && allowedDepthV2Mode(belief.requestedMode()),
                "laoWangDepthV2Continuation.state.beliefState", "unsupported belief mode");
        check((belief.activeMode() != BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2
                        && belief.requestedMode() != BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2)
                        || state.actorDepthV2EverRequested(),
                "laoWangDepthV2Continuation.state.beliefState", "V2 mode requires actor sticky latch");
        check(aware.active() == (belief.activeMode() == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2),
                "laoWangDepthV2Continuation.state.goalAwareState.active", "active mode differs");
        check(!aware.active() || !state.compatibilityGoalHandoffActive(),
                "laoWangDepthV2Continuation.state", "active Goal-aware mode conflicts with handoff");
        check(!state.compatibilityGoalHandoffActive() || compatibility.goalAwarePath(),
                "laoWangDepthV2Continuation.state", "handoff lacks compatibility Goal-aware path");
        check(engine != null && engine.version() == ActorBeliefEngine.ContinuationState.CURRENT_VERSION,
                "laoWangDepthV2Continuation.state.beliefState.engineContinuation", "exact belief state is required");
        check(actorId.equals(engine.actorId()) && actorId.equals(belief.currentView().ownerActorId())
                        && actorId.equals(compatibility.actorId()) && actorId.equals(aware.actorId())
                        && actorId.equals(coordinator.actorId())
                        && actorId.equals(state.supportState().snapshot().actorAgentId()),
                "laoWangDepthV2Continuation.actorId", "nested actor owner differs");
        check(symbol.equals(compatibility.symbol()) && symbol.equals(aware.symbol())
                        && symbol.equals(coordinator.symbol()),
                "laoWangDepthV2Continuation.symbol", "nested actor symbol differs");
        check(engine.lastUpdateTick() == belief.lastUpdateTick()
                        && engine.updateCount() == belief.updateCount()
                        && engine.duplicateUpdateCount() == belief.duplicateUpdateCount(),
                "laoWangDepthV2Continuation.state.beliefState", "belief engine counters differ");
        check(belief.lastObservationTick() >= -1 && belief.lastUpdateTick() >= -1
                        && belief.lastObservationTick() >= belief.lastUpdateTick()
                        && belief.lastObservationTick() <= tick && belief.lastUpdateTick() <= tick
                        && (belief.lastUpdateTick() < 0 || belief.updateCount() > 0
                                && belief.updateCount() - 1 <= belief.lastUpdateTick())
                        && belief.currentView().observedTick() <= tick,
                "laoWangDepthV2Continuation.state.beliefState", "invalid belief clock");
        check(aware.lastGoalEvaluationTick() <= tick && aware.lastRecordedDecisionTick() <= tick
                        && aware.lastRiskTick() <= tick && coordinator.lastEvaluatedTick() <= tick
                        && (aware.riskState().lastEvaluationTick() == Integer.MIN_VALUE
                                || aware.riskState().lastEvaluationTick() <= tick)
                        && compatibility.lastTerminalTick() <= tick
                        && state.lifecycleState().lastEvaluatedTick() <= tick
                        && state.supportState().lastSourceEvaluationTick() <= tick,
                "laoWangDepthV2Continuation.state", "nested clock is ahead of session");
        for (var observation : belief.currentTickQueue()) {
            check(observation.tick() <= tick,
                    "laoWangDepthV2Continuation.state.beliefState.currentTickQueue", "observation is in the future");
        }
        for (var observation : belief.nextTickQueue()) {
            check(observation.tick() <= tick,
                    "laoWangDepthV2Continuation.state.beliefState.nextTickQueue", "observation is in the future");
        }
        // Reuse the actor-owned validation against detached DTOs before a model is allocated.
        // These temporary validators have no account, market, clock, or live-session ownership.
        try {
            new StockMainAction.model.agent.LaoWangBeliefRuntime(actorId)
                    .validateContinuationState(belief);
            StockMainAction.model.agent.NamedAgentRuntime.validateExactContinuationState(
                    actorId, symbol, compatibility);
            var identity = new StockMainAction.model.agent.AgentIdentity(
                    actorId, actorId, actorId, actorId, actorId, true, actorId);
            new StockMainAction.model.agent.LaoWangGoalAwareRuntime(identity, symbol,
                    new StockMainAction.model.agent.policy.LaoWangGoalPolicyAdapter(),
                    new StockMainAction.model.agent.policy.LaoWangRiskPolicyAdapter())
                    .validateExactContinuationState(aware);
            new StockMainAction.model.agent.LaoWangRuntimeSupport(actorId)
                    .validateContinuationState(state.supportState(), tick);
        } catch (RuntimeException exception) {
            fail("laoWangDepthV2Continuation.state", "actor owner invariants: " + exception.getMessage());
        }
        validateLaoWangProjections(snapshot, state);
    }

    /** Existing V1-compatible projections are mirrors of the schema-2 actor bundle. */
    private static void validateLaoWangProjections(
            GameSessionSnapshot snapshot, LaoWangRuntime.ContinuationState state) {
        String actorId = LaoWangRuntime.ACTOR_ID;
        GameSessionSnapshot.ActorRuntimeSnapshot runtime = snapshot.actorRuntimes().stream()
                .filter(item -> actorId.equals(item.actorId())).findFirst().orElse(null);
        GameSessionSnapshot.GoalBeliefRiskSnapshot projection = snapshot.goalBeliefRisk().stream()
                .filter(item -> actorId.equals(item.actorId())).findFirst().orElse(null);
        check(runtime != null, "actorRuntimes.actor.lao_wang", "actor projection is required");
        check(projection != null, "goalBeliefRisk.actor.lao_wang", "Goal/belief projection is required");
        var account = snapshot.accounts().stream().filter(item -> actorId.equals(item.ownerId()))
                .findFirst().orElse(null);
        check(account != null, "accounts.actor.lao_wang", "actor account is required");
        var expectedProjection = StockMainAction.persistence.capture.GameSessionSnapshotService
                .projectLaoWangDepthV2(state, account);
        check(expectedProjection.equals(projection), "laoWangDepthV2Continuation.projections",
                "Goal, evidence, risk, pending Goal, progress or belief mirror differs");

        var belief = state.beliefState();
        var expectedPending = java.util.stream.Stream.concat(belief.currentTickQueue().stream(),
                        belief.nextTickQueue().stream()).map(item -> projectOwnExecution(actorId, item))
                .collect(java.util.stream.Collectors.groupingBy(
                        java.util.function.Function.identity(), java.util.stream.Collectors.counting()));
        var actualPending = snapshot.pendingObservations().stream()
                .filter(item -> actorId.equals(item.actorId()))
                .collect(java.util.stream.Collectors.groupingBy(
                        java.util.function.Function.identity(), java.util.stream.Collectors.counting()));
        check(expectedPending.equals(actualPending), "pendingObservations.actor.lao_wang",
                "pending observation mirror differs");
        String expectedMode = state.runtimeMode().name() + "|" + belief.activeMode().name();
        check(expectedMode.equals(runtime.activeMode()) && expectedMode.equals(projection.activeMode()),
                "laoWangDepthV2Continuation.projections.activeMode",
                "mode projections differ: " + expectedMode + ", "
                        + runtime.activeMode() + ", " + projection.activeMode());
        check(belief.activeMode().name().equals(projection.beliefRuntime().activeMode())
                        && belief.requestedMode().name().equals(projection.beliefRuntime().requestedMode())
                        && belief.lastObservationTick() == projection.beliefRuntime().lastObservationTick()
                        && belief.lastUpdateTick() == projection.beliefRuntime().lastUpdateTick()
                        && belief.updateCount() == projection.beliefRuntime().updateCount()
                        && belief.duplicateUpdateCount() == projection.beliefRuntime().duplicateUpdateCount()
                        && belief.trace().stream().map(item -> item.beliefFingerprint()).toList()
                                .equals(projection.beliefRuntime().traceFingerprints()),
                "laoWangDepthV2Continuation.projections.beliefRuntime", "belief runtime projection differs");

        List<GameSessionSnapshot.BeliefStateSnapshot> expectedBeliefs = belief.currentView().snapshots()
                .entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(key -> key.qualifiedId())))
                .map(entry -> {
                    var item = entry.getValue();
                    List<String> contributors = item.contributors().stream()
                            .map(contributor -> contributor.category().name() + "/"
                                    + contributor.source().name() + "/" + contributor.provenanceKey()
                                    + "@" + contributor.observedTick() + ":"
                                    + contributor.signedContribution())
                            .toList();
                    return new GameSessionSnapshot.BeliefStateSnapshot(
                            item.key().qualifiedId(), item.key().subject().toString(),
                            item.key().proposition().qualifiedId(), item.key().proposition().category(),
                            item.stance().name(), item.confidence(), item.lifecycle().name(),
                            item.firstObservedTick(), item.lastEvidenceTick(),
                            item.lastContradictedTick(), contributors);
                }).toList();
        check(expectedBeliefs.equals(projection.beliefRuntime().beliefs()),
                "laoWangDepthV2Continuation.projections.beliefs", "belief entries differ");
        List<GameSessionSnapshot.PendingObservationSnapshot> expectedCurrent = belief.currentTickQueue()
                .stream().map(item -> projectOwnExecution(actorId, item)).toList();
        List<GameSessionSnapshot.PendingObservationSnapshot> expectedNext = belief.nextTickQueue()
                .stream().map(item -> projectOwnExecution(actorId, item)).toList();
        check(expectedCurrent.equals(projection.beliefRuntime().currentTickQueue())
                        && expectedNext.equals(projection.beliefRuntime().nextTickQueue()),
                "laoWangDepthV2Continuation.projections.ownExecutionQueues",
                "ordered belief queues differ");

        boolean goalAware = belief.activeMode() == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2;
        var currentGoal = goalAware ? state.goalAwareState().currentGoal()
                : state.compatibilityState().currentGoal();
        var history = goalAware ? state.goalAwareState().goalHistory()
                : state.compatibilityState().goalHistory();
        check(Objects.equals(runtime.currentGoalId(), currentGoal == null ? null : currentGoal.goalId()),
                "laoWangDepthV2Continuation.projections.currentGoal", "current Goal ID differs");
        var terminalGoal = goalAware ? state.goalAwareState().lastTerminalGoal()
                : history.stream().filter(StockMainAction.model.agent.AgentGoal::isTerminal)
                        .reduce((left, right) -> right).orElse(null);
        check(sameGoalIdentity(currentGoal, projection.actualGoal())
                        && sameGoalIdentity(terminalGoal, projection.terminalGoal()),
                "laoWangDepthV2Continuation.projections.goals", "actual or terminal Goal differs");
        check(history.size() == projection.goalHistory().size(),
                "laoWangDepthV2Continuation.projections.goalHistory", "Goal history size differs");
        for (int i = 0; i < history.size(); i++) {
            check(sameGoalIdentity(history.get(i), projection.goalHistory().get(i)),
                    "laoWangDepthV2Continuation.projections.goalHistory[" + i + "]",
                    "Goal history entry differs");
        }
        long expectedDecisionCycles = goalAware
                ? state.goalAwareState().diagnosticEvaluationCount()
                : state.compatibilityState().decisionCycleCount();
        check(runtime.decisionCycleCount() == expectedDecisionCycles,
                "laoWangDepthV2Continuation.projections.decisionCycleCount",
                "decision cycle projection differs");
        Map<String, Long> expectedCounters = new java.util.TreeMap<>();
        expectedCounters.put("nextGoalSequence", (long) (goalAware
                ? state.goalAwareState().nextGoalSequence() : state.compatibilityState().nextGoalSequence()));
        expectedCounters.put("goalHistorySize", (long) history.size());
        if (!goalAware) expectedCounters.put("lastTerminalTick",
                Math.max(0L, state.compatibilityState().lastTerminalTick()));
        if (currentGoal != null) expectedCounters.put("currentGoalCreatedTick", (long) currentGoal.createdTick());
        check(expectedCounters.equals(runtime.counters()),
                "laoWangDepthV2Continuation.projections.goalCounters", "Goal counters differ");
    }

    private static void validateGoalProgressAgainstAccount(AgentGoal goal, GoalProgress progress,
            AccountSnapshot account, String path) {
        check(new GoalProgressEvaluator().isValidContinuation(goal, progress, account), path,
                "Goal progress is inconsistent with its continuation state or settled account");
    }

    private static GameSessionSnapshot.PendingObservationSnapshot projectOwnExecution(
            String actorId, StockMainAction.model.belief.OwnExecutionObservation item) {
        return new GameSessionSnapshot.PendingObservationSnapshot(
                actorId, "own-execution", item.tick(), item.tick() + 1, item.kind().name(),
                item.side().name(), item.type().name(), item.price(), item.volume(),
                item.accepted(), item.reason());
    }

    private static boolean sameGoalIdentity(
            StockMainAction.model.agent.AgentGoal goal,
            GameSessionSnapshot.GoalSnapshot projection) {
        if (goal == null) return projection == null;
        return projection != null && goal.goalId().equals(projection.goalId())
                && goal.ownerAgentId().equals(projection.actorId())
                && goal.symbol().equals(projection.symbol())
                && goal.goalType().name().equals(projection.goalType())
                && goal.baselineSettledShares() == projection.baselineSettledShares()
                && goal.targetDeltaShares() == projection.targetDeltaShares()
                && goal.state().name().equals(projection.state())
                && goal.createdTick() == projection.createdTick()
                && goal.activatedTick() == projection.activationTick()
                && goal.updatedTick() == projection.updatedTick()
                && Objects.equals(goal.reasonCategory(), projection.reasonCategory())
                && Objects.equals(goal.terminationReason() == null ? null : goal.terminationReason().name(),
                        projection.terminationReason());
    }

    private static boolean allowedDepthV2Mode(BeliefRuntimeMode mode) {
        return mode == BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2 || mode == BeliefRuntimeMode.BELIEF_OFF;
    }

    /** Convenience predicate for tests and diagnostics; it never repairs input. */
    public static boolean isValid(GameSessionSnapshot snapshot) {
        try {
            validate(snapshot);
            return true;
        } catch (SnapshotCaptureException exception) {
            return false;
        }
    }

    private static void validateSession(GameSessionSnapshot snapshot) {
        GameSessionSnapshot.SnapshotMetadata metadata = snapshot.metadata();
        GameSessionSnapshot.SessionSnapshot session = snapshot.session();
        check(metadata != null, "metadata", "metadata is required");
        check(session != null, "session", "session is required");
        check(BOUNDARY.equals(metadata.boundary()), "metadata.boundary",
                "snapshot must identify the canonical quiescent boundary");
        check(metadata.sessionId().equals(session.sessionId()), "session.sessionId",
                "metadata and session IDs differ");
        check(session.atQuiescentBoundary(), "session.atQuiescentBoundary",
                "snapshot is not at a quiescent boundary");
        check(session.tick() >= 0, "session.tick", "tick must not be negative");
        check(session.actorModeGates() != null, "session.actorModeGates", "mode gates are required");
        for (Map.Entry<String, String> entry : session.actorModeGates().entrySet()) {
            nonBlank(entry.getKey(), "session.actorModeGates.key");
            nonBlank(entry.getValue(), "session.actorModeGates.value");
        }
    }

    private static void validateWorldAndAnalytics(GameSessionSnapshot snapshot) {
        GameSessionSnapshot.WorldSnapshot world = snapshot.world();
        String symbol = nonBlank(world.symbol(), "world.symbol");
        check(world.marketInventory() <= world.marketCapacity(), "world.marketCapacity",
                "market inventory exceeds market capacity");
        check(world.lastTradePrice() > 0.0, "world.lastTradePrice",
                "last trade price must be positive");

        GameSessionSnapshot.MarketAnalyzerSnapshot analyzer = snapshot.marketAnalyzer();
        check(analyzer.recentTransactionPrices().size() == analyzer.recentVolumes().size(),
                "marketAnalyzer.recentVolumes", "transaction prices and volumes must be paired");
        check(analyzer.recentPriceData().size() <= analyzer.priceHistoryCapacity(),
                "marketAnalyzer.recentPriceData", "price history exceeds capacity");
        check(analyzer.recentTransactionPrices().size() <= analyzer.smaPeriod(),
                "marketAnalyzer.recentTransactionPrices", "transaction history exceeds SMA window");
        check(analyzer.gainHistory().size() == analyzer.lossHistory().size(),
                "marketAnalyzer.lossHistory", "gain/loss histories must be paired");
        check(analyzer.gainHistory().size() <= analyzer.rsiPeriod(),
                "marketAnalyzer.gainHistory", "RSI history exceeds period");
        check(analyzer.sumVolume() == analyzer.recentVolumes().stream()
                        .mapToInt(Integer::intValue).sum(),
                "marketAnalyzer.sumVolume", "sumVolume does not match recent volumes");
        double weighted = 0.0;
        for (int i = 0; i < analyzer.recentTransactionPrices().size(); i++) {
            double price = analyzer.recentTransactionPrices().get(i);
            int volume = analyzer.recentVolumes().get(i);
            check(Double.isFinite(price) && price > 0.0,
                    "marketAnalyzer.recentTransactionPrices", "transaction price must be positive");
            check(volume >= 0, "marketAnalyzer.recentVolumes", "volume must not be negative");
            weighted += price * volume;
        }
        check(closeEnough(weighted, analyzer.sumPriceVolume()),
                "marketAnalyzer.sumPriceVolume", "weighted price sum does not match history");
        for (double price : analyzer.recentPriceData()) {
            check(Double.isFinite(price) && price > 0.0,
                    "marketAnalyzer.recentPriceData", "price history contains an invalid price");
        }
        for (double gain : analyzer.gainHistory()) {
            check(Double.isFinite(gain) && gain >= 0.0,
                    "marketAnalyzer.gainHistory", "gain history contains an invalid value");
        }
        for (double loss : analyzer.lossHistory()) {
            check(Double.isFinite(loss) && loss >= 0.0,
                    "marketAnalyzer.lossHistory", "loss history contains an invalid value");
        }
        if (analyzer.previousClose() != null) {
            check(analyzer.previousClose() > 0.0, "marketAnalyzer.previousClose",
                    "previous close must be positive");
        }

        GameSessionSnapshot.CandleSnapshot candle = snapshot.candle();
        if (candle.bucket() >= 0) {
            check(candle.open() > 0.0 && candle.high() > 0.0
                            && candle.low() > 0.0 && candle.close() > 0.0,
                    "candle", "an active candle must contain positive prices");
            check(candle.high() >= candle.low()
                            && candle.high() >= candle.open() && candle.high() >= candle.close()
                            && candle.low() <= candle.open() && candle.low() <= candle.close(),
                    "candle", "active candle OHLC bounds are inconsistent");
        } else {
            check(candle.bucket() == -1, "candle.bucket", "unknown pre-start candle bucket");
        }
        for (GameSessionSnapshot.CandleSnapshot.Candle closed : candle.closedCandles()) {
            check(closed.open() > 0.0 && closed.high() > 0.0
                            && closed.low() > 0.0 && closed.close() > 0.0,
                    "candle.closedCandles", "closed candle must contain positive prices");
            check(closed.high() >= closed.open() && closed.high() >= closed.close()
                            && closed.low() <= closed.open() && closed.low() <= closed.close(),
                    "candle.closedCandles", "closed candle OHLC bounds are inconsistent");
        }
        check(!symbol.isBlank(), "world.symbol", "symbol is required");
    }

    private static IdentityIndex validateIdentitiesAndAccounts(GameSessionSnapshot snapshot) {
        Map<String, GameSessionSnapshot.IdentitySnapshot> identities = new HashMap<>();
        Map<String, GameSessionSnapshot.IdentitySnapshot> identitiesByAccount = new HashMap<>();
        Set<String> important = new HashSet<>();
        for (GameSessionSnapshot.IdentitySnapshot identity : snapshot.identities()) {
            nonBlank(identity.actorId(), "identity.actorId");
            nonBlank(identity.accountId(), "identity.accountId");
            nonBlank(identity.family(), "identity.family");
            nonBlank(identity.legacyTraderId(), "identity.legacyTraderId");
            nonBlank(identity.legacyTraderType(), "identity.legacyTraderType");
            check(identities.put(identity.actorId(), identity) == null,
                    "identities", "duplicate actor identity " + identity.actorId());
            check(identitiesByAccount.put(identity.accountId(), identity) == null,
                    "identities", "duplicate account identity " + identity.accountId());
            if (identity.importantActor()) important.add(identity.actorId());
        }
        check(important.equals(IMPORTANT_ACTORS), "identities.importantActor",
                "important actor identity set is incomplete or contains an unexpected actor");
        check(snapshot.session().actorModeGates().keySet().equals(identities.keySet()),
                "session.actorModeGates", "mode gates do not cover the actor directory exactly");
        check(snapshot.accounts().size() == identities.size(), "accounts",
                "account count does not match identity count");

        Map<String, GameSessionSnapshot.AccountSnapshot> accounts = new HashMap<>();
        Map<String, Long> cashReservations = new HashMap<>();
        Map<String, Long> shareReservations = new HashMap<>();
        for (GameSessionSnapshot.AccountSnapshot account : snapshot.accounts()) {
            check(accounts.put(account.accountId(), account) == null,
                    "accounts", "duplicate account " + account.accountId());
            GameSessionSnapshot.IdentitySnapshot identity = identities.get(account.ownerId());
            check(identity != null, "accounts.ownerId", "account owner is unknown: " + account.ownerId());
            check(identity.accountId().equals(account.accountId()), "accounts.accountId",
                    "account ID does not match its actor identity");
            validateAudit(account);
        }
        check(accounts.keySet().equals(identitiesByAccount.keySet()), "accounts",
                "account directory is incomplete");

        List<GameSessionSnapshot.AccountSnapshot> canonical = snapshot.accounts().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.AccountSnapshot::ownerId))
                .toList();
        check(snapshot.accounts().equals(canonical), "accounts", "accounts are not canonically ordered");

        validateOrderReservationSums(snapshot.orderBook().workingOrders(), cashReservations,
                shareReservations);
        for (GameSessionSnapshot.AccountSnapshot account : snapshot.accounts()) {
            long cash = cashReservations.getOrDefault(account.accountId(), 0L);
            long shares = shareReservations.getOrDefault(account.accountId(), 0L);
            check(cash == account.frozenCashCents(), "accounts.frozenCashCents",
                    "working-order cash reservations do not match frozen cash for " + account.accountId());
            check(shares == account.frozenShares(), "accounts.frozenShares",
                    "working-order share reservations do not match frozen shares for " + account.accountId());
        }
        return new IdentityIndex(identities, accounts);
    }

    private static void validateAudit(GameSessionSnapshot.AccountSnapshot account) {
        long previousSequence = 0;
        long maxSequence = 0;
        GameSessionSnapshot.AccountAuditEntry previous = null;
        for (GameSessionSnapshot.AccountAuditEntry entry : account.auditTrail()) {
            check(entry.sequence() > previousSequence, "account.auditTrail.sequence",
                    "audit sequence is not strictly increasing for " + account.accountId());
            check(entry.sequence() <= account.auditSequence(), "account.auditTrail.sequence",
                    "audit sequence exceeds account high-water mark");
            enumValue(AccountOperation.class, entry.operation(), "account.auditTrail.operation");
            if (!entry.success()) {
                check(sameAuditState(entry), "account.auditTrail", "failed mutation changed account state");
            }
            if (previous != null) {
                check(previous.afterAvailableCashCents() == entry.beforeAvailableCashCents()
                                && previous.afterFrozenCashCents() == entry.beforeFrozenCashCents()
                                && previous.afterAvailableShares() == entry.beforeAvailableShares()
                                && previous.afterFrozenShares() == entry.beforeFrozenShares(),
                        "account.auditTrail", "audit before/after chain is discontinuous");
            }
            previous = entry;
            previousSequence = entry.sequence();
            maxSequence = Math.max(maxSequence, entry.sequence());
        }
        check(maxSequence == account.auditSequence(), "account.auditSequence",
                "account audit high-water mark does not match captured audit trail");
    }

    private static boolean sameAuditState(GameSessionSnapshot.AccountAuditEntry entry) {
        return entry.beforeAvailableCashCents() == entry.afterAvailableCashCents()
                && entry.beforeFrozenCashCents() == entry.afterFrozenCashCents()
                && entry.beforeAvailableShares() == entry.afterAvailableShares()
                && entry.beforeFrozenShares() == entry.afterFrozenShares();
    }

    private static void validateOrderReservationSums(
            List<GameSessionSnapshot.WorkingOrderSnapshot> orders,
            Map<String, Long> cashReservations,
            Map<String, Long> shareReservations) {
        for (GameSessionSnapshot.WorkingOrderSnapshot order : orders) {
            if (OrderSide.BUY.name().equals(order.side())) {
                add(cashReservations, order.accountId(), order.reservedAmount(), "cash reservation");
            } else if (OrderSide.SELL.name().equals(order.side())) {
                add(shareReservations, order.accountId(), order.reservedAmount(), "share reservation");
            }
        }
    }

    private static void validateOrders(GameSessionSnapshot snapshot, IdentityIndex index) {
        GameSessionSnapshot.OrderBookSnapshot orderBook = snapshot.orderBook();
        check(orderBook.orderSequenceHighWater() >= 0, "orderBook.orderSequenceHighWater",
                "sequence high-water mark must not be negative");
        Set<String> orderIds = new HashSet<>();
        Set<Long> sequences = new HashSet<>();
        long tick = snapshot.session().tick();
        String symbol = snapshot.world().symbol();
        for (GameSessionSnapshot.WorkingOrderSnapshot order : orderBook.workingOrders()) {
            check(orderIds.add(order.orderId()), "orderBook.workingOrders.orderId",
                    "duplicate working order ID " + order.orderId());
            check(sequences.add(order.sequence()), "orderBook.workingOrders.sequence",
                    "duplicate working order sequence " + order.sequence());
            check(index.identities().containsKey(order.ownerId()), "orderBook.workingOrders.ownerId",
                    "unknown working order owner " + order.ownerId());
            check(index.accounts().containsKey(order.accountId()), "orderBook.workingOrders.accountId",
                    "unknown working order account " + order.accountId());
            check(index.identities().get(order.ownerId()).accountId().equals(order.accountId()),
                    "orderBook.workingOrders.accountId", "working order owner/account mismatch");
            check(symbol.equals(order.symbol()), "orderBook.workingOrders.symbol",
                    "working order symbol differs from world symbol");
            enumValue(OrderSide.class, order.side(), "orderBook.workingOrders.side");
            enumValue(OrderType.class, order.orderType(), "orderBook.workingOrders.orderType");
            enumValue(OrderStatus.class, order.status(), "orderBook.workingOrders.status");
            check(ACTIVE_ORDER_STATUSES.contains(order.status()), "orderBook.workingOrders.status",
                    "non-working order was included in working orders");
            check(order.sequence() <= orderBook.orderSequenceHighWater(),
                    "orderBook.workingOrders.sequence", "sequence exceeds high-water mark");
            check(order.logicalPlacementTick() <= tick || order.logicalPlacementTick() == -1,
                    "orderBook.workingOrders.logicalPlacementTick", "placement is in the future");
            long expectedAge = order.logicalPlacementTick() < 0
                    ? 0 : tick - order.logicalPlacementTick();
            check(order.logicalAgeTicks() == expectedAge,
                    "orderBook.workingOrders.logicalAgeTicks", "logical age is inconsistent with tick");
            String expectedReservation = OrderSide.BUY.name().equals(order.side())
                    ? "FROZEN_CASH_CENTS" : "FROZEN_SHARES";
            check(expectedReservation.equals(order.reservationKind()),
                    "orderBook.workingOrders.reservationKind", "reservation kind does not match side");
            long expectedReserved = expectedReservation.equals("FROZEN_CASH_CENTS")
                    ? cents(order.price()) * order.remainingQuantity() : order.remainingQuantity();
            check(order.reservedAmount() == expectedReserved,
                    "orderBook.workingOrders.reservedAmount", "reservation does not match remaining quantity");
        }
        List<GameSessionSnapshot.WorkingOrderSnapshot> canonical = orderBook.workingOrders().stream()
                .sorted(workingOrderComparator())
                .toList();
        check(orderBook.workingOrders().equals(canonical), "orderBook.workingOrders",
                "working orders are not canonically FIFO ordered");
    }

    private static Comparator<GameSessionSnapshot.WorkingOrderSnapshot> workingOrderComparator() {
        return Comparator.comparingInt((GameSessionSnapshot.WorkingOrderSnapshot order)
                        -> OrderSide.BUY.name().equals(order.side()) ? 0 : 1)
                .thenComparingDouble(GameSessionSnapshot.WorkingOrderSnapshot::price)
                .thenComparingLong(GameSessionSnapshot.WorkingOrderSnapshot::sequence)
                .thenComparing(GameSessionSnapshot.WorkingOrderSnapshot::orderId);
    }

    private static void validateJournal(GameSessionSnapshot snapshot, IdentityIndex index) {
        GameSessionSnapshot.TransactionJournalSnapshot journal = snapshot.transactionJournal();
        check(journal.records().size() <= journal.capacity(), "transactionJournal.records",
                "transaction journal exceeds capacity");
        Set<String> transactionIds = new HashSet<>();
        for (GameSessionSnapshot.TransactionRecordSnapshot record : journal.records()) {
            check(transactionIds.add(record.transactionId()), "transactionJournal.transactionId",
                    "duplicate transaction ID " + record.transactionId());
            check(record.tick() <= snapshot.session().tick() || record.tick() == -1,
                    "transactionJournal.tick", "transaction is in the future");
            check(record.ageMillisAtCapture() >= -1,
                    "transactionJournal.ageMillisAtCapture", "relative transaction age is invalid");
            if (record.side() != null) enumValue(OrderSide.class, record.side(), "transactionJournal.side");
            if (record.orderType() != null) nonBlank(record.orderType(), "transactionJournal.orderType");
            if (record.transactionType() != null) nonBlank(record.transactionType(), "transactionJournal.transactionType");
            if (record.buyerId() != null) knownActor(record.buyerId(), index, "transactionJournal.buyerId");
            if (record.sellerId() != null) knownActor(record.sellerId(), index, "transactionJournal.sellerId");
            if (record.buyerAccountId() != null) knownAccount(record.buyerAccountId(), index, "transactionJournal.buyerAccountId");
            if (record.sellerAccountId() != null) knownAccount(record.sellerAccountId(), index, "transactionJournal.sellerAccountId");
            if (record.matchingMode() != null) nonBlank(record.matchingMode(), "transactionJournal.matchingMode");
        }
    }

    private static void validateRng(GameSessionSnapshot snapshot) {
        GameSessionSnapshot.RngSnapshot rng = snapshot.rng();
        check(!rng.streams().isEmpty(), "rng.streams", "continuation snapshot must contain RNG streams");
        Set<String> streamIds = new HashSet<>();
        for (GameSessionSnapshot.RngStreamSnapshot stream : rng.streams()) {
            check(streamIds.add(stream.streamId()), "rng.streamId", "duplicate RNG stream");
            check(stream.state() >= 0 && stream.state() <= RngStreamState.MAX_LCG_STATE,
                    "rng.state", "RNG state is outside the frozen 48-bit range");
            check(stream.drawCount() >= 0, "rng.drawCount", "draw count must not be negative");
            if (!stream.gaussianCached()) {
                check(Double.doubleToLongBits(stream.gaussianNext())
                                == Double.doubleToLongBits(0.0d),
                        "rng.gaussianNext", "uncached Gaussian state must be zero");
            }
        }
    }

    private static void validateEvents(GameSessionSnapshot snapshot) {
        GameSessionSnapshot.EventSnapshot events = snapshot.events();
        Set<String> definitionIds = new HashSet<>();
        for (GameSessionSnapshot.EventDefinitionSnapshot definition : events.definitions()) {
            check(definitionIds.add(definition.eventId()), "events.definitions.eventId",
                    "duplicate event definition");
            check(definition.phaseSwitchPercent() <= 100,
                    "events.definitions.phaseSwitchPercent", "phase switch percent exceeds 100");
            validateImpactMap(definition.firstPhase(), "events.firstPhase");
            validateImpactMap(definition.secondPhase(), "events.secondPhase");
        }
        for (String history : events.history()) nonBlank(history, "events.history");
        if (events.requestedEventId() != null) {
            check(definitionIds.contains(events.requestedEventId()), "events.requestedEventId",
                    "requested event is not defined");
        }
        GameSessionSnapshot.EventFrameSnapshot active = events.active();
        check(events.lastStartTick() <= snapshot.session().tick(), "events.lastStartTick",
                "event start tick is in the future");
        if (active != null) {
            check(definitionIds.contains(active.eventId()), "events.active.eventId",
                    "active event is not defined");
            check(active.startTick() <= active.tick()
                            && active.tick() <= snapshot.session().tick(),
                    "events.active", "active event frame tick is invalid");
            check(active.sequence() <= events.sequence(), "events.active.sequence",
                    "active event sequence exceeds event high-water mark");
            check(active.phase() == 1 || active.phase() == 2, "events.active.phase",
                    "active event phase is invalid");
            check(events.definitions().stream()
                            .anyMatch(candidate -> candidate.eventId().equals(active.eventId())),
                    "events.active.eventId", "active frame definition is missing");
        }
    }

    private static void validateImpactMap(
            Map<String, GameSessionSnapshot.EventImpactSnapshot> impacts, String field) {
        for (Map.Entry<String, GameSessionSnapshot.EventImpactSnapshot> entry : impacts.entrySet()) {
            enumValue(MarketEventDefinition.Role.class, entry.getKey(), field + ".role");
            check(entry.getValue() != null, field, "event impact is null");
        }
    }

    private static void validateActorRuntimes(GameSessionSnapshot snapshot, IdentityIndex index) {
        Map<String, GameSessionSnapshot.ActorRuntimeSnapshot> runtimes = new HashMap<>();
        Map<String, GameSessionSnapshot.WorkingOrderSnapshot> schema2Orders = new HashMap<>();
        if (snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            snapshot.orderBook().workingOrders().forEach(order ->
                    schema2Orders.put(order.orderId(), order));
        }
        long tick = snapshot.session().tick();
        for (GameSessionSnapshot.ActorRuntimeSnapshot runtime : snapshot.actorRuntimes()) {
            check(runtimes.put(runtime.actorId(), runtime) == null,
                    "actorRuntimes.actorId", "duplicate actor runtime");
            knownActor(runtime.actorId(), index, "actorRuntimes.actorId");
            check(index.identities().get(runtime.actorId()).accountId().equals(runtime.accountId()),
                    "actorRuntimes.accountId", "runtime/account identity mismatch");
            check(runtime.lastTradeTick() <= tick || runtime.lastTradeTick() == -1,
                    "actorRuntimes.lastTradeTick", "trade tick is in the future");
            check(runtime.lastOrderTick() <= tick || runtime.lastOrderTick() == -1,
                    "actorRuntimes.lastOrderTick", "order tick is in the future");
            validateActorContinuation(runtime, tick);
            if (snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
                validateOrderTrackingOwners(runtime, schema2Orders);
            }
            for (Map.Entry<String, Long> counter : runtime.counters().entrySet()) {
                nonBlank(counter.getKey(), "actorRuntimes.counter.key");
                check(counter.getValue() != null && counter.getValue() >= 0,
                        "actorRuntimes.counter", "runtime counter must be nonnegative");
            }
        }
        check(runtimes.keySet().equals(index.identities().keySet()), "actorRuntimes",
                "actor runtime directory is incomplete");
        List<GameSessionSnapshot.ActorRuntimeSnapshot> canonical = snapshot.actorRuntimes().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.ActorRuntimeSnapshot::actorId))
                .toList();
        check(snapshot.actorRuntimes().equals(canonical), "actorRuntimes",
                "actor runtimes are not canonically ordered");
    }

    private static void validateOrderTrackingOwners(
            GameSessionSnapshot.ActorRuntimeSnapshot runtime,
            Map<String, GameSessionSnapshot.WorkingOrderSnapshot> orders) {
        var continuation = runtime.continuation();
        for (String orderId : continuation.trackedOrderAgesMillis().keySet()) {
            var order = orders.get(orderId);
            check(order != null && runtime.actorId().equals(order.ownerId()),
                    "actorRuntimes.trackedOrderAgesMillis",
                    "schema-2 tracking must reference an owned working order");
        }
        for (String orderId : continuation.managedOrderPlacementTicks().keySet()) {
            var order = orders.get(orderId);
            check(order != null && runtime.actorId().equals(order.ownerId()),
                    "actorRuntimes.managedOrderPlacementTicks",
                    "schema-2 tracking must reference an owned working order");
        }
    }

    private static void validateActorContinuation(
            GameSessionSnapshot.ActorRuntimeSnapshot runtime, long tick) {
        GameSessionSnapshot.ActorContinuationSnapshot continuation = runtime.continuation();
        check(continuation != null, "actorRuntimes.continuation", "continuation state is missing");
        for (Map.Entry<String, Long> entry : continuation.trackedOrderAgesMillis().entrySet()) {
            nonBlank(entry.getKey(), "actorRuntimes.trackedOrderAgesMillis.orderId");
            check(entry.getValue() != null && entry.getValue() >= 0,
                    "actorRuntimes.trackedOrderAgesMillis", "relative order age is invalid");
        }
        for (Map.Entry<String, Long> entry : continuation.managedOrderPlacementTicks().entrySet()) {
            nonBlank(entry.getKey(), "actorRuntimes.managedOrderPlacementTicks.orderId");
            check(entry.getValue() != null && entry.getValue() >= 0 && entry.getValue() <= tick,
                    "actorRuntimes.managedOrderPlacementTicks", "order placement tick is invalid");
        }
        if ("MARKET_MAKER".equals(runtime.family())) {
            check(continuation.marketBehavior() != null,
                    "actorRuntimes.marketBehavior", "market maker state is missing");
        } else {
            check(continuation.marketBehavior() == null,
                    "actorRuntimes.marketBehavior", "market behavior state belongs only to market makers");
        }
        GameSessionSnapshot.MarketBehaviorSnapshot marketBehavior = continuation.marketBehavior();
        if (marketBehavior != null) {
            check(marketBehavior.timeStep() <= tick,
                    "actorRuntimes.marketBehavior.timeStep", "market maker tick is in the future");
            check(marketBehavior.lastOrderAgeMillis() >= -1,
                    "actorRuntimes.marketBehavior.lastOrderAgeMillis", "relative order age is invalid");
        }
    }

    private static void validateGoalsBeliefsRisk(GameSessionSnapshot snapshot, IdentityIndex index) {
        Map<String, GameSessionSnapshot.GoalBeliefRiskSnapshot> byActor = new HashMap<>();
        long tick = snapshot.session().tick();
        for (GameSessionSnapshot.GoalBeliefRiskSnapshot state : snapshot.goalBeliefRisk()) {
            check(byActor.put(state.actorId(), state) == null,
                    "goalBeliefRisk.actorId", "duplicate goal/belief/risk state");
            knownActor(state.actorId(), index, "goalBeliefRisk.actorId");
            validateGoal(state.actualGoal(), state.actorId(), snapshot.world().symbol(),
                    index.accounts().get(index.identities().get(state.actorId()).accountId()), tick, "actualGoal");
            validateGoal(state.terminalGoal(), state.actorId(), snapshot.world().symbol(),
                    index.accounts().get(index.identities().get(state.actorId()).accountId()), tick, "terminalGoal");
            for (GameSessionSnapshot.GoalSnapshot goal : state.goalHistory()) {
                validateGoal(goal, state.actorId(), snapshot.world().symbol(), null, tick, "goalHistory");
            }
            validatePendingGoal(state.pendingGoal(), state.actorId(), snapshot.world().symbol(), tick);
            validateEvidence(state.goalEvidence(), tick);
            validateBeliefRuntime(state.beliefRuntime(), state.actorId(), tick);
            validateRisk(state.risk(), tick);
        }
        check(byActor.keySet().equals(index.identities().keySet()), "goalBeliefRisk",
                "goal/belief/risk directory is incomplete");
        List<GameSessionSnapshot.GoalBeliefRiskSnapshot> canonical = snapshot.goalBeliefRisk().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.GoalBeliefRiskSnapshot::actorId))
                .toList();
        check(snapshot.goalBeliefRisk().equals(canonical), "goalBeliefRisk",
                "goal/belief/risk states are not canonically ordered");
    }

    private static void validateGoal(
            GameSessionSnapshot.GoalSnapshot goal,
            String actorId,
            String symbol,
            GameSessionSnapshot.AccountSnapshot account,
            long tick,
            String field) {
        if (goal == null) return;
        check(actorId.equals(goal.actorId()), field + ".actorId", "goal owner differs from containing actor");
        check(symbol.equals(goal.symbol()), field + ".symbol", "goal symbol differs from world symbol");
        enumValue(GoalType.class, goal.goalType(), field + ".goalType");
        GoalState state = enumValue(GoalState.class, goal.state(), field + ".state");
        check(goal.createdTick() <= tick && goal.updatedTick() <= tick,
                field + ".ticks", "goal is in the future");
        if (goal.activationTick() >= 0) {
            check(goal.activationTick() <= goal.updatedTick(), field + ".activationTick",
                    "activation tick is newer than goal update");
        }
        if (state.terminal()) {
            if (goal.terminationReason() != null) {
                enumValue(GoalTerminationReason.class, goal.terminationReason(), field + ".terminationReason");
            }
        } else {
            check(goal.terminationReason() == null, field + ".terminationReason",
                    "non-terminal goal must not have a terminal reason");
        }
        if (goal.progress() != null) {
            GameSessionSnapshot.GoalProgressSnapshot progress = goal.progress();
            check(progress.targetDeltaShares() == goal.targetDeltaShares(), field + ".progress",
                    "progress target differs from goal target");
            if (account != null) {
                long current = account.totalShares();
                long raw = GoalType.BUILD_POSITION.name().equals(goal.goalType())
                        ? current - goal.baselineSettledShares()
                        : (long) goal.baselineSettledShares() - current;
                long expectedProgress = Math.max(0L, raw);
                long expectedRemaining = Math.max(0L, goal.targetDeltaShares() - expectedProgress);
                check(progress.currentSettledShares() == current,
                        field + ".progress.currentSettledShares", "progress is not settled-account based");
                check(progress.progressShares() == expectedProgress
                                && progress.remainingShares() == expectedRemaining
                                && progress.completed() == (expectedProgress >= goal.targetDeltaShares()),
                        field + ".progress", "progress values do not match settled holdings");
            }
        }
    }

    private static void validateEvidence(GameSessionSnapshot.GoalEvidenceSnapshot evidence, long tick) {
        if (evidence.activeGoalType() != null) enumValue(GoalType.class, evidence.activeGoalType(), "goalEvidence.activeGoalType");
        enumValue(ShadowGoalState.class, evidence.lifecycle(), "goalEvidence.lifecycle");
        enumValue(GoalDecisionOperation.class, evidence.lastDecisionOperation(), "goalEvidence.lastDecisionOperation");
        enumValue(GoalDecisionReason.class, evidence.lastDecisionReason(), "goalEvidence.lastDecisionReason");
        check(evidence.firstQualifyingTick() <= tick || evidence.firstQualifyingTick() == -1,
                "goalEvidence.firstQualifyingTick", "evidence tick is in the future");
        check(evidence.lastQualifyingTick() <= tick || evidence.lastQualifyingTick() == -1,
                "goalEvidence.lastQualifyingTick", "evidence tick is in the future");
        check(evidence.lastEvaluatedTick() <= tick || evidence.lastEvaluatedTick() == -1,
                "goalEvidence.lastEvaluatedTick", "evaluation tick is in the future");
    }

    private static void validatePendingGoal(
            GameSessionSnapshot.PendingGoalSnapshot pending,
            String actorId,
            String symbol,
            long tick) {
        if (pending == null) return;
        check(actorId.equals(pending.actorId()), "pendingGoal.actorId",
                "pending Goal owner differs from containing actor");
        check(symbol.equals(pending.symbol()), "pendingGoal.symbol",
                "pending Goal symbol differs from world symbol");
        enumValue(GoalType.class, pending.goalType(), "pendingGoal.goalType");
        check(pending.proposalTick() <= tick, "pendingGoal.proposalTick",
                "pending Goal proposal is in the future");
        check(pending.activationTick() == pending.proposalTick() + 1,
                "pendingGoal.activationTick", "pending Goal must activate at T+1");
        check(pending.activationTick() >= 0, "pendingGoal.activationTick",
                "pending Goal activation tick is invalid");
        check(pending.actualGoalId().startsWith(actorId + ".goal."),
                "pendingGoal.actualGoalId", "pending actual Goal id is not actor-scoped");
        check(pending.nextGoalSequence() > 0, "pendingGoal.nextGoalSequence",
                "pending Goal sequence must be positive");
    }

    private static void validateBeliefRuntime(
            GameSessionSnapshot.BeliefRuntimeSnapshot belief,
            String actorId,
            long tick) {
        check(belief.lastObservationTick() <= tick || belief.lastObservationTick() == -1,
                "belief.lastObservationTick", "observation tick is in the future");
        check(belief.lastUpdateTick() <= tick || belief.lastUpdateTick() == -1,
                "belief.lastUpdateTick", "belief update tick is in the future");
        Set<String> keys = new HashSet<>();
        for (GameSessionSnapshot.BeliefStateSnapshot state : belief.beliefs()) {
            check(keys.add(state.key()), "belief.beliefs.key", "duplicate belief key");
            check(state.lastEvidenceTick() <= tick || state.lastEvidenceTick() == -1,
                    "belief.beliefs.lastEvidenceTick", "belief evidence is in the future");
            for (String contributor : state.contributors()) nonBlank(contributor, "belief.contributor");
        }
        for (GameSessionSnapshot.PendingObservationSnapshot observation : belief.currentTickQueue()) {
            validatePendingObservation(observation, actorId, tick, "belief.currentTickQueue");
        }
        for (GameSessionSnapshot.PendingObservationSnapshot observation : belief.nextTickQueue()) {
            validatePendingObservation(observation, actorId, tick, "belief.nextTickQueue");
        }
        for (String fingerprint : belief.traceFingerprints()) nonBlank(fingerprint, "belief.traceFingerprint");
    }

    private static void validateRisk(GameSessionSnapshot.RiskSnapshot risk, long tick) {
        enumValue(RiskAssessment.State.class, risk.state(), "risk.state");
        enumValue(RiskAssessment.Cause.class, risk.cause(), "risk.cause");
        nonBlank(risk.reasonCode(), "risk.reasonCode");
        check(risk.lastEvaluationTick() <= tick || risk.lastEvaluationTick() == -1,
                "risk.lastEvaluationTick", "risk evaluation is in the future");
        check(risk.stableTicks() <= risk.pauseAgeTicks() + 1L || risk.pauseAgeTicks() == 0,
                "risk.stableTicks", "risk recovery stable ticks are implausible for pause age");
    }

    private static void validatePending(GameSessionSnapshot snapshot, IdentityIndex index) {
        for (GameSessionSnapshot.PendingObservationSnapshot observation : snapshot.pendingObservations()) {
            knownActor(observation.actorId(), index, "pendingObservations.actorId");
            validatePendingObservation(observation, observation.actorId(), snapshot.session().tick(),
                    "pendingObservations");
        }
        List<GameSessionSnapshot.PendingObservationSnapshot> canonical = snapshot.pendingObservations().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.PendingObservationSnapshot::actorId)
                        .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::deliveryTick)
                        .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::sourceTick)
                        .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::sourceIdentity)
                        .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::semantic)
                        .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::kind)
                        .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::side)
                        .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::orderType)
                        .thenComparingDouble(GameSessionSnapshot.PendingObservationSnapshot::price)
                        .thenComparingInt(GameSessionSnapshot.PendingObservationSnapshot::quantity))
                .toList();
        check(snapshot.pendingObservations().equals(canonical), "pendingObservations",
                "pending observations are not canonically ordered");
    }

    private static void validatePendingObservation(
            GameSessionSnapshot.PendingObservationSnapshot observation,
            String actorId,
            long tick,
            String field) {
        check(actorId.equals(observation.actorId()), field + ".actorId", "pending observation owner mismatch");
        check(observation.sourceTick() <= tick, field + ".sourceTick", "pending observation is from the future");
        check(observation.deliveryTick() > observation.sourceTick(), field + ".deliveryTick",
                "delivery tick must be later than source tick");
        nonBlank(observation.sourceIdentity(), field + ".sourceIdentity");
        nonBlank(observation.kind(), field + ".kind");
        nonBlank(observation.side(), field + ".side");
        nonBlank(observation.orderType(), field + ".orderType");
    }

    private static void knownActor(String actorId, IdentityIndex index, String field) {
        check(index.identities().containsKey(actorId), field, "unknown actor " + actorId);
    }

    private static void knownAccount(String accountId, IdentityIndex index, String field) {
        check(index.accounts().containsKey(accountId), field, "unknown account " + accountId);
    }

    private static long cents(double price) {
        try {
            return BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP)
                    .movePointRight(2).longValueExact();
        } catch (ArithmeticException exception) {
            fail("workingOrder.price", "price cannot be represented as cents");
            return 0L;
        }
    }

    private static void add(Map<String, Long> values, String key, long amount, String field) {
        try {
            values.put(key, Math.addExact(values.getOrDefault(key, 0L), amount));
        } catch (ArithmeticException exception) {
            fail(field, "reservation total overflow");
        }
    }

    private static boolean closeEnough(double left, double right) {
        double tolerance = 1.0e-8 * Math.max(1.0, Math.max(Math.abs(left), Math.abs(right)));
        return Math.abs(left - right) <= tolerance;
    }

    private static String nonBlank(String value, String field) {
        if (value == null || value.isBlank()) fail(field, "value must not be blank");
        return value;
    }

    private static <E extends Enum<E>> E enumValue(Class<E> type, String value, String field) {
        nonBlank(value, field);
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            fail(field, "unknown enum value " + value);
            return null;
        }
    }

    private static void check(boolean condition, String field, String message) {
        if (!condition) fail(field, message);
    }

    private static void fail(String field, String message) {
        throw new SnapshotCaptureException(
                SnapshotCaptureException.Code.VALIDATION_FAILED,
                field + ": " + message);
    }

    private record IdentityIndex(
            Map<String, GameSessionSnapshot.IdentitySnapshot> identities,
            Map<String, GameSessionSnapshot.AccountSnapshot> accounts) {
        private IdentityIndex {
            identities = Map.copyOf(Objects.requireNonNull(identities, "identities"));
            accounts = Map.copyOf(Objects.requireNonNull(accounts, "accounts"));
        }
    }
}
