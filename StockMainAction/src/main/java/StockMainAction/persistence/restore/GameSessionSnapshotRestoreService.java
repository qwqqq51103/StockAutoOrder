package StockMainAction.persistence.restore;

import StockMainAction.model.BlackSharkRuntime;
import StockMainAction.model.BlackSharkRuntimeMode;
import StockMainAction.model.InstitutionalTraderAI;
import StockMainAction.model.InstitutionalTraderAI.Type;
import StockMainAction.model.MainForceStrategyWithOrderBook;
import StockMainAction.model.MarketBehavior;
import StockMainAction.model.MarketAnalyzer;
import StockMainAction.model.NoiseTraderAI;
import StockMainAction.model.PersonalAI;
import StockMainAction.model.RetailInvestorAI;
import StockMainAction.model.StockMarketModel;
import StockMainAction.model.YongshengRuntime;
import StockMainAction.model.YongshengRuntimeMode;
import StockMainAction.model.bot.BotStrategy;
import StockMainAction.model.agent.AgentIdentity;
import StockMainAction.model.agent.AgentGoal;
import StockMainAction.model.agent.BlackSharkActualGoalMutationAdapter;
import StockMainAction.model.agent.BlackSharkBeliefRuntime;
import StockMainAction.model.agent.BlackSharkBeliefRuntimeMode;
import StockMainAction.model.agent.BlackSharkGoalAwareRuntime;
import StockMainAction.model.agent.GoalEvidenceState;
import StockMainAction.model.agent.GoalProgress;
import StockMainAction.model.agent.GoalProgressEvaluator;
import StockMainAction.model.agent.GoalState;
import StockMainAction.model.agent.GoalTerminationReason;
import StockMainAction.model.agent.GoalType;
import StockMainAction.model.agent.KevinGoalCoordinator;
import StockMainAction.model.agent.KevinGoalStrategyMode;
import StockMainAction.model.agent.LaoWangActualGoalMutationAdapter;
import StockMainAction.model.agent.LaoWangBeliefRuntime;
import StockMainAction.model.agent.LaoWangRuntime;
import StockMainAction.model.agent.LaoWangRuntimeMode;
import StockMainAction.model.agent.NamedAgentRuntime;
import StockMainAction.model.agent.RiskRecoveryPolicy;
import StockMainAction.model.agent.ShadowGoalState;
import StockMainAction.model.agent.GoalDecisionOperation;
import StockMainAction.model.agent.GoalDecisionReason;
import StockMainAction.model.agent.policy.RiskAssessment;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefProposition;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefSubjectKind;
import StockMainAction.model.belief.BeliefView;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceContributionSummary;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.belief.OwnExecutionKind;
import StockMainAction.model.belief.OwnExecutionObservation;
import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.ObservedOrderType;
import StockMainAction.model.belief.BeliefDiagnosticEntry;
import StockMainAction.model.account.AccountMutationResult;
import StockMainAction.model.account.AccountOperation;
import StockMainAction.model.account.AccountSnapshot;
import StockMainAction.model.core.MatchingMode;
import StockMainAction.model.core.Order;
import StockMainAction.model.core.OrderBook;
import StockMainAction.model.core.OrderSequenceState;
import StockMainAction.model.core.OrderSide;
import StockMainAction.model.core.OrderStatus;
import StockMainAction.model.core.OrderType;
import StockMainAction.model.core.StockSnapshot;
import StockMainAction.model.core.Transaction;
import StockMainAction.model.game.MarketEventDefinition;
import StockMainAction.model.game.ScenarioEventEngine;
import StockMainAction.model.random.RngSnapshot;
import StockMainAction.model.random.RngStreamState;
import StockMainAction.model.strategy.CandlePatternAnalyzer;
import StockMainAction.model.strategy.CandlePatternTracker;
import StockMainAction.model.user.UserAccount;
import StockMainAction.persistence.snapshot.GameSessionSnapshot;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Phase 2F.2B detached reconstruction coordinator.
 *
 * <p>The service has no live-model parameter by design. It constructs a new
 * model, restores owner state through restore-only seams, and validates the
 * resulting graph by capture/recapture. It never advances a tick or publishes
 * a replacement session.</p>
 */
public final class GameSessionSnapshotRestoreService {
    private static final String LAO_WANG = "actor.lao_wang";
    private static final String BLACK_SHARK = "actor.black_shark_capital";
    private static final String KEVIN = "actor.kevin";
    private static final String YONGSHENG = "actor.yongsheng_investment";
    private static final String PERSONAL = "actor.personal";
    private static final String MAIN_FORCE = "actor.lin_guo_xiong"; // detached directory anchor

    private final Clock clock;

    public GameSessionSnapshotRestoreService(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public static DetachedRestoredGameSession restore(
            GameSessionSnapshot snapshot, Clock clock) {
        return new GameSessionSnapshotRestoreService(clock).restore(snapshot);
    }

    public DetachedRestoredGameSession restore(GameSessionSnapshot snapshot) {
        return restoreCore(snapshot, false);
    }

    static DetachedRestoredGameSession restoreForValidationOnly(GameSessionSnapshot snapshot, Clock clock) {
        return new GameSessionSnapshotRestoreService(clock).restoreCore(snapshot, true);
    }

    private DetachedRestoredGameSession restoreCore(
            GameSessionSnapshot snapshot, boolean validationOnly) {
        if (validationOnly) GameSessionSnapshotPreValidator.validateForValidationOnly(snapshot);
        else GameSessionSnapshotPreValidator.validate(snapshot);
        StockMarketModel detached = null;
        RestoreValidationClock validationClock = new RestoreValidationClock(clock);
        try {
            // Constructor initialization is the only permitted initialization
            // draw. The complete frozen RNG registry is restored before the
            // detached world is returned, and no gameplay method is called.
            StockMarketModel candidate = StockMarketModel.createRestoreCandidate(
                    snapshot.session().seedReference(), validationClock);
            detached = candidate;
            RngSnapshot convertedRng = convertRng(snapshot.rng());
            DetachedRestoredGameSession result = candidate.withSessionLifecycle(() -> {
                candidate.prepareDetachedRngTopology(convertedRng);
                DetachedActors actors = DetachedActors.from(candidate, validationClock);
                actors.validateSnapshotDirectory(snapshot);
                requireCore(candidate);

                ScenarioEventEngine.Frame eventFrame = restoreEvents(candidate, snapshot.events());
                restoreWorldAndAnalytics(candidate, snapshot, eventFrame);
                restoreAccounts(actors, snapshot.accounts());
                restoreWorkingOrders(actors, snapshot.orderBook(), snapshot.world().symbol());
                restoreJournal(candidate, snapshot.transactionJournal(), validationClock);
                restoreRng(candidate, convertedRng);
                // Actor continuation restore is only valid on a detached session.
                // Mark the reconstructed model before restoring actor-owned state,
                // not later when the validated detached-session token is created.
                candidate.markDetachedSession();
                restoreActorContinuation(candidate, actors, snapshot, validationClock);
                restoreNamedContinuation(candidate, actors, snapshot,
                        validationOnly && snapshot.isSchemaVersion(
                                GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2));
                if (snapshot.isSchemaVersion(GameSessionSnapshot.SCHEMA_VERSION)) {
                    candidate.markLaoWangLoadedFromV1Origin();
                }

                return validateRestoredWorld(candidate, snapshot, validationClock);
            });
            // Schema 2 retains this same validation anchor until the root's
            // commit-time recapture; V1 keeps its existing release timing.
            if (snapshot.isSchemaVersion(GameSessionSnapshot.SCHEMA_VERSION)) {
                validationClock.release();
            }
            detached = null;
            return result;
        } catch (SnapshotRestoreException exception) {
            validationClock.release();
            closeQuietly(detached);
            throw exception;
        } catch (RuntimeException exception) {
            validationClock.release();
            closeQuietly(detached);
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.RESTORE_FAILED,
                    "detached restore failed: " + message(exception), exception);
        }
    }

