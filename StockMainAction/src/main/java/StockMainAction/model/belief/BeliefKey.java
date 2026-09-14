package StockMainAction.model.belief;

import java.util.Objects;

/** Composite identity of a subject and a versioned proposition. */
public record BeliefKey(BeliefSubject subject, BeliefProposition proposition) {
    public BeliefKey {
        subject = Objects.requireNonNull(subject, "subject");
        proposition = Objects.requireNonNull(proposition, "proposition");
    }

    public String qualifiedId() {
        return subject + "|" + proposition.qualifiedId();
    }
}
