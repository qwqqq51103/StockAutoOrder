package StockMainAction.view.formal;

import StockMainAction.model.intelligence.MarketSignal;
import StockMainAction.model.intelligence.MarketSignalBias;
import StockMainAction.model.intelligence.MarketSignalCondition;
import StockMainAction.model.intelligence.MarketSignalType;
import StockMainAction.model.intelligence.PublicMarketIntelligenceView;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalFreshness;
import StockMainAction.model.intelligence.SignalStrength;
import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityEvidenceRef;
import StockMainAction.model.intelligence.activity.ParticipantActivitySignal;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.activity.ParticipantActivityView;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Pure player-facing projection of the public L1/L2 intelligence views.
 *
 * <p>This class owns wording, ordering, filtering, and progressive disclosure
 * only.  It does not infer new market facts, alter retained state, or make a
 * trading recommendation.</p>
 */
public final class MarketIntelligencePresentationModel {
    public static final int PRIMARY_ACTIVITY_LIMIT = 3;
    public static final int RECENT_CHANGE_LIMIT = 8;

    public enum DisplayMode {
        FULL,
        COMPACT,
        MINIMUM;

        int primaryActivityLimit() {
            return this == MINIMUM ? 2 : PRIMARY_ACTIVITY_LIMIT;
        }

        int recentChangeLimit() {
            return switch (this) {
                case FULL -> 8;
                case COMPACT -> 6;
                case MINIMUM -> 4;
            };
        }
    }

    public enum Semantic {
        UP,
        DOWN,
        WARNING,
        INFO,
        NEUTRAL
    }

    public record StateRow(
            String label,
            String value,
            String detail,
            Semantic semantic,
            boolean available) {
        public StateRow {
            label = requireText(label, "label");
            value = requireText(value, "value");
            detail = detail == null ? "" : detail.strip();
            semantic = Objects.requireNonNull(semantic, "semantic");
        }
    }

    public record EvidenceItem(String label, String detail) {
        public EvidenceItem {
            label = requireText(label, "label");
            detail = detail == null ? "" : detail.strip();
        }
    }

    public record ActivityCard(
            String title,
            String direction,
            String summary,
            String freshness,
            String evidenceQuality,
            String attribution,
            List<EvidenceItem> evidence,
            boolean uncertain,
            String strength,
            int strengthLevel) {
        public ActivityCard(
                String title,
                String direction,
                String summary,
                String freshness,
                String evidenceQuality,
                String attribution,
                List<EvidenceItem> evidence,
                boolean uncertain) {
            this(title, direction, summary, freshness, evidenceQuality, attribution, evidence,
                    uncertain, "低", 1);
        }

        public ActivityCard {
            title = requireText(title, "title");
            direction = requireText(direction, "direction");
            summary = requireText(summary, "summary");
            freshness = requireText(freshness, "freshness");
            evidenceQuality = requireText(evidenceQuality, "evidenceQuality");
            attribution = requireText(attribution, "attribution");
            evidence = evidence == null ? List.of() : List.copyOf(evidence);
            strength = requireText(strength, "strength");
            if (strengthLevel < 1 || strengthLevel > 3) {
                throw new IllegalArgumentException("strengthLevel must be between 1 and 3");
            }
        }
    }

    /** Presentation-only summary composed from the existing L1 signals. */
    public record MarketOverview(
            String headline,
            String detail,
            Semantic semantic,
            boolean conflict,
            boolean warmingUp) {
        public MarketOverview {
            headline = requireText(headline, "headline");
            detail = requireText(detail, "detail");
            semantic = Objects.requireNonNull(semantic, "semantic");
        }
    }

    /** Compact player-facing tile; it does not represent a new domain signal. */
    public record StatusTile(
            String icon,
            String label,
            String value,
            String detail,
            Semantic semantic,
            boolean available,
            boolean primary) {
        public StatusTile {
            icon = requireText(icon, "icon");
            label = requireText(label, "label");
            value = requireText(value, "value");
            detail = requireText(detail, "detail");
            semantic = Objects.requireNonNull(semantic, "semantic");
        }
    }

