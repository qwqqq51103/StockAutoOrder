package StockMainAction.model.user;

/** Read-only signal shared by a trusted Career root and its account gate. */
@FunctionalInterface
public interface CareerHistoryFailureView {
    boolean isRejected();
}