    private static void requireCore(StockMarketModel model) {
        if (model.getStock() == null || model.getOrderBook() == null
                || model.getMarketAnalyzer() == null || model.getMarketEvents() == null
                || model.getMainForce() == null || model.getRetailInvestors().isEmpty()
                || model.getActorIdentityResolver() == null
                || model.getImportantActorRegistry() == null) {
            fail(SnapshotRestoreException.Code.RESTORE_FAILED,
                    "detached StockMarketModel did not initialize its core graph");
        }
    }

    private static void restoreWorldAndAnalytics(
            StockMarketModel model,
            GameSessionSnapshot snapshot,
            ScenarioEventEngine.Frame eventFrame) {
        GameSessionSnapshot.WorldSnapshot world = snapshot.world();
        if (!world.symbol().equals(model.getStock().getName())) {
            fail(SnapshotRestoreException.Code.RULESET_MISMATCH,
                    "detached stock symbol does not match snapshot");
        }
        model.getStock().restoreState(new StockSnapshot(
                world.symbol(), world.currentPrice(), world.previousPrice(), world.stockVolume()));

        GameSessionSnapshot.MarketAnalyzerSnapshot analyzer = snapshot.marketAnalyzer();
        model.restoreDetachedAnalyzer(new MarketAnalyzer.State(
                analyzer.smaPeriod(), analyzer.priceHistoryCapacity(), analyzer.recentPriceData(),
                analyzer.recentTransactionPrices(), analyzer.recentVolumes(), analyzer.volatility(),
                analyzer.sumPriceVolume(), analyzer.sumVolume(), analyzer.rsiPeriod(),
                analyzer.gainHistory(), analyzer.lossHistory(), analyzer.averageGain(),
                analyzer.averageLoss(), analyzer.rsiInitialized(), analyzer.previousClose()));
        GameSessionSnapshot.TechnicalIndicatorsSnapshot technical = analyzer.technicalIndicators();
        model.restoreDetachedTechnicalIndicators(
                technical.state(), technical.lastMacdHist(), technical.lastK());

        GameSessionSnapshot.CandleSnapshot candle = snapshot.candle();
        CandlePatternAnalyzer.Pattern pattern;
        try {
            pattern = CandlePatternAnalyzer.Pattern.valueOf(candle.pattern());
        } catch (IllegalArgumentException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_SNAPSHOT,
                    "unknown candle pattern: " + candle.pattern(), exception);
        }
        CandlePatternAnalyzer.Signal signal = new CandlePatternAnalyzer.Signal(
                pattern, candle.score(), candle.confidence());
        List<CandlePatternAnalyzer.Candle> closedCandles = candle.closedCandles().stream()
                .map(value -> new CandlePatternAnalyzer.Candle(value.open(), value.high(),
                        value.low(), value.close(), value.volume()))
                .toList();
        model.restoreDetachedCandle(new CandlePatternTracker.State(
                candle.ticksPerCandle(), candle.bucket(), candle.open(), candle.high(),
                candle.low(), candle.close(), candle.volume(), signal, closedCandles));
        model.restoreDetachedCoreState(Math.toIntExact(snapshot.session().tick()),
                snapshot.world().lastTradeVolume(), eventFrame);
        model.restoreDetachedEventOrderState();