    public record ChangeRow(String text, long tick) {
        public ChangeRow {
            text = requireText(text, "text");
            if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        }
    }

    private record ActivityOrderKey(
            int freshness,
            int strength,
            int quality,
            int uncertainty,
            long lastObservedTick,
            int typeOrdinal) implements Comparable<ActivityOrderKey> {
        @Override
        public int compareTo(ActivityOrderKey other) {
            int result = Integer.compare(freshness, other.freshness);
            if (result != 0) return result;
            result = Integer.compare(strength, other.strength);
            if (result != 0) return result;
            result = Integer.compare(quality, other.quality);
            if (result != 0) return result;
            result = Integer.compare(uncertainty, other.uncertainty);
            if (result != 0) return result;
            result = Long.compare(other.lastObservedTick, lastObservedTick);
            if (result != 0) return result;
            return Integer.compare(typeOrdinal, other.typeOrdinal);
        }
    }

    private final long sourceTick;
    private final String symbol;
    private final DisplayMode displayMode;
    private final MarketOverview overview;
    private final List<StateRow> marketState;
    private final List<StatusTile> statusTiles;
    private final List<ActivityCard> primaryActivities;
    private final int hiddenActivityCount;
    private final List<ChangeRow> recentChanges;
    private final String activityEmptyMessage;
    private final boolean warmingUp;

    private MarketIntelligencePresentationModel(
            long sourceTick,
            String symbol,
            DisplayMode displayMode,
            MarketOverview overview,
            List<StateRow> marketState,
            List<StatusTile> statusTiles,
            List<ActivityCard> primaryActivities,
            int hiddenActivityCount,
            List<ChangeRow> recentChanges,
            String activityEmptyMessage,
            boolean warmingUp) {
        this.sourceTick = sourceTick;
        this.symbol = symbol;
        this.displayMode = Objects.requireNonNull(displayMode, "displayMode");
        this.overview = Objects.requireNonNull(overview, "overview");
        this.marketState = List.copyOf(marketState);
        this.statusTiles = List.copyOf(statusTiles);
        this.primaryActivities = List.copyOf(primaryActivities);
        this.hiddenActivityCount = hiddenActivityCount;
        this.recentChanges = List.copyOf(recentChanges);
        this.activityEmptyMessage = activityEmptyMessage;
        this.warmingUp = warmingUp;
    }

    public static MarketIntelligencePresentationModel from(
            PublicMarketIntelligenceView market,
            ParticipantActivityView activities) {
        return from(market, activities, DisplayMode.FULL);
    }

    public static MarketIntelligencePresentationModel from(
            PublicMarketIntelligenceView market,
            ParticipantActivityView activities,
            DisplayMode displayMode) {
        Objects.requireNonNull(market, "market");
        Objects.requireNonNull(activities, "activities");
        DisplayMode safeDisplayMode = displayMode == null ? DisplayMode.FULL : displayMode;
        if (market.sourceTick() != activities.sourceTick()) {
            throw new IllegalArgumentException("intelligence views must share sourceTick");
        }

        Map<MarketSignalType, MarketSignal> currentSignals = new EnumMap<>(MarketSignalType.class);
        for (MarketSignal signal : market.currentSignals()) {
            if (signal.freshness() != SignalFreshness.EXPIRED) {
                currentSignals.putIfAbsent(signal.type(), signal);
            }
        }
        List<StateRow> state = new ArrayList<>();
        for (MarketSignalType type : MarketSignalType.values()) {
            MarketSignal signal = currentSignals.get(type);
            state.add(stateRow(type, signal));
        }

        List<ParticipantActivitySignal> currentActivities = activities.currentActivities().stream()
                .filter(signal -> signal.freshness() != SignalFreshness.EXPIRED)
                .sorted(Comparator.comparing(MarketIntelligencePresentationModel::activityOrderKey))
                .toList();
        List<ActivityCard> cards = currentActivities.stream()
                .limit(safeDisplayMode.primaryActivityLimit())
                .map(MarketIntelligencePresentationModel::activityCard)
                .toList();

        List<ChangeRow> changes = recentChanges(
                market.recentTransitions(), activities.recentTransitions(),
                safeDisplayMode.recentChangeLimit());
        boolean warmingUp = currentSignals.isEmpty()
                && (!market.insufficientDataSignals().isEmpty() || market.historySize() == 0);
        String emptyMessage = activityEmptyMessage(activities, currentActivities.isEmpty());
        MarketOverview overview = marketOverview(state, warmingUp);
        return new MarketIntelligencePresentationModel(
                market.sourceTick(), market.symbol(), safeDisplayMode, overview, state,
                statusTiles(state), cards,
                Math.max(0, currentActivities.size() - safeDisplayMode.primaryActivityLimit()),
                changes, emptyMessage, warmingUp);
    }

