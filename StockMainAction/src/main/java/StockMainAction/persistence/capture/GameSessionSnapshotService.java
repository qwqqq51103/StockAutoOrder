package StockMainAction.persistence.capture;

import StockMainAction.model.BlackSharkRuntime;
import StockMainAction.model.InstitutionalTraderAI;
import StockMainAction.model.MainForceStrategyWithOrderBook;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.NoiseTraderAI;
import StockMainAction.model.PersonalAI;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.YongshengRuntime;
import StockMainAction.model.account.AccountMutationResult;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.ActorIdentityResolver;
import StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter;
import StockMainAction.model.agent.GoalEvidenceState;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.LaoWangBeliefRuntime;
import StockMainAction.model.agent.LaoWangActualGoalMutationAdapter;
import StockMainAction.model.agent.LaoWangGoalAwareRuntime;
import StockMainAction.model.agent.BlackSharkGoalAwareRuntime;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.NamedAgentAdapter;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.agent.BlackSharkBeliefRuntime;
import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.agent.ImportantActorRegistry;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.bot.BotStrategyContinuationState;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.EvidenceContributionSummary;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.Stock;
import StockMainAction.model.core.StockSnapshot;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.game.ScenarioEventEngine;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.random.RngStreamState;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;
import StockMainAction.model.core.Trader;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.validation.GameSessionSnapshotValidator;

/**
 * Pure capture coordinator for Phase 2F.2A.
 *
 * <p>The service reads existing domain owners and assembles a detached,
 * canonical DTO. It does not advance a tick, evaluate a policy, consume a
 * queue, allocate an order sequence, submit/cancel an order, settle an
 * account, or perform any I/O. Restore, codec, repository and save-slot
 * responsibilities deliberately do not exist here.</p>
 */
public final class GameSessionSnapshotService {
    // Snapshot capture remains detached from the live-session publish boundary.
    private static final String SESSION_ID = "stock-main-action-session";
    private static final String BOUNDARY = "POST_SETTLEMENT / QUIESCENT_TICK_BOUNDARY";
    private static final String RULESET = "CORE_FOUNDATION_V1";
    private static final String ACTIVE_MODE = "ACTOR_SCOPED";
    private static final String PERSONAL_ACTOR_ID = "actor.personal";
    private static final String LAO_WANG_ACTOR_ID = "actor.lao_wang";
    private static final String BLACK_SHARK_ACTOR_ID = "actor.black_shark_capital";
    private static final String YONGSHENG_ACTOR_ID = "actor.yongsheng_investment";
    private static final String KEVIN_ACTOR_ID = "actor.kevin";

    private final StockMarketModel model;

    public GameSessionSnapshotService(StockMarketModel model) {
        this.model = Objects.requireNonNull(model, "model");
    }

    /** Captures one already-quiescent model boundary and validates it before returning. */
    public GameSessionSnapshot captureAtQuiescentBoundary() {
        return model.captureSnapshot();
    }

    /** Fixed production assembler entry; only StockMarketModel can issue the capability. */
    public GameSessionSnapshot captureWithCapability(
            StockMarketModel.SnapshotCaptureCapability capability) {
        Objects.requireNonNull(capability, "capability").assertUsableFor(model);
        return captureAtQuiescentBoundaryUnderLocks(false);
    }

    /**
     * Restricted schema-2 proof route. The model issues a call-scoped token
     * only while holding its lifecycle and OrderBook locks; public capture
     * continues to use the sticky V2 fail-closed guard.
     */
    public GameSessionSnapshot captureForValidationOnly(
            StockMarketModel.SnapshotValidationCapability capability) {
        Objects.requireNonNull(capability, "capability").assertUsableFor(model);
        return captureAtQuiescentBoundaryUnderLocks(true);
    }

    private GameSessionSnapshot captureAtQuiescentBoundaryUnderLocks(boolean depthV2Ever) {
        try {
            int tick = model.getTimeStep();
            if (tick < 0) fail(SnapshotCaptureException.Code.INVALID_LIVE_STATE,
                    "negative simulation tick");
            Stock stock = require(model.getStock(), "stock");
            OrderBook orderBook = require(model.getOrderBook(), "orderBook");
            ActorDirectory directory = ActorDirectory.from(model);
            long captureClockMillis = model.getClockMillisForSnapshot();
            LaoWangRuntime.ContinuationState laoWangDepthV2 = depthV2Ever
                    ? model.captureLaoWangExactContinuationState() : null;

            List<GameSessionSnapshot.AccountSnapshot> accounts = captureAccounts(directory);
            List<GameSessionSnapshot.WorkingOrderSnapshot> workingOrders = captureWorkingOrders(
                    orderBook, directory, stock.getName(), tick);
            List<Transaction> transactions = model.getTransactionHistory();
            long marketInventory = totalShares(accounts);
            GameSessionSnapshot snapshot = new GameSessionSnapshot(
                    depthV2Ever ? GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2
                            : GameSessionSnapshot.SCHEMA_VERSION,
                    new GameSessionSnapshot.SnapshotMetadata(
                            "snapshot.tick." + tick, SESSION_ID, captureClockMillis, BOUNDARY),
                    new GameSessionSnapshot.SessionSnapshot(
                            SESSION_ID,
                            tick,
                            model.getSeedReference(),
                            ACTIVE_MODE,
                            directory.modeGates(model),
                            RULESET,
                            true),
                    captureWorld(stock, model.getLastTradeVolume(), marketInventory,
                            latestTradePrice(transactions, stock.getPrice())),
                    captureAnalyzer(require(model.getMarketAnalyzer(), "marketAnalyzer"), model),
                    captureCandle(model.captureCandlePatternState()),
                    new GameSessionSnapshot.OrderBookSnapshot(
                            orderBook.getMatchingMode().name(),
                            orderBook.getMaxMarketSlippageRatio(),
                            orderBook.captureOrderSequenceState().lastAllocatedSequence(),
                            workingOrders),
                    accounts,
                    captureJournal(transactions,
                            model.getTransactionJournalCapacityForSnapshot(), directory,
                            captureClockMillis),
                    captureRng(model),
                    captureEvents(require(model.getMarketEvents(), "marketEvents"), depthV2Ever),
                    directory.identitySnapshots(),
                    captureActorRuntimes(directory, workingOrders, tick, stock.getName(),
                            captureClockMillis, laoWangDepthV2),
                    captureGoalBeliefRisk(directory, accounts, tick, stock.getName(), laoWangDepthV2),
                    capturePendingObservations(directory, laoWangDepthV2),
                    depthV2Ever ? new GameSessionSnapshot.LaoWangDepthV2Continuation(
                            GameSessionSnapshot.LaoWangDepthV2Continuation.CURRENT_VERSION,
                            LaoWangRuntime.ACTOR_ID, stock.getName(), laoWangDepthV2) : null);
            GameSessionSnapshotValidator.validate(snapshot);
            return snapshot;
        } catch (SnapshotCaptureException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new SnapshotCaptureException(
                    SnapshotCaptureException.Code.INVALID_LIVE_STATE,
                    "live state could not be captured: " + message(exception), exception);
        }
    }

    private static GameSessionSnapshot.WorldSnapshot captureWorld(
            Stock stock, int lastTradeVolume, long marketInventory, double lastTradePrice) {
        StockSnapshot state = stock.snapshot();
        return new GameSessionSnapshot.WorldSnapshot(
                state.name(), state.price(), state.previousPrice(), state.volume(),
                lastTradePrice, Math.max(0, lastTradeVolume), marketInventory, marketInventory);
    }

    private static double latestTradePrice(List<Transaction> transactions, double fallback) {
        for (int index = transactions.size() - 1; index >= 0; index--) {
            Transaction transaction = transactions.get(index);
            if (transaction != null && transaction.getVolume() > 0
                    && Double.isFinite(transaction.getPrice()) && transaction.getPrice() > 0.0) {
                return transaction.getPrice();
            }
        }
        return fallback;
    }

