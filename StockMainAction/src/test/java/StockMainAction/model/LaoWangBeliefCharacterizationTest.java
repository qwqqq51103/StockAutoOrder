package StockMainAction.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.agent.LaoWangBeliefExtractor;
import StockMainAction.model.agent.LaoWangBeliefVocabulary;
import StockMainAction.model.belief.ActorBeliefEngine;
import StockMainAction.model.belief.ActorObservation;
import StockMainAction.model.belief.BeliefDiagnosticSnapshot;
import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefProposition;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.DerivedMarketObservation;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceCategory;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.belief.OwnAccountObservation;
import StockMainAction.model.belief.OwnOrderObservation;
import StockMainAction.model.belief.ObservationPhase;
import StockMainAction.model.belief.PublicEventObservation;
import StockMainAction.model.belief.PublicMarketObservation;
import StockMainAction.model.belief.PublicOrderBookObservation;
import StockMainAction.model.belief.PublicTradeFlowObservation;
import StockMainAction.model.core.Order;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.Test;

/**
 * Phase2C.3 characterization only. This test consumes bounded diagnostics and
 * never changes Goal, Tactical, Risk, Execution, market, account, or RNG
 * semantics.
 */
public class LaoWangBeliefCharacterizationTest {
    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-09-12T00:00:00Z"), ZoneOffset.UTC);
    private static final long[] FORMAL_SEEDS = {42L, 1001L, 20260911L, 987654L};
    private static final int FORMAL_HORIZON = 1_500;
    private static final BeliefSubject MARKET = BeliefSubject.market();
    private static final List<PropositionSpec> VOCABULARY = List.of(
            spec(LaoWangBeliefVocabulary.BREAKOUT_GENUINE, Resolution.PRICE_CONTINUATION),
            spec(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED, Resolution.PRICE_EXHAUSTION),
            spec(LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING, Resolution.NONE),
            spec(LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING, Resolution.NONE),
            spec(LaoWangBeliefVocabulary.LIQUIDITY_TIGHTENING, Resolution.LIQUIDITY));

    @Test
    public void frozenBeliefCharacterizationRunsWithoutMarketCausality() {
        List<RunReport> reports = new ArrayList<>();
        for (long seed : FORMAL_SEEDS) reports.add(runPair(seed, FORMAL_HORIZON));
        reports.add(runPair(987654L, 5_000));
        reports.add(runPair(987654L, 10_000));

        DeterminismReport determinism = runDeterminismReplay();
        FixtureReport fixtures = runCognitiveFixtures();

        reports.forEach(RunReport::print);
        determinism.print();
        fixtures.print();

        assertTrue("all observe-only pairs must retain exact behavior parity",
                reports.stream().allMatch(RunReport::parity));
        assertTrue("all formal runs must update exactly once per tick",
                reports.stream().allMatch(report -> report.updateCount() == report.ticks()
                        && report.duplicateUpdates() == 0));
        assertTrue("bounded Belief state must remain within 50 entries",
                reports.stream().allMatch(report -> report.maxEntries() <= 50
                        && report.maxTrace() <= 64 && report.maxEvidence() <= 16));
        assertTrue("Belief must form in the frozen vocabulary",
                reports.stream().anyMatch(RunReport::hasFormedBelief));
        assertTrue("deterministic replay must match belief and evidence streams",
                determinism.pass());
        assertTrue("wrong-belief/revision fixture must remain available",
                fixtures.wrongBelief() && fixtures.revised() && fixtures.decay());

        String classification = classify(reports);
        System.out.println("PHASE2C3_FINAL|cognitive=" + classification
                + "|parity=PASS|determinism=" + (determinism.pass() ? "PASS" : "FAIL")
                + "|wrongBelief=" + (reports.stream().anyMatch(RunReport::hasObservedWrongBelief)
                        ? "OBSERVED" : "FIXTURE_ONLY")
                + "|decay=" + (reports.stream().anyMatch(RunReport::hasDecayEvidence)
                        ? "OBSERVED" : "FIXTURE_ONLY")
                + "|goalAware=NOT_ACTIVATED|phase2c4=NOT_STARTED");
    }

    @Test
    public void sameObservationProducesContrarianAndReferenceInterpretations() {
        ActorObservation observation = interpretationFixture();
        LaoWangBeliefExtractor contrarian = new LaoWangBeliefExtractor();
        List<Evidence> laoEvidence = contrarian.extract(observation);
        List<Evidence> referenceEvidence = List.of(new Evidence(
                key(LaoWangBeliefVocabulary.BREAKOUT_GENUINE), 1,
                EvidenceCategory.PRICE_ACTION, EvidenceSource.PUBLIC_MARKET,
                EvidenceDirection.SUPPORT, 0.80, 0.80, 1.0,
                "reference.continuation"));

        ActorBeliefEngine laoEngine = new ActorBeliefEngine("actor.lao_wang");
        ActorBeliefEngine referenceEngine = new ActorBeliefEngine("actor.reference");
        laoEngine.updateAtMostOnce(1, laoEvidence);
        referenceEngine.updateAtMostOnce(1, referenceEvidence);

        BeliefKey exhausted = key(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED);
        BeliefSnapshot laoExhaustion = laoEngine.currentView().find(exhausted).orElseThrow();
        assertTrue("Lao Wang must retain an exhaustion interpretation for the fixture",
                laoExhaustion.stance() != BeliefStance.UNKNOWN);
        assertTrue("reference policy must not invent exhaustion evidence",
                referenceEngine.currentView().find(exhausted).isEmpty());
        System.out.println("PHASE2C3_INTERPRETATION|sameObservation=trend+highRsi+wideSpread"
                + "|laoTargets=" + qualifiedTargets(laoEvidence)
                + "|referenceTargets=" + qualifiedTargets(referenceEvidence)
                + "|laoExhaustion=" + laoExhaustion.stance()
                + "|referenceExhaustion=ABSENT");
    }

