package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.BlackSharkBeliefTestSupport;
import StockMainAction.model.belief.Evidence;
import StockMainAction.model.belief.EvidenceDirection;
import StockMainAction.model.belief.EvidenceSource;
import StockMainAction.model.belief.OwnOrderObservation;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.Test;

/** Phase2D.2 actor-specific interpretation and information-boundary fixtures. */
public class BlackSharkBeliefExtractorTest {
    @Test
    public void vocabularyIsVersionedAndActorSpecific() {
        assertEquals(5, BlackSharkBeliefVocabulary.all().size());
        assertTrue(BlackSharkBeliefVocabulary.all().stream()
                .allMatch(value -> value.namespace().equals("black_shark") && value.version() == 1));

        var observation = BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20,
                List.of(BlackSharkBeliefTestSupport.workingOrder(
                        StockMainAction.model.belief.ObservedOrderSide.BUY, 10, 10)), List.of());
        List<Evidence> evidence = new BlackSharkBeliefExtractor().extract(observation);
        Set<String> targets = evidence.stream()
                .map(value -> value.target().proposition().qualifiedId()).collect(Collectors.toSet());
        assertTrue(targets.contains("black_shark.institutional_trend_persistence.v1"));
        assertTrue(targets.contains("black_shark.accumulation_acceptance.v1"));
        assertTrue(targets.contains("black_shark.liquidity_acceptance.v1"));
        assertTrue(targets.contains("black_shark.market_impact_tolerance.v1"));
        assertTrue(evidence.stream().allMatch(value ->
                value.target().proposition().namespace().equals("black_shark")));
    }

    @Test
    public void trendPersistenceRequiresMultiplePublicSignals() {
        BlackSharkBeliefExtractor extractor = new BlackSharkBeliefExtractor();
        List<Evidence> trendOnly = extractor.extract(BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.TREND_ONLY, 0));
        assertFalse(trendOnly.stream().anyMatch(value -> value.target().proposition()
                .equals(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE)));

        List<Evidence> aligned = extractor.extract(BlackSharkBeliefTestSupport.observation(2,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 0));
        assertTrue(aligned.stream().anyMatch(value -> value.target().proposition()
                .equals(BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE)));
    }

    @Test
    public void samePublicObservationProducesDifferentActorInterpretation() {
        var observation = BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20);
        List<Evidence> blackShark = new BlackSharkBeliefExtractor().extract(observation);
        List<Evidence> laoWang = new LaoWangBeliefExtractor().extract(observation);

        assertTrue("Black Shark must emit its own namespace",
                blackShark.stream().allMatch(value ->
                        value.target().proposition().namespace().equals("black_shark")));
        assertTrue("the reference actor must not receive Black Shark propositions",
                laoWang.stream().noneMatch(value ->
                        value.target().proposition().namespace().equals("black_shark")));
        assertTrue("the same input should have at least one distinct target set",
                !targetIds(blackShark).equals(targetIds(laoWang)));
        System.out.println("PHASE2D2_INTERPRETATION|sameObservation=public-positive-with-own-capacity"
                + "|blackSharkTargets=" + targetIds(blackShark)
                + "|laoWangTargets=" + targetIds(laoWang));
    }

    @Test
    public void distributionAndImpactRemainInterpretationsNotOrders() {
        BlackSharkBeliefExtractor extractor = new BlackSharkBeliefExtractor();
        List<Evidence> distribution = extractor.extract(BlackSharkBeliefTestSupport.observation(1,
                BlackSharkBeliefTestSupport.MarketShape.NEGATIVE, 100));
        assertTrue(distribution.stream().anyMatch(value -> value.target().proposition()
                .equals(BlackSharkBeliefVocabulary.DISTRIBUTION_RISK)
                && value.direction() == EvidenceDirection.SUPPORT));
        assertTrue(distribution.stream().noneMatch(value -> value.provenanceKey().contains("SELL")));

        List<Evidence> impact = extractor.extract(BlackSharkBeliefTestSupport.observation(2,
                BlackSharkBeliefTestSupport.MarketShape.POSITIVE, 20,
                List.of(BlackSharkBeliefTestSupport.workingOrder(
                        StockMainAction.model.belief.ObservedOrderSide.BUY, 10, 10)), List.of()));
        assertTrue(impact.stream().anyMatch(value -> value.target().proposition()
                .equals(BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE)));
        assertTrue(impact.stream().allMatch(value -> value.target().proposition().namespace()
                .equals("black_shark")));
    }

    @Test
    public void ownExecutionContradictionUsesOnlyTheOwnExecutionProjection() {
        var rejected = new StockMainAction.model.belief.OwnExecutionObservation(2,
                StockMainAction.model.belief.OwnExecutionKind.REJECTED,
                StockMainAction.model.belief.ObservedOrderSide.BUY,
                StockMainAction.model.belief.ObservedOrderType.LIMIT,
                100.0, 5, false, "capacity");
        List<Evidence> evidence = new BlackSharkBeliefExtractor().extract(
                BlackSharkBeliefTestSupport.observation(2,
                        BlackSharkBeliefTestSupport.MarketShape.NEUTRAL, 20,
                        List.of(), List.of(rejected)));
        assertTrue(evidence.stream().anyMatch(value -> value.source() == EvidenceSource.OWN_EXECUTION
                && value.target().proposition().equals(BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE)
                && value.direction() == EvidenceDirection.CONTRADICT));
        assertTrue("liquidity acceptance must remain public-only",
                evidence.stream().noneMatch(value -> value.target().proposition()
                        .equals(BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE)
                        && value.source() == EvidenceSource.OWN_EXECUTION));
    }

    private static Set<String> targetIds(List<Evidence> evidence) {
        return evidence.stream().map(value -> value.target().proposition().qualifiedId())
                .collect(Collectors.toSet());
    }
}
