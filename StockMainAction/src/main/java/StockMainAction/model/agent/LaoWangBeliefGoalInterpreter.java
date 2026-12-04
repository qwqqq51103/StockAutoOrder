package StockMainAction.model.agent;

import StockMainAction.model.belief.BeliefKey;
import StockMainAction.model.belief.BeliefLifecycle;
import StockMainAction.model.belief.BeliefSnapshot;
import StockMainAction.model.belief.BeliefStance;
import StockMainAction.model.belief.BeliefSubject;
import StockMainAction.model.belief.BeliefView;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure Lao Wang V1 Belief-to-Goal interpreter.
 *
 * <p>Only the immutable BeliefView and the proposed/current Goal directions
 * enter this class.  It cannot read an engine, raw evidence, market model,
 * order book, Trader, account, another actor, or future state.</p>
 */
public final class LaoWangBeliefGoalInterpreter {
    private static final double SATURATED_PRESSURE_CONFIDENCE = 0.95;
    private static final BeliefSubject MARKET = BeliefSubject.market();

    public GoalEvidenceAssessment assess(
            BeliefView view, GoalType candidateGoalType, GoalType currentGoalType, int tick) {
        return assess(view, candidateGoalType, currentGoalType, tick,
                LaoWangPressurePolicy.ORDER_VOLUME_V1);
    }

    public GoalEvidenceAssessment assess(
            BeliefView view, GoalType candidateGoalType, GoalType currentGoalType, int tick,
            LaoWangPressurePolicy pressurePolicy) {
        Objects.requireNonNull(view, "view");
        Objects.requireNonNull(pressurePolicy, "pressurePolicy");
        if (tick < 0) throw new IllegalArgumentException("tick must not be negative");

        BeliefSnapshot genuine = find(view, LaoWangBeliefVocabulary.BREAKOUT_GENUINE);
        BeliefSnapshot exhausted = find(view, LaoWangBeliefVocabulary.BREAKOUT_EXHAUSTED);
        BeliefSnapshot buying = find(view, pressurePolicy == LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2
                ? LaoWangBeliefVocabulary.BID_DEPTH_DOMINANT_V2
                : LaoWangBeliefVocabulary.BUYING_PRESSURE_STRENGTHENING);
        BeliefSnapshot selling = find(view, pressurePolicy == LaoWangPressurePolicy.PRICE_LEVEL_DEPTH_V2
                ? LaoWangBeliefVocabulary.ASK_DEPTH_DOMINANT_V2
                : LaoWangBeliefVocabulary.SELLING_PRESSURE_STRENGTHENING);
        BeliefSnapshot liquidity = find(view, LaoWangBeliefVocabulary.LIQUIDITY_TIGHTENING);

        GoalConflictState conflict = conflictOf(genuine, exhausted);
        boolean buyingSupport = activeSupport(buying);
        boolean saturatedBuying = buyingSupport
                && buying.confidence() >= SATURATED_PRESSURE_CONFIDENCE;
        boolean liquidityUncertain = liquidity == null || !active(liquidity)
                || liquidity.stance() == BeliefStance.UNKNOWN;

        GoalType selected = currentGoalType != null ? currentGoalType : candidateGoalType;
        if (selected == null) {
            return emptyWithoutGoal(tick, candidateGoalType, conflict, genuine, exhausted,
                    buying, selling, liquidity, saturatedBuying, liquidityUncertain);
        }

        BeliefSnapshot primary = selected == GoalType.BUILD_POSITION ? exhausted : genuine;
        BeliefSnapshot corroborating = selected == GoalType.BUILD_POSITION ? selling : buying;
        BeliefSnapshot inversePrimary = selected == GoalType.BUILD_POSITION ? genuine : exhausted;
        GoalEvidenceAvailability primaryAvailability = availability(primary);
        GoalEvidenceAvailability corroboratingAvailability = availability(corroborating);
        GoalEvidenceAvailability inversePrimaryAvailability = availability(inversePrimary);
        GoalEvidenceAvailability liquidityAvailability = availability(liquidity);
        boolean primarySupport = activeSupport(primary);
        boolean corroboratingSupport = activeSupport(corroborating);
        boolean primaryContradiction = activeOppose(primary) || activeSupport(inversePrimary);
        boolean supportPresent = primarySupport || corroboratingSupport;
        boolean uncertainty = relevantUncertain(primary, corroborating, inversePrimary)
                || liquidityUncertain;
        boolean sparse = !active(primary) && !active(corroborating) && !active(inversePrimary);
        boolean staleOnly = relevantStaleOnly(primary, corroborating, inversePrimary);
        boolean retiredOnly = relevantRetiredOnly(primary, corroborating, inversePrimary);
        GoalEvidenceSupport supportLevel = primarySupport && corroboratingSupport
                ? GoalEvidenceSupport.STRONG
                : primarySupport ? GoalEvidenceSupport.MODERATE
                : corroboratingSupport ? GoalEvidenceSupport.WEAK
                : GoalEvidenceSupport.NONE;
        boolean createEligible = primarySupport && corroboratingSupport
                && conflict == GoalConflictState.NONE && !staleOnly && !retiredOnly;
        boolean invalidateEligible = currentGoalType != null && primaryContradiction
                && conflict != GoalConflictState.GENUINE_AND_EXHAUSTED
                && !staleOnly && !retiredOnly;

        List<String> primaryContributors = contributor(primary, primarySupport || primaryContradiction);
        List<String> corroboratingContributors = contributor(corroborating, corroboratingSupport);
        List<String> excluded = excluded(primary, corroborating, inversePrimary, liquidity);
        String reason = reasonCode(conflict, primarySupport, corroboratingSupport,
                primaryContradiction, sparse, staleOnly, retiredOnly, uncertainty);
        return new GoalEvidenceAssessment(tick, candidateGoalType, currentGoalType,
                supportLevel, supportPresent, primaryContradiction, uncertainty, conflict,
                primaryContributors, corroboratingContributors, excluded,
                primarySupport, corroboratingSupport, primaryContradiction, sparse,
                staleOnly, retiredOnly, saturatedBuying, liquidityUncertain,
                createEligible, invalidateEligible, reason, primaryAvailability,
                corroboratingAvailability, inversePrimaryAvailability, liquidityAvailability);
    }

