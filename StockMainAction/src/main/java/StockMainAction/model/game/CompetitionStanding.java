package StockMainAction.model.game;

public record CompetitionStanding(
        int rank,
        String traderId,
        String role,
        String intelligence,
        double totalAssets,
        double returnPct,
        double maxDrawdownPct,
        double competitionScore,
        boolean human) { }
