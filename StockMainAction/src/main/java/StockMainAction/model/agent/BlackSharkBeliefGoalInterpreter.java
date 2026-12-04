package StockMainAction.model.agent;

import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefProposition;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure Black Shark V1 Belief-to-Goal interpreter. It cannot read account,
 * tactical, risk, order, market, or future state.
 */
public final class BlackSharkBeliefGoalInterpreter {
    private static final BeliefSubject MARKET = BeliefSubject.market();

    public BlackSharkGoalEvidenceAssessment assess(
            BeliefView view, GoalType currentGoalType, int tick) {
        Objects.requireNonNull(view, "view");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");
        if (!view.ownerActorId().equals(BlackSharkGoalThesis.ACTOR_ID)) {
            throw new IllegalArgumentException("Black Shark Belief owner mismatch");
        }
        if (view.observedTick() >= 0 && view.observedTick() != tick) {
            throw new IllegalArgumentException("Black Shark Belief tick mismatch");
        }

        BeliefSnapshot trend = find(view, BlackSharkBeliefVocabulary.INSTITUTIONAL_TREND_PERSISTENCE);
        BeliefSnapshot accumulation = find(view, BlackSharkBeliefVocabulary.ACCUMULATION_ACCEPTANCE);
        BeliefSnapshot distribution = find(view, BlackSharkBeliefVocabulary.DISTRIBUTION_RISK);
        BeliefSnapshot liquidity = find(view, BlackSharkBeliefVocabulary.LIQUIDITY_ACCEPTANCE);
        BeliefSnapshot impact = find(view, BlackSharkBeliefVocabulary.MARKET_IMPACT_TOLERANCE);
        BeliefSnapshot newsOutlook = find(view, BlackSharkBeliefVocabulary.NEWS_DIRECTIONAL_OUTLOOK);

        boolean buildPrimary = activeSupport(accumulation);
        boolean buildTrend = activeSupport(trend);
        boolean buildLiquidity = activeSupport(liquidity);
        boolean buildNews = activeSupport(newsOutlook);
        boolean buildCorroborating = buildTrend || buildLiquidity || buildNews;
        boolean buildQualifying = buildPrimary && buildCorroborating;

        boolean reducePrimary = activeSupport(distribution);
        boolean reduceAdverseTrend = activeOppose(trend);
        boolean reduceLiquidity = activeOppose(liquidity);
        boolean reduceNews = activeOppose(newsOutlook);
        boolean reduceCorroborating = reduceAdverseTrend || reduceLiquidity || reduceNews;
        boolean reduceQualifying = reducePrimary && reduceCorroborating;

        GoalConflictState conflict = buildPrimary && reducePrimary
                ? GoalConflictState.CONTRADICTORY : GoalConflictState.NONE;
        if (!buildPrimary && !reducePrimary && uncertain(accumulation, distribution)) {
            conflict = GoalConflictState.UNCERTAIN;
        }

        GoalType candidate = selectCandidate(
                currentGoalType, buildQualifying, reduceQualifying,
                buildPrimary, reducePrimary);
        boolean selectedBuild = candidate == GoalType.BUILD_POSITION;
        boolean selectedReduce = candidate == GoalType.REDUCE_POSITION;
        BeliefSnapshot primary = selectedBuild ? accumulation
                : selectedReduce ? distribution : null;
        BeliefSnapshot corroborating = selectedBuild
                ? (buildTrend ? trend : buildLiquidity ? liquidity : buildNews ? newsOutlook : null)
                : selectedReduce
                ? (reduceAdverseTrend ? trend
                        : reduceLiquidity ? liquidity : reduceNews ? newsOutlook : null)
                : null;
        BeliefSnapshot inversePrimary = selectedBuild ? distribution
                : selectedReduce ? accumulation : null;

        boolean primarySupport = selectedBuild ? buildPrimary : selectedReduce && reducePrimary;
        boolean corroboratingSupport = selectedBuild
                ? buildCorroborating : selectedReduce && reduceCorroborating;
        boolean primaryContradiction = currentGoalType == GoalType.BUILD_POSITION
                ? activeSupport(distribution)
                : currentGoalType == GoalType.REDUCE_POSITION && activeSupport(accumulation);
        boolean supportPresent = buildPrimary || reducePrimary
                || buildCorroborating || reduceCorroborating;
        boolean contradictionPresent = activeSupport(distribution) || activeSupport(accumulation)
                || activeOppose(trend) || activeOppose(liquidity) || active(newsOutlook);
        boolean uncertainty = uncertain(
                trend, accumulation, distribution, liquidity, impact, newsOutlook);
        boolean sparse = noActive(trend, accumulation, distribution, liquidity, impact, newsOutlook);
        boolean staleOnly = staleOnly(
                trend, accumulation, distribution, liquidity, impact, newsOutlook);
        boolean retiredOnly = retiredOnly(
                trend, accumulation, distribution, liquidity, impact, newsOutlook);
        boolean createEligible = candidate != null && conflict == GoalConflictState.NONE
                && (selectedBuild ? buildQualifying : selectedReduce && reduceQualifying)
                && !staleOnly && !retiredOnly;
        boolean invalidateEligible = currentGoalType != null && primaryContradiction
                && !staleOnly && !retiredOnly;

        List<String> primaryContributors = contributor(primary, primarySupport || primaryContradiction);
        List<String> corroboratingContributors = selectedBuild
                ? contributors(
                        buildTrend ? trend : null,
                        buildLiquidity ? liquidity : null,
                        buildNews ? newsOutlook : null)
                : selectedReduce
                ? contributors(
                        reduceAdverseTrend ? trend : null,
                        reduceLiquidity ? liquidity : null,
                        reduceNews ? newsOutlook : null)
                : List.of();
        List<String> contextContributors = contributor(impact, active(impact));
        List<String> contradictingContributors = currentGoalType == GoalType.BUILD_POSITION
                ? contributors(activeSupport(distribution) ? distribution : null, activeOppose(newsOutlook)
                        ? newsOutlook : null)
                : currentGoalType == GoalType.REDUCE_POSITION
                ? contributors(activeSupport(accumulation) ? accumulation : null, activeSupport(newsOutlook)
                        ? newsOutlook : null) : List.of();
        List<String> excluded = excluded(
                trend, accumulation, distribution, liquidity, impact, newsOutlook);
        BlackSharkNoGoalReason noGoalReason = reasonFor(
                candidate, primarySupport, corroboratingSupport, conflict, staleOnly, retiredOnly);
        String reasonCode = noGoalReason.name();
        return new BlackSharkGoalEvidenceAssessment(
                tick, candidate, currentGoalType,
                primarySupport ? BlackSharkGoalEvidenceRole.PRIMARY
                        : corroboratingSupport ? BlackSharkGoalEvidenceRole.CORROBORATING
                        : BlackSharkGoalEvidenceRole.NONE,
                primaryContributors, corroboratingContributors, contextContributors,
                contradictingContributors, excluded, primarySupport, corroboratingSupport,
                active(impact), primaryContradiction, supportPresent, contradictionPresent,
                uncertainty, conflict, sparse, staleOnly, retiredOnly,
                !activeSupport(liquidity) && !activeOppose(liquidity),
                !activeSupport(impact) && !activeOppose(impact), buildQualifying, reduceQualifying,
                createEligible, invalidateEligible, noGoalReason, reasonCode,
                availability(primary), availability(corroborating), availability(inversePrimary),
                availability(liquidity), availability(impact));
    }

