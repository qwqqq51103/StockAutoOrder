package StockMainAction.persistence.snapshot;

import StockMainAction.model.bot.BotStrategyContinuationState;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Canonical continuation fingerprint for a {@link GameSessionSnapshot}.
 *
 * <p>The encoder is intentionally explicit rather than based on Java
 * serialization, object identity, record {@code toString()}, or map iteration
 * order.  Snapshot metadata such as capture time and snapshot id is omitted;
 * every authoritative continuation field is represented here.</p>
 */
public final class GameSessionSnapshotFingerprint {
    private GameSessionSnapshotFingerprint() {
    }

    public static String semanticFingerprint(GameSessionSnapshot snapshot) {
        Objects.requireNonNull(snapshot, "snapshot");
        return fingerprint(snapshot, true,
                snapshot.schemaVersion() != GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2);
    }

    /**
     * Continuation fingerprint used by publish/continue validation.  It omits
     * capture-relative journal age because that value depends on the restore
     * clock and is not a gameplay transition input.
     */
    public static String continuationFingerprint(GameSessionSnapshot snapshot) {
        return fingerprint(snapshot, false, false);
    }

    private static String fingerprint(GameSessionSnapshot snapshot,
            boolean includeJournalAge, boolean includeEphemeralIds) {
        Objects.requireNonNull(snapshot, "snapshot");
        StringBuilder value = new StringBuilder(16_384);
        field(value, snapshot.schemaVersion());
        appendSession(value, snapshot.session());
        appendWorld(value, snapshot.world());
        appendAnalyzer(value, snapshot.marketAnalyzer());
        appendCandle(value, snapshot.candle());
        appendOrderBook(value, snapshot.orderBook(), includeEphemeralIds);

        snapshot.accounts().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.AccountSnapshot::ownerId))
                .forEach(account -> appendAccount(value, account));
        appendJournal(value, snapshot.transactionJournal(), includeJournalAge, includeEphemeralIds);
        appendRng(value, snapshot.rng());
        appendEvents(value, snapshot.events());
        snapshot.identities().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.IdentitySnapshot::actorId))
                .forEach(identity -> appendIdentity(value, identity));
        Map<String, GameSessionSnapshot.WorkingOrderSnapshot> schema2Orders =
                snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2
                        ? snapshot.orderBook().workingOrders().stream().collect(
                                java.util.stream.Collectors.toUnmodifiableMap(
                                        GameSessionSnapshot.WorkingOrderSnapshot::orderId,
                                        order -> order)) : null;
        snapshot.actorRuntimes().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.ActorRuntimeSnapshot::actorId))
                .forEach(runtime -> appendActorRuntime(value, runtime, includeEphemeralIds,
                        schema2Orders));
        snapshot.goalBeliefRisk().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.GoalBeliefRiskSnapshot::actorId))
                .forEach(state -> appendGoalBeliefRisk(value, state));
        snapshot.pendingObservations().stream()
                .sorted(PENDING_ORDER)
                .forEach(observation -> appendPending(value, observation));
        if (snapshot.schemaVersion() == GameSessionSnapshot.SCHEMA_VERSION_DEPTH_V2) {
            var extension = snapshot.laoWangDepthV2Continuation();
            appendExactRecord(value, "laoWangDepthV2Continuation",
                    extension.version(), extension.actorId(), extension.symbol(), extension.state());
        }
        return sha256(value.toString());
    }

    private static void appendSession(StringBuilder value,
            GameSessionSnapshot.SessionSnapshot session) {
        field(value, session.sessionId());
        field(value, session.tick());
        field(value, session.seedReference());
        field(value, session.activeMode());
        appendStringMap(value, session.actorModeGates());
        field(value, session.rulesetReference());
        field(value, session.atQuiescentBoundary());
    }

    private static void appendWorld(StringBuilder value,
            GameSessionSnapshot.WorldSnapshot world) {
        field(value, world.symbol());
        field(value, world.currentPrice());
        field(value, world.previousPrice());
        field(value, world.stockVolume());
        field(value, world.lastTradePrice());
        field(value, world.lastTradeVolume());
        field(value, world.marketInventory());
        field(value, world.marketCapacity());
    }

    private static void appendCandle(StringBuilder value,
            GameSessionSnapshot.CandleSnapshot candle) {
        field(value, candle.ticksPerCandle()); field(value, candle.bucket());
        field(value, candle.open()); field(value, candle.high()); field(value, candle.low());
        field(value, candle.close()); field(value, candle.volume()); field(value, candle.pattern());
        field(value, candle.score()); field(value, candle.confidence());
        candle.closedCandles().forEach(item -> {
            field(value, item.open()); field(value, item.high()); field(value, item.low());
            field(value, item.close()); field(value, item.volume());
        });
    }

    private static void appendOrderBook(StringBuilder value,
            GameSessionSnapshot.OrderBookSnapshot book, boolean includeEphemeralIds) {
        field(value, book.matchingMode());
        field(value, book.maxMarketSlippageRatio());
        field(value, book.orderSequenceHighWater());
        book.workingOrders().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.WorkingOrderSnapshot::side)
                        .thenComparingDouble(GameSessionSnapshot.WorkingOrderSnapshot::price)
                .thenComparingLong(GameSessionSnapshot.WorkingOrderSnapshot::sequence)
                .thenComparing(GameSessionSnapshot.WorkingOrderSnapshot::orderId))
                .forEach(order -> {
                    // Existing working-order IDs are validated by the restore
                    // contract.  Future order UUIDs are process identities,
                    // not gameplay inputs, so continuation replay keys them
                    // by their authoritative sequence instead.
                    if (includeEphemeralIds) field(value, order.orderId());
                    field(value, order.ownerId());
                    field(value, order.accountId()); field(value, order.symbol());
                    field(value, order.side()); field(value, order.orderType());
                    field(value, order.price()); field(value, order.originalQuantity());
                    field(value, order.remainingQuantity()); field(value, order.status());
                    field(value, order.sequence()); field(value, order.logicalPlacementTick());
                    field(value, order.logicalAgeTicks()); field(value, order.reservationKind());
                    field(value, order.reservedAmount()); field(value, order.simulation());
                });
    }

    private static void appendAccount(StringBuilder value,
            GameSessionSnapshot.AccountSnapshot account) {
        field(value, account.accountId()); field(value, account.ownerId());
        field(value, account.availableCashCents()); field(value, account.frozenCashCents());
        field(value, account.availableShares()); field(value, account.frozenShares());
        field(value, account.auditSequence());
        account.auditTrail().stream()
                .sorted(Comparator.comparingLong(GameSessionSnapshot.AccountAuditEntry::sequence))
                .forEach(entry -> {
                    field(value, entry.sequence()); field(value, entry.operation());
                    field(value, entry.success()); field(value, entry.failureReason());
                    field(value, entry.beforeAvailableCashCents());
                    field(value, entry.beforeFrozenCashCents());
                    field(value, entry.beforeAvailableShares());
                    field(value, entry.beforeFrozenShares());
                    field(value, entry.afterAvailableCashCents());
                    field(value, entry.afterFrozenCashCents());
                    field(value, entry.afterAvailableShares());
                    field(value, entry.afterFrozenShares());
                });
    }

    private static void appendJournal(StringBuilder value,
            GameSessionSnapshot.TransactionJournalSnapshot journal,
            boolean includeJournalAge, boolean includeEphemeralIds) {
        field(value, journal.capacity());
        for (GameSessionSnapshot.TransactionRecordSnapshot record : journal.records()) {
            if (includeEphemeralIds) field(value, record.transactionId());
            field(value, record.tick());
            // Timestamp and capture-relative age are wall-clock metadata for
            // continuation purposes; semanticFingerprint retains the age for
            // the older snapshot contract, while continuationFingerprint does not.
            if (includeJournalAge) field(value, record.ageMillisAtCapture());
            field(value, record.price());
            field(value, record.volume()); field(value, record.side());
            field(value, record.orderType()); field(value, record.transactionType());
            field(value, record.buyerId()); field(value, record.sellerId());
            field(value, record.buyerAccountId()); field(value, record.sellerAccountId());
            field(value, record.initiatingTraderType()); field(value, record.estimatedPrice());
            field(value, record.averagePrice()); field(value, record.slippage());
            field(value, record.slippagePercentage()); field(value, record.requestedVolume());
            field(value, record.actualVolume()); field(value, record.fullyFilled());
            field(value, record.failureReason()); field(value, record.preTradePrice());
            field(value, record.postTradePrice()); field(value, record.buyerInitiated());
            field(value, record.matchingMode());
        }
    }

    private static void appendRng(StringBuilder value,
            GameSessionSnapshot.RngSnapshot rng) {
        field(value, rng.formatVersion());
        rng.streams().stream()
                .sorted(Comparator.comparing(GameSessionSnapshot.RngStreamSnapshot::streamId))
                .forEach(stream -> {
                    field(value, stream.streamId()); field(value, stream.algorithmId());
                    field(value, stream.algorithmVersion()); field(value, stream.state());
                    field(value, stream.gaussianCached()); field(value, stream.gaussianNext());
                    field(value, stream.drawCount());
                });
    }

    private static void appendEvents(StringBuilder value,
            GameSessionSnapshot.EventSnapshot events) {
        field(value, events.automatic()); field(value, events.intervalTicks());
        field(value, events.lastStartTick()); field(value, events.sequence());
        field(value, events.requestedEventId()); field(value, events.cancelRequested());
        if (events.active() == null) field(value, null);
        else {
            GameSessionSnapshot.EventFrameSnapshot frame = events.active();
            field(value, frame.eventId()); field(value, frame.title());
            field(value, frame.description()); field(value, frame.startTick());
            field(value, frame.tick()); field(value, frame.sequence()); field(value, frame.phase());
        }
        // Definition iteration order is gameplay state because the event
        // engine performs weighted selection in that order.
        events.definitions().forEach(definition -> {
                    field(value, definition.eventId()); field(value, definition.title());
                    field(value, definition.description()); field(value, definition.enabled());
                    field(value, definition.weight()); field(value, definition.durationTicks());
                    field(value, definition.phaseSwitchPercent());
                    appendImpactMap(value, definition.firstPhase());
                    appendImpactMap(value, definition.secondPhase());
                });
        events.history().forEach(item -> field(value, item));
    }

    private static void appendImpactMap(StringBuilder value,
            Map<String, GameSessionSnapshot.EventImpactSnapshot> impacts) {
        impacts.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            field(value, entry.getKey());
            GameSessionSnapshot.EventImpactSnapshot impact = entry.getValue();
            field(value, impact.coverage()); field(value, impact.direction());
            field(value, impact.activity()); field(value, impact.volumeMultiplier());
            field(value, impact.aggression()); field(value, impact.spreadMultiplier());
        });
    }

    private static void appendIdentity(StringBuilder value,
            GameSessionSnapshot.IdentitySnapshot identity) {
        field(value, identity.actorId()); field(value, identity.accountId());
        field(value, identity.family()); field(value, identity.legacyTraderId());
        field(value, identity.legacyTraderType()); field(value, identity.importantActor());
    }

    private static void appendActorRuntime(StringBuilder value,
            GameSessionSnapshot.ActorRuntimeSnapshot runtime, boolean includeEphemeralIds,
            Map<String, GameSessionSnapshot.WorkingOrderSnapshot> schema2Orders) {
        field(value, runtime.actorId()); field(value, runtime.family());
        field(value, runtime.accountId()); field(value, runtime.activeMode());
        field(value, runtime.decisionCycleCount()); field(value, runtime.currentGoalId());
        field(value, runtime.lastTradeTick()); field(value, runtime.lastOrderTick());
        field(value, runtime.cooldownRemainingTicks()); field(value, runtime.phase());
        field(value, runtime.phaseTicks()); field(value, runtime.manualLock());
        field(value, runtime.averageCostPrice()); field(value, runtime.realizedPnl());
        field(value, runtime.peakReference()); field(value, runtime.consecutiveLosses());
        runtime.counters().entrySet().stream().sorted(Map.Entry.comparingByKey())
                .forEach(entry -> { field(value, entry.getKey()); field(value, entry.getValue()); });
        appendActorContinuation(value, runtime.continuation(), includeEphemeralIds,
                runtime.actorId(), schema2Orders);
    }

    private static void appendActorContinuation(StringBuilder value,
            GameSessionSnapshot.ActorContinuationSnapshot continuation,
            boolean includeEphemeralIds, String actorId,
            Map<String, GameSessionSnapshot.WorkingOrderSnapshot> schema2Orders) {
        if (continuation == null) {
            field(value, null);
            return;
        }
        appendOrderMap(value, continuation.trackedOrderAgesMillis(), includeEphemeralIds,
                actorId, schema2Orders);
        field(value, continuation.orderManagementCounter());
        field(value, continuation.nextEventTick());
        field(value, continuation.targetReferencePrice());
        appendOrderMap(value, continuation.managedOrderPlacementTicks(), includeEphemeralIds,
                actorId, schema2Orders);
        GameSessionSnapshot.MarketBehaviorSnapshot marketBehavior = continuation.marketBehavior();
        if (marketBehavior == null) {
            field(value, null);
        } else {
            field(value, marketBehavior.timeStep());
            field(value, marketBehavior.marketTrend());
            field(value, marketBehavior.longTermMeanPrice());
            field(value, marketBehavior.lastOrderAgeMillis());
            field(value, marketBehavior.orderCooldownMillis());
        }
        appendBotStrategy(value, continuation.botStrategy());
    }

    private static void appendOrderMap(StringBuilder value, Map<String, Long> orders,
            boolean includeEphemeralIds, String actorId,
            Map<String, GameSessionSnapshot.WorkingOrderSnapshot> schema2Orders) {
        if (schema2Orders != null) {
            // Schema 2 preserves the relationship between each active order
            // and its tracking value without using process-specific UUIDs.
            // An orphan cannot be assigned a stable sequence and is rejected.
            var entries = orders.entrySet().stream().map(entry -> {
                GameSessionSnapshot.WorkingOrderSnapshot order = schema2Orders.get(entry.getKey());
                if (order == null || !actorId.equals(order.ownerId())) {
                    throw new IllegalArgumentException(
                            "schema-2 order tracking must reference an owned working order");
                }
                return Map.entry(order.sequence(), entry.getValue());
            }).sorted(Map.Entry.comparingByKey()).toList();
            field(value, entries.size());
            entries.forEach(entry -> {
                field(value, entry.getKey());
                field(value, entry.getValue());
            });
            return;
        }
        if (includeEphemeralIds) {
            orders.entrySet().stream().sorted(Map.Entry.comparingByKey())
                    .forEach(entry -> { field(value, entry.getKey()); field(value, entry.getValue()); });
            return;
        }
        // The order book already carries owner/sequence/placement semantics.
        // These actor-local maps are bookkeeping indexes; future UUID keys
        // are process identities and must not break continuation equality.
        orders.values().stream().sorted().forEach(item -> field(value, item));
    }

    private static void appendBotStrategy(StringBuilder value,
            BotStrategyContinuationState strategy) {
        if (strategy == null) {
            field(value, null);
            return;
        }
        var signal = strategy.signal();
        signal.prices().forEach(item -> field(value, item));
        field(value, signal.previousImbalance());
        field(value, signal.previousClose());
        field(value, signal.fastEma());
        field(value, signal.slowEma());
        field(value, signal.averageTrueRange());
        strategy.bandit().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(Comparator.comparing(Enum::name)))
                .forEach(regime -> {
                    field(value, regime.getKey().name());
                    regime.getValue().entrySet().stream()
                            .sorted(Map.Entry.comparingByKey(Comparator.comparing(Enum::name)))
                            .forEach(arm -> {
                                field(value, arm.getKey().name());
                                field(value, arm.getValue().value());
                                field(value, arm.getValue().count());
                            });
                });
        field(value, strategy.previousArm() == null ? null : strategy.previousArm().name());
        field(value, strategy.previousRegime() == null ? null : strategy.previousRegime().name());
        field(value, strategy.previousAction().name());
        field(value, strategy.previousEquity());
        field(value, strategy.previousStocks());
        field(value, strategy.peakEquity());
        field(value, strategy.cooldownUntilTick());
        field(value, strategy.cooldownCommitMode().name());
        field(value, strategy.lastSuggestedTradeCooldownTicks());
        field(value, strategy.riskPauseStarted());
        field(value, strategy.lastInventoryChangeTick());
        field(value, strategy.inventoryObserved());
        field(value, strategy.referencePrice());
    }

    private static void appendGoalBeliefRisk(StringBuilder value,
            GameSessionSnapshot.GoalBeliefRiskSnapshot state) {
        field(value, state.actorId()); field(value, state.activeMode());
        appendGoal(value, state.actualGoal()); appendGoal(value, state.terminalGoal());
        state.goalHistory().forEach(goal -> appendGoal(value, goal));
        appendPendingGoal(value, state.pendingGoal());
        appendEvidence(value, state.goalEvidence());
        appendBelief(value, state.beliefRuntime());
        appendRisk(value, state.risk());
    }

    private static void appendGoal(StringBuilder value, GameSessionSnapshot.GoalSnapshot goal) {
        if (goal == null) { field(value, null); return; }
        field(value, goal.goalId()); field(value, goal.actorId()); field(value, goal.symbol());
        field(value, goal.goalType()); field(value, goal.baselineSettledShares());
        field(value, goal.targetDeltaShares()); field(value, goal.state());
        field(value, goal.createdTick()); field(value, goal.activationTick());
        field(value, goal.updatedTick()); field(value, goal.reasonCategory());
        field(value, goal.terminationReason()); appendProgress(value, goal.progress());
    }

    private static void appendPendingGoal(StringBuilder value,
            GameSessionSnapshot.PendingGoalSnapshot pending) {
        if (pending == null) {
            field(value, null);
            return;
        }
        field(value, pending.actorId()); field(value, pending.actualGoalId());
        field(value, pending.decisionGoalId()); field(value, pending.symbol());
        field(value, pending.goalType()); field(value, pending.baselineSettledShares());
        field(value, pending.targetDeltaShares()); field(value, pending.proposalTick());
        field(value, pending.activationTick()); field(value, pending.reasonCategory());
        field(value, pending.nextGoalSequence());
    }

    private static void appendProgress(StringBuilder value,
            GameSessionSnapshot.GoalProgressSnapshot progress) {
        if (progress == null) { field(value, null); return; }
        field(value, progress.currentSettledShares()); field(value, progress.progressShares());
        field(value, progress.remainingShares()); field(value, progress.targetDeltaShares());
        field(value, progress.completed());
    }

    private static void appendEvidence(StringBuilder value,
            GameSessionSnapshot.GoalEvidenceSnapshot evidence) {
        field(value, evidence.activeGoalType()); field(value, evidence.lifecycle());
        field(value, evidence.supportStreak()); field(value, evidence.supportCountWindow());
        field(value, evidence.contradictionStreak()); field(value, evidence.contradictionCountWindow());
        field(value, evidence.firstQualifyingTick()); field(value, evidence.lastQualifyingTick());
        field(value, evidence.lastMeaningfulSettledProgressTick());
        field(value, evidence.ticksSinceMeaningfulSettledProgress());
        field(value, evidence.crossDirectionStabilizationCount()); field(value, evidence.conflictCount());
        field(value, evidence.uncertaintyCount()); field(value, evidence.sameDirectionCooldownRemaining());
        field(value, evidence.lastDecisionOperation()); field(value, evidence.lastDecisionReason());
        field(value, evidence.lastEvaluatedTick());
    }

    private static void appendBelief(StringBuilder value,
            GameSessionSnapshot.BeliefRuntimeSnapshot belief) {
        field(value, belief.activeMode()); field(value, belief.requestedMode());
        field(value, belief.lastObservationTick()); field(value, belief.lastUpdateTick());
        field(value, belief.updateCount()); field(value, belief.duplicateUpdateCount());
        belief.beliefs().stream().sorted(Comparator.comparing(GameSessionSnapshot.BeliefStateSnapshot::key))
                .forEach(state -> {
                    field(value, state.key()); field(value, state.subject());
                    field(value, state.proposition()); field(value, state.category());
                    field(value, state.stance()); field(value, state.confidence());
                    field(value, state.lifecycle()); field(value, state.firstObservedTick());
                    field(value, state.lastEvidenceTick()); field(value, state.lastContradictedTick());
                    state.contributors().forEach(item -> field(value, item));
                });
        belief.currentTickQueue().stream().sorted(PENDING_ORDER)
                .forEach(item -> appendPending(value, item));
        belief.nextTickQueue().stream().sorted(PENDING_ORDER)
                .forEach(item -> appendPending(value, item));
        belief.traceFingerprints().forEach(item -> field(value, item));
    }

    private static void appendRisk(StringBuilder value,
                                    GameSessionSnapshot.RiskSnapshot risk) {
        field(value, risk.state()); field(value, risk.cause()); field(value, risk.trackedGoalId());
        field(value, risk.lastEvaluationTick());
        field(value, risk.stableTicks()); field(value, risk.pauseAgeTicks());
        field(value, risk.requiredStableTicks()); field(value, risk.maxPauseTicks());
        field(value, risk.riskActive()); field(value, risk.defensiveRequired());
        field(value, risk.recoverySafe()); field(value, risk.resolved());
        field(value, risk.fallbackActive()); field(value, risk.reasonCode());
    }

    private static void appendPending(StringBuilder value,
            GameSessionSnapshot.PendingObservationSnapshot observation) {
        field(value, observation.actorId()); field(value, observation.sourceIdentity());
        field(value, observation.sourceTick()); field(value, observation.deliveryTick());
        field(value, observation.kind()); field(value, observation.side());
        field(value, observation.orderType()); field(value, observation.price());
        field(value, observation.quantity()); field(value, observation.accepted());
        field(value, observation.semantic());
    }

    private static void appendAnalyzer(StringBuilder value,
            GameSessionSnapshot.MarketAnalyzerSnapshot analyzer) {
        if (analyzer == null) return;
        field(value, analyzer.smaPeriod()); field(value, analyzer.priceHistoryCapacity());
        appendNumbers(value, analyzer.recentPriceData());
        appendNumbers(value, analyzer.recentTransactionPrices());
        appendNumbers(value, analyzer.recentVolumes()); field(value, analyzer.volatility());
        field(value, analyzer.sumPriceVolume()); field(value, analyzer.sumVolume());
        field(value, analyzer.rsiPeriod()); appendNumbers(value, analyzer.gainHistory());
        appendNumbers(value, analyzer.lossHistory()); field(value, analyzer.averageGain());
        field(value, analyzer.averageLoss()); field(value, analyzer.rsiInitialized());
        field(value, analyzer.previousClose());
        appendTechnicalIndicators(value, analyzer.technicalIndicators());
    }

    private static void appendTechnicalIndicators(StringBuilder value,
            GameSessionSnapshot.TechnicalIndicatorsSnapshot technical) {
        if (technical == null) {
            field(value, null);
            return;
        }
        var state = technical.state();
        appendNumbers(value, state.priceHistory());
        appendNumbers(value, state.highHistory());
        appendNumbers(value, state.lowHistory());
        field(value, state.macdShortPeriod()); field(value, state.macdLongPeriod());
        field(value, state.macdSignalPeriod()); field(value, state.validPriceSamples());
        field(value, state.shortEmaSeedSum()); field(value, state.longEmaSeedSum());
        field(value, state.shortEma()); field(value, state.longEma());
        field(value, state.macdSamples()); field(value, state.signalEmaSeedSum());
        field(value, state.macdLine()); field(value, state.signalLine());
        field(value, state.bollingerPeriod()); field(value, state.bollingerStdDevMultiplier());
        field(value, state.kdjPeriod()); field(value, state.kPeriod()); field(value, state.dPeriod());
        field(value, technical.lastMacdHist()); field(value, technical.lastK());
    }

    /** Explicit schema-2 actor encoder. V1 never enters this path. */
    private static void appendExact(StringBuilder value, Object input) {
        if (input == null) {
            field(value, "null");
        } else if (input instanceof String text) {
            field(value, "string"); field(value, text);
        } else if (input instanceof Boolean flag) {
            field(value, "boolean"); field(value, flag ? "true" : "false");
        } else if (input instanceof Integer number) {
            field(value, "int"); field(value, Integer.toString(number));
        } else if (input instanceof Long number) {
            field(value, "long"); field(value, Long.toString(number));
        } else if (input instanceof Double number) {
            if (!Double.isFinite(number)) throw new IllegalArgumentException("non-finite exact actor value");
            field(value, "double"); field(value, Double.toHexString(number));
        } else if (input instanceof Enum<?> enumeration) {
            field(value, "enum"); field(value, enumeration.name());
        } else if (input instanceof java.util.OptionalLong optional) {
            field(value, "optionalLong"); field(value, optional.isPresent());
            if (optional.isPresent()) appendExact(value, optional.getAsLong());
        } else if (input instanceof List<?> items) {
            field(value, "list"); field(value, items.size());
            for (Object item : items) appendExact(value, item);
        } else if (input instanceof Map<?, ?> entries) {
            field(value, "map"); field(value, entries.size());
            List<Map.Entry<String, String>> ordered = new ArrayList<>();
            for (var entry : entries.entrySet()) {
                StringBuilder key = new StringBuilder();
                StringBuilder mapped = new StringBuilder();
                appendExact(key, entry.getKey());
                appendExact(mapped, entry.getValue());
                ordered.add(Map.entry(key.toString(), mapped.toString()));
            }
            ordered.sort(Map.Entry.comparingByKey());
            for (var entry : ordered) {
                field(value, entry.getKey()); field(value, entry.getValue());
            }
        } else if (input instanceof StockMainAction.model.belief.BeliefView item) {
            appendExactRecord(value, "belief.BeliefView",
                    item.ownerActorId(), item.observedTick(), item.snapshots());
        } else if (input instanceof StockMainAction.model.belief.BeliefSubject item) {
            appendExactRecord(value, "belief.BeliefSubject",
                    item.kind(), item.stableKey(), item.displayLabel());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntime.ContinuationState item) {
            appendExactRecord(value, "agent.LaoWangRuntime.ContinuationState",
                    item.version(),
                    item.simulationTick(),
                    item.modelDepthV2EverEnabled(),
                    item.actorDepthV2EverRequested(),
                    item.runtimeMode(),
                    item.compatibilityGoalHandoffActive(),
                    item.beliefState(),
                    item.compatibilityState(),
                    item.goalAwareState(),
                    item.lifecycleState(),
                    item.supportState(),
                    item.goalShadowActive(),
                    item.loadedV1OriginGuarded());
        } else if (input instanceof StockMainAction.model.belief.BeliefSnapshot item) {
            appendExactRecord(value, "belief.BeliefSnapshot",
                    item.key(),
                    item.stance(),
                    item.confidence(),
                    item.lifecycle(),
                    item.firstObservedTick(),
                    item.lastEvidenceTick(),
                    item.lastContradictedTick(),
                    item.lastEvidenceCategory(),
                    item.contributors());
        } else if (input instanceof StockMainAction.model.agent.LaoWangBeliefRuntime.RuntimeState item) {
            appendExactRecord(value, "agent.LaoWangBeliefRuntime.RuntimeState",
                    item.activeMode(),
                    item.requestedMode(),
                    item.lastObservationTick(),
                    item.lastUpdateTick(),
                    item.updateCount(),
                    item.duplicateUpdateCount(),
                    item.currentView(),
                    item.currentTickQueue(),
                    item.nextTickQueue(),
                    item.trace(),
                    item.depthV2EverRequested(),
                    item.engineContinuation(),
                    item.lastEvidence());
        } else if (input instanceof StockMainAction.model.agent.NamedAgentRuntime.ContinuationState item) {
            appendExactRecord(value, "agent.NamedAgentRuntime.ContinuationState",
                    item.version(),
                    item.actorId(),
                    item.symbol(),
                    item.currentGoal(),
                    item.progress(),
                    item.goalHistory(),
                    item.nextGoalSequence(),
                    item.lastTerminalTick(),
                    item.decisionCycleCount(),
                    item.goalAwarePath());
        } else if (input instanceof StockMainAction.model.agent.LaoWangGoalAwareRuntime.ContinuationState item) {
            appendExactRecord(value, "agent.LaoWangGoalAwareRuntime.ContinuationState",
                    item.version(),
                    item.actorId(),
                    item.symbol(),
                    item.active(),
                    item.currentGoal(),
                    item.lastTerminalGoal(),
                    item.lastProgress(),
                    item.goalHistory(),
                    item.pendingCreate(),
                    item.nextGoalSequence(),
                    item.lastGoalEvaluationTick(),
                    item.lastRecordedDecisionTick(),
                    item.lastRiskTick(),
                    item.lastRiskAssessment(),
                    item.lastEvaluation(),
                    item.restoredEvidenceState(),
                    item.coordinatorState(),
                    item.riskState(),
                    item.diagnosticEvaluationCount());
        } else if (input instanceof StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy.ContinuationState item) {
            appendExactRecord(value, "agent.policy.LaoWangGoalLifecyclePolicy.ContinuationState",
                    item.version(),
                    item.currentGoalId(),
                    item.currentGoalType(),
                    item.lastGoalState(),
                    item.oppositeEvidenceCount(),
                    item.weightedOppositePressure(),
                    item.firstOppositeActiveAge(),
                    item.lastMeaningfulProgressActiveAge(),
                    item.lastMeaningfulProgressShares(),
                    item.activeGoalAge(),
                    item.lastEvaluatedTick(),
                    item.lastTerminationReason(),
                    item.sameDirectionCooldownUntil(),
                    item.lastEvaluation());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntimeSupport.ContinuationState item) {
            appendExactRecord(value, "agent.LaoWangRuntimeSupport.ContinuationState",
                    item.version(),
                    item.snapshot(),
                    item.lastSourceEvaluationTick());
        } else if (input instanceof StockMainAction.model.belief.BeliefKey item) {
            appendExactRecord(value, "belief.BeliefKey",
                    item.subject(),
                    item.proposition());
        } else if (input instanceof StockMainAction.model.belief.EvidenceContributionSummary item) {
            appendExactRecord(value, "belief.EvidenceContributionSummary",
                    item.category(),
                    item.source(),
                    item.provenanceKey(),
                    item.observedTick(),
                    item.signedContribution());
        } else if (input instanceof StockMainAction.model.belief.OwnExecutionObservation item) {
            appendExactRecord(value, "belief.OwnExecutionObservation",
                    item.tick(),
                    item.kind(),
                    item.side(),
                    item.type(),
                    item.price(),
                    item.volume(),
                    item.accepted(),
                    item.reason());
        } else if (input instanceof StockMainAction.model.belief.BeliefDiagnosticEntry item) {
            appendExactRecord(value, "belief.BeliefDiagnosticEntry",
                    item.tick(),
                    item.evidenceCount(),
                    item.ownExecutionCount(),
                    item.beliefFingerprint());
        } else if (input instanceof StockMainAction.model.belief.ActorBeliefEngine.ContinuationState item) {
            appendExactRecord(value, "belief.ActorBeliefEngine.ContinuationState",
                    item.version(),
                    item.actorId(),
                    item.updatePolicy(),
                    item.decayPolicy(),
                    item.capacityPolicy(),
                    item.lastUpdateTick(),
                    item.updateCount(),
                    item.duplicateUpdateCount(),
                    item.beliefs());
        } else if (input instanceof StockMainAction.model.belief.Evidence item) {
            appendExactRecord(value, "belief.Evidence",
                    item.target(),
                    item.observedTick(),
                    item.category(),
                    item.source(),
                    item.direction(),
                    item.strength(),
                    item.reliability(),
                    item.freshness(),
                    item.provenanceKey(),
                    item.validUntilTick());
        } else if (input instanceof StockMainAction.model.agent.AgentGoal item) {
            appendExactRecord(value, "agent.AgentGoal",
                    item.goalId(),
                    item.ownerAgentId(),
                    item.symbol(),
                    item.goalType(),
                    item.baselineSettledShares(),
                    item.targetDeltaShares(),
                    item.state(),
                    item.createdTick(),
                    item.activatedTick(),
                    item.updatedTick(),
                    item.reasonCategory(),
                    item.terminationReason());
        } else if (input instanceof StockMainAction.model.agent.GoalProgress item) {
            appendExactRecord(value, "agent.GoalProgress",
                    item.currentSettledShares(),
                    item.progressShares(),
                    item.remainingShares(),
                    item.targetDeltaShares(),
                    item.completed());
        } else if (input instanceof StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.PendingCreate item) {
            appendExactRecord(value, "agent.LaoWangActualGoalMutationAdapter.PendingCreate",
                    item.actualGoalId(),
                    item.decisionGoalId(),
                    item.symbol(),
                    item.goalType(),
                    item.baselineSettledShares(),
                    item.targetDeltaShares(),
                    item.proposalTick(),
                    item.activationTick(),
                    item.reasonCategory(),
                    item.nextGoalSequence());
        } else if (input instanceof StockMainAction.model.agent.policy.RiskAssessment item) {
            appendExactRecord(value, "agent.policy.RiskAssessment",
                    item.state(),
                    item.cause(),
                    item.riskActive(),
                    item.defensiveRequired(),
                    item.recoverySafe(),
                    item.resolved(),
                    item.fallbackActive(),
                    item.stableTicks(),
                    item.pauseAgeTicks(),
                    item.stopDistance(),
                    item.reasonCode(),
                    item.defensiveAssessment());
        } else if (input instanceof StockMainAction.model.agent.LaoWangGoalAwareRuntime.Evaluation item) {
            appendExactRecord(value, "agent.LaoWangGoalAwareRuntime.Evaluation",
                    item.coordinatorEvaluation(),
                    item.mutation(),
                    item.actualGoal(),
                    item.progress(),
                    item.candidateFeasibility(),
                    item.tacticalAssessment(),
                    item.riskAssessment());
        } else if (input instanceof StockMainAction.model.agent.GoalEvidenceState item) {
            appendExactRecord(value, "agent.GoalEvidenceState",
                    item.actorId(),
                    item.activeGoalType(),
                    item.lifecycle(),
                    item.supportStreak(),
                    item.supportCountWindow(),
                    item.contradictionStreak(),
                    item.contradictionCountWindow(),
                    item.firstQualifyingTick(),
                    item.lastQualifyingTick(),
                    item.lastMeaningfulSettledProgressTick(),
                    item.ticksSinceMeaningfulSettledProgress(),
                    item.crossDirectionStabilizationCount(),
                    item.conflictCount(),
                    item.uncertaintyCount(),
                    item.sameDirectionCooldownRemaining(),
                    item.lastDecisionOperation(),
                    item.lastDecisionReason(),
                    item.lastEvaluatedTick());
        } else if (input instanceof StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.ContinuationState item) {
            appendExactRecord(value, "agent.LaoWangGoalDecisionCoordinator.ContinuationState",
                    item.version(),
                    item.actorId(),
                    item.symbol(),
                    item.shadowGoal(),
                    item.lastTerminalGoal(),
                    item.evidenceWindow(),
                    item.sameDirectionCooldownUntil(),
                    item.lastDirectionCandidate(),
                    item.supportStreak(),
                    item.contradictionStreak(),
                    item.firstQualifyingTick(),
                    item.lastQualifyingTick(),
                    item.crossDirectionStabilizationCount(),
                    item.conflictCount(),
                    item.uncertaintyCount(),
                    item.lastEvaluatedTick(),
                    item.nextGoalSequence(),
                    item.duplicateGoalEvaluationCount(),
                    item.lastEvaluation());
        } else if (input instanceof StockMainAction.model.agent.RiskRecoveryPolicy.StateSnapshot item) {
            appendExactRecord(value, "agent.RiskRecoveryPolicy.StateSnapshot",
                    item.trackedGoalId(),
                    item.stableTicks(),
                    item.lastEvaluationTick(),
                    item.requiredStableTicks(),
                    item.maxPauseTicks(),
                    item.lastEvaluation());
        } else if (input instanceof StockMainAction.model.agent.policy.LaoWangGoalLifecyclePolicy.Evaluation item) {
            appendExactRecord(value, "agent.policy.LaoWangGoalLifecyclePolicy.Evaluation",
                    item.tick(),
                    item.goalId(),
                    item.goalType(),
                    item.outcome(),
                    item.terminationReason(),
                    item.oppositeEvidence(),
                    item.compatibleAllowed(),
                    item.meaningfulProgress(),
                    item.riskFrozen(),
                    item.oppositeEvidenceCount(),
                    item.weightedOppositePressure(),
                    item.oppositeEvidenceAge(),
                    item.ticksSinceMeaningfulProgress(),
                    item.activeGoalAge(),
                    item.lastMeaningfulProgressShares(),
                    item.sameDirectionCooldownRemaining());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntimeSupport.Snapshot item) {
            appendExactRecord(value, "agent.LaoWangRuntimeSupport.Snapshot",
                    item.actorAgentId(),
                    item.aggressiveOpportunity(),
                    item.sourceEvaluations(),
                    item.gateBlocks(),
                    item.executionAttempts(),
                    item.acceptedExecutions(),
                    item.rejectedExecutions(),
                    item.holdDecisions(),
                    item.waitDecisions(),
                    item.allowedDecisions(),
                    item.riskOverrideDecisions(),
                    item.lastDecision(),
                    item.lastExecution(),
                    item.lastAccountObservation(),
                    item.lastOpenOrderObservation(),
                    item.lastGoalProgress());
        } else if (input instanceof StockMainAction.model.belief.BeliefProposition item) {
            appendExactRecord(value, "belief.BeliefProposition",
                    item.namespace(),
                    item.propositionId(),
                    item.category(),
                    item.version());
        } else if (input instanceof StockMainAction.model.belief.BeliefUpdatePolicy item) {
            appendExactRecord(value, "belief.BeliefUpdatePolicy",
                    item.supportGain(),
                    item.contradictionGain(),
                    item.scoreCap(),
                    item.maxUpDelta(),
                    item.maxDownDelta(),
                    item.unknownFloor(),
                    item.categoryWeights());
        } else if (input instanceof StockMainAction.model.belief.BeliefDecayPolicy item) {
            appendExactRecord(value, "belief.BeliefDecayPolicy",
                    item.retentionByCategory(),
                    item.staleAfterTicks(),
                    item.retireAfterTicks());
        } else if (input instanceof StockMainAction.model.belief.BeliefCapacityPolicy item) {
            appendExactRecord(value, "belief.BeliefCapacityPolicy",
                    item.maxEntries(),
                    item.maxContributorsPerKey(),
                    item.maxDiagnosticEntries());
        } else if (input instanceof StockMainAction.model.belief.ActorBeliefEngine.BeliefContinuation item) {
            appendExactRecord(value, "belief.ActorBeliefEngine.BeliefContinuation",
                    item.key(),
                    item.score(),
                    item.firstObservedTick(),
                    item.lastEvidenceTick(),
                    item.lastContradictedTick(),
                    item.lastEvidenceCategory(),
                    item.contributors());
        } else if (input instanceof StockMainAction.model.strategy.TacticalAssessment item) {
            appendExactRecord(value, "strategy.TacticalAssessment",
                    item.bias(),
                    item.actionable(),
                    item.confidence(),
                    item.sourceAction(),
                    item.sourceReason(),
                    item.orderType(),
                    item.quantityRatio(),
                    item.priceOffsetTicks(),
                    item.observedTick());
        } else if (input instanceof StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.Evaluation item) {
            appendExactRecord(value, "agent.LaoWangGoalDecisionCoordinator.Evaluation",
                    item.decision(),
                    item.shadowGoal(),
                    item.lastTerminalGoal(),
                    item.evidenceState());
        } else if (input instanceof StockMainAction.model.agent.LaoWangActualGoalMutationAdapter.MutationResult item) {
            appendExactRecord(value, "agent.LaoWangActualGoalMutationAdapter.MutationResult",
                    item.actualGoal(),
                    item.pendingCreate(),
                    item.nextGoalSequence(),
                    item.kind(),
                    item.contractMismatch(),
                    item.reasonCode());
        } else if (input instanceof StockMainAction.model.agent.ShadowGoal item) {
            appendExactRecord(value, "agent.ShadowGoal",
                    item.goalId(),
                    item.ownerAgentId(),
                    item.symbol(),
                    item.thesis(),
                    item.goalType(),
                    item.baselineSettledShares(),
                    item.targetDeltaShares(),
                    item.state(),
                    item.createdTick(),
                    item.updatedTick(),
                    item.pausedSinceTick(),
                    item.lastMeaningfulSettledProgressTick(),
                    item.lastMeaningfulProgressShares());
        } else if (input instanceof StockMainAction.model.agent.LaoWangGoalDecisionCoordinator.EvidenceWindowSample item) {
            appendExactRecord(value, "agent.LaoWangGoalDecisionCoordinator.EvidenceWindowSample",
                    item.tick(),
                    item.support(),
                    item.contradiction());
        } else if (input instanceof StockMainAction.model.agent.RiskRecoveryPolicy.Evaluation item) {
            appendExactRecord(value, "agent.RiskRecoveryPolicy.Evaluation",
                    item.state(),
                    item.cause(),
                    item.riskActive(),
                    item.defensiveRequired(),
                    item.recoverySafe(),
                    item.resolved(),
                    item.fallbackActive(),
                    item.stableTicks(),
                    item.pauseAgeTicks(),
                    item.stopDistance(),
                    item.reasonCode());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntimeSupport.DecisionTrace item) {
            appendExactRecord(value, "agent.LaoWangRuntimeSupport.DecisionTrace",
                    item.tick(),
                    item.goal(),
                    item.tacticalAssessment(),
                    item.riskAssessment(),
                    item.proposal(),
                    item.sourceEvaluated(),
                    item.goalAwarePath());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntimeSupport.ExecutionTrace item) {
            appendExactRecord(value, "agent.LaoWangRuntimeSupport.ExecutionTrace",
                    item.tick(),
                    item.intent(),
                    item.result(),
                    item.goal());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntimeSupport.AccountObservation item) {
            appendExactRecord(value, "agent.LaoWangRuntimeSupport.AccountObservation",
                    item.tick(),
                    item.price(),
                    item.account());
        } else if (input instanceof StockMainAction.model.agent.LaoWangRuntimeSupport.OpenOrderObservation item) {
            appendExactRecord(value, "agent.LaoWangRuntimeSupport.OpenOrderObservation",
                    item.tick(),
                    item.orderCount());
        } else if (input instanceof StockMainAction.model.agent.GoalDecision item) {
            appendExactRecord(value, "agent.GoalDecision",
                    item.tick(),
                    item.operation(),
                    item.reason(),
                    item.reasonCode(),
                    item.shadowGoalId(),
                    item.candidateGoalType(),
                    item.currentGoalType(),
                    item.assessment(),
                    item.evidenceState(),
                    item.tacticalSignal(),
                    item.riskAssessment(),
                    item.executionEligibleNextTick(),
                    item.sameTickOppositeGoal());
        } else if (input instanceof StockMainAction.model.agent.GoalThesis item) {
            appendExactRecord(value, "agent.GoalThesis",
                    item.thesisId(),
                    item.actorId(),
                    item.goalType(),
                    item.version(),
                    item.createdTick());
        } else if (input instanceof StockMainAction.model.strategy.ExecutionProposal item) {
            appendExactRecord(value, "strategy.ExecutionProposal",
                    item.intents(),
                    item.disposition(),
                    item.reason(),
                    item.sourceAction(),
                    item.urgency(),
                    item.style(),
                    item.reasonCode());
        } else if (input instanceof StockMainAction.model.strategy.OrderIntent item) {
            appendExactRecord(value, "strategy.OrderIntent",
                    item.side(),
                    item.type(),
                    item.quantity(),
                    item.price(),
                    item.reason());
        } else if (input instanceof StockMainAction.model.strategy.StrategyExecutionResult item) {
            appendExactRecord(value, "strategy.StrategyExecutionResult",
                    item.accepted(),
                    item.submission(),
                    item.execution(),
                    item.failureReason());
        } else if (input instanceof StockMainAction.model.account.AccountSnapshot item) {
            appendExactRecord(value, "account.AccountSnapshot",
                    item.availableCashCents(),
                    item.frozenCashCents(),
                    item.availableStocks(),
                    item.frozenStocks());
        } else if (input instanceof StockMainAction.model.agent.GoalEvidenceAssessment item) {
            appendExactRecord(value, "agent.GoalEvidenceAssessment",
                    item.tick(),
                    item.candidateGoalType(),
                    item.currentGoalType(),
                    item.supportLevel(),
                    item.supportPresent(),
                    item.contradictionPresent(),
                    item.uncertainty(),
                    item.conflictState(),
                    item.primaryContributors(),
                    item.corroboratingContributors(),
                    item.excludedContributors(),
                    item.primarySupport(),
                    item.corroboratingSupport(),
                    item.primaryContradiction(),
                    item.sparseObservation(),
                    item.staleOnly(),
                    item.retiredOnly(),
                    item.saturatedBuyingPressure(),
                    item.liquidityUncertain(),
                    item.createEvidenceEligible(),
                    item.invalidateEvidenceEligible(),
                    item.reasonCode(),
                    item.primaryAvailability(),
                    item.corroboratingAvailability(),
                    item.inversePrimaryAvailability(),
                    item.liquidityAvailability());
        } else if (input instanceof StockMainAction.model.core.OrderSubmissionResult item) {
            // Only reachable through the support diagnostic execution trace: the
            // submission UUID is retained by the DTO but is not continuation identity.
            appendExactRecord(value, "core.OrderSubmissionResult",
                    item.accepted(),
                    item.failureReason());
        } else if (input instanceof StockMainAction.model.core.ExecutionResult item) {
            appendExactRecord(value, "core.ExecutionResult",
                    item.requestedVolume(),
                    item.filledVolume(),
                    item.averagePrice(),
                    item.totalValue(),
                    item.failureReason());
        } else {
            throw new IllegalArgumentException("unsupported exact actor value type: " + input.getClass().getName());
        }
    }

    private static void appendExactRecord(StringBuilder value, String type, Object... fields) {
        field(value, "record"); field(value, type); field(value, fields.length);
        for (Object item : fields) appendExact(value, item);
    }

    private static void appendNumbers(StringBuilder value, List<?> numbers) {
        for (Object number : numbers) field(value, number);
    }

    private static void appendStringMap(StringBuilder value, Map<String, String> values) {
        values.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            field(value, entry.getKey()); field(value, entry.getValue());
        });
    }

    private static final Comparator<GameSessionSnapshot.PendingObservationSnapshot> PENDING_ORDER =
            Comparator.comparing(GameSessionSnapshot.PendingObservationSnapshot::actorId)
                    .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::deliveryTick)
                    .thenComparingLong(GameSessionSnapshot.PendingObservationSnapshot::sourceTick)
                    .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::sourceIdentity)
                    .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::semantic)
                    .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::kind)
                    .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::side)
                    .thenComparing(GameSessionSnapshot.PendingObservationSnapshot::orderType)
                    .thenComparingDouble(GameSessionSnapshot.PendingObservationSnapshot::price)
                    .thenComparingInt(GameSessionSnapshot.PendingObservationSnapshot::quantity);

    private static void field(StringBuilder value, Object field) {
        if (field == null) {
            value.append("-1:");
        } else {
            String text = String.valueOf(field);
            value.append(text.length()).append(':').append(text);
        }
        value.append('|');
    }

    private static String sha256(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte item : digest) hex.append(String.format("%02x", item));
            return hex.toString();
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }
}