    public long sourceTick() {
        return sourceTick;
    }

    public String symbol() {
        return symbol;
    }

    public DisplayMode displayMode() {
        return displayMode;
    }

    public MarketOverview overview() {
        return overview;
    }

    public List<StateRow> marketState() {
        return marketState;
    }

    public List<StatusTile> statusTiles() {
        return statusTiles;
    }

    public List<ActivityCard> primaryActivities() {
        return primaryActivities;
    }

    public int hiddenActivityCount() {
        return hiddenActivityCount;
    }

    public List<ChangeRow> recentChanges() {
        return recentChanges;
    }

    public String activityEmptyMessage() {
        return activityEmptyMessage;
    }

    public boolean warmingUp() {
        return warmingUp;
    }

    /** Stable text surface used by leak and accessibility tests. */
    public String renderedText() {
        StringBuilder result = new StringBuilder(symbol);
        result.append('|').append(overview.headline()).append('|').append(overview.detail());
        for (StatusTile tile : statusTiles) {
            result.append('|').append(tile.label()).append('|').append(tile.value())
                    .append('|').append(tile.detail());
        }
        for (StateRow row : marketState) {
            result.append('|').append(row.label()).append('|').append(row.value())
                    .append('|').append(row.detail());
        }
        for (ActivityCard card : primaryActivities) {
            result.append('|').append(card.title()).append('|').append(card.direction())
                    .append('|').append(card.summary()).append('|').append(card.attribution())
                    .append('|').append(card.strength());
            for (EvidenceItem item : card.evidence()) {
                result.append('|').append(item.label()).append('|').append(item.detail());
            }
        }
        for (ChangeRow change : recentChanges) result.append('|').append(change.text());
        return result.append('|').append(activityEmptyMessage).toString();
    }

    private static StateRow stateRow(MarketSignalType type, MarketSignal signal) {
        String label = stateLabel(type);
        if (signal == null) {
            return new StateRow(label, "資料累積中", "公開資料尚未達到可解讀門檻", Semantic.INFO, false);
        }
        return new StateRow(label, stateValue(type, signal),
                stateDetail(type, signal),
                stateSemantic(type, signal), true);
    }

    private static String stateDetail(MarketSignalType type, MarketSignal signal) {
        return switch (type) {
            case PRICE_TREND -> "價格變化的公開線索";
            case VOLATILITY_CONDITION -> "近期價格波動相對基準";
            case VOLUME_SURGE -> "成交量相對近期基準";
            case TRADE_FLOW_PRESSURE -> "公開成交方向的彙整線索";
            case ORDER_BOOK_IMBALANCE -> "可見五檔的相對結構";
            case SPREAD_CONDITION -> "買一與賣一的距離";
            case LIQUIDITY_THINNESS -> "可見市場深度的狀態";
            case LARGE_TRADE_ACTIVITY -> "公開成交中的大額變化";
        };
    }

