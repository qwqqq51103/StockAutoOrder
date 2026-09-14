package StockMainAction.model;

/** Black Shark compatibility name for the shared institutional risk adapter. */
public final class BlackSharkRiskPolicyAdapter extends InstitutionalRiskPolicyAdapter {
    public BlackSharkRiskPolicyAdapter(BlackSharkTacticalPolicyAdapter tacticalAdapter) {
        super(tacticalAdapter);
    }
}
