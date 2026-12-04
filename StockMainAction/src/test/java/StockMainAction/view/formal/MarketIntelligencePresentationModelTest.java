package StockMainAction.view.formal;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidence;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityExplanationKey;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class MarketIntelligencePresentationModelTest {
    @Test
    public void mapsTaiwanDirectionAndDoesNotTurnBuyPressureIntoPriceDirection() {
        PublicMarketIntelligenceView market = market(
                signal(MarketSignalType.PRICE_TREND, MarketSignalBias.UP,
                        MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                        SignalEvidenceQuality.HIGH, SignalFreshness.CURRENT),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, MarketSignalBias.BUY_PRESSURE,
                        MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                        SignalEvidenceQuality.HIGH, SignalFreshness.CURRENT));

        MarketIntelligencePresentationModel model = MarketIntelligencePresentationModel.from(
                market, activities());
        assertEquals("明顯向上", row(model, MarketSignalType.PRICE_TREND).value());
        assertEquals("買方偏強", row(model, MarketSignalType.TRADE_FLOW_PRESSURE).value());
        assertEquals(MarketIntelligencePresentationModel.Semantic.INFO,
                row(model, MarketSignalType.TRADE_FLOW_PRESSURE).semantic());
        assertFalse(model.renderedText().contains("BUY_PRESSURE"));
        assertFalse(model.renderedText().contains("建議買進"));
    }

    @Test
    public void absorptionWordingDependsOnPublicPressureSide() {
        ParticipantActivitySignal sell = activity(
                ParticipantActivityType.ABSORPTION_ACTIVITY,
                ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 1);
        ParticipantActivitySignal buy = activity(
                ParticipantActivityType.ABSORPTION_ACTIVITY,
                ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.HIGH, 1);

        MarketIntelligencePresentationModel sellModel = MarketIntelligencePresentationModel.from(
                market(), activities(sell));
        MarketIntelligencePresentationModel buyModel = MarketIntelligencePresentationModel.from(
                market(), activities(buy));
        assertEquals("持續承接跡象", sellModel.primaryActivities().get(0).title());
        assertTrue(sellModel.primaryActivities().get(0).summary().contains("賣方成交壓力存在"));
        assertEquals("買方壓力受到吸收", buyModel.primaryActivities().get(0).title());
        assertTrue(buyModel.primaryActivities().get(0).summary().contains("買方成交壓力受到吸收"));
    }

    @Test
    public void mixedOrLowQualityActivityIsPresentedAsUncertain() {
        ParticipantActivitySignal signal = activity(
                ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY,
                ParticipantActivityBias.MIXED, SignalEvidenceQuality.LOW, 1);
        MarketIntelligencePresentationModel model = MarketIntelligencePresentationModel.from(
                market(), activities(signal));

        MarketIntelligencePresentationModel.ActivityCard card = model.primaryActivities().get(0);
        assertTrue(card.uncertain());
        assertEquals("方向不明", card.direction());
        assertTrue(card.summary().contains("訊號互相矛盾"));
        assertFalse(model.renderedText().contains("Kevin"));
        assertFalse(model.renderedText().contains("Black Shark"));
        assertFalse(model.renderedText().contains("老王"));
    }

    @Test
    public void primaryActivityListIsBoundedAndOrderingIsDeterministic() {
        List<ParticipantActivitySignal> signals = List.of(
                activity(ParticipantActivityType.LIQUIDITY_WITHDRAWAL_ACTIVITY,
                        ParticipantActivityBias.NEUTRAL, SignalEvidenceQuality.MEDIUM, 1),
                activity(ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                        ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.HIGH, 3),
                activity(ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY,
                        ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 2),
                activity(ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY,
                        ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.LOW, 4),
                activity(ParticipantActivityType.ABSORPTION_ACTIVITY,
                        ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 5));

        MarketIntelligencePresentationModel first = MarketIntelligencePresentationModel.from(
                market(), activities(signals.toArray(ParticipantActivitySignal[]::new)));
        MarketIntelligencePresentationModel second = MarketIntelligencePresentationModel.from(
                market(), activities(signals.toArray(ParticipantActivitySignal[]::new)));
        assertEquals(3, first.primaryActivities().size());
        assertEquals(2, first.hiddenActivityCount());
        assertEquals(first.renderedText(), second.renderedText());
        assertEquals("持續承接跡象", first.primaryActivities().get(0).title());
    }

    @Test
    public void expiredCurrentSignalsAreNotDisplayedAndWarmupIsFriendly() {
        PublicMarketIntelligenceView market = new PublicMarketIntelligenceView(
                1, "台積電",
                List.of(signal(MarketSignalType.PRICE_TREND, MarketSignalBias.UP,
                        MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                        SignalEvidenceQuality.HIGH, SignalFreshness.EXPIRED)),
                List.of(), List.of(MarketSignalType.PRICE_TREND), List.of(), 0);
        MarketIntelligencePresentationModel model = MarketIntelligencePresentationModel.from(
                market, activities());
        assertFalse(row(model, MarketSignalType.PRICE_TREND).available());
        assertEquals("資料累積中", row(model, MarketSignalType.PRICE_TREND).value());
        assertTrue(model.warmingUp());
        assertEquals("目前沒有可辨識的公開活動訊號", model.activityEmptyMessage());
    }

    @Test
    public void recentChangesAreCappedAndSameInputDoesNotCreateDuplicates() {
        List<MarketSignal> transitions = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            transitions.add(signal(MarketSignalType.values()[index],
                    index % 2 == 0 ? MarketSignalBias.UP : MarketSignalBias.SELL_PRESSURE,
                    MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                    SignalEvidenceQuality.MEDIUM, SignalFreshness.CURRENT));
        }
        PublicMarketIntelligenceView market = new PublicMarketIntelligenceView(
                1, "台積電", List.of(), transitions, List.of(), List.of(), 8);
        List<ParticipantActivitySignal> activityTransitions = List.of(
                activity(ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                        ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.HIGH, 1),
                activity(ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY,
                        ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.HIGH, 2),
                activity(ParticipantActivityType.ABSORPTION_ACTIVITY,
                        ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 3),
                activity(ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY,
                        ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 4),
                activity(ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY,
                        ParticipantActivityBias.TWO_SIDED, SignalEvidenceQuality.HIGH, 5));
        ParticipantActivityView activityView = new ParticipantActivityView(
                1, List.of(), activityTransitions, List.of(), List.of(), 5);
        MarketIntelligencePresentationModel first = MarketIntelligencePresentationModel.from(
                market, activityView);
        MarketIntelligencePresentationModel second = MarketIntelligencePresentationModel.from(
                market, activityView);
        assertEquals(MarketIntelligencePresentationModel.RECENT_CHANGE_LIMIT,
                first.recentChanges().size());
        assertEquals(first.renderedText(), second.renderedText());
    }

    @Test
    public void responsiveModesOnlyChangeDisclosureNotMarketMeaning() {
        List<MarketSignal> current = List.of(
                signal(MarketSignalType.PRICE_TREND, MarketSignalBias.UP,
                        MarketSignalCondition.NORMAL, SignalStrength.STRONG,
                        SignalEvidenceQuality.HIGH, SignalFreshness.CURRENT),
                signal(MarketSignalType.TRADE_FLOW_PRESSURE, MarketSignalBias.BUY_PRESSURE,
                        MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                        SignalEvidenceQuality.HIGH, SignalFreshness.CURRENT));
        List<MarketSignal> transitions = new ArrayList<>();
        for (int index = 0; index < 8; index++) {
            transitions.add(signal(MarketSignalType.values()[index],
                    index % 2 == 0 ? MarketSignalBias.UP : MarketSignalBias.BUY_PRESSURE,
                    MarketSignalCondition.NORMAL, SignalStrength.MODERATE,
                    SignalEvidenceQuality.MEDIUM, SignalFreshness.CURRENT));
        }
        PublicMarketIntelligenceView market = new PublicMarketIntelligenceView(
                1, "台積電", current, transitions, List.of(), List.of(), 8);
        List<ParticipantActivitySignal> currentActivities = List.of(
                activity(ParticipantActivityType.LARGE_CAPITAL_ACTIVITY,
                        ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.HIGH, 1),
                activity(ParticipantActivityType.MOMENTUM_CHASING_ACTIVITY,
                        ParticipantActivityBias.BUY_SIDE, SignalEvidenceQuality.HIGH, 2),
                activity(ParticipantActivityType.ABSORPTION_ACTIVITY,
                        ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 3),
                activity(ParticipantActivityType.CONCENTRATED_SELLING_ACTIVITY,
                        ParticipantActivityBias.SELL_SIDE, SignalEvidenceQuality.HIGH, 4),
                activity(ParticipantActivityType.LIQUIDITY_PROVISION_ACTIVITY,
                        ParticipantActivityBias.TWO_SIDED, SignalEvidenceQuality.HIGH, 5));
        ParticipantActivityView activityView = new ParticipantActivityView(
                1, currentActivities, currentActivities, List.of(), List.of(), 5);

        MarketIntelligencePresentationModel full = MarketIntelligencePresentationModel.from(
                market, activityView, MarketIntelligencePresentationModel.DisplayMode.FULL);
        MarketIntelligencePresentationModel compact = MarketIntelligencePresentationModel.from(
                market, activityView, MarketIntelligencePresentationModel.DisplayMode.COMPACT);
        MarketIntelligencePresentationModel minimum = MarketIntelligencePresentationModel.from(
                market, activityView, MarketIntelligencePresentationModel.DisplayMode.MINIMUM);

        assertEquals(full.overview().headline(), compact.overview().headline());
        assertEquals(full.overview().headline(), minimum.overview().headline());
        assertEquals(8, full.statusTiles().size());
        assertEquals(8, full.recentChanges().size());
        assertEquals(6, compact.recentChanges().size());
        assertEquals(4, minimum.recentChanges().size());
        assertEquals(3, full.primaryActivities().size());
        assertEquals(3, compact.primaryActivities().size());
        assertEquals(2, minimum.primaryActivities().size());
        assertFalse(full.renderedText().contains("PRICE_TREND"));
        assertFalse(full.renderedText().contains("Kevin"));
    }

    private static MarketIntelligencePresentationModel.StateRow row(
            MarketIntelligencePresentationModel model, MarketSignalType type) {
        String label = switch (type) {
            case PRICE_TREND -> "近期趨勢";
            case VOLATILITY_CONDITION -> "波動狀態";
            case VOLUME_SURGE -> "成交量變化";
            case TRADE_FLOW_PRESSURE -> "成交壓力";
            case ORDER_BOOK_IMBALANCE -> "五檔結構";
            case SPREAD_CONDITION -> "買賣價差";
            case LIQUIDITY_THINNESS -> "流動性";
            case LARGE_TRADE_ACTIVITY -> "大額成交";
        };
        return model.marketState().stream().filter(value -> value.label().equals(label))
                .findFirst().orElseThrow();
    }

    private static PublicMarketIntelligenceView market(MarketSignal... signals) {
        return new PublicMarketIntelligenceView(1, "台積電", List.of(signals),
                List.of(), List.of(), List.of(), signals.length);
    }

    private static ParticipantActivityView activities(ParticipantActivitySignal... signals) {
        return new ParticipantActivityView(1, List.of(signals), List.of(), List.of(), List.of(),
                signals.length);
    }

    private static ParticipantActivitySignal activity(
            ParticipantActivityType type,
            ParticipantActivityBias bias,
            SignalEvidenceQuality quality,
            long tick) {
        return new ParticipantActivitySignal(type, bias, SignalStrength.STRONG, quality,
                StockMainAction.model.intelligence.activity.ParticipantAttributionLevel.UNKNOWN,
                tick, tick, tick + 20, SignalFreshness.CURRENT, List.of(),
                switch (type) {
                    case LARGE_CAPITAL_ACTIVITY -> ParticipantActivityExplanationKey.LARGE_CAPITAL_PUBLIC_PRESSURE;
                    case MOMENTUM_CHASING_ACTIVITY -> ParticipantActivityExplanationKey.MOMENTUM_PRICE_VOLUME_FLOW;
                    case ABSORPTION_ACTIVITY -> ParticipantActivityExplanationKey.ABSORPTION_PRESSURE_WITH_LIMITED_PRICE_MOVE;
                    case CONCENTRATED_SELLING_ACTIVITY -> ParticipantActivityExplanationKey.CONCENTRATED_SELLING_PUBLIC_PRESSURE;
                    case LIQUIDITY_PROVISION_ACTIVITY -> ParticipantActivityExplanationKey.LIQUIDITY_PROVISION_TIGHT_BALANCED_BOOK;
                    case LIQUIDITY_WITHDRAWAL_ACTIVITY -> ParticipantActivityExplanationKey.LIQUIDITY_WITHDRAWAL_THIN_WIDE_BOOK;
                });
    }

    private static MarketSignal signal(
            MarketSignalType type,
            MarketSignalBias bias,
            MarketSignalCondition condition,
            SignalStrength strength,
            SignalEvidenceQuality quality,
            SignalFreshness freshness) {
        return new MarketSignal(type, 1, 1, 1, 20, freshness, bias, condition,
                strength, quality, switch (type) {
                    case PRICE_TREND -> StockMainAction.model.intelligence.SignalExplanationKey.PRICE_RECENT_TREND;
                    case VOLATILITY_CONDITION -> StockMainAction.model.intelligence.SignalExplanationKey.VOLATILITY_RELATIVE_BASELINE;
                    case VOLUME_SURGE -> StockMainAction.model.intelligence.SignalExplanationKey.VOLUME_RELATIVE_BASELINE;
                    case TRADE_FLOW_PRESSURE -> StockMainAction.model.intelligence.SignalExplanationKey.TRADE_FLOW_AGGREGATE;
                    case ORDER_BOOK_IMBALANCE -> StockMainAction.model.intelligence.SignalExplanationKey.ORDER_BOOK_VISIBLE_DEPTH;
                    case SPREAD_CONDITION -> StockMainAction.model.intelligence.SignalExplanationKey.SPREAD_IN_TICKS;
                    case LIQUIDITY_THINNESS -> StockMainAction.model.intelligence.SignalExplanationKey.LIQUIDITY_RELATIVE_BASELINE;
                    case LARGE_TRADE_ACTIVITY -> StockMainAction.model.intelligence.SignalExplanationKey.LARGE_TRADE_RELATIVE_BASELINE;
                }, new SignalEvidence(1.0, 1.0, 8));
    }
}