    private static String stateLabel(MarketSignalType type) {
        return switch (type) {
            case PRICE_TREND -> "近期趨勢";
            case VOLATILITY_CONDITION -> "波動狀態";
            case VOLUME_SURGE -> "成交量變化";
            case TRADE_FLOW_PRESSURE -> "成交壓力";
            case ORDER_BOOK_IMBALANCE -> "五檔結構";
            case SPREAD_CONDITION -> "買賣價差";
            case LIQUIDITY_THINNESS -> "流動性";
            case LARGE_TRADE_ACTIVITY -> "大額成交";
        };
    }

    private static String stateValue(MarketSignalType type, MarketSignal signal) {
        return switch (type) {
            case PRICE_TREND -> directionalTrend(signal.bias(), signal.strength());
            case VOLATILITY_CONDITION -> switch (signal.condition()) {
                case ELEVATED -> "波動偏高";
                case LOW -> "波動偏低";
                case NORMAL -> "波動正常";
                default -> "資料累積中";
            };
            case VOLUME_SURGE -> switch (signal.condition()) {
                case ELEVATED -> "成交量放大";
                case LOW -> "成交量偏低";
                case NORMAL -> "成交量接近近期水準";
                default -> "資料累積中";
            };
            case TRADE_FLOW_PRESSURE -> pressureText(signal.bias());
            case ORDER_BOOK_IMBALANCE -> orderBookText(signal.bias());
            case SPREAD_CONDITION -> switch (signal.condition()) {
                case TIGHT -> "價差偏窄";
                case WIDE -> "價差偏寬";
                case NORMAL -> "價差正常";
                default -> "資料累積中";
            };
            case LIQUIDITY_THINNESS -> switch (signal.condition()) {
                case THIN -> "流動性偏薄";
                case LOW -> "流動性較充足";
                case NORMAL -> "流動性正常";
                default -> "資料累積中";
            };
            case LARGE_TRADE_ACTIVITY -> switch (signal.condition()) {
                case ELEVATED -> "大額成交增加";
                case LOW -> "大額成交較少";
                case NORMAL -> "大額成交正常";
                default -> "資料累積中";
            };
        };
    }

    private static Semantic stateSemantic(MarketSignalType type, MarketSignal signal) {
        if (type == MarketSignalType.PRICE_TREND) {
            return signal.bias() == MarketSignalBias.UP ? Semantic.UP
                    : signal.bias() == MarketSignalBias.DOWN ? Semantic.DOWN : Semantic.NEUTRAL;
        }
        if (type == MarketSignalType.VOLATILITY_CONDITION
                || type == MarketSignalType.SPREAD_CONDITION
                || type == MarketSignalType.LIQUIDITY_THINNESS) {
            return signal.condition() == MarketSignalCondition.ELEVATED
                    || signal.condition() == MarketSignalCondition.WIDE
                    || signal.condition() == MarketSignalCondition.THIN
                    ? Semantic.WARNING : Semantic.INFO;
        }
        return signal.bias() == MarketSignalBias.UNKNOWN
                || signal.bias() == MarketSignalBias.BALANCED
                || signal.bias() == MarketSignalBias.NEUTRAL
                ? Semantic.NEUTRAL : Semantic.INFO;
    }

    private static String directionalTrend(MarketSignalBias bias, SignalStrength strength) {
        String degree = switch (strength) {
            case STRONG -> "明顯";
            case MODERATE -> "偏強";
            case WEAK -> "略偏";
        };
        return switch (bias) {
            case UP -> degree + "向上";
            case DOWN -> degree + "向下";
            default -> "方向不明";
        };
    }

    private static String pressureText(MarketSignalBias bias) {
        return switch (bias) {
            case BUY_PRESSURE -> "買方偏強";
            case SELL_PRESSURE -> "賣方偏強";
            case BALANCED, NEUTRAL -> "買賣接近";
            default -> "方向不明";
        };
    }