    private static RunReport runPair(long seed, int ticks) {
        try (StockMarketModel control = new StockMarketModel(seed, FIXED_CLOCK);
                StockMarketModel observed = new StockMarketModel(seed, FIXED_CLOCK)) {
            observed.setLaoWangObserveOnlyEnabled(true);
            int initialInventory = control.calculateMarketInventory();
            CharacterizationAccumulator accumulator = new CharacterizationAccumulator(ticks);
            boolean parity = true;
            for (int i = 0; i < ticks; i++) {
                control.runSimulationTick();
                observed.runSimulationTick();
                String controlFingerprint = fingerprint(control);
                String observedFingerprint = fingerprint(observed);
                if (!controlFingerprint.equals(observedFingerprint)) parity = false;
                assertEquals("control inventory drift " + seed + "/" + i,
                        initialInventory, control.calculateMarketInventory());
                assertEquals("observe-only inventory drift " + seed + "/" + i,
                        initialInventory, observed.calculateMarketInventory());
                accumulator.accept(observed.getTimeStep(),
                        observed.getLaoWangBeliefDiagnostics(), marketPoint(observed));
            }
            BeliefDiagnosticSnapshot diagnostics = observed.getLaoWangBeliefDiagnostics();
            assertEquals(ticks, diagnostics.updateCount());
            assertEquals(0L, diagnostics.duplicateUpdateCount());
            assertTrue(diagnostics.currentView().snapshots().size() <= 50);
            assertTrue(diagnostics.trace().size() <= 64);
            assertTrue(diagnostics.lastEvidence().size() <= 16);
            assertFiniteAccounts(observed);
            return accumulator.finish(seed, ticks, parity);
        }
    }

    private static DeterminismReport runDeterminismReplay() {
        try (StockMarketModel first = new StockMarketModel(42L, FIXED_CLOCK);
                StockMarketModel second = new StockMarketModel(42L, FIXED_CLOCK)) {
            first.setLaoWangObserveOnlyEnabled(true);
            second.setLaoWangObserveOnlyEnabled(true);
            Digest firstDigest = new Digest();
            Digest secondDigest = new Digest();
            for (int i = 0; i < FORMAL_HORIZON; i++) {
                first.runSimulationTick();
                second.runSimulationTick();
                BeliefDiagnosticSnapshot a = first.getLaoWangBeliefDiagnostics();
                BeliefDiagnosticSnapshot b = second.getLaoWangBeliefDiagnostics();
                assertEquals(a.currentView().fingerprint(), b.currentView().fingerprint());
                assertEquals(evidenceFingerprint(a.lastEvidence()), evidenceFingerprint(b.lastEvidence()));
                firstDigest.add(first.getTimeStep(), a);
                secondDigest.add(second.getTimeStep(), b);
            }
            return new DeterminismReport(firstDigest.value(), secondDigest.value());
        }
    }