    private static GameSessionSnapshot.MarketAnalyzerSnapshot captureAnalyzer(
            StockMainAction.model.MarketAnalyzer analyzer, StockMarketModel model) {
        StockMainAction.model.MarketAnalyzer.State state = analyzer.captureState();
        GameSessionSnapshot.TechnicalIndicatorsSnapshot technical =
                new GameSessionSnapshot.TechnicalIndicatorsSnapshot(
                        model.captureTechnicalIndicatorsState(), model.getLastMacdHist(), model.getLastK());
        return new GameSessionSnapshot.MarketAnalyzerSnapshot(
                state.smaPeriod(), state.priceHistoryCapacity(), state.recentPriceData(),
                state.recentTransactionPrices(), state.recentVolumes(), state.volatility(),
                state.sumPriceVolume(), state.sumVolume(), state.rsiPeriod(), state.gainHistory(),
                state.lossHistory(), state.averageGain(), state.averageLoss(),
                state.rsiInitialized(), state.previousClose(), technical);
    }

    private static GameSessionSnapshot.CandleSnapshot captureCandle(
            CandlePatternTracker.State state) {
        CandlePatternAnalyzer.Signal signal = state.signal() == null
                ? CandlePatternAnalyzer.Signal.none() : state.signal();
        List<GameSessionSnapshot.CandleSnapshot.Candle> closed = state.closedCandles().stream()
                .map(candle -> new GameSessionSnapshot.CandleSnapshot.Candle(
                        candle.open(), candle.high(), candle.low(), candle.close(), candle.volume()))
                .toList();
        return new GameSessionSnapshot.CandleSnapshot(
                state.ticksPerCandle(), state.bucket(), state.open(), state.high(), state.low(),
                state.close(), state.volume(), signal.pattern().name(), signal.score(),
                signal.confidence(), closed);
    }

    private static List<GameSessionSnapshot.AccountSnapshot> captureAccounts(
            ActorDirectory directory) {
        List<GameSessionSnapshot.AccountSnapshot> result = new ArrayList<>();
        for (ActorEntry entry : directory.entries()) {
            AccountSnapshot state = entry.account().snapshot();
            List<GameSessionSnapshot.AccountAuditEntry> audit = entry.account().auditTrail().stream()
                    .map(GameSessionSnapshotService::captureAudit)
                    .toList();
            long auditSequence = audit.stream()
                    .mapToLong(GameSessionSnapshot.AccountAuditEntry::sequence)
                    .max().orElse(0L);
            result.add(new GameSessionSnapshot.AccountSnapshot(
                    entry.accountId(), entry.actorId(), state.availableCashCents(),
                    state.frozenCashCents(), state.availableStocks(), state.frozenStocks(),
                    auditSequence, audit));
        }
        result.sort(Comparator.comparing(GameSessionSnapshot.AccountSnapshot::ownerId));
        return List.copyOf(result);
    }

    private static GameSessionSnapshot.AccountAuditEntry captureAudit(
            AccountMutationResult result) {
        AccountSnapshot before = require(result.before(), "account audit before");
        AccountSnapshot after = require(result.after(), "account audit after");
        return new GameSessionSnapshot.AccountAuditEntry(
                result.sequence(), result.operation().name(), result.success(), result.failureReason(),
                before.availableCashCents(), before.frozenCashCents(), before.availableStocks(),
                before.frozenStocks(), after.availableCashCents(), after.frozenCashCents(),
                after.availableStocks(), after.frozenStocks());
    }

    private static List<GameSessionSnapshot.WorkingOrderSnapshot> captureWorkingOrders(
            OrderBook orderBook, ActorDirectory directory, String symbol, long tick) {
        return orderBook.captureWorkingOrderStates(
                        directory::actorId, directory::accountId, symbol, tick).stream()
                .map(state -> new GameSessionSnapshot.WorkingOrderSnapshot(
                        state.orderId(), state.ownerId(), state.accountId(), state.symbol(),
                        state.side().name(), state.orderType().name(), state.price(),
                        state.originalVolume(), state.remainingVolume(), state.status().name(),
                        state.sequence(), state.logicalPlacementTick(), state.logicalAgeTicks(),
                        state.reservationKind(), state.reservedAmount(), state.simulation()))
                .toList();
    }

    private static GameSessionSnapshot.TransactionJournalSnapshot captureJournal(
            List<Transaction> transactions, int capacity, ActorDirectory directory,
            long captureClockMillis) {
        List<GameSessionSnapshot.TransactionRecordSnapshot> records = transactions.stream()
                .map(transaction -> captureTransaction(transaction, directory, captureClockMillis))
                .toList();
        return new GameSessionSnapshot.TransactionJournalSnapshot(capacity, records);
    }

    private static GameSessionSnapshot.TransactionRecordSnapshot captureTransaction(
            Transaction transaction, ActorDirectory directory, long captureClockMillis) {
        require(transaction, "transaction");
        String orderType = transaction.getOrderType();
        String side = transaction.isBuyerInitiated() ? "BUY" : "SELL";
        if (orderType != null && orderType.toUpperCase(java.util.Locale.ROOT).contains("SELL")) {
            side = "SELL";
        } else if (orderType != null && orderType.toUpperCase(java.util.Locale.ROOT).contains("BUY")) {
            side = "BUY";
        }
        String buyerId = transaction.getBuyer() == null
                ? transaction.getRestoredBuyerId() : directory.actorId(transaction.getBuyer());
        String sellerId = transaction.getSeller() == null
                ? transaction.getRestoredSellerId() : directory.actorId(transaction.getSeller());
        String buyerAccountId = transaction.getBuyOrder() == null
                ? transaction.getRestoredBuyerAccountId()
                : directory.accountId(transaction.getBuyOrder().getTraderAccount());
        String sellerAccountId = transaction.getSellOrder() == null
                ? transaction.getRestoredSellerAccountId()
                : directory.accountId(transaction.getSellOrder().getTraderAccount());
        return new GameSessionSnapshot.TransactionRecordSnapshot(
                transaction.getId(), transaction.getSimulationTick(), transaction.getTimestamp(),
                transaction.getPrice(), transaction.getVolume(), side, orderType,
                transaction.getTransactionType() == null
                        ? null : transaction.getTransactionType().name(), buyerId, sellerId,
                buyerAccountId, sellerAccountId, transaction.getInitiatingTraderType(),
                transaction.getEstimatedPrice(), transaction.getAveragePrice(), transaction.getSlippage(),
                transaction.getSlippagePercentage(), transaction.getRequestedVolume(),
                transaction.getActualVolume(), transaction.isFullyFilled(),
                transaction.getFailureReason(), transaction.getPreTradePrice(),
                transaction.getPostTradePrice(), transaction.isBuyerInitiated(),
                transaction.getMatchingMode(),
                elapsedMillis(captureClockMillis, transaction.getTimestamp()));
    }

    private static GameSessionSnapshot.RngSnapshot captureRng(StockMarketModel model) {
        try {
            RngSnapshot state = model.captureAllRngStates();
            List<GameSessionSnapshot.RngStreamSnapshot> streams = state.streams().stream()
                    .map(stream -> new GameSessionSnapshot.RngStreamSnapshot(
                            stream.streamId(), stream.algorithmId(), stream.algorithmVersion(),
                            stream.state(), stream.gaussianCached(), stream.gaussianNext(),
                            stream.drawCount()))
                    .toList();
            return new GameSessionSnapshot.RngSnapshot(state.formatVersion(), streams);
        } catch (RuntimeException exception) {
            throw new SnapshotCaptureException(
                    SnapshotCaptureException.Code.UNSUPPORTED_CONTINUATION,
                    "gameplay RNG continuation is unavailable: " + message(exception), exception);
        }
    }