    private static String orderBookText(MarketSignalBias bias) {
        return switch (bias) {
            case BUY_PRESSURE -> "買方略優";
            case SELL_PRESSURE -> "賣方略優";
            case BALANCED, NEUTRAL -> "買賣接近";
            default -> "方向不明";
        };
    }

    private static ActivityOrderKey activityOrderKey(ParticipantActivitySignal signal) {
        return new ActivityOrderKey(
                freshnessRank(signal.freshness()),
                strengthRank(signal.strength()),
                qualityRank(signal.evidenceQuality()),
                uncertain(signal) ? 1 : 0,
                signal.lastObservedTick(),
                signal.activityType().ordinal());
    }

    private static ActivityCard activityCard(ParticipantActivitySignal signal) {
        boolean uncertain = uncertain(signal);
        String direction = uncertain ? "方向不明" : directionText(signal.bias());
        String summary = uncertain
                ? "訊號互相矛盾或證據仍有限，先保留判斷。"
                : activitySummary(signal);
        return new ActivityCard(
                activityTitle(signal.activityType(), signal.bias(), uncertain),
                direction,
                summary,
                freshnessText(signal),
                evidenceQualityText(signal.evidenceQuality()),
                "參與者未識別",
                evidenceItems(signal.evidenceRefs()),
                uncertain,
                strengthText(signal.strength()),
                strengthLevel(signal.strength()));
    }

    private static boolean uncertain(ParticipantActivitySignal signal) {
        return signal.bias() == ParticipantActivityBias.MIXED
                || signal.bias() == ParticipantActivityBias.UNKNOWN
                || signal.evidenceQuality() == SignalEvidenceQuality.LOW;
    }

    private static String activityTitle(
            ParticipantActivityType type, ParticipantActivityBias bias, boolean uncertain) {
        return switch (type) {
            case LARGE_CAPITAL_ACTIVITY -> "大型資金活動";
            case MOMENTUM_CHASING_ACTIVITY -> "追價活動";
            case ABSORPTION_ACTIVITY -> uncertain ? "買賣壓力受到吸收"
                    : switch (bias) {
                        case SELL_SIDE -> "持續承接跡象";
                        case BUY_SIDE -> "買方壓力受到吸收";
                        default -> "買賣壓力受到吸收";
                    };
            case CONCENTRATED_SELLING_ACTIVITY -> "集中賣壓";
            case LIQUIDITY_PROVISION_ACTIVITY -> "流動性供給增加";
            case LIQUIDITY_WITHDRAWAL_ACTIVITY -> "流動性下降";
        };
    }

    private static String directionText(ParticipantActivityBias bias) {
        return switch (bias) {
            case BUY_SIDE -> "偏買方";
            case SELL_SIDE -> "偏賣方";
            case TWO_SIDED -> "雙向活動";
            case NEUTRAL -> "方向中性";
            default -> "方向不明";
        };
    }

    private static String activitySummary(ParticipantActivitySignal signal) {
        return switch (signal.activityType()) {
            case LARGE_CAPITAL_ACTIVITY -> "大額成交與公開成交壓力同時出現。";
            case MOMENTUM_CHASING_ACTIVITY -> "價格方向、成交量與成交壓力呈現同向變化。";
            case ABSORPTION_ACTIVITY -> switch (signal.bias()) {
                case SELL_SIDE -> "賣方成交壓力存在，但價格未同步明顯走弱。";
                case BUY_SIDE -> "買方成交壓力受到吸收，價格未同步明顯走強。";
                default -> "買賣成交壓力存在，但價格變化仍不明確。";
            };
            case CONCENTRATED_SELLING_ACTIVITY -> "成交量與公開賣方壓力集中出現。";
            case LIQUIDITY_PROVISION_ACTIVITY -> "價差偏窄且可見五檔結構相對平衡。";
            case LIQUIDITY_WITHDRAWAL_ACTIVITY -> "可見深度偏薄，且買賣價差擴大。";
        };
    }