        OrderBook orderBook = model.getOrderBook();
        try {
            orderBook.setMatchingMode(MatchingMode.valueOf(snapshot.orderBook().matchingMode()));
        } catch (IllegalArgumentException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_ORDER,
                    "unknown matching mode: " + snapshot.orderBook().matchingMode(), exception);
        }
        orderBook.setMaxMarketSlippageRatio(snapshot.orderBook().maxMarketSlippageRatio());
    }

    private static ScenarioEventEngine.Frame restoreEvents(
            StockMarketModel model, GameSessionSnapshot.EventSnapshot snapshot) {
        ScenarioEventEngine engine = model.getMarketEvents();
        Map<String, MarketEventDefinition> definitions = new LinkedHashMap<>();
        GameSessionSnapshot.EventFrameSnapshot activeSnapshot = snapshot.active();
        for (GameSessionSnapshot.EventDefinitionSnapshot value : snapshot.definitions()) {
            String title = value.title();
            String description = value.description();
            // Older in-memory DTOs only carried labels for the active frame.
            // Keep those snapshots restoreable while using the definition's
            // own labels for new continuation snapshots.
            if (activeSnapshot != null && activeSnapshot.eventId().equals(value.eventId())
                    && (value.title().equals(value.eventId()) || value.description().isBlank())) {
                title = activeSnapshot.title();
                description = activeSnapshot.description();
            }
            if (definitions.put(value.eventId(), toEventDefinition(value, title, description)) != null) {
                fail(SnapshotRestoreException.Code.INVALID_EVENT,
                        "duplicate event definition: " + value.eventId());
            }
        }
        ScenarioEventEngine.Frame frame = null;
        if (snapshot.active() != null) {
            GameSessionSnapshot.EventFrameSnapshot active = snapshot.active();
            MarketEventDefinition definition = definitions.get(active.eventId());
            if (definition == null) {
                fail(SnapshotRestoreException.Code.INVALID_EVENT,
                        "active event is not defined: " + active.eventId());
            }
            frame = new ScenarioEventEngine.Frame(definition, active.startTick(),
                    active.tick(), active.sequence());
            if (frame.phase() != active.phase()) {
                fail(SnapshotRestoreException.Code.INVALID_EVENT,
                        "active event phase does not match its frame ticks");
            }
        }
        try {
            engine.restoreState(new ScenarioEventEngine.State(
                    definitions.values().stream().toList(), snapshot.history(), snapshot.automatic(),
                    snapshot.intervalTicks(), snapshot.lastStartTick(), snapshot.sequence(), frame,
                    snapshot.requestedEventId(), snapshot.cancelRequested()));
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_EVENT,
                    "event continuation could not be restored: " + message(exception), exception);
        }
        return frame;
    }

    private static MarketEventDefinition toEventDefinition(
            GameSessionSnapshot.EventDefinitionSnapshot snapshot,
            String title, String description) {
        return new MarketEventDefinition(snapshot.eventId(), title, description, snapshot.enabled(),
                snapshot.weight(), snapshot.durationTicks(), snapshot.phaseSwitchPercent(),
                toImpactMap(snapshot.firstPhase()), toImpactMap(snapshot.secondPhase()));
    }

    private static Map<MarketEventDefinition.Role, MarketEventDefinition.Impact> toImpactMap(
            Map<String, GameSessionSnapshot.EventImpactSnapshot> source) {
        EnumMap<MarketEventDefinition.Role, MarketEventDefinition.Impact> result =
                new EnumMap<>(MarketEventDefinition.Role.class);
        for (MarketEventDefinition.Role role : MarketEventDefinition.Role.values()) {
            GameSessionSnapshot.EventImpactSnapshot impact = source.get(role.name());
            if (impact == null) {
                fail(SnapshotRestoreException.Code.INVALID_EVENT,
                        "event impact is missing role " + role.name());
            }
            result.put(role, new MarketEventDefinition.Impact(
                    impact.coverage(), impact.direction(), impact.activity(),
                    impact.volumeMultiplier(), impact.aggression(), impact.spreadMultiplier()));
        }
        return result;
    }

    private static void restoreAccounts(
            DetachedActors actors, List<GameSessionSnapshot.AccountSnapshot> snapshots) {
        for (GameSessionSnapshot.AccountSnapshot snapshot : snapshots) {
            DetachedActor actor = actors.byActorId(snapshot.ownerId());
            if (actor == null || !actor.accountId().equals(snapshot.accountId())) {
                fail(SnapshotRestoreException.Code.UNKNOWN_ACCOUNT,
                        "account owner is not present in detached actor directory: "
                                + snapshot.ownerId());
            }
            AccountSnapshot state = new AccountSnapshot(snapshot.availableCashCents(),
                    snapshot.frozenCashCents(), snapshot.availableShares(), snapshot.frozenShares());
            List<AccountMutationResult> audit = snapshot.auditTrail().stream()
                    .map(GameSessionSnapshotRestoreService::toAuditResult).toList();
            try {
                actor.account().restoreState(state, snapshot.auditSequence(), audit);
            } catch (RuntimeException exception) {
                throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_SNAPSHOT,
                        "account restore failed for " + snapshot.accountId() + ": "
                                + message(exception), exception);
            }
        }
    }

    private static AccountMutationResult toAuditResult(
            GameSessionSnapshot.AccountAuditEntry snapshot) {
        try {
            AccountOperation operation = AccountOperation.valueOf(snapshot.operation());
            AccountSnapshot before = new AccountSnapshot(snapshot.beforeAvailableCashCents(),
                    snapshot.beforeFrozenCashCents(), snapshot.beforeAvailableShares(),
                    snapshot.beforeFrozenShares());
            AccountSnapshot after = new AccountSnapshot(snapshot.afterAvailableCashCents(),
                    snapshot.afterFrozenCashCents(), snapshot.afterAvailableShares(),
                    snapshot.afterFrozenShares());
            return new AccountMutationResult(snapshot.sequence(), operation, snapshot.success(),
                    snapshot.failureReason(), before, after);
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_SNAPSHOT,
                    "invalid account audit entry: " + message(exception), exception);
        }
    }

    private static void restoreWorkingOrders(
            DetachedActors actors,
            GameSessionSnapshot.OrderBookSnapshot snapshot,
            String symbol) {
        List<Order> restored = new ArrayList<>();
        for (GameSessionSnapshot.WorkingOrderSnapshot value : snapshot.workingOrders()) {
            DetachedActor actor = actors.byActorId(value.ownerId());
            if (actor == null || !actor.accountId().equals(value.accountId())
                    || !symbol.equals(value.symbol())) {
                fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                        "working order owner/account/symbol is not bound: " + value.orderId());
            }
            try {
                OrderSide side = OrderSide.valueOf(value.side());
                OrderType orderType = OrderType.valueOf(value.orderType());
                OrderStatus status = OrderStatus.valueOf(value.status());
                if (orderType != OrderType.LIMIT) {
                    fail(SnapshotRestoreException.Code.INVALID_ORDER,
                            "working order is not a limit order: " + value.orderId());
                }
                restored.add(Order.restoreWorkingOrder(value.orderId(), side, value.price(),
                        value.originalQuantity(), value.remainingQuantity(), actor.trader(),
                        value.simulation(), orderType, actors.clock(), value.sequence(),
                        value.logicalPlacementTick(), status));
            } catch (SnapshotRestoreException exception) {
                throw exception;
            } catch (RuntimeException exception) {
                throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_ORDER,
                        "working order restore failed for " + value.orderId() + ": "
                                + message(exception), exception);
            }
        }
        try {
            actors.model().getOrderBook().restoreWorkingOrders(restored,
                    new OrderSequenceState(snapshot.orderSequenceHighWater()));
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_ORDER,
                    "working-order book restore failed: " + message(exception), exception);
        }
    }

    private static void restoreJournal(
            StockMarketModel model, GameSessionSnapshot.TransactionJournalSnapshot snapshot,
            Clock restoreClock) {
        List<Transaction> transactions = snapshot.records().stream().map(value ->
                Transaction.restoreDetached(new Transaction.DetachedState(
                        value.transactionId(), value.timestamp(), value.ageMillisAtCapture(),
                        value.price(), value.volume(), value.orderType(), value.transactionType(),
                        value.initiatingTraderType(), value.estimatedPrice(), value.averagePrice(),
                        value.slippage(), value.slippagePercentage(), value.requestedVolume(),
                        value.actualVolume(), value.fullyFilled(), value.failureReason(),
                        value.preTradePrice(), value.postTradePrice(), value.buyerInitiated(),
                        value.matchingMode(), value.tick(), value.buyerId(), value.sellerId(),
                        value.buyerAccountId(), value.sellerAccountId()), restoreClock))
                .toList();
        try {
            model.restoreDetachedJournal(transactions);
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_SNAPSHOT,
                    "transaction journal restore failed: " + message(exception), exception);
        }
    }

    private static RngSnapshot convertRng(GameSessionSnapshot.RngSnapshot snapshot) {
        return new RngSnapshot(snapshot.formatVersion(), snapshot.streams().stream()
                .map(value -> new RngStreamState(value.streamId(), value.algorithmId(),
                        value.algorithmVersion(), value.state(), value.gaussianCached(),
                        value.gaussianNext(), value.drawCount()))
                .toList());
    }

    private static void restoreRng(StockMarketModel model, RngSnapshot snapshot) {
        try {
            model.restoreAllRngStates(snapshot);
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.RNG_MISMATCH,
                    "detached RNG restore failed: " + message(exception), exception);
        }
    }

    private void restoreActorContinuation(
            StockMarketModel model, DetachedActors actors, GameSessionSnapshot snapshot,
            Clock restoreClock) {
        // Restore continuation state directly; this path must not advance gameplay.
        Map<String, GameSessionSnapshot.ActorRuntimeSnapshot> runtimes = snapshot.actorRuntimes()
                .stream().collect(Collectors.toUnmodifiableMap(
                        GameSessionSnapshot.ActorRuntimeSnapshot::actorId, Function.identity()));
        long restoreClockMillis = restoreClock.millis();
        for (DetachedActor actor : actors.entries()) {
            GameSessionSnapshot.ActorRuntimeSnapshot state = runtimes.get(actor.actorId());
            if (state == null) {
                fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                        "actor runtime is missing: " + actor.actorId());
            }
            GameSessionSnapshot.ActorContinuationSnapshot continuation = state.continuation();
            if (actor.trader() instanceof MainForceStrategyWithOrderBook mainForce) {
                mainForce.restoreContinuationState(state.phase(), state.phaseTicks(),
                        (int) state.cooldownRemainingTicks(), state.manualLock(),
                        state.averageCostPrice(), state.peakReference(),
                        continuation.orderManagementCounter(), continuation.nextEventTick(),
                        continuation.targetReferencePrice(), continuation.trackedOrderAgesMillis(),
                        restoreClockMillis);
            } else if (actor.trader() instanceof PersonalAI personal) {
                personal.restoreContinuationState((int) state.cooldownRemainingTicks(),
                        (int) state.lastTradeTick(), state.averageCostPrice(), state.realizedPnl(),
                        state.consecutiveLosses(), state.peakReference(),
                        continuation.orderManagementCounter(), continuation.trackedOrderAgesMillis(),
                        continuation.managedOrderPlacementTicks(), restoreClockMillis);
                personal.restorePersonalContinuation(state.averageCostPrice());
            } else if (actor.trader() instanceof RetailInvestorAI retail) {
                retail.restoreContinuationState((int) state.cooldownRemainingTicks(),
                        (int) state.lastTradeTick(), state.averageCostPrice(), state.realizedPnl(),
                        state.consecutiveLosses(), state.peakReference(),
                        continuation.orderManagementCounter(), continuation.trackedOrderAgesMillis(),
                        continuation.managedOrderPlacementTicks(), restoreClockMillis);
                BotStrategy strategy = model.getRetailBotStrategyForSnapshot(retail);
                if (strategy != null) {
                    strategy.restoreContinuationState(continuation.botStrategy());
                }
            } else if (actor.trader() instanceof MarketBehavior marketBehavior) {
                if (continuation.marketBehavior() == null) {
                    fail(SnapshotRestoreException.Code.UNSUPPORTED_CONTINUATION,
                            "market behavior continuation is missing: " + actor.actorId());
                }
                GameSessionSnapshot.MarketBehaviorSnapshot value = continuation.marketBehavior();
                marketBehavior.restoreSnapshotState(new MarketBehavior.SnapshotState(
                        value.timeStep(), value.marketTrend(), value.longTermMeanPrice(),
                        value.lastOrderAgeMillis(), value.orderCooldownMillis()), restoreClockMillis);
            } else if (actor.trader() instanceof InstitutionalTraderAI institutional) {
                institutional.restoreContinuationState((int) state.cooldownRemainingTicks(),
                        state.phase().isBlank() ? institutional.getStatus() : state.phase(),
                        (int) state.lastTradeTick());
            } else if (actor.trader() instanceof NoiseTraderAI noise) {
                noise.restoreContinuationState((int) state.cooldownRemainingTicks());
            }
        }
    }

    private static void restoreNamedContinuation(
            StockMarketModel model, DetachedActors actors, GameSessionSnapshot snapshot,
            boolean schema2ValidationOnly) {
        Map<String, GameSessionSnapshot.ActorRuntimeSnapshot> runtimeSnapshots = snapshot.actorRuntimes()
                .stream().collect(Collectors.toUnmodifiableMap(
                        GameSessionSnapshot.ActorRuntimeSnapshot::actorId, Function.identity()));
        Map<String, GameSessionSnapshot.GoalBeliefRiskSnapshot> goalSnapshots = snapshot.goalBeliefRisk()
                .stream().collect(Collectors.toUnmodifiableMap(
                        GameSessionSnapshot.GoalBeliefRiskSnapshot::actorId, Function.identity()));

        if (schema2ValidationOnly) {
            model.restoreDetachedLaoWangExactContinuation(
                    snapshot.laoWangDepthV2Continuation().state());
        } else {
            restoreLaoWang(model, actors, runtimeSnapshots.get(LAO_WANG), goalSnapshots.get(LAO_WANG));
        }
        restoreBlackShark(model, actors, runtimeSnapshots.get(BLACK_SHARK), goalSnapshots.get(BLACK_SHARK));
        restoreKevin(model, actors, runtimeSnapshots.get(KEVIN), goalSnapshots.get(KEVIN));
        restoreYongsheng(model, actors, runtimeSnapshots.get(YONGSHENG), goalSnapshots.get(YONGSHENG));
    }

    private static void restoreLaoWang(
            StockMarketModel model, DetachedActors actors,
            GameSessionSnapshot.ActorRuntimeSnapshot runtimeSnapshot,
            GameSessionSnapshot.GoalBeliefRiskSnapshot goalSnapshot) {
        if (runtimeSnapshot == null || goalSnapshot == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR, "Lao Wang continuation is incomplete");
        }
        LaoWangRuntime runtime = model.getLaoWangRuntime();
        DetachedActor actor = actors.byActorId(LAO_WANG);
        if (runtime == null || actor == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR, "Lao Wang runtime binding is missing");
        }
        ModePair mode = parseModePair(runtimeSnapshot.activeMode());
        model.setLaoWangRuntimeMode(mode.laoMode());
        LaoWangBeliefRuntime.RuntimeState belief = toLaoBeliefState(
                LAO_WANG, goalSnapshot.beliefRuntime());
        runtime.restoreDetachedBeliefState(mode.laoMode(), belief);

        AgentGoal actual = toGoal(goalSnapshot.actualGoal());
        AgentGoal terminal = toGoal(goalSnapshot.terminalGoal());
        List<AgentGoal> history = goalSnapshot.goalHistory().stream().map(
                GameSessionSnapshotRestoreService::toGoal).toList();
        GoalProgress progress = progressFor(actual, goalSnapshot.actualGoal(), actor.account());
        int nextSequence = counter(runtimeSnapshot, "nextGoalSequence", 1);
        int lastTerminalTick = counter(runtimeSnapshot, "lastTerminalTick", -1);
        GoalEvidenceState evidence = toEvidence(LAO_WANG, goalSnapshot.goalEvidence());
        if (mode.beliefMode() == StockMainAction.model.belief.BeliefRuntimeMode.GOAL_AWARE) {
            LaoWangActualGoalMutationAdapter.PendingCreate pending = toLaoPending(
                    goalSnapshot.pendingGoal());
            runtime.goalAwareRuntimeForVerification().restoreContinuationState(
                    actual, terminal, progress, history, pending, nextSequence, evidence,
                    toRiskState(goalSnapshot.risk()));
            runtime.restoreGoalAwareEvaluationCount(runtimeSnapshot.decisionCycleCount());
        } else {
            runtime.runtime().restoreContinuationState(actual, progress, history,
                    runtimeSnapshot.decisionCycleCount(), nextSequence, lastTerminalTick,
                    mode.laoMode() == LaoWangRuntimeMode.CANDIDATE);
            if (mode.beliefMode() == StockMainAction.model.belief.BeliefRuntimeMode.GOAL_SHADOW) {
                runtime.restoreDetachedGoalShadowState(null, null, evidence, nextSequence);
            }
        }
    }

    private static void restoreBlackShark(
            StockMarketModel model, DetachedActors actors,
            GameSessionSnapshot.ActorRuntimeSnapshot runtimeSnapshot,
            GameSessionSnapshot.GoalBeliefRiskSnapshot goalSnapshot) {
        if (runtimeSnapshot == null || goalSnapshot == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                    "Black Shark continuation is incomplete");
        }
        BlackSharkRuntime runtime = model.getBlackSharkRuntimeForVerification();
        if (runtime == null || actors.byActorId(BLACK_SHARK) == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                    "Black Shark runtime binding is missing");
        }
        ModePair mode = parseModePair(runtimeSnapshot.activeMode());
        model.setBlackSharkRuntimeMode(mode.blackMode());
        runtime.restoreDetachedBeliefState(toBlackBeliefState(
                BLACK_SHARK, goalSnapshot.beliefRuntime()));

        AgentGoal actual = toGoal(goalSnapshot.actualGoal());
        AgentGoal terminal = toGoal(goalSnapshot.terminalGoal());
        List<AgentGoal> history = goalSnapshot.goalHistory().stream().map(
                GameSessionSnapshotRestoreService::toGoal).toList();
        DetachedActor actor = actors.byActorId(BLACK_SHARK);
        GoalProgress progress = progressFor(actual, goalSnapshot.actualGoal(), actor.account());
        int nextSequence = counter(runtimeSnapshot, "nextGoalSequence", 1);
        int lastTerminalTick = counter(runtimeSnapshot, "lastTerminalTick", -1);
        GoalEvidenceState evidence = toEvidence(BLACK_SHARK, goalSnapshot.goalEvidence());
        if (mode.blackBeliefMode() == BlackSharkBeliefRuntimeMode.GOAL_AWARE) {
            BlackSharkActualGoalMutationAdapter.PendingCreate pending = toBlackPending(
                    goalSnapshot.pendingGoal());
            runtime.goalAwareRuntimeForVerification().restoreContinuationState(
                    actual, terminal, progress, history, pending, nextSequence, evidence);
            runtime.goalAwareRuntimeForVerification().restoreRiskContinuation(
                    toBlackRiskContinuation(goalSnapshot.risk()));
            runtime.restoreGoalAwareEvaluationCount(runtimeSnapshot.decisionCycleCount());
        } else {
            runtime.runtime().restoreContinuationState(actual, progress, history,
                    runtimeSnapshot.decisionCycleCount(), nextSequence, lastTerminalTick,
                    mode.blackMode() == BlackSharkRuntimeMode.CANDIDATE);
            if (mode.blackBeliefMode() == BlackSharkBeliefRuntimeMode.GOAL_SHADOW) {
                runtime.restoreDetachedGoalShadowState(null, null, evidence, nextSequence);
            }
        }
    }

    private static void restoreKevin(
            StockMarketModel model,
            DetachedActors actors,
            GameSessionSnapshot.ActorRuntimeSnapshot runtimeSnapshot,
            GameSessionSnapshot.GoalBeliefRiskSnapshot goalSnapshot) {
        Optional<KevinGoalCoordinator> optional = model.getKevinGoalCoordinator();
        if (optional.isEmpty() || runtimeSnapshot == null || goalSnapshot == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR, "Kevin continuation is incomplete");
        }
        KevinGoalCoordinator coordinator = optional.get();
        KevinGoalStrategyMode mode;
        try {
            mode = KevinGoalStrategyMode.valueOf(runtimeSnapshot.activeMode());
        } catch (IllegalArgumentException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_GOAL,
                    "unknown Kevin strategy mode: " + runtimeSnapshot.activeMode(), exception);
        }
        model.setKevinGoalStrategyMode(mode);
        AgentGoal actual = toGoal(goalSnapshot.actualGoal());
        List<AgentGoal> history = goalSnapshot.goalHistory().stream().map(
                GameSessionSnapshotRestoreService::toGoal).toList();
        DetachedActor actor = actors.byActorId(KEVIN);
        if (actor == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR, "Kevin actor binding is missing");
        }
        GoalProgress progress = progressFor(actual, goalSnapshot.actualGoal(),
                actor.account());
        coordinator.runtime().restoreContinuationState(actual, progress, history,
                runtimeSnapshot.decisionCycleCount(),
                counter(runtimeSnapshot, "nextGoalSequence", 1),
                counter(runtimeSnapshot, "lastTerminalTick", -1),
                mode == KevinGoalStrategyMode.PHASE2B2_GOAL_AWARE);
    }

    private static void restoreYongsheng(
            StockMarketModel model,
            DetachedActors actors,
            GameSessionSnapshot.ActorRuntimeSnapshot runtimeSnapshot,
            GameSessionSnapshot.GoalBeliefRiskSnapshot goalSnapshot) {
        YongshengRuntime runtime = model.getYongshengRuntimeForVerification();
        DetachedActor actor = actors.byActorId(YONGSHENG);
        if (runtime == null || actor == null || runtimeSnapshot == null || goalSnapshot == null) {
            fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                    "Yongsheng continuation is incomplete");
        }
        try {
            model.setYongshengRuntimeMode(YongshengRuntimeMode.valueOf(runtimeSnapshot.activeMode()));
        } catch (IllegalArgumentException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_GOAL,
                    "unknown Yongsheng runtime mode: " + runtimeSnapshot.activeMode(), exception);
        }
        AgentGoal actual = toGoal(goalSnapshot.actualGoal());
        List<AgentGoal> history = goalSnapshot.goalHistory().stream().map(
                GameSessionSnapshotRestoreService::toGoal).toList();
        // The runtime owns the already-bound institutional account. The
        // progress DTO is preferred; null is valid for a terminal/no-goal state.
        GoalProgress progress = progressFor(actual, goalSnapshot.actualGoal(),
                actor.account());
        runtime.runtime().restoreContinuationState(actual, progress, history,
                runtimeSnapshot.decisionCycleCount(),
                counter(runtimeSnapshot, "nextGoalSequence", 1),
                counter(runtimeSnapshot, "lastTerminalTick", -1),
                false);
    }

    private static DetachedRestoredGameSession validateRestoredWorld(
            StockMarketModel detached, GameSessionSnapshot source,
            RestoreValidationClock validationClock) {
        try {
            if (source.isSchemaVersion(GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2)) {
                RestoredWorldValidator.validateSchema2(detached, source);
                return DetachedRestoredGameSession.verifiedSchema2(
                        detached, source, source.semanticFingerprint(), validationClock);
            }
            RestoredWorldValidator.Result result = RestoredWorldValidator.validate(detached, source);
            return new DetachedRestoredGameSession(detached, source, result.restoredFingerprint());
        } catch (RuntimeException exception) {
            if (exception instanceof SnapshotRestoreException snapshotException) {
                throw snapshotException;
            }
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.CROSS_DOMAIN_MISMATCH,
                    "restored world validation failed: " + message(exception), exception);
        }
    }

    private static AgentGoal toGoal(GameSessionSnapshot.GoalSnapshot snapshot) {
        if (snapshot == null) return null;
        try {
            return new AgentGoal(snapshot.goalId(), snapshot.actorId(), snapshot.symbol(),
                    GoalType.valueOf(snapshot.goalType()), snapshot.baselineSettledShares(),
                    snapshot.targetDeltaShares(), GoalState.valueOf(snapshot.state()),
                    snapshot.createdTick(), snapshot.activationTick(), snapshot.updatedTick(),
                    snapshot.reasonCategory(), snapshot.terminationReason() == null
                            ? null : GoalTerminationReason.valueOf(snapshot.terminationReason()));
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_GOAL,
                    "invalid Goal snapshot: " + message(exception), exception);
        }
    }

    private static GoalProgress progressFor(
            AgentGoal goal, GameSessionSnapshot.GoalSnapshot snapshot, UserAccount account) {
        if (goal == null) return null;
        if (snapshot != null && snapshot.progress() != null) {
            GameSessionSnapshot.GoalProgressSnapshot value = snapshot.progress();
            return new GoalProgress(value.currentSettledShares(), value.progressShares(),
                    value.remainingShares(), value.targetDeltaShares(), value.completed());
        }
        if (account == null) return null;
        AccountSnapshot state = account.snapshot();
        return new GoalProgressEvaluator().evaluate(goal, state);
    }

    private static GoalEvidenceState toEvidence(
            String actorId, GameSessionSnapshot.GoalEvidenceSnapshot snapshot) {
        try {
            return new GoalEvidenceState(actorId,
                    snapshot.activeGoalType() == null ? null : GoalType.valueOf(snapshot.activeGoalType()),
                    ShadowGoalState.valueOf(snapshot.lifecycle()), snapshot.supportStreak(),
                    snapshot.supportCountWindow(), snapshot.contradictionStreak(),
                    snapshot.contradictionCountWindow(), snapshot.firstQualifyingTick(),
                    snapshot.lastQualifyingTick(), snapshot.lastMeaningfulSettledProgressTick(),
                    snapshot.ticksSinceMeaningfulSettledProgress(),
                    snapshot.crossDirectionStabilizationCount(), snapshot.conflictCount(),
                    snapshot.uncertaintyCount(), snapshot.sameDirectionCooldownRemaining(),
                    GoalDecisionOperation.valueOf(snapshot.lastDecisionOperation()),
                    GoalDecisionReason.valueOf(snapshot.lastDecisionReason()),
                    snapshot.lastEvaluatedTick());
        } catch (RuntimeException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_GOAL,
                    "invalid Goal evidence state: " + message(exception), exception);
        }
    }

    private static LaoWangActualGoalMutationAdapter.PendingCreate toLaoPending(
            GameSessionSnapshot.PendingGoalSnapshot snapshot) {
        if (snapshot == null) return null;
        if (!LAO_WANG.equals(snapshot.actorId())) {
            fail(SnapshotRestoreException.Code.INVALID_GOAL, "Lao Wang pending Goal owner mismatch");
        }
        return new LaoWangActualGoalMutationAdapter.PendingCreate(snapshot.actualGoalId(),
                snapshot.decisionGoalId(), snapshot.symbol(), GoalType.valueOf(snapshot.goalType()),
                snapshot.baselineSettledShares(), snapshot.targetDeltaShares(),
                snapshot.proposalTick(), snapshot.activationTick(), snapshot.reasonCategory(),
                snapshot.nextGoalSequence());
    }

    private static BlackSharkActualGoalMutationAdapter.PendingCreate toBlackPending(
            GameSessionSnapshot.PendingGoalSnapshot snapshot) {
        if (snapshot == null) return null;
        if (!BLACK_SHARK.equals(snapshot.actorId())) {
            fail(SnapshotRestoreException.Code.INVALID_GOAL,
                    "Black Shark pending Goal owner mismatch");
        }
        return new BlackSharkActualGoalMutationAdapter.PendingCreate(snapshot.actualGoalId(),
                snapshot.decisionGoalId(), snapshot.symbol(), GoalType.valueOf(snapshot.goalType()),
                snapshot.baselineSettledShares(), snapshot.targetDeltaShares(),
                snapshot.proposalTick(), snapshot.activationTick(), snapshot.reasonCategory(),
                snapshot.nextGoalSequence());
    }

    private static RiskRecoveryPolicy.StateSnapshot toRiskState(
            GameSessionSnapshot.RiskSnapshot snapshot) {
        RiskRecoveryPolicy.Evaluation evaluation = new RiskRecoveryPolicy.Evaluation(
                RiskRecoveryPolicy.State.valueOf(snapshot.state()),
                RiskRecoveryPolicy.Cause.valueOf(snapshot.cause()), snapshot.riskActive(),
                snapshot.defensiveRequired(), snapshot.recoverySafe(), snapshot.resolved(),
                snapshot.fallbackActive(), snapshot.stableTicks(), snapshot.pauseAgeTicks(),
                0.0, snapshot.reasonCode());
        return new RiskRecoveryPolicy.StateSnapshot(snapshot.trackedGoalId(), snapshot.stableTicks(),
                snapshot.lastEvaluationTick(), snapshot.requiredStableTicks(), snapshot.maxPauseTicks(),
                snapshot.lastEvaluationTick() < 0 && "NORMAL".equals(snapshot.state())
                        ? null : evaluation);
    }

    private static BlackSharkGoalAwareRuntime.RiskContinuation toBlackRiskContinuation(
            GameSessionSnapshot.RiskSnapshot snapshot) {
        RiskAssessment assessment = new RiskAssessment(
                RiskAssessment.State.valueOf(snapshot.state()),
                RiskAssessment.Cause.valueOf(snapshot.cause()), snapshot.riskActive(),
                snapshot.defensiveRequired(), snapshot.recoverySafe(), snapshot.resolved(),
                snapshot.fallbackActive(), snapshot.stableTicks(), snapshot.pauseAgeTicks(),
                0.0, snapshot.reasonCode(), null);
        if (snapshot.lastEvaluationTick() < 0 && "NORMAL".equals(snapshot.state())) return null;
        return new BlackSharkGoalAwareRuntime.RiskContinuation(assessment,
                snapshot.lastEvaluationTick(), snapshot.trackedGoalId(),
                snapshot.requiredStableTicks(), snapshot.maxPauseTicks());
    }

    private static LaoWangBeliefRuntime.RuntimeState toLaoBeliefState(
            String actorId, GameSessionSnapshot.BeliefRuntimeSnapshot snapshot) {
        return new LaoWangBeliefRuntime.RuntimeState(
                StockMainAction.model.belief.BeliefRuntimeMode.valueOf(snapshot.activeMode()),
                StockMainAction.model.belief.BeliefRuntimeMode.valueOf(snapshot.requestedMode()),
                snapshot.lastObservationTick(), snapshot.lastUpdateTick(), snapshot.updateCount(),
                snapshot.duplicateUpdateCount(), toBeliefView(actorId, snapshot),
                toOwnExecutions(actorId, snapshot.currentTickQueue()),
                toOwnExecutions(actorId, snapshot.nextTickQueue()),
                snapshot.traceFingerprints().stream().map(fingerprint ->
                        new BeliefDiagnosticEntry(
                                Math.max(0L, snapshot.lastUpdateTick()), 0, 0, fingerprint)).toList());
    }

    private static BlackSharkBeliefRuntime.RuntimeState toBlackBeliefState(
            String actorId, GameSessionSnapshot.BeliefRuntimeSnapshot snapshot) {
        return new BlackSharkBeliefRuntime.RuntimeState(
                BlackSharkBeliefRuntimeMode.valueOf(snapshot.activeMode()),
                BlackSharkBeliefRuntimeMode.valueOf(snapshot.requestedMode()),
                snapshot.lastObservationTick(), snapshot.lastUpdateTick(), snapshot.updateCount(),
                snapshot.duplicateUpdateCount(), toBeliefView(actorId, snapshot),
                toOwnExecutions(actorId, snapshot.currentTickQueue()),
                toOwnExecutions(actorId, snapshot.nextTickQueue()), snapshot.traceFingerprints());
    }

    private static BeliefView toBeliefView(
            String actorId, GameSessionSnapshot.BeliefRuntimeSnapshot snapshot) {
        Map<BeliefKey, BeliefSnapshot> beliefs = new LinkedHashMap<>();
        for (GameSessionSnapshot.BeliefStateSnapshot value : snapshot.beliefs()) {
            BeliefSnapshot belief = toBelief(value);
            beliefs.put(belief.key(), belief);
        }
        // ActorBeliefEngine treats the view's observed tick as its own
        // update-clock, not as the newest evidence timestamp of an entry.
        // Evidence can legitimately be stale while the engine continues to
        // advance at later ticks, so deriving this from lastEvidenceTick would
        // make a valid GOAL_AWARE continuation fail closed on restore.
        return new BeliefView(actorId, Math.max(-1L, snapshot.lastUpdateTick()), beliefs);
    }

    private static BeliefSnapshot toBelief(GameSessionSnapshot.BeliefStateSnapshot snapshot) {
        BeliefSubject subject = parseSubject(snapshot.subject());
        BeliefProposition proposition = parseProposition(snapshot.proposition(), snapshot.category());
        List<EvidenceContributionSummary> contributors = snapshot.contributors().stream()
                .map(GameSessionSnapshotRestoreService::parseContributor).toList();
        EvidenceCategory lastCategory = contributors.stream()
                .max(Comparator.comparingLong(EvidenceContributionSummary::observedTick))
                .map(EvidenceContributionSummary::category).orElse(null);
        return new BeliefSnapshot(new BeliefKey(subject, proposition),
                BeliefStance.valueOf(snapshot.stance()), snapshot.confidence(),
                BeliefLifecycle.valueOf(snapshot.lifecycle()), snapshot.firstObservedTick(),
                snapshot.lastEvidenceTick(), snapshot.lastContradictedTick(), lastCategory,
                contributors);
    }

    private static BeliefSubject parseSubject(String value) {
        String[] parts = value.split(":", 2);
        if (parts.length != 2) throw new IllegalArgumentException("invalid belief subject: " + value);
        return BeliefSubject.of(BeliefSubjectKind.valueOf(parts[0].toUpperCase(Locale.ROOT)), parts[1]);
    }

    private static BeliefProposition parseProposition(String value, String category) {
        int versionSeparator = value.lastIndexOf(".v");
        int namespaceSeparator = value.indexOf('.');
        if (versionSeparator <= namespaceSeparator) {
            throw new IllegalArgumentException("invalid belief proposition: " + value);
        }
        return new BeliefProposition(value.substring(0, namespaceSeparator),
                value.substring(namespaceSeparator + 1, versionSeparator), category,
                Integer.parseInt(value.substring(versionSeparator + 2)));
    }

    private static EvidenceContributionSummary parseContributor(String value) {
        int slashOne = value.indexOf('/');
        int slashTwo = value.indexOf('/', slashOne + 1);
        int at = value.lastIndexOf('@');
        int colon = value.lastIndexOf(':');
        if (slashOne <= 0 || slashTwo <= slashOne || at <= slashTwo || colon <= at) {
            throw new IllegalArgumentException("invalid belief contributor: " + value);
        }
        return new EvidenceContributionSummary(
                EvidenceCategory.valueOf(value.substring(0, slashOne)),
                EvidenceSource.valueOf(value.substring(slashOne + 1, slashTwo)),
                value.substring(slashTwo + 1, at),
                Long.parseLong(value.substring(at + 1, colon)),
                Double.parseDouble(value.substring(colon + 1)));
    }

    private static List<OwnExecutionObservation> toOwnExecutions(
            String actorId, List<GameSessionSnapshot.PendingObservationSnapshot> snapshots) {
        return snapshots.stream().map(value -> {
            if (!actorId.equals(value.actorId())) {
                throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_BELIEF,
                        "pending observation owner mismatch: " + value.actorId());
            }
            return new OwnExecutionObservation(value.sourceTick(), OwnExecutionKind.valueOf(value.kind()),
                    ObservedOrderSide.valueOf(value.side()), ObservedOrderType.valueOf(value.orderType()),
                    value.price(), value.quantity(), value.accepted(), value.semantic());
        }).toList();
    }

    private static int counter(
            GameSessionSnapshot.ActorRuntimeSnapshot snapshot, String key, int fallback) {
        Long value = snapshot.counters().get(key);
        if (value == null) return fallback;
        if (value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            fail(SnapshotRestoreException.Code.INVALID_GOAL, "actor counter outside integer range: " + key);
        }
        return value.intValue();
    }

    private static ModePair parseModePair(String activeMode) {
        String[] parts = activeMode.split("\\|", -1);
        if (parts.length != 2) {
            fail(SnapshotRestoreException.Code.INVALID_GOAL,
                    "named actor mode must contain runtime and belief mode: " + activeMode);
        }
        try {
            return new ModePair(LaoWangRuntimeMode.valueOf(parts[0]),
                    StockMainAction.model.belief.BeliefRuntimeMode.valueOf(parts[1]),
                    BlackSharkRuntimeMode.valueOf(parts[0]),
                    BlackSharkBeliefRuntimeMode.valueOf(parts[1]));
        } catch (IllegalArgumentException exception) {
            throw new SnapshotRestoreException(SnapshotRestoreException.Code.INVALID_GOAL,
                    "unknown named actor mode: " + activeMode, exception);
        }
    }

    private static void closeQuietly(StockMarketModel model) {
        if (model == null) return;
        try {
            model.close();
        } catch (RuntimeException ignored) {
            // The original error is authoritative; detached cleanup is best effort.
        }
    }

    private static void fail(SnapshotRestoreException.Code code, String message) {
        throw new SnapshotRestoreException(code, message);
    }

    private static String message(RuntimeException exception) {
        return exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage();
    }

    private record ModePair(
            LaoWangRuntimeMode laoMode,
            StockMainAction.model.belief.BeliefRuntimeMode beliefMode,
            BlackSharkRuntimeMode blackMode,
            BlackSharkBeliefRuntimeMode blackBeliefMode) { }

    private record DetachedActor(
            String actorId,
            String accountId,
            String family,
            String legacyTraderId,
            String legacyTraderType,
            boolean importantActor,
            StockMainAction.model.core.Trader trader,
            UserAccount account,
            StockMarketModel model,
            Clock clock) { }

    /** Rebuilds the same deterministic actor directory used by capture. */
    private static final class DetachedActors {
        private final StockMarketModel model;
        private final Clock clock;
        private final List<DetachedActor> entries;
        private final Map<String, DetachedActor> byActorId;

        private DetachedActors(StockMarketModel model, Clock clock,
                List<DetachedActor> entries) {
            this.model = model;
            this.clock = clock;
            this.entries = List.copyOf(entries);
            this.byActorId = entries.stream().collect(Collectors.toUnmodifiableMap(
                    DetachedActor::actorId, Function.identity()));
        }

        static DetachedActors from(StockMarketModel model, Clock clock) {
            List<DetachedActor> entries = new ArrayList<>();
            add(entries, model, model.getMainForce(), "MAIN_FORCE", MAIN_FORCE);
            List<MarketBehavior> marketMakers = model.getMarketMakers();
            for (int i = 0; i < marketMakers.size(); i++) {
                add(entries, model, marketMakers.get(i), "MARKET_MAKER",
                        "actor.market_maker." + (i + 1));
            }
            List<NoiseTraderAI> noise = model.getNoiseTraders();
            for (int i = 0; i < noise.size(); i++) {
                add(entries, model, noise.get(i), "NOISE", "actor.noise_trader." + (i + 1));
            }
            Map<Type, Integer> counts = new EnumMap<>(Type.class);
            for (Type type : Type.values()) counts.put(type, 0);
            for (InstitutionalTraderAI institution : model.getInstitutionalInvestors()) {
                int index = counts.merge(institution.getInstitutionType(), 1, Integer::sum);
                String fallback = switch (institution.getInstitutionType()) {
                    case FOREIGN -> index == 1 ? BLACK_SHARK
                            : "actor.institutional.foreign." + index;
                    case INVESTMENT_TRUST -> index == 1 ? YONGSHENG
                            : "actor.institutional.investment_trust." + index;
                    case DEALER -> "actor.institutional.dealer." + index;
                };
                add(entries, model, institution, "INSTITUTIONAL", fallback);
            }
            List<RetailInvestorAI> retail = model.getRetailInvestors();
            for (int i = 0; i < retail.size(); i++) {
                String fallback = i == 2 ? LAO_WANG : i == 3 ? KEVIN
                        : "actor.retail_investor." + (i + 1);
                add(entries, model, retail.get(i), "RETAIL", fallback);
            }
            add(entries, model, model.getUserInvestor(), "PERSONAL", PERSONAL);
            return new DetachedActors(model, clock, entries);
        }

        private static void add(List<DetachedActor> entries, StockMarketModel model,
                StockMainAction.model.core.Trader trader, String family, String fallback) {
            if (trader == null || trader.getAccount() == null) {
                fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                        "detached actor/account is missing: " + fallback);
            }
            AgentIdentity identity = model.getActorIdentityResolver().resolve(trader).orElse(null);
            String actorId = identity == null ? fallback : identity.agentId();
            String legacyId = identity == null ? legacyTraderId(trader, fallback)
                    : identity.legacyTraderId();
            String legacyType = identity == null
                    ? nonBlank(trader.getTraderType(), family) : identity.legacyTraderType();
            entries.add(new DetachedActor(actorId, "account." + actorId, family,
                    legacyId, legacyType, identity != null && identity.importantActor(),
                    trader, trader.getAccount(), model, null));
        }

        private static String legacyTraderId(StockMainAction.model.core.Trader trader,
                String fallback) {
            if (trader instanceof RetailInvestorAI) {
                RetailInvestorAI retail = (RetailInvestorAI) trader;
                return nonBlank(retail.getTraderID(), fallback);
            }
            return nonBlank(trader.getDisplayName(), fallback);
        }

        private static String nonBlank(String value, String fallback) {
            return value == null || value.isBlank() ? fallback : value.strip();
        }

        void validateSnapshotDirectory(GameSessionSnapshot snapshot) {
            Map<String, GameSessionSnapshot.IdentitySnapshot> expected = snapshot.identities().stream()
                    .collect(Collectors.toUnmodifiableMap(
                            GameSessionSnapshot.IdentitySnapshot::actorId, Function.identity()));
            if (expected.size() != entries.size() || !expected.keySet().equals(byActorId.keySet())) {
                fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                        "snapshot actor directory does not match detached runtime topology");
            }
            for (DetachedActor actor : entries) {
                GameSessionSnapshot.IdentitySnapshot value = expected.get(actor.actorId());
                if (!actor.accountId().equals(value.accountId())
                        || !actor.family().equals(value.family())
                        || !actor.legacyTraderId().equals(value.legacyTraderId())
                        || !actor.legacyTraderType().equals(value.legacyTraderType())
                        || actor.importantActor() != value.importantActor()) {
                    fail(SnapshotRestoreException.Code.UNKNOWN_ACTOR,
                            "actor identity binding differs for " + actor.actorId());
                }
            }
        }

        DetachedActor byActorId(String actorId) { return byActorId.get(actorId); }
        List<DetachedActor> entries() { return entries; }
        StockMarketModel model() { return model; }
        Clock clock() { return clock; }
    }

    /**
     * Freezes the detached restore/recapture validation window. V1 releases
     * before returning; a schema-2 validation token owns the lease until
     * publish or disposal so commit-time age comparisons use the same cut.
     */
    static final class RestoreValidationClock extends Clock {
        private final Clock delegate;
        private final long validationMillis;
        private final AtomicBoolean released;

        private RestoreValidationClock(Clock delegate) {
            this(delegate, delegate.millis(), new AtomicBoolean());
        }

        private RestoreValidationClock(Clock delegate, long validationMillis,
                AtomicBoolean released) {
            this.delegate = Objects.requireNonNull(delegate, "delegate");
            this.validationMillis = validationMillis;
            this.released = released;
        }

        @Override
        public ZoneId getZone() {
            return delegate.getZone();
        }

        @Override
        public Clock withZone(ZoneId zone) {
            Objects.requireNonNull(zone, "zone");
            return new RestoreValidationClock(delegate.withZone(zone), validationMillis, released);
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(millis());
        }

        @Override
        public long millis() {
            return released.get() ? delegate.millis() : validationMillis;
        }

        void release() {
            released.set(true);
        }
    }
}
