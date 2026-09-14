package StockMainAction.model.game;

import StockMainAction.model.StockMarketModel.TraderSnapshot;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Produces a capital-neutral human-vs-machine ranking and tracks each participant's drawdown. */
public final class CompetitionTracker {
    private final Map<String, Double> peaks = new HashMap<>();
    private final Map<String, Double> maxDrawdowns = new HashMap<>();

    public synchronized List<CompetitionStanding> update(List<TraderSnapshot> snapshots) {
        List<Unranked> values = new ArrayList<>();
        if (snapshots == null) return List.of();
        for (TraderSnapshot snapshot : snapshots) {
            String key = hasText(snapshot.agentId) ? snapshot.agentId : snapshot.traderType;
            String displayId = hasText(snapshot.publicDisplayName)
                    ? snapshot.publicDisplayName : snapshot.traderType;
            if (key == null) key = "";
            double assets = Math.max(0.0, snapshot.totalAssets);
            double peak = Math.max(assets, peaks.getOrDefault(key, assets));
            peaks.put(key, peak);
            double drawdown = peak <= 0.0 ? 0.0 : Math.max(0.0, (peak - assets) / peak * 100.0);
            double maxDrawdown = Math.max(drawdown, maxDrawdowns.getOrDefault(key, 0.0));
            maxDrawdowns.put(key, maxDrawdown);
            double score = snapshot.profitPct - maxDrawdown * 0.60;
            boolean human = "個人".equals(snapshot.role)
                    || "PERSONAL".equalsIgnoreCase(snapshot.traderType);
            String intelligence = human ? "玩家" : (snapshot.extra == null || snapshot.extra.isBlank()
                    ? "本機策略" : snapshot.extra);
            values.add(new Unranked(key, displayId, snapshot.role, intelligence, assets,
                    snapshot.profitPct, maxDrawdown, score, human));
        }
        values.sort((a, b) -> Double.compare(b.score, a.score));
        List<CompetitionStanding> standings = new ArrayList<>(values.size());
        for (int i = 0; i < values.size(); i++) {
            Unranked v = values.get(i);
            standings.add(new CompetitionStanding(i + 1, v.displayId, v.role, v.intelligence,
                    v.assets, v.returnPct, v.maxDrawdown, v.score, v.human));
        }
        return List.copyOf(standings);
    }

    public synchronized void reset() {
        peaks.clear();
        maxDrawdowns.clear();
    }

    private record Unranked(String key, String displayId, String role, String intelligence, double assets,
            double returnPct, double maxDrawdown, double score, boolean human) { }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
