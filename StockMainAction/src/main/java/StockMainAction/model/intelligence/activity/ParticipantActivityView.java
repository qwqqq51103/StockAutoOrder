package StockMainAction.model.intelligence.activity;

import java.util.List;
import java.util.Objects;

/** Detached, player-safe projection of anonymous public activity evidence. */
public record ParticipantActivityView(
        long sourceTick,
        List<ParticipantActivitySignal> currentActivities,
        List<ParticipantActivitySignal> recentTransitions,
        List<ParticipantActivityType> insufficientEvidence,
        List<ParticipantActivityType> deferredTypes,
        int historySize) {

    public ParticipantActivityView {
        if (sourceTick < 0) throw new IllegalArgumentException("sourceTick must not be negative");
        currentActivities = currentActivities == null ? List.of() : List.copyOf(currentActivities);
        recentTransitions = recentTransitions == null ? List.of() : List.copyOf(recentTransitions);
        insufficientEvidence = insufficientEvidence == null
                ? List.of() : List.copyOf(insufficientEvidence);
        deferredTypes = deferredTypes == null ? List.of() : List.copyOf(deferredTypes);
        if (historySize < 0) throw new IllegalArgumentException("historySize must not be negative");
        for (ParticipantActivitySignal signal : currentActivities) {
            Objects.requireNonNull(signal, "current activity");
        }
        for (ParticipantActivitySignal signal : recentTransitions) {
            Objects.requireNonNull(signal, "activity transition");
        }
        for (ParticipantActivityType type : insufficientEvidence) {
            Objects.requireNonNull(type, "insufficient activity type");
        }
        for (ParticipantActivityType type : deferredTypes) {
            Objects.requireNonNull(type, "deferred activity type");
        }
    }
}