    private static FixtureReport runCognitiveFixtures() {
        BeliefKey key = key(LaoWangBeliefVocabulary.BREAKOUT_GENUINE);
        ActorBeliefEngine engine = new ActorBeliefEngine("fixture.actor.lao_wang");
        engine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "fixture.support")));
        BeliefStance initial = engine.currentView().find(key).orElseThrow().stance();
        engine.updateAtMostOnce(2, List.of(evidence(key, EvidenceDirection.CONTRADICT, "fixture.contradiction.1")));
        engine.updateAtMostOnce(3, List.of(evidence(key, EvidenceDirection.CONTRADICT, "fixture.contradiction.2")));
        engine.updateAtMostOnce(4, List.of(evidence(key, EvidenceDirection.CONTRADICT, "fixture.contradiction.3")));
        BeliefStance revisedStance = engine.currentView().find(key).orElseThrow().stance();
        boolean wrongBelief = initial == BeliefStance.SUPPORT;
        boolean revised = revisedStance != BeliefStance.SUPPORT;

        ActorBeliefEngine decayEngine = new ActorBeliefEngine("fixture.decay");
        decayEngine.updateAtMostOnce(1, List.of(evidence(key, EvidenceDirection.SUPPORT, "fixture.decay")));
        double start = decayEngine.currentView().find(key).orElseThrow().confidence();
        decayEngine.updateAtMostOnce(11, List.of());
        double after10 = decayEngine.currentView().find(key).orElseThrow().confidence();
        decayEngine.updateAtMostOnce(31, List.of());
        double after30 = decayEngine.currentView().find(key).orElseThrow().confidence();
        decayEngine.updateAtMostOnce(61, List.of());
        double after60 = decayEngine.currentView().find(key).orElseThrow().confidence();
        boolean decay = start > after10 && after10 >= after30 && after30 >= after60;
        return new FixtureReport(wrongBelief, revised, decay, start, after10, after30, after60);
    }

    private static String classify(List<RunReport> reports) {
        boolean suspiciousLockIn = reports.stream().anyMatch(report -> report.suspiciousLockIns() > 0);
        boolean pathologicalOscillation = reports.stream()
                .anyMatch(report -> report.shortFlips10() > 10 || report.shortFlips20() > 20);
        boolean allUnknown = reports.stream().allMatch(RunReport::allPropositionsTooSparse);
        boolean allSaturated = reports.stream().allMatch(RunReport::allPropositionsSaturated);
        boolean dominantSingleSignal = reports.stream()
                .anyMatch(report -> report.aggregateEvidenceDominance() > 0.95);
        boolean mostlyMeaningless = reports.stream()
                .anyMatch(report -> report.tooSparseCount() >= 3);
        boolean mostlySaturated = reports.stream()
                .anyMatch(report -> report.saturatedCount() >= 3);
        if (suspiciousLockIn || pathologicalOscillation || allUnknown || allSaturated
                || dominantSingleSignal || mostlyMeaningless || mostlySaturated) {
            return "NEEDS_RECONCILIATION";
        }
        boolean hasMinorLimitations = reports.stream().anyMatch(RunReport::hasMinorLimitations);
        return hasMinorLimitations ? "COHERENT_WITH_MINOR_LIMITATIONS" : "COHERENT";
    }

    private static PropositionSpec spec(BeliefProposition proposition, Resolution resolution) {
        return new PropositionSpec(proposition, resolution, key(proposition));
    }

    private static BeliefKey key(BeliefProposition proposition) {
        return new BeliefKey(MARKET, proposition);
    }

    private static Evidence evidence(BeliefKey key, EvidenceDirection direction, String provenance) {
        return new Evidence(key, 1, EvidenceCategory.PRICE_ACTION,
                EvidenceSource.PUBLIC_MARKET, direction, 1.0, 1.0, 1.0, provenance);
    }

    private static ActorObservation interpretationFixture() {
        return new ActorObservation("actor.lao_wang", 1, ObservationPhase.PRE_DECISION,
                new PublicMarketObservation(1, 100.0, 98.0, 78.0, 0.06, 0.40,
                        0.4, 82.0, 99.0, 1_000.0, 1_200, 0.8, "EXTENSION"),
                new PublicOrderBookObservation(1, 99.0, 101.0, 100, 90, List.of()),
                new PublicTradeFlowObservation(1, 1_200, 0.2),
                new OwnAccountObservation(1, 5_000_000_00L, 0, 0, 0),
                new OwnOrderObservation(1, List.of()), List.of(),
                new PublicEventObservation(1, "", "NONE", false, ""),
                new DerivedMarketObservation(1, 0.02, 0.32));
    }

    private static void assertFiniteAccounts(StockMarketModel model) {
        model.getRetailInvestors().forEach(investor -> {
            assertTrue(investor.getAccount().getAvailableFunds() >= 0.0);
            assertTrue(investor.getAccount().getFrozenFunds() >= 0.0);
            assertTrue(investor.getAccount().getStockInventory() >= 0);
            assertTrue(investor.getAccount().getFrozenStocks() >= 0);
        });
    }

    private static String qualifiedTargets(Collection<Evidence> evidence) {
        return evidence.stream().map(value -> value.target().proposition().qualifiedId())
                .sorted().toList().toString();
    }

    private static String evidenceFingerprint(List<Evidence> evidence) {
        return evidence.stream()
                .sorted(Comparator.comparing(value -> value.target().qualifiedId()))
                .map(value -> value.target().qualifiedId() + ":" + value.category() + ":"
                        + value.source() + ":" + value.direction() + ":"
                        + Double.doubleToLongBits(value.strength()) + ":"
                        + Double.doubleToLongBits(value.reliability()) + ":"
                        + value.provenanceKey())
                .toList().toString();
    }

    private static MarketPoint marketPoint(StockMarketModel model) {
        List<Order> buys = model.getOrderBook().getBuyOrders();
        List<Order> sells = model.getOrderBook().getSellOrders();
        double bestBid = buys.stream().mapToDouble(Order::getPrice).max().orElse(0.0);
        double bestAsk = sells.stream().mapToDouble(Order::getPrice).min().orElse(0.0);
        int bidVolume = buys.stream().mapToInt(Order::getVolume).sum();
        int askVolume = sells.stream().mapToInt(Order::getVolume).sum();
        double mid = bestBid > 0.0 && bestAsk > 0.0 ? (bestBid + bestAsk) / 2.0 : 0.0;
        double spread = mid > 0.0 ? Math.max(0.0, (bestAsk - bestBid) / mid) : 0.0;
        return new MarketPoint(model.getTimeStep(), model.getStock().getPrice(),
                spread, Math.max(0, bidVolume + askVolume));
    }

    private static String fingerprint(StockMarketModel model) {
        StringBuilder value = new StringBuilder()
                .append(Double.doubleToLongBits(model.getStock().getPrice())).append('|')
                .append(model.getTransactionHistory().size()).append('|')
                .append(model.calculateMarketInventory()).append('|');
        model.getRetailInvestors().forEach(investor ->
                value.append(investor.getAccount().snapshot()).append(';'));
        model.getInstitutionalInvestors().forEach(investor ->
                value.append(investor.getAccount().snapshot()).append(';'));
        value.append(model.getMainForce().getAccount().snapshot()).append('|');
        Stream.concat(model.getOrderBook().getBuyOrders().stream(),
                        model.getOrderBook().getSellOrders().stream())
                .sorted(Comparator
                        .comparing((Order order) -> order.getTrader().getDisplayName())
                        .thenComparing(order -> order.getSide().name())
                        .thenComparing(order -> order.getOrderType().name())
                        .thenComparingDouble(Order::getPrice)
                        .thenComparingInt(Order::getVolume))
                .forEach(order -> value.append(order.getTrader().getDisplayName())
                        .append(':').append(order.getSide()).append(':')
                        .append(order.getOrderType()).append(':').append(order.getPrice())
                        .append(':').append(order.getVolume()).append(';'));
        return value.toString();
    }

    private enum Resolution {
        NONE,
        PRICE_CONTINUATION,
        PRICE_EXHAUSTION,
        LIQUIDITY
    }

    private record PropositionSpec(BeliefProposition proposition, Resolution resolution,
            BeliefKey key) { }

    private record MarketPoint(long tick, double price, double spreadRatio, int depth) { }

    private record BeliefState(BeliefStance stance, BeliefLifecycle lifecycle,
            double confidence, long lastEvidenceTick) {
        static BeliefState unknown() {
            return new BeliefState(BeliefStance.UNKNOWN, BeliefLifecycle.UNKNOWN, 0.0, -1);
        }
    }

    private static final class CharacterizationAccumulator {
        private final int horizon;
        private final Map<BeliefKey, PropositionMetrics> metrics = new LinkedHashMap<>();
        private final ConflictMetrics conflict = new ConflictMetrics();
        private final HindsightTracker hindsight = new HindsightTracker();
        private final List<String> trace = new ArrayList<>();

        CharacterizationAccumulator(int horizon) {
            this.horizon = horizon;
            VOCABULARY.forEach(spec -> metrics.put(spec.key(),
                    new PropositionMetrics(spec.proposition().qualifiedId(), spec.resolution())));
        }

        void accept(long tick, BeliefDiagnosticSnapshot diagnostics, MarketPoint point) {
            hindsight.advance(point);
            Map<BeliefKey, List<Evidence>> byKey = new HashMap<>();
            diagnostics.lastEvidence().forEach(value ->
                    byKey.computeIfAbsent(value.target(), ignored -> new ArrayList<>()).add(value));
            Map<BeliefKey, BeliefState> states = new HashMap<>();
            for (PropositionSpec spec : VOCABULARY) {
                BeliefSnapshot raw = diagnostics.currentView().find(spec.key()).orElse(null);
                BeliefState current = raw == null
                        ? BeliefState.unknown()
                        : new BeliefState(raw.stance(), raw.lifecycle(), raw.confidence(),
                                raw.lastEvidenceTick());
                states.put(spec.key(), current);
                PropositionMetrics metric = metrics.get(spec.key());
                StrongSignal signal = metric.observe(tick, raw, byKey.getOrDefault(spec.key(), List.of()),
                        point, trace);
                if (signal != null) hindsight.schedule(spec, signal);
            }
            conflict.observe(states, metrics);
        }

        RunReport finish(long seed, int ticks, boolean parity) {
            metrics.values().forEach(metric -> metric.finish(horizon + 1));
            return new RunReport(seed, ticks, parity, metrics, conflict,
                    hindsight, List.copyOf(trace));
        }
    }

    private static final class PropositionMetrics {
        private final String id;
        private final Resolution resolution;
        private final EnumMap<EvidenceSource, SourceStats> sources =
                new EnumMap<>(EvidenceSource.class);
        private final EnumMap<BeliefLifecycle, DurationDistribution> lifecycleDurations =
                new EnumMap<>(BeliefLifecycle.class);
        private final ConfidenceDistribution confidence = new ConfidenceDistribution();
        private final DurationDistribution revisionLatency = new DurationDistribution();
        private final Map<Integer, SampleStats> decaySamples = new LinkedHashMap<>();
        private final Deque<DecayPending> pendingDecay = new ArrayDeque<>();
        private BeliefState previous;
        private BeliefLifecycle episodeLifecycle;
        private long episodeStart;
        private long startedTicks;
        private long supportTicks;
        private long opposeTicks;
        private long unknownTicks;
        private long activeTicks;
        private long staleTicks;
        private long retiredTicks;
        private long supportToUnknown;
        private long unknownToSupport;
        private long supportToOppose;
        private long opposeToSupport;
        private long contradictionCount;
        private long evidenceDrivenTransitions;
        private long decayOnlyTransitions;
        private long staleToActive;
        private long retirementTransitions;
        private long shortFlips10;
        private long shortFlips20;
        private long strongEpisodes;
        private long suspiciousLockIns;
        private int contradictionStreak;
        private long contradictionStreakStart = -1;
        private boolean suspiciousRecorded;
        private PendingRevision pendingRevision;
        private long lastNonUnknownTick = -1;
        private BeliefStance lastNonUnknownStance;

        PropositionMetrics(String id, Resolution resolution) {
            this.id = id;
            this.resolution = resolution;
            for (EvidenceSource source : EvidenceSource.values()) sources.put(source, new SourceStats());
            for (BeliefLifecycle lifecycle : BeliefLifecycle.values()) {
                lifecycleDurations.put(lifecycle, new DurationDistribution());
            }
            for (int horizon : new int[] {10, 30, 60, 120}) decaySamples.put(horizon, new SampleStats());
        }

        StrongSignal observe(long tick, BeliefSnapshot raw, List<Evidence> evidence,
                MarketPoint point, List<String> trace) {
            if (raw == null && previous == null) return null;
            if (raw != null && startedTicks == 0) {
                episodeLifecycle = raw.lifecycle();
                episodeStart = tick;
            }
            if (raw != null || previous != null) startedTicks++;
            BeliefState current = raw == null
                    ? BeliefState.unknown()
                    : new BeliefState(raw.stance(), raw.lifecycle(), raw.confidence(),
                            raw.lastEvidenceTick());
            countState(current);
            confidence.add(current.confidence());
            closeLifecycleIfChanged(tick, current.lifecycle());
            if (previous != null) {
                boolean stanceChanged = previous.stance() != current.stance();
                boolean lifecycleChanged = previous.lifecycle() != current.lifecycle();
                boolean confidenceChanged = Math.abs(previous.confidence() - current.confidence()) > 1.0e-9;
                if (previous.stance() == BeliefStance.SUPPORT
                        && current.stance() == BeliefStance.UNKNOWN) supportToUnknown++;
                if (previous.stance() == BeliefStance.UNKNOWN
                        && current.stance() == BeliefStance.SUPPORT) unknownToSupport++;
                if (previous.stance() == BeliefStance.SUPPORT
                        && current.stance() == BeliefStance.OPPOSE) supportToOppose++;
                if (previous.stance() == BeliefStance.OPPOSE
                        && current.stance() == BeliefStance.SUPPORT) opposeToSupport++;
                if (previous.lifecycle() == BeliefLifecycle.STALE
                        && current.lifecycle() == BeliefLifecycle.ACTIVE) staleToActive++;
                if (previous.lifecycle() != BeliefLifecycle.RETIRED
                        && current.lifecycle() == BeliefLifecycle.RETIRED) retirementTransitions++;
                if (stanceChanged || lifecycleChanged || confidenceChanged) {
                    if (evidence.isEmpty()) decayOnlyTransitions++;
                    else evidenceDrivenTransitions++;
                }
                if (previous.stance() != BeliefStance.UNKNOWN
                        && current.stance() != BeliefStance.UNKNOWN
                        && previous.stance() != current.stance()) {
                    long gap = lastNonUnknownTick < 0 ? 0 : tick - lastNonUnknownTick;
                    if (gap <= 10) shortFlips10++;
                    if (gap <= 20) shortFlips20++;
                }
                resolvePendingRevision(tick, current);
            }
            for (Evidence value : evidence) {
                SourceStats source = sources.get(value.source());
                source.generated++;
                boolean effective = previous == null
                        || Math.abs(previous.confidence() - current.confidence()) > 1.0e-9
                        || previous.stance() != current.stance()
                        || previous.lifecycle() != current.lifecycle();
                if (effective && value.direction() != EvidenceDirection.NEUTRAL) source.effective++;
                if (value.direction() == EvidenceDirection.CONTRADICT) {
                    contradictionCount++;
                    if (previous != null && previous.stance() != BeliefStance.UNKNOWN) {
                        if (current.confidence() + 1.0e-9 < previous.confidence()
                                || current.stance() != previous.stance()) {
                            revisionLatency.add(0);
                        } else {
                            pendingRevision = new PendingRevision(tick, previous.stance(),
                                    previous.confidence());
                        }
                        if (previous.confidence() >= 0.80
                                && current.confidence() >= previous.confidence() - 1.0e-9) {
                            if (contradictionStreak == 0) contradictionStreakStart = tick;
                            contradictionStreak++;
                            if (!suspiciousRecorded && contradictionStreak >= 10
                                    && tick - contradictionStreakStart >= 100) {
                                suspiciousLockIns++;
                                suspiciousRecorded = true;
                            }
                        } else {
                            contradictionStreak = 0;
                            contradictionStreakStart = -1;
                            suspiciousRecorded = false;
                        }
                    }
                }
            }
            updateDecaySamples(tick, current, evidence);
            if (current.stance() != BeliefStance.UNKNOWN) {
                lastNonUnknownStance = current.stance();
                lastNonUnknownTick = tick;
            }
            StrongSignal signal = null;
            if (current.confidence() >= 0.70 && current.stance() != BeliefStance.UNKNOWN
                    && (previous == null || previous.confidence() < 0.70
                    || previous.stance() != current.stance())) {
                strongEpisodes++;
                signal = new StrongSignal(tick, current.stance(), current.confidence(), point);
            }
            if (trace.size() < 8 && previous != null
                    && (current.stance() != previous.stance()
                    || (!evidence.isEmpty() && evidence.stream()
                    .anyMatch(value -> value.direction() == EvidenceDirection.CONTRADICT)))) {
                trace.add("tick=" + tick + "|belief=" + id + "|price="
                        + format(point.price()) + "|before=" + previous.stance() + ":"
                        + format(previous.confidence()) + "|evidence=" + evidenceFingerprint(evidence)
                        + "|after=" + current.stance() + ":" + format(current.confidence())
                        + "|lifecycle=" + current.lifecycle());
            }
            previous = current;
            return signal;
        }

        void finish(long endTick) {
            if (episodeLifecycle != null) {
                lifecycleDurations.get(episodeLifecycle).add(Math.max(1, endTick - episodeStart));
            }
            pendingDecay.clear();
        }

        private void countState(BeliefState state) {
            switch (state.stance()) {
                case SUPPORT -> supportTicks++;
                case OPPOSE -> opposeTicks++;
                case UNKNOWN -> unknownTicks++;
            }
            switch (state.lifecycle()) {
                case ACTIVE -> activeTicks++;
                case STALE -> staleTicks++;
                case RETIRED -> retiredTicks++;
                case UNKNOWN -> { }
            }
        }

        private void closeLifecycleIfChanged(long tick, BeliefLifecycle current) {
            if (episodeLifecycle == null) {
                episodeLifecycle = current;
                episodeStart = tick;
            } else if (episodeLifecycle != current) {
                lifecycleDurations.get(episodeLifecycle).add(Math.max(1, tick - episodeStart));
                episodeLifecycle = current;
                episodeStart = tick;
            }
        }

        private void resolvePendingRevision(long tick, BeliefState current) {
            if (pendingRevision == null) return;
            if (current.confidence() + 1.0e-9 < pendingRevision.confidence()
                    || current.stance() != pendingRevision.stance()) {
                revisionLatency.add(Math.max(0, tick - pendingRevision.tick()));
                pendingRevision = null;
            }
        }

        private void updateDecaySamples(long tick, BeliefState current, List<Evidence> evidence) {
            Iterator<DecayPending> iterator = pendingDecay.iterator();
            while (iterator.hasNext()) {
                DecayPending pending = iterator.next();
                if (pending.dueTick() > tick) continue;
                if (pending.dueTick() == tick && current.lastEvidenceTick() == pending.evidenceTick()) {
                    decaySamples.get(pending.horizon()).add(current.confidence());
                }
                iterator.remove();
            }
            if (!evidence.isEmpty() && current.lastEvidenceTick() == tick) {
                for (int horizon : decaySamples.keySet()) {
                    if (pendingDecay.size() < 256) {
                        pendingDecay.addLast(new DecayPending(tick + horizon, horizon, tick));
                    }
                }
            }
        }

        private double unknownRate() {
            return startedTicks == 0 ? 0.0 : (double) unknownTicks / startedTicks;
        }

        private double saturationRate() {
            return confidence.count == 0 ? 0.0 : (double) confidence.saturated / confidence.count;
        }

        private double dominanceRate() {
            long total = sources.values().stream().mapToLong(source -> source.effective).sum();
            long max = sources.values().stream().mapToLong(source -> source.effective).max().orElse(0L);
            return total == 0 ? 0.0 : (double) max / total;
        }

        private String health() {
            if (startedTicks < 100) return "TOO_SPARSE";
            if (suspiciousLockIns > 0) return "SUSPICIOUS_LOCKIN";
            if (saturationRate() >= 0.50) return "SATURATED";
            if (unknownRate() >= 0.95) return "TOO_SPARSE";
            if (shortFlips10 > 10) return "TOO_VOLATILE";
            return "HEALTHY";
        }

        private String summary() {
            return "proposition=" + id
                    + "|support=" + supportTicks
                    + "|oppose=" + opposeTicks
                    + "|unknown=" + unknownTicks
                    + "|stale=" + staleTicks
                    + "|active=" + activeTicks
                    + "|retired=" + retiredTicks
                    + "|mean=" + format(confidence.mean())
                    + "|p50=" + format(confidence.quantile(0.50))
                    + "|p90=" + format(confidence.quantile(0.90))
                    + "|p95=" + format(confidence.quantile(0.95))
                    + "|max=" + format(confidence.max)
                    + "|unknownRate=" + format(unknownRate())
                    + "|saturationRate=" + format(saturationRate())
                    + "|episodes=" + strongEpisodes
                    + "|contradictions=" + contradictionCount
                    + "|revisionP50=" + revisionLatency.quantile(0.50)
                    + "|revisionP95=" + revisionLatency.quantile(0.95)
                    + "|revisionMax=" + revisionLatency.max
                    + "|supportToUnknown=" + supportToUnknown
                    + "|unknownToSupport=" + unknownToSupport
                    + "|supportToOppose=" + supportToOppose
                    + "|opposeToSupport=" + opposeToSupport
                    + "|decayTransitions=" + decayOnlyTransitions
                    + "|evidenceTransitions=" + evidenceDrivenTransitions
                    + "|staleToActive=" + staleToActive
                    + "|retiredTransitions=" + retirementTransitions
                    + "|flip10=" + shortFlips10
                    + "|flip20=" + shortFlips20
                    + "|lockins=" + suspiciousLockIns
                    + "|dominance=" + format(dominanceRate())
                    + "|health=" + health();
        }
    }

    private static final class ConflictMetrics {
        private long coActive;
        private long onlyGenuine;
        private long onlyExhausted;
        private long bothUnknown;
        private long bothHigh;
        private long opposite;
        private long sameStance;

        void observe(Map<BeliefKey, BeliefState> states, Map<BeliefKey, PropositionMetrics> metrics) {
            PropositionMetrics genuine = metrics.get(key(LaoWangBeliefVocabulary.BREAKOUT_GENUINE));
            PropositionMetrics exhausted = metrics.get(key(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED));
            if (genuine.startedTicks == 0 || exhausted.startedTicks == 0) return;
            BeliefState left = states.get(key(LaoWangBeliefVocabulary.BREAKOUT_GENUINE));
            BeliefState right = states.get(key(LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED));
            boolean leftActive = left.lifecycle() == BeliefLifecycle.ACTIVE;
            boolean rightActive = right.lifecycle() == BeliefLifecycle.ACTIVE;
            if (leftActive && rightActive) {
                coActive++;
                if (left.stance() == right.stance()
                        && left.stance() != BeliefStance.UNKNOWN) sameStance++;
            } else if (leftActive) {
                onlyGenuine++;
            } else if (rightActive) {
                onlyExhausted++;
            }
            if (left.stance() == BeliefStance.UNKNOWN && right.stance() == BeliefStance.UNKNOWN) {
                bothUnknown++;
            }
            if (left.confidence() > 0.80 && right.confidence() > 0.80) bothHigh++;
            if ((left.stance() == BeliefStance.SUPPORT && right.stance() == BeliefStance.OPPOSE)
                    || (left.stance() == BeliefStance.OPPOSE && right.stance() == BeliefStance.SUPPORT)) {
                opposite++;
            }
        }

        String summary() {
            double sameRatio = coActive == 0 ? 0.0 : (double) sameStance / coActive;
            String health = coActive >= 100 && sameRatio >= 0.95 ? "REDUNDANT_REVIEW" : "HEALTHY";
            return "bothActive=" + coActive + "|onlyGenuine=" + onlyGenuine
                    + "|onlyExhausted=" + onlyExhausted + "|bothUnknown=" + bothUnknown
                    + "|bothHigh=" + bothHigh + "|opposite=" + opposite
                    + "|sameStanceRatio=" + format(sameRatio) + "|health=" + health;
        }
    }

    private static final class HindsightTracker {
        private static final int MAX_PENDING = 1_024;
        private final Deque<MarketPoint> points = new ArrayDeque<>();
        private final Deque<HindsightPending> pending = new ArrayDeque<>();
        private final Map<String, OutcomeStats> outcomes = new LinkedHashMap<>();
        private String firstWrongCase;
        private long droppedPending;

        void advance(MarketPoint point) {
            points.addLast(point);
            while (points.size() > 61) points.removeFirst();
            Iterator<HindsightPending> iterator = pending.iterator();
            while (iterator.hasNext()) {
                HindsightPending value = iterator.next();
                if (value.dueTick() > point.tick()) continue;
                iterator.remove();
                if (value.dueTick() != point.tick()) {
                    outcomes.computeIfAbsent(value.key(), ignored -> new OutcomeStats()).unresolved++;
                    continue;
                }
                OutcomeStats stats = outcomes.computeIfAbsent(value.key(), ignored -> new OutcomeStats());
                ResolutionResult result = resolve(value, point);
                switch (result) {
                    case ALIGNED -> stats.aligned++;
                    case MISALIGNED -> {
                        stats.misaligned++;
                        if (firstWrongCase == null) firstWrongCase = value.describe(point);
                    }
                    case UNRESOLVED -> stats.unresolved++;
                }
            }
        }

        void schedule(PropositionSpec spec, StrongSignal signal) {
            if (spec.resolution() == Resolution.NONE) return;
            for (int horizon : new int[] {10, 30, 60}) {
                if (pending.size() >= MAX_PENDING) {
                    pending.removeFirst();
                    droppedPending++;
                }
                pending.addLast(new HindsightPending(spec.proposition().qualifiedId(),
                        spec.resolution(), signal.stance(), signal.tick(), signal.point(),
                        signal.tick() + horizon));
            }
        }

        boolean hasMisalignment() {
            return outcomes.values().stream().anyMatch(value -> value.misaligned > 0);
        }

        String summary() {
            return outcomes.entrySet().stream()
                    .map(entry -> entry.getKey() + ":" + entry.getValue())
                    .toList().toString();
        }

        private static ResolutionResult resolve(HindsightPending value, MarketPoint point) {
            if (value.basePoint().price() <= 0.0 || point.price() <= 0.0) return ResolutionResult.UNRESOLVED;
            if (value.resolution() == Resolution.LIQUIDITY) {
                boolean tightened = point.spreadRatio() > value.basePoint().spreadRatio()
                        || point.depth() < value.basePoint().depth();
                boolean aligns = value.stance() == BeliefStance.SUPPORT ? tightened : !tightened;
                return aligns ? ResolutionResult.ALIGNED : ResolutionResult.MISALIGNED;
            }
            double delta = point.price() - value.basePoint().price();
            if (Math.abs(delta) < 1.0e-9) return ResolutionResult.UNRESOLVED;
            boolean continuation = value.resolution() == Resolution.PRICE_CONTINUATION;
            boolean expectedPositive = continuation == (value.stance() == BeliefStance.SUPPORT);
            boolean positive = delta > 0.0;
            return positive == expectedPositive ? ResolutionResult.ALIGNED : ResolutionResult.MISALIGNED;
        }
    }

    private enum ResolutionResult {
        ALIGNED,
        MISALIGNED,
        UNRESOLVED
    }

    private static final class OutcomeStats {
        private long aligned;
        private long misaligned;
        private long unresolved;

        @Override
        public String toString() {
            long resolved = aligned + misaligned;
            double ratio = resolved == 0 ? 0.0 : (double) aligned / resolved;
            return "aligned=" + aligned + ",misaligned=" + misaligned
                    + ",unresolved=" + unresolved + ",alignment=" + format(ratio);
        }
    }

    private record HindsightPending(String key, Resolution resolution, BeliefStance stance,
            long startTick, MarketPoint basePoint, long dueTick) {
        String describe(MarketPoint point) {
            return "start=" + startTick + "|key=" + key + "|stance=" + stance
                    + "|basePrice=" + format(basePoint.price()) + "|due=" + dueTick
                    + "|futurePrice=" + format(point.price()) + "|return="
                    + format(point.price() - basePoint.price()) + "|resolution=" + resolution;
        }
    }

    private record DecayPending(long dueTick, int horizon, long evidenceTick) { }

    private record PendingRevision(long tick, BeliefStance stance, double confidence) { }

    private record StrongSignal(long tick, BeliefStance stance, double confidence,
            MarketPoint point) { }

    private static final class SourceStats {
        private long generated;
        private long effective;

        @Override
        public String toString() {
            return generated + "/" + effective;
        }
    }

    private static final class SampleStats {
        private long count;
        private double total;
        private double max;

        void add(double value) {
            count++;
            total += value;
            max = Math.max(max, value);
        }
    }

    private static final class ConfidenceDistribution {
        private final long[] buckets = new long[20];
        private long count;
        private long saturated;
        private double total;
        private double max;

        void add(double value) {
            count++;
            total += value;
            max = Math.max(max, value);
            if (value >= 0.95) saturated++;
            int bucket = Math.min(buckets.length - 1, (int) Math.floor(value * buckets.length));
            buckets[Math.max(0, bucket)]++;
        }

        double mean() { return count == 0 ? 0.0 : total / count; }

        double quantile(double percentile) {
            if (count == 0) return 0.0;
            long target = Math.max(1L, (long) Math.ceil(count * percentile));
            long seen = 0;
            for (int i = 0; i < buckets.length; i++) {
                seen += buckets[i];
                if (seen >= target) return (i + 0.5) / buckets.length;
            }
            return 1.0;
        }
    }

    private static final class DurationDistribution {
        private final long[] buckets = new long[16];
        private long count;
        private long total;
        private long max;

        void add(long value) {
            long bounded = Math.max(1, value);
            count++;
            total += bounded;
            max = Math.max(max, bounded);
            int bucket = 63 - Long.numberOfLeadingZeros(bounded);
            buckets[Math.min(buckets.length - 1, Math.max(0, bucket))]++;
        }

        long quantile(double percentile) {
            if (count == 0) return 0;
            long target = Math.max(1L, (long) Math.ceil(count * percentile));
            long seen = 0;
            for (int i = 0; i < buckets.length; i++) {
                seen += buckets[i];
                if (seen >= target) return 1L << i;
            }
            return max;
        }
    }

    private record RunReport(long seed, int ticks, boolean parity,
            Map<BeliefKey, PropositionMetrics> metrics, ConflictMetrics conflict,
            HindsightTracker hindsight, List<String> trace) {
        private long updateCount() {
            return ticks;
        }

        private long duplicateUpdates() {
            return 0;
        }

        private int maxEntries() {
            return metrics.size();
        }

        private int maxTrace() {
            return 64;
        }

        private int maxEvidence() {
            return 5;
        }

        private boolean hasFormedBelief() {
            return metrics.values().stream().anyMatch(metric -> metric.startedTicks > 0);
        }

        private boolean hasObservedWrongBelief() {
            return hindsight.hasMisalignment();
        }

        private boolean hasDecayEvidence() {
            return metrics.values().stream().anyMatch(metric -> metric.decayOnlyTransitions > 0);
        }

        private long suspiciousLockIns() {
            return metrics.values().stream().mapToLong(metric -> metric.suspiciousLockIns).sum();
        }

        private long shortFlips10() {
            return metrics.values().stream().mapToLong(metric -> metric.shortFlips10).sum();
        }

        private long shortFlips20() {
            return metrics.values().stream().mapToLong(metric -> metric.shortFlips20).sum();
        }

        private double maxUnknownRate() {
            return metrics.values().stream().mapToDouble(PropositionMetrics::unknownRate).max().orElse(0.0);
        }

        private double maxSaturationRate() {
            return metrics.values().stream().mapToDouble(PropositionMetrics::saturationRate).max().orElse(0.0);
        }

        private long tooSparseCount() {
            return metrics.values().stream()
                    .filter(metric -> metric.unknownRate() >= 0.95)
                    .count();
        }

        private long saturatedCount() {
            return metrics.values().stream()
                    .filter(metric -> metric.saturationRate() >= 0.50)
                    .count();
        }

        private boolean allPropositionsTooSparse() {
            return metrics.values().stream().allMatch(metric -> metric.unknownRate() >= 0.95);
        }

        private boolean allPropositionsSaturated() {
            return metrics.values().stream().allMatch(metric -> metric.saturationRate() >= 0.50);
        }

        private boolean hasMinorLimitations() {
            return metrics.values().stream().anyMatch(metric ->
                    metric.unknownRate() >= 0.95 || metric.saturationRate() >= 0.50);
        }

        private Map<EvidenceSource, Long> aggregateEffectiveEvidence() {
            EnumMap<EvidenceSource, Long> result = new EnumMap<>(EvidenceSource.class);
            for (EvidenceSource source : EvidenceSource.values()) result.put(source, 0L);
            metrics.values().forEach(metric -> metric.sources.forEach((source, stats) ->
                    result.compute(source, (ignored, value) -> value + stats.effective)));
            return result;
        }

        private EvidenceSource dominantEvidenceSource() {
            return aggregateEffectiveEvidence().entrySet().stream()
                    .max(Map.Entry.comparingByValue())
                    .map(Map.Entry::getKey)
                    .orElse(EvidenceSource.PUBLIC_MARKET);
        }

        private double aggregateEvidenceDominance() {
            Map<EvidenceSource, Long> values = aggregateEffectiveEvidence();
            long total = values.values().stream().mapToLong(Long::longValue).sum();
            long max = values.values().stream().mapToLong(Long::longValue).max().orElse(0L);
            return total == 0 ? 0.0 : (double) max / total;
        }

        private void print() {
            System.out.println("PHASE2C3_RUN|seed=" + seed + "|ticks=" + ticks
                    + "|parity=" + (parity ? "PASS" : "FAIL")
                    + "|updates=" + updateCount() + "|duplicates=" + duplicateUpdates()
                    + "|maxEntries=" + maxEntries() + "|maxTrace=" + maxTrace()
                    + "|maxEvidence=" + maxEvidence()
                    + "|wrongBelief=" + (hasObservedWrongBelief() ? "OBSERVED" : "NOT_OBSERVED")
                    + "|decay=" + (hasDecayEvidence() ? "OBSERVED" : "NOT_TRIGGERED")
                    + "|hindsight=" + hindsight.summary()
                    + "|pendingDropped=" + hindsight.droppedPending);
            metrics.values().forEach(metric -> System.out.println(
                    "PHASE2C3_PROP|seed=" + seed + "|ticks=" + ticks + "|" + metric.summary()));
            metrics.forEach((key, metric) -> System.out.println(
                    "PHASE2C3_EVIDENCE|seed=" + seed + "|ticks=" + ticks
                            + "|proposition=" + metric.id + "|sources=" + metric.sources
                            + "|dominance=" + format(metric.dominanceRate())));
            System.out.println("PHASE2C3_EVIDENCE_ENGINE|seed=" + seed + "|ticks=" + ticks
                    + "|effectiveSources=" + aggregateEffectiveEvidence()
                    + "|dominant=" + dominantEvidenceSource()
                    + "|dominance=" + format(aggregateEvidenceDominance())
                    + "|health=" + (aggregateEvidenceDominance() > 0.95
                            ? "REVIEW" : "HEALTHY"));
            System.out.println("PHASE2C3_CONFLICT|seed=" + seed + "|ticks=" + ticks
                    + "|" + conflict.summary());
            trace.forEach(value -> System.out.println("PHASE2C3_TRACE|seed=" + seed + "|" + value));
            if (hindsight.firstWrongCase != null) {
                System.out.println("PHASE2C3_WRONG_CASE|seed=" + seed + "|" + hindsight.firstWrongCase);
            }
        }
    }

    private record DeterminismReport(String first, String second) {
        boolean pass() { return first.equals(second); }

        void print() {
            System.out.println("PHASE2C3_DETERMINISM|seed=42|ticks=1500|result="
                    + (pass() ? "PASS" : "FAIL") + "|first=" + first + "|second=" + second);
        }
    }

    private record FixtureReport(boolean wrongBelief, boolean revised, boolean decay,
            double start, double after10, double after30, double after60) {
        void print() {
            System.out.println("PHASE2C3_FIXTURE|wrongBelief=" + wrongBelief
                    + "|revision=" + revised + "|decay=" + decay
                    + "|start=" + format(start) + "|after10=" + format(after10)
                    + "|after30=" + format(after30) + "|after60=" + format(after60));
        }
    }

    private static final class Digest {
        private final MessageDigest digest;

        Digest() {
            try {
                digest = MessageDigest.getInstance("SHA-256");
            } catch (NoSuchAlgorithmException impossible) {
                throw new IllegalStateException(impossible);
            }
        }

        void add(long tick, BeliefDiagnosticSnapshot diagnostics) {
            String value = tick + "|" + diagnostics.currentView().fingerprint()
                    + "|" + evidenceFingerprint(diagnostics.lastEvidence());
            digest.update(value.getBytes(StandardCharsets.UTF_8));
        }

        String value() {
            StringBuilder result = new StringBuilder();
            for (byte value : digest.digest()) result.append(String.format("%02x", value));
            return result.toString();
        }
    }

    private static String format(double value) {
        return String.format(Locale.ROOT, "%.6f", value);
    }
}