    private GoalEvidenceAssessment emptyWithoutGoal(
            int tick, GoalType candidate, GoalConflictState conflict,
            BeliefSnapshot genuine, BeliefSnapshot exhausted, BeliefSnapshot buying,
            BeliefSnapshot selling, BeliefSnapshot liquidity,
            boolean saturatedBuying, boolean liquidityUncertain) {
        List<String> primary = contributor(genuine, activeSupport(genuine));
        primary = append(primary, contributor(exhausted, activeSupport(exhausted)));
        List<String> corroborating = contributor(buying, activeSupport(buying));
        corroborating = append(corroborating, contributor(selling, activeSupport(selling)));
        List<String> excluded = excluded(genuine, exhausted, buying, liquidity);
        excluded = append(excluded, excluded(selling, null, null, null));
        return new GoalEvidenceAssessment(tick, candidate, null, GoalEvidenceSupport.NONE,
                !primary.isEmpty() || !corroborating.isEmpty(), false,
                conflict != GoalConflictState.NONE || liquidityUncertain,
                conflict, primary, corroborating, excluded, false, false, false,
                primary.isEmpty() && corroborating.isEmpty(), false, false,
                saturatedBuying, liquidityUncertain, false, false, "NO_GOAL_DIRECTION",
                availability(genuine), availability(buying), availability(exhausted),
                availability(liquidity));
    }

    private static GoalConflictState conflictOf(BeliefSnapshot genuine, BeliefSnapshot exhausted) {
        if (activeSupport(genuine) && activeSupport(exhausted)) {
            return GoalConflictState.GENUINE_AND_EXHAUSTED;
        }
        if ((activeSupport(genuine) && activeOppose(exhausted))
                || (activeSupport(exhausted) && activeOppose(genuine))) {
            return GoalConflictState.CONTRADICTORY;
        }
        return GoalConflictState.NONE;
    }

    private static boolean relevantUncertain(BeliefSnapshot... snapshots) {
        for (BeliefSnapshot snapshot : snapshots) {
            if (snapshot == null) continue;
            if (snapshot.stance() == BeliefStance.UNKNOWN
                    || snapshot.lifecycle() == BeliefLifecycle.UNKNOWN
                    || snapshot.lifecycle() == BeliefLifecycle.STALE) return true;
        }
        return false;
    }