    /** Convenience overload for a no-current-Goal evaluation. */
    public BlackSharkGoalEvidenceAssessment assess(BeliefView view, int tick) {
        return assess(view, null, tick);
    }

    private static GoalType selectCandidate(
            GoalType current, boolean buildQualifying, boolean reduceQualifying,
            boolean buildPrimary, boolean reducePrimary) {
        if (buildQualifying && reduceQualifying) return null;
        if (current == GoalType.BUILD_POSITION) {
            if (buildQualifying || buildPrimary) return GoalType.BUILD_POSITION;
            if (reduceQualifying || reducePrimary) return GoalType.REDUCE_POSITION;
        } else if (current == GoalType.REDUCE_POSITION) {
            if (reduceQualifying || reducePrimary) return GoalType.REDUCE_POSITION;
            if (buildQualifying || buildPrimary) return GoalType.BUILD_POSITION;
        } else {
            if (buildQualifying) return GoalType.BUILD_POSITION;
            if (reduceQualifying) return GoalType.REDUCE_POSITION;
            if (buildPrimary && !reducePrimary) return GoalType.BUILD_POSITION;
            if (reducePrimary && !buildPrimary) return GoalType.REDUCE_POSITION;
        }
        return current;
    }

    private static BlackSharkNoGoalReason reasonFor(
            GoalType candidate, boolean primary, boolean corroborating,
            GoalConflictState conflict, boolean staleOnly, boolean retiredOnly) {
        if (retiredOnly) return BlackSharkNoGoalReason.RETIRED_ONLY;
        if (staleOnly) return BlackSharkNoGoalReason.STALE_ONLY;
        if (conflict != GoalConflictState.NONE) return BlackSharkNoGoalReason.CONFLICT;
        if (candidate == null || !primary) return BlackSharkNoGoalReason.PRIMARY_NOT_ACTIVE;
        if (!corroborating) return BlackSharkNoGoalReason.CORROBORATION_NOT_MET;
        return BlackSharkNoGoalReason.INSUFFICIENT_EVIDENCE;
    }

