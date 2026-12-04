package StockMainAction.application.intelligence;

import StockMainAction.model.intelligence.activity.ParticipantActivityBias;
import StockMainAction.model.intelligence.activity.ParticipantActivityType;
import StockMainAction.model.intelligence.SignalEvidenceQuality;
import StockMainAction.model.intelligence.SignalStrength;
import java.util.List;

/** Detached, rebuttable public-evidence candidate for the player's own research. */
public record CareerNamedActorInferenceCandidateView(
        long generation,
        long sourceTick,
        CandidateStatus status,
        Integer score,
        int supportingDistinctTicks,
        List<ParticipantActivityType> supportingActivityTypes,
        List<Evidence> evidence) {

    public static final String SUBJECT_KEY = "LIN_GUO_XIONG_PUBLIC_PATTERN";
    public static final int MAX_EVIDENCE = 64;

    public CareerNamedActorInferenceCandidateView {
        if (generation < 1 || sourceTick < 0 || supportingDistinctTicks < 0) {
            throw new IllegalArgumentException("candidate identity is invalid");
        }
        if (status == null) throw new NullPointerException("status");
        supportingActivityTypes = supportingActivityTypes == null
                ? List.of() : List.copyOf(supportingActivityTypes);
        evidence = evidence == null ? List.of() : List.copyOf(evidence);
        if (evidence.size() > MAX_EVIDENCE) {
            throw new IllegalArgumentException("candidate evidence exceeds bound");
        }
        if (status == CandidateStatus.UNAVAILABLE
                ? score != null || !supportingActivityTypes.isEmpty() || !evidence.isEmpty()
                : score == null) {
            throw new IllegalArgumentException("candidate payload does not match availability");
        }
    }

    public enum CandidateStatus {
        UNAVAILABLE,
        INSUFFICIENT,
        POSSIBLE_PATTERN,
        MEDIUM_PUBLIC_EVIDENCE,
        STRONG_PUBLIC_EVIDENCE
    }

    /** A bounded public reference keyed by generation and the activity's first observed tick. */
    public record Evidence(long sourceTick, long firstObservedTick,
            ParticipantActivityType activityType,
            ParticipantActivityBias bias, SignalStrength strength,
            SignalEvidenceQuality quality, int signedWeight) {
        public Evidence {
            if (sourceTick < 0 || firstObservedTick < 0 || firstObservedTick > sourceTick
                    || activityType == null || bias == null
                    || strength == null || quality == null || signedWeight == 0) {
                throw new IllegalArgumentException("candidate evidence reference is invalid");
            }
        }
    }
}