    private static String freshnessText(ParticipantActivitySignal signal) {
        return switch (signal.freshness()) {
            case CURRENT -> signal.firstObservedTick() == signal.lastObservedTick()
                    ? "剛出現" : "持續中";
            case AGING -> "較早訊號";
            case EXPIRED -> "已過期";
        };
    }

    private static List<EvidenceItem> evidenceItems(List<ParticipantActivityEvidenceRef> refs) {
        List<EvidenceItem> result = new ArrayList<>();
        for (ParticipantActivityEvidenceRef ref : refs) {
            result.add(new EvidenceItem(signalLabel(ref.signalType()), signalDetail(ref)));
        }
        return List.copyOf(result);
    }

    private static String signalLabel(MarketSignalType type) {
        return switch (type) {
            case PRICE_TREND -> "價格方向";
            case VOLATILITY_CONDITION -> "波動狀態";
            case VOLUME_SURGE -> "成交量變化";
            case TRADE_FLOW_PRESSURE -> "成交壓力";
            case ORDER_BOOK_IMBALANCE -> "五檔結構";
            case SPREAD_CONDITION -> "買賣價差";
            case LIQUIDITY_THINNESS -> "可見深度";
            case LARGE_TRADE_ACTIVITY -> "大額成交";
        };
    }

    private static String signalDetail(ParticipantActivityEvidenceRef ref) {
        String bias = switch (ref.signalBias()) {
            case BUY_PRESSURE -> "買方壓力";
            case SELL_PRESSURE -> "賣方壓力";
            case UP -> "向上變化";
            case DOWN -> "向下變化";
            case BALANCED, NEUTRAL -> "接近平衡";
            default -> "方向不明";
        };
        return bias + "｜強度：" + strengthText(ref.strength())
                + "｜證據：" + qualityText(ref.quality());
    }

    private static List<ChangeRow> recentChanges(
            List<MarketSignal> marketTransitions,
            List<ParticipantActivitySignal> activityTransitions,
            int limit) {
        List<ChangeRow> result = new ArrayList<>();
        for (MarketSignal signal : marketTransitions) {
            result.add(new ChangeRow(signalLabel(signal.type()) + "出現更新："
                    + stateValue(signal.type(), signal), signal.lastChangedTick()));
        }
        for (ParticipantActivitySignal signal : activityTransitions) {
            result.add(new ChangeRow(activityTitle(signal.activityType(), signal.bias(), uncertain(signal))
                    + "出現更新（" + freshnessText(signal) + "）", signal.lastObservedTick()));
        }
        result.sort(Comparator.comparingLong(ChangeRow::tick).reversed()
                .thenComparing(ChangeRow::text));
        return result.stream().limit(Math.max(0, limit)).toList();
    }

    private static String activityEmptyMessage(
            ParticipantActivityView activities, boolean noCurrentActivities) {
        if (!noCurrentActivities) return "";
        if (!activities.insufficientEvidence().isEmpty()) {
            return "正在觀察市場…需要更多成交資料才能形成市場判斷。";
        }
        return "目前沒有可辨識的公開活動訊號";
    }

    private static List<StatusTile> statusTiles(List<StateRow> rows) {
        List<StatusTile> result = new ArrayList<>(rows.size());
        for (StateRow row : rows) {
            result.add(new StatusTile(
                    signalIcon(row.label()),
                    row.label(),
                    row.available() ? row.value() : "待觀察",
                    row.available() ? row.detail() : "等待更多公開資料",
                    row.semantic(),
                    row.available(),
                    isPrimary(row.label())));
        }
        return List.copyOf(result);
    }