    private static BeliefSnapshot find(BeliefView view, BeliefProposition proposition) {
        return view.find(new BeliefKey(MARKET, proposition)).orElse(null);
    }

    private static boolean active(BeliefSnapshot snapshot) {
        return snapshot != null && snapshot.lifecycle() == BeliefLifecycle.ACTIVE;
    }

    private static boolean activeSupport(BeliefSnapshot snapshot) {
        return active(snapshot) && snapshot.stance() == BeliefStance.SUPPORT;
    }

    private static boolean activeOppose(BeliefSnapshot snapshot) {
        return active(snapshot) && snapshot.stance() == BeliefStance.OPPOSE;
    }

    private static boolean uncertain(BeliefSnapshot... values) {
        for (BeliefSnapshot value : values) {
            if (value != null && (value.stance() == BeliefStance.UNKNOWN
                    || value.lifecycle() == BeliefLifecycle.UNKNOWN
                    || value.lifecycle() == BeliefLifecycle.STALE)) return true;
        }
        return false;
    }

    private static boolean noActive(BeliefSnapshot... values) {
        for (BeliefSnapshot value : values) if (active(value)) return false;
        return true;
    }

    private static boolean staleOnly(BeliefSnapshot... values) {
        boolean present = false;
        for (BeliefSnapshot value : values) {
            if (value == null || value.lifecycle() == BeliefLifecycle.RETIRED) continue;
            present = true;
            if (active(value) || value.lifecycle() == BeliefLifecycle.UNKNOWN) return false;
        }
        return present;
    }

    private static boolean retiredOnly(BeliefSnapshot... values) {
        boolean present = false;
        for (BeliefSnapshot value : values) {
            if (value == null) continue;
            present = true;
            if (value.lifecycle() != BeliefLifecycle.RETIRED) return false;
        }
        return present;
    }

    private static GoalEvidenceAvailability availability(BeliefSnapshot value) {
        if (value == null) return GoalEvidenceAvailability.ABSENT;
        if (value.lifecycle() == BeliefLifecycle.RETIRED) return GoalEvidenceAvailability.RETIRED;
        if (value.lifecycle() == BeliefLifecycle.STALE) return GoalEvidenceAvailability.STALE;
        if (value.lifecycle() == BeliefLifecycle.UNKNOWN) {
            return GoalEvidenceAvailability.UNKNOWN_LIFECYCLE;
        }
        return switch (value.stance()) {
            case SUPPORT -> GoalEvidenceAvailability.ACTIVE_SUPPORT;
            case OPPOSE -> GoalEvidenceAvailability.ACTIVE_OPPOSE;
            case UNKNOWN -> GoalEvidenceAvailability.ACTIVE_UNKNOWN;
        };
    }

    private static List<String> contributor(BeliefSnapshot value, boolean include) {
        if (!include || value == null || !active(value)) return List.of();
        return List.of(value.key().proposition().qualifiedId());
    }

    private static List<String> contributors(BeliefSnapshot... values) {
        List<String> result = new ArrayList<>();
        for (BeliefSnapshot value : values) {
            if (value != null && active(value)) {
                result.add(value.key().proposition().qualifiedId());
            }
        }
        return result.stream().distinct().toList();
    }

    private static List<String> excluded(BeliefSnapshot... values) {
        List<String> result = new ArrayList<>();
        for (BeliefSnapshot value : values) {
            if (value == null) continue;
            String suffix = value.lifecycle() == BeliefLifecycle.RETIRED ? "RETIRED"
                    : value.lifecycle() == BeliefLifecycle.STALE ? "STALE"
                    : value.stance() == BeliefStance.UNKNOWN
                    || value.lifecycle() == BeliefLifecycle.UNKNOWN ? "UNKNOWN" : null;
            if (suffix != null) result.add(value.key().proposition().qualifiedId() + ":" + suffix);
        }
        return result.stream().distinct().limit(8).toList();
    }
}