    private static boolean relevantStaleOnly(BeliefSnapshot... snapshots) {
        boolean present = false;
        for (BeliefSnapshot snapshot : snapshots) {
            if (snapshot == null || snapshot.lifecycle() == BeliefLifecycle.RETIRED) continue;
            present = true;
            if (active(snapshot)) return false;
        }
        return present;
    }

    private static boolean relevantRetiredOnly(BeliefSnapshot... snapshots) {
        boolean present = false;
        for (BeliefSnapshot snapshot : snapshots) {
            if (snapshot == null) continue;
            present = true;
            if (snapshot.lifecycle() != BeliefLifecycle.RETIRED) return false;
        }
        return present;
    }

    private static List<String> excluded(
            BeliefSnapshot primary, BeliefSnapshot corroborating,
            BeliefSnapshot inverse, BeliefSnapshot liquidity) {
        List<String> result = new ArrayList<>();
        for (BeliefSnapshot snapshot : new BeliefSnapshot[] {
                primary, corroborating, inverse, liquidity
        }) {
            if (snapshot == null) continue;
            if (snapshot.lifecycle() == BeliefLifecycle.RETIRED) {
                result.add(snapshot.key().proposition().qualifiedId() + ":RETIRED");
            } else if (snapshot.lifecycle() == BeliefLifecycle.STALE) {
                result.add(snapshot.key().proposition().qualifiedId() + ":STALE");
            } else if (snapshot.stance() == BeliefStance.UNKNOWN
                    || snapshot.lifecycle() == BeliefLifecycle.UNKNOWN) {
                result.add(snapshot.key().proposition().qualifiedId() + ":UNKNOWN");
            }
        }
        return result.stream().distinct().limit(8).toList();
    }

    private static String reasonCode(
            GoalConflictState conflict, boolean primarySupport, boolean corroboratingSupport,
            boolean primaryContradiction, boolean sparse, boolean staleOnly,
            boolean retiredOnly, boolean uncertainty) {
        if (conflict != GoalConflictState.NONE) return "CONFLICT";
        if (primaryContradiction) return "PRIMARY_CONTRADICTION";
        if (primarySupport && corroboratingSupport) return "PRIMARY_PLUS_CORROBORATION";
        if (primarySupport) return "PRIMARY_ONLY";
        if (corroboratingSupport) return "CORROBORATION_ONLY";
        if (staleOnly) return "STALE_ONLY";
        if (retiredOnly) return "RETIRED_ONLY";
        if (sparse) return "SPARSE";
        return uncertainty ? "UNCERTAIN" : "NO_SUPPORT";
    }

    private static BeliefSnapshot find(BeliefView view, StockMainAction.model.belief.BeliefProposition proposition) {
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

    private static GoalEvidenceAvailability availability(BeliefSnapshot snapshot) {
        if (snapshot == null) return GoalEvidenceAvailability.ABSENT;
        if (snapshot.lifecycle() == BeliefLifecycle.RETIRED) return GoalEvidenceAvailability.RETIRED;
        if (snapshot.lifecycle() == BeliefLifecycle.STALE) return GoalEvidenceAvailability.STALE;
        if (snapshot.lifecycle() == BeliefLifecycle.UNKNOWN) {
            return GoalEvidenceAvailability.UNKNOWN_LIFECYCLE;
        }
        return switch (snapshot.stance()) {
            case SUPPORT -> GoalEvidenceAvailability.ACTIVE_SUPPORT;
            case OPPOSE -> GoalEvidenceAvailability.ACTIVE_OPPOSE;
            case UNKNOWN -> GoalEvidenceAvailability.ACTIVE_UNKNOWN;
        };
    }

    private static List<String> contributor(BeliefSnapshot snapshot, boolean include) {
        if (!include || snapshot == null || !active(snapshot)) return List.of();
        return List.of(snapshot.key().proposition().qualifiedId());
    }

    private static List<String> append(List<String> left, List<String> right) {
        if (right.isEmpty()) return left;
        List<String> result = new ArrayList<>(left);
        result.addAll(right);
        return result.stream().distinct().limit(8).toList();
    }
}
