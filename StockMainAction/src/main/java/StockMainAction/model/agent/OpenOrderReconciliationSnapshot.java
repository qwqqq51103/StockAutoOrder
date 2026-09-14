package StockMainAction.model.agent;

import java.util.List;

/**
 * Bounded open-order/lifetime reconciliation evidence. This is diagnostics
 * only and is never a Career/UI domain projection.
 */
public record OpenOrderReconciliationSnapshot(
        long obstructionTicks,
        long obstructionEpisodeCount,
        int maxObstructionDuration,
        long noGoalTicksOverlappingObstruction,
        long noGoalEpisodesOverlappingObstruction,
        List<Integer> obstructionDurations,
        List<OpenOrderObstructionEpisode> obstructionEpisodes,
        OpenOrderObstructionEpisode longestObstructionEpisode,
        List<NoGoalObstructionOverlap> noGoalOverlaps,
        long terminalRowsObserved,
        long zeroRemainingRowsObserved,
        long terminalRowsCountedAsObstruction,
        long zeroRemainingRowsCountedAsObstruction,
        long foreignRowsIgnored,
        long summaryFallbackObstructionTicks,
        long summaryFallbackEpisodeCount) {

    private static final int MAX_SAMPLES = 256;

    public OpenOrderReconciliationSnapshot {
        if (obstructionTicks < 0 || obstructionEpisodeCount < 0
                || maxObstructionDuration < 0 || noGoalTicksOverlappingObstruction < 0
                || noGoalEpisodesOverlappingObstruction < 0 || terminalRowsObserved < 0
                || zeroRemainingRowsObserved < 0 || terminalRowsCountedAsObstruction < 0
                || zeroRemainingRowsCountedAsObstruction < 0 || foreignRowsIgnored < 0
                || summaryFallbackObstructionTicks < 0 || summaryFallbackEpisodeCount < 0) {
            throw new IllegalArgumentException("open-order reconciliation counters must not be negative");
        }
        obstructionDurations = bounded(obstructionDurations);
        obstructionEpisodes = bounded(obstructionEpisodes);
        if (longestObstructionEpisode != null
                && longestObstructionEpisode.duration() > maxObstructionDuration) {
            throw new IllegalArgumentException("longest obstruction exceeds aggregate maximum");
        }
        noGoalOverlaps = bounded(noGoalOverlaps);
        if (terminalRowsCountedAsObstruction > 0 || zeroRemainingRowsCountedAsObstruction > 0) {
            throw new IllegalArgumentException("terminal/zero-remaining rows cannot obstruct");
        }
    }

    public static OpenOrderReconciliationSnapshot empty() {
        return new OpenOrderReconciliationSnapshot(0, 0, 0, 0, 0,
                List.of(), List.of(), null, List.of(), 0, 0, 0, 0, 0, 0, 0);
    }

    /** Compatibility constructor for the original reconciliation counters. */
    public OpenOrderReconciliationSnapshot(
            long obstructionTicks,
            long obstructionEpisodeCount,
            int maxObstructionDuration,
            long noGoalTicksOverlappingObstruction,
            long noGoalEpisodesOverlappingObstruction,
            List<Integer> obstructionDurations,
            List<OpenOrderObstructionEpisode> obstructionEpisodes,
            List<NoGoalObstructionOverlap> noGoalOverlaps,
            long terminalRowsObserved,
            long zeroRemainingRowsObserved,
            long terminalRowsCountedAsObstruction,
            long zeroRemainingRowsCountedAsObstruction,
            long foreignRowsIgnored) {
        this(obstructionTicks, obstructionEpisodeCount, maxObstructionDuration,
                noGoalTicksOverlappingObstruction, noGoalEpisodesOverlappingObstruction,
                obstructionDurations, obstructionEpisodes, null, noGoalOverlaps,
                terminalRowsObserved, zeroRemainingRowsObserved,
                terminalRowsCountedAsObstruction, zeroRemainingRowsCountedAsObstruction,
                foreignRowsIgnored, 0, 0);
    }

    /** Compatibility constructor for callers that already supplied a longest case. */
    public OpenOrderReconciliationSnapshot(
            long obstructionTicks,
            long obstructionEpisodeCount,
            int maxObstructionDuration,
            long noGoalTicksOverlappingObstruction,
            long noGoalEpisodesOverlappingObstruction,
            List<Integer> obstructionDurations,
            List<OpenOrderObstructionEpisode> obstructionEpisodes,
            OpenOrderObstructionEpisode longestObstructionEpisode,
            List<NoGoalObstructionOverlap> noGoalOverlaps,
            long terminalRowsObserved,
            long zeroRemainingRowsObserved,
            long terminalRowsCountedAsObstruction,
            long zeroRemainingRowsCountedAsObstruction,
            long foreignRowsIgnored) {
        this(obstructionTicks, obstructionEpisodeCount, maxObstructionDuration,
                noGoalTicksOverlappingObstruction, noGoalEpisodesOverlappingObstruction,
                obstructionDurations, obstructionEpisodes, longestObstructionEpisode,
                noGoalOverlaps,
                terminalRowsObserved, zeroRemainingRowsObserved,
                terminalRowsCountedAsObstruction, zeroRemainingRowsCountedAsObstruction,
                foreignRowsIgnored, 0, 0);
    }

    public boolean terminalFilterPassed() {
        return terminalRowsCountedAsObstruction == 0
                && zeroRemainingRowsCountedAsObstruction == 0;
    }

    public long noGoalTicks() {
        return noGoalTicksOverlappingObstruction;
    }

    private static <T> List<T> bounded(List<T> values) {
        if (values == null) return List.of();
        if (values.size() > MAX_SAMPLES) {
            return List.copyOf(values.subList(values.size() - MAX_SAMPLES, values.size()));
        }
        return List.copyOf(values);
    }
}