    private static GameSessionSnapshot.EventSnapshot captureEvents(
            ScenarioEventEngine engine, boolean requireActiveDefinitionMatch) {
        ScenarioEventEngine.State state = engine.captureState();
        if (requireActiveDefinitionMatch && state.active() != null) {
            MarketEventDefinition activeDefinition = state.active().definition();
            MarketEventDefinition currentDefinition = state.definitions().stream()
                    .filter(definition -> definition.id().equals(activeDefinition.id()))
                    .findFirst()
                    .orElse(null);
            if (!activeDefinition.equals(currentDefinition)) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.INVALID_LIVE_STATE,
                        "active event definition differs from its current definition: "
                                + activeDefinition.id());
            }
        }
        // ScenarioEventEngine selects weighted events by definition iteration
        // order.  Preserve that order as gameplay continuation state; sorting
        // here would keep a semantic fingerprint stable while changing the
        // next event after restore.
        List<GameSessionSnapshot.EventDefinitionSnapshot> definitions = state.definitions().stream()
                .map(GameSessionSnapshotService::captureEventDefinition)
                .toList();
        GameSessionSnapshot.EventFrameSnapshot active = state.active() == null
                ? null : captureEventFrame(state.active());
        return new GameSessionSnapshot.EventSnapshot(
                state.automatic(), state.intervalTicks(), state.lastStart(), state.sequence(),
                state.requested(), state.cancelRequested(), active, definitions, state.history());
    }

    private static GameSessionSnapshot.EventFrameSnapshot captureEventFrame(
            ScenarioEventEngine.Frame frame) {
        MarketEventDefinition definition = frame.definition();
        return new GameSessionSnapshot.EventFrameSnapshot(
                definition.id(), definition.title(), definition.description(), frame.startTick(),
                frame.tick(), frame.sequence(), frame.phase());
    }

    private static GameSessionSnapshot.EventDefinitionSnapshot captureEventDefinition(
            MarketEventDefinition definition) {
        return new GameSessionSnapshot.EventDefinitionSnapshot(
                definition.id(), definition.enabled(), definition.weight(), definition.durationTicks(),
                definition.phaseSwitchPercent(), captureImpactMap(definition.firstPhase()),
                captureImpactMap(definition.secondPhase()), definition.title(), definition.description());
    }

    private static Map<String, GameSessionSnapshot.EventImpactSnapshot> captureImpactMap(
            Map<MarketEventDefinition.Role, MarketEventDefinition.Impact> source) {
        Map<String, GameSessionSnapshot.EventImpactSnapshot> result = new TreeMap<>();
        source.forEach((role, impact) -> result.put(role.name(), new GameSessionSnapshot.EventImpactSnapshot(
                impact.coverage(), impact.direction(), impact.activity(), impact.volumeMultiplier(),
                impact.aggression(), impact.spreadMultiplier())));
        return Map.copyOf(result);
    }

    private static List<GameSessionSnapshot.IdentitySnapshot> captureIdentities(
            ActorDirectory directory) {
        return directory.identitySnapshots();
    }

    private static List<GameSessionSnapshot.ActorRuntimeSnapshot> captureActorRuntimes(
            ActorDirectory directory,
            List<GameSessionSnapshot.WorkingOrderSnapshot> workingOrders,
            int tick,
            String symbol,
            long captureClockMillis, LaoWangRuntime.ContinuationState laoWangDepthV2) {
        Map<String, GameSessionSnapshot.WorkingOrderSnapshot> workingOrdersById = new TreeMap<>();
        for (var order : workingOrders) {
            if (workingOrdersById.putIfAbsent(order.orderId(), order) != null) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.INVALID_LIVE_STATE,
                        "duplicate working order ID during actor tracking projection: " + order.orderId());
            }
        }
        Map<String, Long> lastOrderTicks = workingOrders.stream()
                .collect(Collectors.groupingBy(GameSessionSnapshot.WorkingOrderSnapshot::ownerId,
                        Collectors.mapping(GameSessionSnapshot.WorkingOrderSnapshot::logicalPlacementTick,
                                Collectors.collectingAndThen(Collectors.maxBy(Long::compareTo),
                                        optional -> optional.orElse(-1L)))));
        List<GameSessionSnapshot.ActorRuntimeSnapshot> result = new ArrayList<>();
        for (ActorEntry entry : directory.entries()) {
            RuntimeFacts facts = runtimeFacts(entry, tick, symbol, captureClockMillis, laoWangDepthV2);
            GameSessionSnapshot.ActorContinuationSnapshot continuation = facts.continuation();
            if (laoWangDepthV2 != null) {
                continuation = projectSchema2OrderTracking(
                        entry.actorId(), continuation, workingOrdersById);
            }
            result.add(new GameSessionSnapshot.ActorRuntimeSnapshot(
                    entry.actorId(), entry.family(), entry.accountId(), facts.activeMode(),
                    facts.decisionCycleCount(), facts.currentGoalId(), facts.lastTradeTick(),
                    lastOrderTicks.getOrDefault(entry.actorId(), -1L), facts.cooldownRemainingTicks(),
                    facts.phase(), facts.phaseTicks(), facts.manualLock(), facts.averageCostPrice(),
                    facts.realizedPnl(), facts.peakReference(), facts.consecutiveLosses(),
                    facts.counters(), continuation));
        }
        result.sort(Comparator.comparing(GameSessionSnapshot.ActorRuntimeSnapshot::actorId));
        return List.copyOf(result);
    }

    /** Captures only complete same-owner V2 tracking state from this order-book cut. */
    private static GameSessionSnapshot.ActorContinuationSnapshot projectSchema2OrderTracking(
            String actorId,
            GameSessionSnapshot.ActorContinuationSnapshot continuation,
            Map<String, GameSessionSnapshot.WorkingOrderSnapshot> workingOrdersById) {
        return new GameSessionSnapshot.ActorContinuationSnapshot(
                projectOwnedWorkingOrderTracking(actorId, continuation.trackedOrderAgesMillis(),
                        workingOrdersById),
                projectOwnedWorkingOrderTracking(actorId, continuation.managedOrderPlacementTicks(),
                        workingOrdersById),
                continuation.orderManagementCounter(), continuation.nextEventTick(),
                continuation.targetReferencePrice(), continuation.marketBehavior(),
                continuation.botStrategy());
    }

    private static Map<String, Long> projectOwnedWorkingOrderTracking(
            String actorId, Map<String, Long> tracked,
            Map<String, GameSessionSnapshot.WorkingOrderSnapshot> workingOrdersById) {
        Map<String, Long> projected = new TreeMap<>();
        for (Map.Entry<String, Long> entry : tracked.entrySet()) {
            GameSessionSnapshot.WorkingOrderSnapshot order = workingOrdersById.get(entry.getKey());
            if (order == null) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.INVALID_LIVE_STATE,
                        "actor order tracking has no same-cut working order: " + entry.getKey());
            }
            if (!actorId.equals(order.ownerId())) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.INVALID_LIVE_STATE,
                        "actor order tracking points at a foreign working order: " + entry.getKey());
            }
            projected.put(entry.getKey(), entry.getValue());
        }
        return projected;
    }

    private static List<GameSessionSnapshot.GoalBeliefRiskSnapshot> captureGoalBeliefRisk(
            ActorDirectory directory,
            List<GameSessionSnapshot.AccountSnapshot> accounts,
            int tick,
            String symbol, LaoWangRuntime.ContinuationState laoWangDepthV2) {
        Map<String, GameSessionSnapshot.AccountSnapshot> accountsByActor = accounts.stream()
                .collect(Collectors.toUnmodifiableMap(
                        GameSessionSnapshot.AccountSnapshot::ownerId, Function.identity()));
        List<GameSessionSnapshot.GoalBeliefRiskSnapshot> result = new ArrayList<>();
        for (ActorEntry entry : directory.entries()) {
            if (LAO_WANG_ACTOR_ID.equals(entry.actorId()) && laoWangDepthV2 != null) {
                result.add(projectLaoWangDepthV2(laoWangDepthV2, accountsByActor.get(entry.actorId())));
            } else {
                GoalFacts facts = goalFacts(entry, accountsByActor.get(entry.actorId()), tick, symbol);
                result.add(projectGoalFacts(entry.actorId(), facts));
            }
        }
        result.sort(Comparator.comparing(GameSessionSnapshot.GoalBeliefRiskSnapshot::actorId));
        return List.copyOf(result);
    }

    private static GameSessionSnapshot.GoalBeliefRiskSnapshot projectGoalFacts(
            String actorId, GoalFacts facts) {
        return new GameSessionSnapshot.GoalBeliefRiskSnapshot(
                actorId, facts.activeMode(), toGoal(facts.actualGoal(), facts.account()),
                toGoal(facts.terminalGoal(), facts.account()),
                facts.goalHistory().stream().map(goal -> toGoal(goal, null)).toList(),
                toEvidence(facts.evidence()), toBelief(facts.belief()), toRisk(facts.risk()),
                toPendingGoal(facts.pendingGoal()));
    }

    /** Pure schema-2 mirror derived exclusively from the captured actor bundle and account DTO. */
    public static GameSessionSnapshot.GoalBeliefRiskSnapshot projectLaoWangDepthV2(
            LaoWangRuntime.ContinuationState state, GameSessionSnapshot.AccountSnapshot account) {
        var belief = state.beliefState();
        var aware = state.goalAwareState();
        boolean active = belief.activeMode() == StockMainAction.model.belief.BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2;
        AgentGoal actual = active ? aware.currentGoal() : state.compatibilityState().currentGoal();
        List<AgentGoal> history = active ? aware.goalHistory() : state.compatibilityState().goalHistory();
        AgentGoal terminal = active ? aware.lastTerminalGoal() : lastTerminal(history);
        GoalEvidenceState evidence = !active ? GoalEvidenceState.empty(LAO_WANG_ACTOR_ID)
                : aware.lastEvaluation() != null ? aware.lastEvaluation().decision().evidenceState()
                : aware.restoredEvidenceState() != null ? aware.restoredEvidenceState()
                : GoalEvidenceState.empty(LAO_WANG_ACTOR_ID);
        RiskFacts risk = null;
        if (active) {
            var riskState = aware.riskState();
            var evaluation = riskState.lastEvaluation();
            risk = new RiskFacts(evaluation == null ? null : toRiskAssessment(evaluation),
                    normalizeEvaluationTick(riskState.lastEvaluationTick()), riskState.trackedGoalId(),
                    riskState.requiredStableTicks(), riskState.maxPauseTicks());
        }
        return projectGoalFacts(LAO_WANG_ACTOR_ID, new GoalFacts(
                state.runtimeMode().name() + "|" + belief.activeMode().name(), actual, terminal,
                history, evidence, beliefFacts(LAO_WANG_ACTOR_ID, belief), risk,
                active ? aware.pendingCreate() : null, account));
    }

    private static GameSessionSnapshot.GoalSnapshot toGoal(
            AgentGoal goal, GameSessionSnapshot.AccountSnapshot account) {
        if (goal == null) return null;
        GameSessionSnapshot.GoalProgressSnapshot progress = null;
        if (account != null) {
            AccountSnapshot live = new AccountSnapshot(
                    account.availableCashCents(), account.frozenCashCents(),
                    account.availableShares(), account.frozenShares());
            GoalProgress value = new GoalProgressEvaluator().evaluate(goal, live);
            progress = new GameSessionSnapshot.GoalProgressSnapshot(
                    value.currentSettledShares(), value.progressShares(), value.remainingShares(),
                    value.targetDeltaShares(), value.completed());
        }
        return new GameSessionSnapshot.GoalSnapshot(
                goal.goalId(), goal.ownerAgentId(), goal.symbol(), goal.goalType().name(),
                goal.baselineSettledShares(), goal.targetDeltaShares(), goal.state().name(),
                goal.createdTick(), goal.activatedTick(), goal.updatedTick(), goal.reasonCategory(),
                goal.terminationReason() == null ? null : goal.terminationReason().name(), progress);
    }

    private static GameSessionSnapshot.GoalEvidenceSnapshot toEvidence(GoalEvidenceState state) {
        GoalEvidenceState value = state == null ? GoalEvidenceState.empty("") : state;
        return new GameSessionSnapshot.GoalEvidenceSnapshot(
                value.activeGoalType() == null ? null : value.activeGoalType().name(),
                value.lifecycle().name(), value.supportStreak(), value.supportCountWindow(),
                value.contradictionStreak(), value.contradictionCountWindow(), value.firstQualifyingTick(),
                value.lastQualifyingTick(), value.lastMeaningfulSettledProgressTick(),
                value.ticksSinceMeaningfulSettledProgress(), value.crossDirectionStabilizationCount(),
                value.conflictCount(), value.uncertaintyCount(), value.sameDirectionCooldownRemaining(),
                value.lastDecisionOperation().name(), value.lastDecisionReason().name(),
                value.lastEvaluatedTick());
    }

    private static GameSessionSnapshot.PendingGoalSnapshot toPendingGoal(Object pending) {
        if (pending instanceof LaoWangActualGoalMutationAdapter.PendingCreate value) {
            return new GameSessionSnapshot.PendingGoalSnapshot(
                    LAO_WANG_ACTOR_ID, value.actualGoalId(), value.decisionGoalId(), value.symbol(),
                    value.goalType().name(), value.baselineSettledShares(), value.targetDeltaShares(),
                    value.proposalTick(), value.activationTick(), value.reasonCategory(),
                    value.nextGoalSequence());
        }
        if (pending instanceof BlackSharkActualGoalMutationAdapter.PendingCreate value) {
            return new GameSessionSnapshot.PendingGoalSnapshot(
                    BLACK_SHARK_ACTOR_ID, value.actualGoalId(), value.decisionGoalId(), value.symbol(),
                    value.goalType().name(), value.baselineSettledShares(), value.targetDeltaShares(),
                    value.proposalTick(), value.activationTick(), value.reasonCategory(),
                    value.nextGoalSequence());
        }
        return null;
    }

    private static GameSessionSnapshot.BeliefRuntimeSnapshot toBelief(
            BeliefFacts facts) {
        if (facts == null) return emptyBelief("BELIEF_OFF", "BELIEF_OFF");
        List<GameSessionSnapshot.BeliefStateSnapshot> beliefs = facts.view().snapshots().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(key -> key.qualifiedId())))
                .map(entry -> toBeliefState(entry.getValue()))
                .toList();
        List<GameSessionSnapshot.PendingObservationSnapshot> current = facts.currentQueue().stream()
                .map(observation -> toPending(facts.actorId(), observation)).toList();
        List<GameSessionSnapshot.PendingObservationSnapshot> next = facts.nextQueue().stream()
                .map(observation -> toPending(facts.actorId(), observation)).toList();
        return new GameSessionSnapshot.BeliefRuntimeSnapshot(
                facts.activeMode(), facts.requestedMode(), facts.lastObservationTick(),
                facts.lastUpdateTick(), facts.updateCount(), facts.duplicateUpdateCount(),
                beliefs, current, next, facts.traceFingerprints());
    }

    private static GameSessionSnapshot.BeliefRuntimeSnapshot emptyBelief(
            String activeMode, String requestedMode) {
        return new GameSessionSnapshot.BeliefRuntimeSnapshot(
                activeMode, requestedMode, -1, -1, 0, 0, List.of(), List.of(), List.of(), List.of());
    }

    private static GameSessionSnapshot.BeliefStateSnapshot toBeliefState(BeliefSnapshot state) {
        List<String> contributors = state.contributors().stream()
                .map(GameSessionSnapshotService::formatContributor).toList();
        return new GameSessionSnapshot.BeliefStateSnapshot(
                state.key().qualifiedId(), state.key().subject().toString(),
                state.key().proposition().qualifiedId(), state.key().proposition().category(),
                state.stance().name(), state.confidence(), state.lifecycle().name(),
                state.firstObservedTick(), state.lastEvidenceTick(), state.lastContradictedTick(),
                contributors);
    }

    private static String formatContributor(EvidenceContributionSummary contributor) {
        return contributor.category().name() + "/" + contributor.source().name() + "/"
                + contributor.provenanceKey() + "@" + contributor.observedTick() + ":"
                + contributor.signedContribution();
    }

    private static GameSessionSnapshot.PendingObservationSnapshot toPending(
            String actorId, OwnExecutionObservation observation) {
        return new GameSessionSnapshot.PendingObservationSnapshot(
                actorId, "own-execution", observation.tick(), observation.tick() + 1,
                observation.kind().name(), observation.side().name(), observation.type().name(),
                observation.price(), observation.volume(), observation.accepted(), observation.reason());
    }

    private static GameSessionSnapshot.RiskSnapshot toRisk(RiskFacts facts) {
        if (facts == null || facts.assessment() == null) {
            return new GameSessionSnapshot.RiskSnapshot(
                    "NORMAL", "NONE", "", -1, 0, 0,
                    RiskRecoveryPolicy.DEFAULT_REQUIRED_STABLE_TICKS,
                    RiskRecoveryPolicy.DEFAULT_MAX_PAUSE_TICKS,
                    false, false, true, false, false, "NONE");
        }
        RiskAssessment assessment = facts.assessment();
        int lastEvaluationTick = facts.lastEvaluationTick();
        String trackedGoalId = facts.trackedGoalId() == null ? "" : facts.trackedGoalId();
        return new GameSessionSnapshot.RiskSnapshot(
                assessment.state().name(), assessment.cause().name(), trackedGoalId,
                Math.max(-1, lastEvaluationTick), assessment.stableTicks(), assessment.pauseAgeTicks(),
                facts.requiredStableTicks(), facts.maxPauseTicks(), assessment.riskActive(),
                assessment.defensiveRequired(), assessment.recoverySafe(), assessment.resolved(),
                assessment.fallbackActive(), assessment.reasonCode());
    }

    private static List<GameSessionSnapshot.PendingObservationSnapshot> capturePendingObservations(
            ActorDirectory directory, LaoWangRuntime.ContinuationState laoWangDepthV2) {
        List<GameSessionSnapshot.PendingObservationSnapshot> result = new ArrayList<>();
        ActorEntry lao = directory.byActorId(LAO_WANG_ACTOR_ID);
        if (lao != null && lao.trader() instanceof RetailInvestorAI) {
            LaoWangRuntime runtime = directory.model().getLaoWangRuntime();
            if (runtime != null) {
                LaoWangBeliefRuntime.RuntimeState state = laoWangDepthV2 != null
                        ? laoWangDepthV2.beliefState() : runtime.beliefRuntime().captureState();
                addBeliefQueues(result, LAO_WANG_ACTOR_ID,
                        state.currentTickQueue(), state.nextTickQueue());
            }
        }
        ActorEntry black = directory.byActorId(BLACK_SHARK_ACTOR_ID);
        if (black != null && black.trader() instanceof InstitutionalTraderAI) {
            BlackSharkRuntime runtime = directory.model().getBlackSharkRuntimeForVerification();
            if (runtime != null) {
                BlackSharkBeliefRuntime.RuntimeState state = runtime.beliefRuntime().captureState();
                addBeliefQueues(result, BLACK_SHARK_ACTOR_ID,
                        state.currentTickQueue(), state.nextTickQueue());
            }
        }
        result.sort(Comparator.comparing(GameSessionSnapshot.PendingObservationSnapshot::actorId)
                .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::deliveryTick)
                .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::sourceTick)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::sourceIdentity)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::semantic)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::kind)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::side)
                .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::orderType)
                .thenComparingDouble(GameSessionSnapshot.PendingObservationSnapshot::price)
                .thenComparingInt(GameSessionSnapshot.PendingObservationSnapshot::quantity));
        return List.copyOf(result);
    }

    private static void addBeliefQueues(
            List<GameSessionSnapshot.PendingObservationSnapshot> target,
            String actorId,
            List<OwnExecutionObservation> current,
            List<OwnExecutionObservation> next) {
        current.forEach(observation -> target.add(toPending(actorId, observation)));
        next.forEach(observation -> target.add(toPending(actorId, observation)));
    }

    private static RuntimeFacts runtimeFacts(
            ActorEntry entry, int tick, String symbol, long captureClockMillis,
            LaoWangRuntime.ContinuationState laoWangDepthV2) {
        Trader trader = entry.trader();
        AgentGoal currentGoal = null;
        long decisionCycles = 0;
        String activeMode = modeFor(entry, entry.directory().model());
        long lastTradeTick = -1;
        long cooldown = 0;
        String phase = "";
        int phaseTicks = 0;
        boolean manualLock = false;
        double average = 0.0;
        double realized = 0.0;
        double peak = 0.0;
        int losses = 0;
        Map<String, Long> counters = new TreeMap<>();
        Map<String, Long> trackedOrderAgesMillis = Map.of();
        Map<String, Long> managedOrderPlacementTicks = Map.of();
        long orderManagementCounter = 0L;
        long nextEventTick = -1L;
        double targetReferencePrice = 0.0;
        GameSessionSnapshot.MarketBehaviorSnapshot marketBehaviorSnapshot = null;
        BotStrategyContinuationState botStrategyState = null;

        if (trader instanceof MarketBehavior marketBehavior) {
            MarketBehavior.SnapshotState state = marketBehavior.captureSnapshotState(captureClockMillis);
            marketBehaviorSnapshot = new GameSessionSnapshot.MarketBehaviorSnapshot(
                    state.timeStep(), state.marketTrend(), state.longTermMeanPrice(),
                    state.lastOrderAgeMillis(), state.orderCooldownMillis());
        } else if (trader instanceof RetailInvestorAI retail) {
            cooldown = retail.getCooldownStepsForSnapshot();
            lastTradeTick = retail.getLastTradeStepForSnapshot();
            average = retail.getAverageCostPrice();
            realized = retail.getRealizedPnl();
            peak = retail.getPeakPriceSinceEntryForSnapshot();
            losses = retail.getConsecutiveLossesForSnapshot();
            trackedOrderAgesMillis = retail.captureOrderAgesForSnapshot(captureClockMillis);
            managedOrderPlacementTicks = retail.captureBotOrderTicksForSnapshot();
            orderManagementCounter = retail.getOrderManagementCounterForSnapshot();
        } else if (trader instanceof MainForceStrategyWithOrderBook mainForce) {
            phase = mainForce.getPhaseNameForSnapshot();
            phaseTicks = mainForce.getPhaseTicksForSnapshot();
            cooldown = mainForce.getCooldownTicksForSnapshot();
            manualLock = mainForce.isManualLockForSnapshot();
            average = mainForce.getAverageCostPrice();
            peak = mainForce.getPeakTotalAssetsForSnapshot();
            trackedOrderAgesMillis = mainForce.captureOrderAgesForSnapshot(captureClockMillis);
            orderManagementCounter = mainForce.getOrderManagementCounterForSnapshot();
            nextEventTick = mainForce.getNextMarketEventTickForSnapshot();
            targetReferencePrice = mainForce.getTargetPriceForSnapshot();
        } else if (trader instanceof InstitutionalTraderAI institutional) {
            cooldown = institutional.getCooldownTicksForSnapshot();
            lastTradeTick = institutional.getRuntimeTraceTickForSnapshot();
            phase = institutional.getStatus();
        } else if (trader instanceof NoiseTraderAI noise) {
            cooldown = noise.getCooldownTicksForSnapshot();
        } else if (trader instanceof PersonalAI personal) {
            average = personal.getAverageCostPrice();
        }

        if (trader instanceof RetailInvestorAI) {
            BotStrategy botStrategy = entry.directory().model()
                    .getRetailBotStrategyForSnapshot(trader);
            if (botStrategy != null) {
                botStrategyState = botStrategy.captureContinuationState();
            }
        }

        if (LAO_WANG_ACTOR_ID.equals(entry.actorId()) && laoWangDepthV2 != null) {
            var belief = laoWangDepthV2.beliefState();
            boolean active = belief.activeMode() == StockMainAction.model.belief.BeliefRuntimeMode.GOAL_AWARE_DEPTH_V2;
            var aware = laoWangDepthV2.goalAwareState();
            var compatibility = laoWangDepthV2.compatibilityState();
            activeMode = laoWangDepthV2.runtimeMode().name() + "|" + belief.activeMode().name();
            currentGoal = active ? aware.currentGoal() : compatibility.currentGoal();
            decisionCycles = active ? aware.diagnosticEvaluationCount() : compatibility.decisionCycleCount();
            counters.put("nextGoalSequence", (long) (active ? aware.nextGoalSequence() : compatibility.nextGoalSequence()));
            counters.put("goalHistorySize", (long) (active ? aware.goalHistory().size() : compatibility.goalHistory().size()));
            if (!active) counters.put("lastTerminalTick", Math.max(0L, compatibility.lastTerminalTick()));
        } else if (LAO_WANG_ACTOR_ID.equals(entry.actorId())) {
            LaoWangRuntime runtime = entry.directory().model().getLaoWangRuntime();
            if (runtime != null) {
                currentGoal = runtime.actualGoal().orElse(null);
                if (runtime.isGoalAwareActive()) {
                    decisionCycles = runtime.goalAwareDiagnosticsSnapshot(tick).evaluationCount();
                    counters.put("nextGoalSequence",
                            (long) runtime.goalAwareRuntimeForVerification().nextGoalSequence());
                } else {
                    decisionCycles = runtime.runtime().decisionCycleCount();
                    counters.put("nextGoalSequence", (long) runtime.runtime().nextGoalSequence());
                    counters.put("lastTerminalTick", Math.max(0L, runtime.runtime().lastTerminalTick()));
                }
                counters.put("goalHistorySize", (long) (runtime.isGoalAwareActive()
                        ? runtime.goalAwareRuntimeForVerification().goalHistory().size()
                        : runtime.runtime().goalHistory().size()));
            }
        } else if (BLACK_SHARK_ACTOR_ID.equals(entry.actorId())) {
            BlackSharkRuntime runtime = entry.directory().model().getBlackSharkRuntimeForVerification();
            if (runtime != null) {
                if (runtime.isGoalAwareActive()) {
                    var goalRuntime = runtime.goalAwareRuntimeForVerification();
                    currentGoal = goalRuntime.currentGoal().orElse(null);
                    decisionCycles = runtime.goalAwareDiagnosticsSnapshot(tick).evaluationCount();
                    counters.put("nextGoalSequence", (long) goalRuntime.nextGoalSequence());
                    counters.put("goalHistorySize", (long) goalRuntime.goalHistory().size());
                } else {
                    currentGoal = runtime.runtime().currentGoal().orElse(null);
                    decisionCycles = runtime.runtime().decisionCycleCount();
                    counters.put("nextGoalSequence", (long) runtime.runtime().nextGoalSequence());
                    counters.put("goalHistorySize", (long) runtime.runtime().goalHistory().size());
                    counters.put("lastTerminalTick", Math.max(0L, runtime.runtime().lastTerminalTick()));
                }
            }
        } else if (KEVIN_ACTOR_ID.equals(entry.actorId())) {
            Optional<KevinGoalCoordinator> coordinator = entry.directory().model()
                    .getKevinGoalCoordinator();
            if (coordinator.isPresent()) {
                KevinGoalCoordinator value = coordinator.get();
                currentGoal = value.currentGoal().orElse(null);
                decisionCycles = value.decisionCycleCount();
                counters.put("nextGoalSequence", (long) value.runtime().nextGoalSequence());
                counters.put("lastTerminalTick", Math.max(0L, value.runtime().lastTerminalTick()));
                counters.put("goalHistorySize", (long) value.goalHistory().size());
            }
        } else if (YONGSHENG_ACTOR_ID.equals(entry.actorId())) {
            YongshengRuntime runtime = entry.directory().model().getYongshengRuntimeForVerification();
            if (runtime != null) {
                currentGoal = runtime.runtime().currentGoal().orElse(null);
                decisionCycles = runtime.runtime().decisionCycleCount();
                counters.put("nextGoalSequence", (long) runtime.runtime().nextGoalSequence());
                counters.put("lastTerminalTick", Math.max(0L, runtime.runtime().lastTerminalTick()));
                counters.put("goalHistorySize", (long) runtime.runtime().goalHistory().size());
            }
        }
        if (currentGoal != null) counters.put("currentGoalCreatedTick", (long) currentGoal.createdTick());
        return new RuntimeFacts(activeMode, decisionCycles, currentGoal == null ? null : currentGoal.goalId(),
                lastTradeTick, cooldown, phase, phaseTicks, manualLock, average, realized, peak, losses,
                counters, new GameSessionSnapshot.ActorContinuationSnapshot(
                        trackedOrderAgesMillis, managedOrderPlacementTicks, orderManagementCounter,
                        nextEventTick, targetReferencePrice, marketBehaviorSnapshot, botStrategyState));
    }

    private static String modeFor(ActorEntry entry, StockMarketModel model) {
        return switch (entry.actorId()) {
            case LAO_WANG_ACTOR_ID -> model.getLaoWangRuntimeMode().name() + "|"
                    + model.getLaoWangBeliefRuntimeMode().name();
            case BLACK_SHARK_ACTOR_ID -> model.getBlackSharkRuntimeMode().name() + "|"
                    + model.getBlackSharkBeliefRuntimeMode().name();
            case YONGSHENG_ACTOR_ID -> model.getYongshengRuntimeMode().name();
            case KEVIN_ACTOR_ID -> model.getKevinGoalCoordinator()
                    .map(coordinator -> coordinator.strategyMode().name()).orElse("LEGACY");
            default -> "LEGACY";
        };
    }

    private static GoalFacts goalFacts(
            ActorEntry entry,
            GameSessionSnapshot.AccountSnapshot account,
            int tick,
            String symbol) {
        StockMarketModel model = entry.directory().model();
        AgentGoal actual = null;
        AgentGoal terminal = null;
        List<AgentGoal> history = List.of();
        GoalEvidenceState evidence = GoalEvidenceState.empty(entry.actorId());
        BeliefFacts belief = emptyBeliefFacts(entry.actorId());
        RiskFacts risk = null;
        Object pendingGoal = null;
        String activeMode = modeFor(entry, model);

        if (LAO_WANG_ACTOR_ID.equals(entry.actorId())) {
            LaoWangRuntime runtime = model.getLaoWangRuntime();
            if (runtime != null) {
                LaoWangBeliefRuntime.RuntimeState state = runtime.beliefRuntime().captureState();
                belief = beliefFacts(entry.actorId(), state);
                if (runtime.isGoalAwareActive()) {
                    LaoWangGoalAwareRuntime value = runtime.goalAwareRuntimeForVerification();
                    actual = value.currentGoal().orElse(null);
                    terminal = value.terminalGoal();
                    history = value.goalHistory();
                    evidence = value.evidenceState();
                    RiskRecoveryPolicy.StateSnapshot riskState = value.riskRecoveryState();
                    RiskRecoveryPolicy.Evaluation evaluation = riskState.lastEvaluation();
                    risk = new RiskFacts(evaluation == null ? null : toRiskAssessment(evaluation),
                            normalizeEvaluationTick(riskState.lastEvaluationTick()),
                            riskState.trackedGoalId(), riskState.requiredStableTicks(),
                            riskState.maxPauseTicks());
                    pendingGoal = value.pendingCreate();
                } else {
                    actual = runtime.runtime().currentGoal().orElse(null);
                    history = runtime.runtime().goalHistory();
                    terminal = lastTerminal(history);
                    if (runtime.beliefMode() == StockMainAction.model.belief.BeliefRuntimeMode.GOAL_SHADOW) {
                        evidence = runtime.goalShadowDiagnosticsSnapshot().evidenceState();
                    }
                }
            }
        } else if (BLACK_SHARK_ACTOR_ID.equals(entry.actorId())) {
            BlackSharkRuntime runtime = model.getBlackSharkRuntimeForVerification();
            if (runtime != null) {
                BlackSharkBeliefRuntime.RuntimeState state = runtime.beliefRuntime().captureState();
                belief = beliefFacts(entry.actorId(), state);
                if (runtime.isGoalAwareActive()) {
                    var value = runtime.goalAwareRuntimeForVerification();
                    actual = value.currentGoal().orElse(null);
                    terminal = value.terminalGoal();
                    history = value.goalHistory();
                    evidence = value.evidenceState();
                } else {
                    actual = runtime.runtime().currentGoal().orElse(null);
                    history = runtime.runtime().goalHistory();
                    terminal = lastTerminal(history);
                    if (runtime.isGoalShadowActive()) {
                        evidence = runtime.goalShadowDiagnosticsSnapshot().evidenceState();
                    }
                }
                if (runtime.isGoalAwareActive()) {
                    pendingGoal = runtime.goalAwareRuntimeForVerification().pendingCreate();
                }
                var continuation = runtime.goalAwareRuntimeForVerification().riskContinuation();
                var support = runtime.support().snapshot();
                if (continuation != null) {
                    risk = new RiskFacts(continuation.assessment(),
                            continuation.lastEvaluationTick(), continuation.trackedGoalId(),
                            continuation.requiredStableTicks(), continuation.maxPauseTicks());
                } else if (support.lastDecision() != null && support.lastDecision().riskAssessment() != null) {
                    risk = new RiskFacts(support.lastDecision().riskAssessment(),
                            support.lastDecision().tick(), actual == null ? "" : actual.goalId(), 3, 240);
                }
            }
        } else if (KEVIN_ACTOR_ID.equals(entry.actorId())) {
            Optional<KevinGoalCoordinator> coordinator = model.getKevinGoalCoordinator();
            if (coordinator.isPresent()) {
                KevinGoalCoordinator value = coordinator.get();
                actual = value.currentGoal().orElse(null);
                history = value.goalHistory();
                terminal = lastTerminal(history);
            }
        } else if (YONGSHENG_ACTOR_ID.equals(entry.actorId())) {
            YongshengRuntime runtime = model.getYongshengRuntimeForVerification();
            if (runtime != null) {
                actual = runtime.runtime().currentGoal().orElse(null);
                history = runtime.runtime().goalHistory();
                terminal = lastTerminal(history);
                var support = runtime.support().snapshot();
                if (support.lastDecision() != null && support.lastDecision().riskAssessment() != null) {
                    risk = new RiskFacts(support.lastDecision().riskAssessment(),
                            support.lastDecision().tick(), actual == null ? "" : actual.goalId(), 3, 240);
                }
            }
        }
        return new GoalFacts(activeMode, actual, terminal, history, evidence, belief, risk,
                pendingGoal, account);
    }

    private static RiskAssessment toRiskAssessment(RiskRecoveryPolicy.Evaluation evaluation) {
        return new RiskAssessment(
                RiskAssessment.State.valueOf(evaluation.state().name()),
                RiskAssessment.Cause.valueOf(evaluation.cause().name()), evaluation.riskActive(),
                evaluation.defensiveRequired(), evaluation.recoverySafe(), evaluation.resolved(),
                evaluation.fallbackActive(), evaluation.stableTicks(), evaluation.pauseAgeTicks(),
                evaluation.stopDistance(), evaluation.reasonCode(), null);
    }

    private static int normalizeEvaluationTick(int tick) {
        return tick == Integer.MIN_VALUE ? -1 : Math.max(-1, tick);
    }

    private static AgentGoal lastTerminal(List<AgentGoal> history) {
        for (int i = history.size() - 1; i >= 0; i--) {
            AgentGoal goal = history.get(i);
            if (goal != null && goal.isTerminal()) return goal;
        }
        return null;
    }

    private static BeliefFacts beliefFacts(
            String actorId, LaoWangBeliefRuntime.RuntimeState state) {
        return new BeliefFacts(actorId, state.activeMode().name(), state.requestedMode().name(),
                state.lastObservationTick(), state.lastUpdateTick(), state.updateCount(),
                state.duplicateUpdateCount(), state.currentView(), state.currentTickQueue(),
                state.nextTickQueue(), state.trace().stream()
                        .map(entry -> entry.beliefFingerprint()).toList());
    }

    private static BeliefFacts beliefFacts(
            String actorId, BlackSharkBeliefRuntime.RuntimeState state) {
        return new BeliefFacts(actorId, state.activeMode().name(), state.requestedMode().name(),
                state.lastObservationTick(), state.lastUpdateTick(), state.updateCount(),
                state.duplicateUpdateCount(), state.currentView(), state.currentTickQueue(),
                state.nextTickQueue(), state.traceFingerprints());
    }

    private static BeliefFacts emptyBeliefFacts(String actorId) {
        return new BeliefFacts(actorId, "BELIEF_OFF", "BELIEF_OFF", -1, -1, 0, 0,
                BeliefView.empty(actorId), List.of(), List.of(), List.of());
    }

    private static long totalShares(List<GameSessionSnapshot.AccountSnapshot> accounts) {
        long total = 0;
        for (GameSessionSnapshot.AccountSnapshot account : accounts) {
            total = Math.addExact(total, account.totalShares());
        }
        return total;
    }

    private static long elapsedMillis(long nowMillis, long previousMillis) {
        if (previousMillis < 0) return -1L;
        if (nowMillis <= previousMillis) return 0L;
        long elapsed = nowMillis - previousMillis;
        return elapsed < 0L ? Long.MAX_VALUE : elapsed;
    }

    private record RuntimeFacts(
            String activeMode,
            long decisionCycleCount,
            String currentGoalId,
            long lastTradeTick,
            long cooldownRemainingTicks,
            String phase,
            int phaseTicks,
            boolean manualLock,
            double averageCostPrice,
            double realizedPnl,
            double peakReference,
            int consecutiveLosses,
            Map<String, Long> counters,
            GameSessionSnapshot.ActorContinuationSnapshot continuation) { }

    private record GoalFacts(
            String activeMode,
            AgentGoal actualGoal,
            AgentGoal terminalGoal,
            List<AgentGoal> goalHistory,
            GoalEvidenceState evidence,
            BeliefFacts belief,
            RiskFacts risk,
            Object pendingGoal,
            GameSessionSnapshot.AccountSnapshot account) { }

    private record BeliefFacts(
            String actorId,
            String activeMode,
            String requestedMode,
            long lastObservationTick,
            long lastUpdateTick,
            long updateCount,
            long duplicateUpdateCount,
            BeliefView view,
            List<OwnExecutionObservation> currentQueue,
            List<OwnExecutionObservation> nextQueue,
            List<String> traceFingerprints) { }

    private record RiskFacts(
            RiskAssessment assessment,
            int lastEvaluationTick,
            String trackedGoalId,
            int requiredStableTicks,
            int maxPauseTicks) { }

    private static <T> T require(T value, String field) {
        if (value == null) {
            fail(SnapshotCaptureException.Code.INVALID_LIVE_STATE, field + " is unavailable");
        }
        return value;
    }

    private static void fail(SnapshotCaptureException.Code code, String message) {
        throw new SnapshotCaptureException(code, message);
    }

    private static String message(RuntimeException exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    private record ActorEntry(
            Trader trader,
            UserAccount account,
            String actorId,
            String accountId,
            String family,
            String legacyTraderId,
            String legacyTraderType,
            boolean importantActor,
            ActorDirectory directory) { }

    /** Stable, identity-based directory for all existing model-owned actors/accounts. */
    private static final class ActorDirectory {
        private final StockMarketModel model;
        private final List<ActorEntry> entries;
        private final IdentityHashMap<Trader, ActorEntry> byTrader;
        private final IdentityHashMap<UserAccount, ActorEntry> byAccount;
        private final Map<String, ActorEntry> byActorId;

        private ActorDirectory(
                StockMarketModel model,
                List<ActorEntry> entries,
                IdentityHashMap<Trader, ActorEntry> byTrader,
                IdentityHashMap<UserAccount, ActorEntry> byAccount,
                Map<String, ActorEntry> byActorId) {
            this.model = model;
            this.entries = List.copyOf(entries);
            this.byTrader = byTrader;
            this.byAccount = byAccount;
            this.byActorId = Map.copyOf(byActorId);
        }

        static ActorDirectory from(StockMarketModel model) {
            ActorDirectoryBuilder builder = new ActorDirectoryBuilder(model);
            MainForceStrategyWithOrderBook main = require(model.getMainForce(), "mainForce");
            builder.add(main, "MAIN_FORCE", "actor.lin_guo_xiong");
            List<MarketBehavior> marketMakers = model.getMarketMakers();
            for (int i = 0; i < marketMakers.size(); i++) {
                builder.add(marketMakers.get(i), "MARKET_MAKER", "actor.market_maker." + (i + 1));
            }
            List<NoiseTraderAI> noise = model.getNoiseTraders();
            for (int i = 0; i < noise.size(); i++) {
                builder.add(noise.get(i), "NOISE", "actor.noise_trader." + (i + 1));
            }
            Map<InstitutionalTraderAI.Type, Integer> institutionCounts = new java.util.EnumMap<>(
                    InstitutionalTraderAI.Type.class);
            for (InstitutionalTraderAI.Type type : InstitutionalTraderAI.Type.values()) {
                institutionCounts.put(type, 0);
            }
            for (InstitutionalTraderAI institution : model.getInstitutionalInvestors()) {
                int index = institutionCounts.merge(institution.getInstitutionType(), 1, Integer::sum);
                String fallback = switch (institution.getInstitutionType()) {
                    case FOREIGN -> index == 1 ? BLACK_SHARK_ACTOR_ID
                            : "actor.institutional.foreign." + index;
                    case INVESTMENT_TRUST -> index == 1 ? YONGSHENG_ACTOR_ID
                            : "actor.institutional.investment_trust." + index;
                    case DEALER -> "actor.institutional.dealer." + index;
                };
                builder.add(institution, "INSTITUTIONAL", fallback);
            }
            List<RetailInvestorAI> retail = model.getRetailInvestors();
            for (int i = 0; i < retail.size(); i++) {
                String fallback = i == 2 ? LAO_WANG_ACTOR_ID
                        : i == 3 ? KEVIN_ACTOR_ID : "actor.retail_investor." + (i + 1);
                builder.add(retail.get(i), "RETAIL", fallback);
            }
            builder.add(require(model.getUserInvestor(), "userInvestor"), "PERSONAL", PERSONAL_ACTOR_ID);
            return builder.build();
        }

        StockMarketModel model() { return model; }
        List<ActorEntry> entries() { return entries; }
        ActorEntry byActorId(String actorId) { return byActorId.get(actorId); }

        String actorId(Trader trader) {
            ActorEntry entry = byTrader.get(trader);
            if (entry == null) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.UNKNOWN_ACTOR,
                        "unknown Trader identity in snapshot: " + safeDisplay(trader));
            }
            return entry.actorId();
        }

        String accountId(UserAccount account) {
            if (account == null) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.UNKNOWN_ACCOUNT,
                        "working order has no account identity");
            }
            ActorEntry entry = byAccount.get(account);
            if (entry == null) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.UNKNOWN_ACCOUNT,
                        "unknown account identity in snapshot");
            }
            return entry.accountId();
        }

        List<GameSessionSnapshot.IdentitySnapshot> identitySnapshots() {
            return entries.stream().sorted(Comparator.comparing(ActorEntry::actorId))
                    .map(entry -> new GameSessionSnapshot.IdentitySnapshot(
                            entry.actorId(), entry.accountId(), entry.family(), entry.legacyTraderId(),
                            entry.legacyTraderType(), entry.importantActor()))
                    .toList();
        }

        Map<String, String> modeGates(StockMarketModel model) {
            Map<String, String> result = new TreeMap<>();
            for (ActorEntry entry : entries) result.put(entry.actorId(), modeFor(entry, model));
            return Map.copyOf(result);
        }

        private static String safeDisplay(Trader trader) {
            return trader == null ? "null" : String.valueOf(trader.getDisplayName());
        }
    }

    private static final class ActorDirectoryBuilder {
        private final StockMarketModel model;
        private final List<ActorEntry> entries = new ArrayList<>();
        private final IdentityHashMap<Trader, ActorEntry> byTrader = new IdentityHashMap<>();
        private final IdentityHashMap<UserAccount, ActorEntry> byAccount = new IdentityHashMap<>();
        private final Map<String, ActorEntry> byActorId = new LinkedHashMap<>();

        private ActorDirectoryBuilder(StockMarketModel model) { this.model = model; }

        void add(Trader trader, String family, String fallbackActorId) {
            require(trader, "actor");
            UserAccount account = require(trader.getAccount(), "actor account");
            AgentIdentity identity = model.getActorIdentityResolver().resolve(trader).orElse(null);
            String actorId = identity == null ? fallbackActorId : identity.agentId();
            String legacyTraderId = identity == null
                    ? legacyId(trader, fallbackActorId) : identity.legacyTraderId();
            String legacyTraderType = identity == null
                    ? nonBlankOrFallback(trader.getTraderType(), family) : identity.legacyTraderType();
            String accountId = "account." + actorId;
            if (byTrader.containsKey(trader) || byAccount.containsKey(account)
                    || byActorId.containsKey(actorId)) {
                throw new SnapshotCaptureException(SnapshotCaptureException.Code.DUPLICATE_IDENTITY,
                        "duplicate actor/account identity: " + actorId);
            }
            ActorEntry entry = new ActorEntry(trader, account, actorId, accountId, family,
                    legacyTraderId, legacyTraderType, identity != null && identity.importantActor(), null);
            entries.add(entry);
            byTrader.put(trader, entry);
            byAccount.put(account, entry);
            byActorId.put(actorId, entry);
        }

        ActorDirectory build() {
            ActorDirectory directory = new ActorDirectory(model, entries, byTrader, byAccount, byActorId);
            List<ActorEntry> rebound = entries.stream().map(entry -> new ActorEntry(
                    entry.trader(), entry.account(), entry.actorId(), entry.accountId(), entry.family(),
                    entry.legacyTraderId(), entry.legacyTraderType(), entry.importantActor(), directory)).toList();
            IdentityHashMap<Trader, ActorEntry> reboundTraders = new IdentityHashMap<>();
            IdentityHashMap<UserAccount, ActorEntry> reboundAccounts = new IdentityHashMap<>();
            Map<String, ActorEntry> reboundIds = new LinkedHashMap<>();
            for (ActorEntry entry : rebound) {
                reboundTraders.put(entry.trader(), entry);
                reboundAccounts.put(entry.account(), entry);
                reboundIds.put(entry.actorId(), entry);
            }
            ActorDirectory result = new ActorDirectory(model, rebound, reboundTraders,
                    reboundAccounts, reboundIds);
            validateNamedBindings(result);
            return result;
        }

        private void validateNamedBindings(ActorDirectory directory) {
            ActorIdentityResolver resolver = model.getActorIdentityResolver();
            for (NamedAgentAdapter adapter : resolver.namedActors()) {
                if (!directory.byActorId.containsKey(adapter.getAgentId())) {
                    throw new SnapshotCaptureException(SnapshotCaptureException.Code.UNKNOWN_ACTOR,
                            "named actor is not present in live actor directory: " + adapter.getAgentId());
                }
            }
            for (ImportantActorRegistry.Descriptor descriptor : model.getImportantActorRegistry().descriptors()) {
                ActorEntry entry = directory.byActorId.get(descriptor.identity().agentId());
                if (entry == null || !entry.importantActor()
                        || !descriptor.identity().legacyTraderId().equals(entry.legacyTraderId())) {
                    throw new SnapshotCaptureException(SnapshotCaptureException.Code.UNKNOWN_ACTOR,
                            "important actor binding is incomplete: " + descriptor.identity().agentId());
                }
            }
        }

        private static String legacyId(Trader trader, String fallback) {
            if (trader instanceof RetailInvestorAI retail) return nonBlankOrFallback(
                    retail.getTraderID(), fallback);
            return nonBlankOrFallback(trader.getDisplayName(), fallback);
        }

        private static String nonBlankOrFallback(String value, String fallback) {
            return value == null || value.isBlank() ? fallback : value.strip();
        }
    }
}
