package StockMainAction.model.agent;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.belief.ObservedOrderSide;
import StockMainAction.model.belief.PublicMarketDepthObservation;
import java.util.List;
import java.util.Optional;
import org.junit.Test;

public class LaoWangDepthPressureShadowComparatorTest {
    @Test
    public void reportsDivergentLegacyAndDepthDirections() {
        LaoWangDepthPressureShadowComparator.Result result =
                LaoWangDepthPressureShadowComparator.compare(1, 0.5, depth(1, 10, 100));

        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.BUY_PRESSURE,
                result.legacyDirection());
        assertEquals(LaoWangDepthPressureShadowComparator.DepthStatus.COMPARABLE,
                result.depthStatus());
        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.SELL_PRESSURE,
                result.depthDirection().orElseThrow());
        assertTrue(result.depthImbalance().getAsDouble() < -0.18);
    }

    @Test
    public void distinguishesUnavailableAndEmptySidesWithoutInventingDirection() {
        PublicMarketDepthObservation unavailable = new PublicMarketDepthObservation(2,
                PublicMarketDepthObservation.SideDepth.unavailable(ObservedOrderSide.BUY),
                side(ObservedOrderSide.SELL, List.of(level(100, 1))));
        PublicMarketDepthObservation bothEmpty = depth(2, List.of(), List.of());
        PublicMarketDepthObservation buyEmpty = depth(2, List.of(), List.of(level(100, 1)));
        PublicMarketDepthObservation sellEmpty = depth(2, List.of(level(100, 1)), List.of());

        assertIncomparable(unavailable,
                LaoWangDepthPressureShadowComparator.DepthStatus.UNAVAILABLE);
        assertIncomparable(bothEmpty,
                LaoWangDepthPressureShadowComparator.DepthStatus.BOTH_SIDES_EMPTY);
        assertIncomparable(buyEmpty,
                LaoWangDepthPressureShadowComparator.DepthStatus.BUY_SIDE_EMPTY);
        assertIncomparable(sellEmpty,
                LaoWangDepthPressureShadowComparator.DepthStatus.SELL_SIDE_EMPTY);
    }

    @Test
    public void exactThresholdsAreNeutralForLegacyAndDepth() {
        LaoWangDepthPressureShadowComparator.Result positive =
                LaoWangDepthPressureShadowComparator.compare(3, 0.18, depth(3, 59, 41));
        LaoWangDepthPressureShadowComparator.Result negative =
                LaoWangDepthPressureShadowComparator.compare(3, -0.18, depth(3, 41, 59));

        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.NEUTRAL,
                positive.legacyDirection());
        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.NEUTRAL,
                positive.depthDirection().orElseThrow());
        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.NEUTRAL,
                negative.legacyDirection());
        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.NEUTRAL,
                negative.depthDirection().orElseThrow());
    }

    @Test
    public void largeLongVolumesAreSummedAsFiniteDoubleValues() {
        PublicMarketDepthObservation large = depth(4,
                List.of(level(100, Long.MAX_VALUE), level(99, Long.MAX_VALUE)),
                List.of(level(101, 1), level(102, 1)));

        LaoWangDepthPressureShadowComparator.Result result =
                LaoWangDepthPressureShadowComparator.compare(4, 0.0, large);

        assertTrue(Double.isFinite(result.depthImbalance().getAsDouble()));
        assertTrue(result.depthImbalance().getAsDouble() <= 1.0);
        assertEquals(LaoWangDepthPressureShadowComparator.PressureDirection.BUY_PRESSURE,
                result.depthDirection().orElseThrow());
    }

    private static void assertIncomparable(PublicMarketDepthObservation depth,
            LaoWangDepthPressureShadowComparator.DepthStatus expectedStatus) {
        LaoWangDepthPressureShadowComparator.Result result =
                LaoWangDepthPressureShadowComparator.compare(depth.tick(), 0.4, depth);
        assertEquals(expectedStatus, result.depthStatus());
        assertFalse(result.depthImbalance().isPresent());
        assertEquals(Optional.empty(), result.depthDirection());
    }

    private static PublicMarketDepthObservation depth(long tick, long buyVolume, long sellVolume) {
        return depth(tick, List.of(level(100, buyVolume)), List.of(level(101, sellVolume)));
    }

    private static PublicMarketDepthObservation depth(long tick,
            List<PublicMarketDepthObservation.Level> bids,
            List<PublicMarketDepthObservation.Level> asks) {
        return new PublicMarketDepthObservation(tick,
                side(ObservedOrderSide.BUY, bids), side(ObservedOrderSide.SELL, asks));
    }

    private static PublicMarketDepthObservation.SideDepth side(ObservedOrderSide side,
            List<PublicMarketDepthObservation.Level> levels) {
        return PublicMarketDepthObservation.SideDepth.available(side, levels);
    }

    private static PublicMarketDepthObservation.Level level(double price, long volume) {
        return new PublicMarketDepthObservation.Level(price, volume);
    }
}
