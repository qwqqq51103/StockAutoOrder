package StockMainAction.model.game;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Immutable event settings. Bias changes decisions, never prices or account balances directly. */
public record MarketEventDefinition(String id, String title, String description, boolean enabled,
        int weight, int durationTicks, int phaseSwitchPercent,
        Map<Role, Impact> firstPhase, Map<Role, Impact> secondPhase) {
    public enum Role {
        MAIN_FORCE("主力"), NOISE("噪音交易者"), MARKET_MAKER("做市商"), RETAIL("散戶"),
        FOREIGN("外資"), INVESTMENT_TRUST("投信"), DEALER("自營商");
        private final String label;
        Role(String label) { this.label = label; }
        @Override public String toString() { return label; }
    }

    public record Impact(double coverage, double direction, double activity,
            double volumeMultiplier, double aggression, double spreadMultiplier) {
        public Impact {
            range(coverage, 0, 1, "影響比例"); range(direction, -1, 1, "方向");
            range(activity, 0, 3, "活躍倍率"); range(volumeMultiplier, 0, 3, "單量倍率");
            range(aggression, 0, 1, "主動成交傾向"); range(spreadMultiplier, 0.5, 4, "報價價差倍率");
            // UI 以百分比與小數步進編輯；統一精度避免 1.7200000000000002 類型的回讀漂移。
            coverage = rounded(coverage); direction = rounded(direction); activity = rounded(activity);
            volumeMultiplier = rounded(volumeMultiplier); aggression = rounded(aggression);
            spreadMultiplier = rounded(spreadMultiplier);
        }
        private static double rounded(double value) { return Math.rint(value * 10_000.0) / 10_000.0; }
        public static Impact neutral() { return new Impact(0, 0, 1, 1, 0, 1); }
    }

    public record Effect(String label, Impact impact) {
        public boolean active() { return !label.isEmpty(); }
        public static Effect none() { return new Effect("", Impact.neutral()); }
    }

    public MarketEventDefinition {
        Objects.requireNonNull(id); Objects.requireNonNull(title); Objects.requireNonNull(description);
        if (id.isBlank() || title.isBlank()) throw new IllegalArgumentException("事件名稱不可空白");
        range(weight, 0, 100, "抽選權重"); range(durationTicks, 10, 3600, "持續 ticks");
        range(phaseSwitchPercent, 10, 100, "轉折時間比例");
        firstPhase = complete(firstPhase); secondPhase = complete(secondPhase);
    }
    private static Map<Role, Impact> complete(Map<Role, Impact> values) {
        EnumMap<Role, Impact> copy = new EnumMap<>(Role.class);
        for (Role role : Role.values()) copy.put(role, Objects.requireNonNull(values.get(role), "缺少角色 " + role));
        return Map.copyOf(copy);
    }
    private static void range(double value, double low, double high, String field) {
        if (!Double.isFinite(value) || value < low || value > high)
            throw new IllegalArgumentException(field + "必須介於 " + low + "～" + high);
    }
}