    private static MarketOverview marketOverview(List<StateRow> rows, boolean warmingUp) {
        if (warmingUp) {
            return new MarketOverview(
                    "正在觀察市場…",
                    "需要更多成交資料才能形成市場判斷。",
                    Semantic.INFO, false, true);
        }
        StateRow trend = row(rows, "近期趨勢");
        StateRow pressure = row(rows, "成交壓力");
        boolean trendUp = trend != null && trend.available() && trend.value().contains("向上");
        boolean trendDown = trend != null && trend.available() && trend.value().contains("向下");
        boolean buyPressure = pressure != null && pressure.available() && pressure.value().contains("買方");
        boolean sellPressure = pressure != null && pressure.available() && pressure.value().contains("賣方");
        if ((trendUp && sellPressure) || (trendDown && buyPressure)) {
            return new MarketOverview(
                    "市場方向分歧",
                    "成交與價格線索目前沒有形成一致方向。",
                    Semantic.WARNING, true, false);
        }
        if (trendUp && buyPressure) {
            return new MarketOverview("買方略占優", "價格與成交壓力暫時同向。", Semantic.UP, false, false);
        }
        if (trendDown && sellPressure) {
            return new MarketOverview("賣方略占優", "價格與成交壓力暫時同向。", Semantic.DOWN, false, false);
        }
        if (buyPressure) {
            return new MarketOverview("買方壓力浮現", "成交線索偏向買方，但價格方向仍需觀察。", Semantic.INFO, false, false);
        }
        if (sellPressure) {
            return new MarketOverview("賣方壓力浮現", "成交線索偏向賣方，但價格方向仍需觀察。", Semantic.INFO, false, false);
        }
        return new MarketOverview("市場正在整理", "目前公開線索尚未形成明確方向。", Semantic.NEUTRAL, false, false);
    }

    private static StateRow row(List<StateRow> rows, String label) {
        return rows.stream().filter(value -> value.label().equals(label)).findFirst().orElse(null);
    }

    private static boolean isPrimary(String label) {
        return switch (label) {
            case "近期趨勢", "成交壓力", "成交量變化", "流動性" -> true;
            default -> false;
        };
    }

    private static String signalIcon(String label) {
        return switch (label) {
            case "近期趨勢" -> "↗";
            case "成交壓力" -> "↑";
            case "成交量變化" -> "▲";
            case "流動性" -> "⚠";
            case "波動狀態" -> "≈";
            case "五檔結構" -> "⇄";
            case "買賣價差" -> "↔";
            case "大額成交" -> "●";
            default -> "•";
        };
    }

    private static int freshnessRank(SignalFreshness freshness) {
        return switch (freshness) {
            case CURRENT -> 0;
            case AGING -> 1;
            case EXPIRED -> 2;
        };
    }

    private static int strengthRank(SignalStrength strength) {
        return switch (strength) {
            case STRONG -> 0;
            case MODERATE -> 1;
            case WEAK -> 2;
        };
    }

    private static int qualityRank(SignalEvidenceQuality quality) {
        return switch (quality) {
            case HIGH -> 0;
            case MEDIUM -> 1;
            case LOW -> 2;
        };
    }

    private static String strengthText(SignalStrength strength) {
        return switch (strength) {
            case STRONG -> "高";
            case MODERATE -> "中";
            case WEAK -> "低";
        };
    }

    private static int strengthLevel(SignalStrength strength) {
        return switch (strength) {
            case STRONG -> 3;
            case MODERATE -> 2;
            case WEAK -> 1;
        };
    }

    private static String evidenceQualityText(SignalEvidenceQuality quality) {
        return switch (quality) {
            case HIGH -> "證據充分";
            case MEDIUM -> "證據一般";
            case LOW -> "證據有限";
        };
    }

    private static String qualityText(SignalEvidenceQuality quality) {
        return switch (quality) {
            case HIGH -> "高";
            case MEDIUM -> "中";
            case LOW -> "低";
        };
    }

    private static String requireText(String value, String field) {
        String normalized = Objects.requireNonNull(value, field).strip();
        if (normalized.isEmpty()) throw new IllegalArgumentException(field + " must not be blank");
        return normalized;
    }
}
