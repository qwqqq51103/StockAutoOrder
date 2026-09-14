package StockMainAction.model;

import StockMainAction.model.agent.GoalProgressEvaluator;

/** Black Shark compatibility name for the shared institutional Goal bridge. */
public final class BlackSharkGoalPolicyAdapter extends InstitutionalGoalPolicyAdapter {
    public BlackSharkGoalPolicyAdapter(BlackSharkTacticalPolicyAdapter tacticalAdapter) {
        super(tacticalAdapter);
    }

    public BlackSharkGoalPolicyAdapter(
            BlackSharkTacticalPolicyAdapter tacticalAdapter,
            GoalProgressEvaluator progressEvaluator) {
        super(tacticalAdapter, progressEvaluator);
    }
}
