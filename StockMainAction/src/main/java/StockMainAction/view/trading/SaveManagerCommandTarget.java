package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalCommandResult;
import StockMainAction.application.research.PlayerResearchDiscardToken;
import java.util.function.Consumer;

/** Async command seam used by Save Manager without exposing persistence internals. */
public interface SaveManagerCommandTarget {
    void saveSession(String saveId, String displayName,
            Consumer<FormalCommandResult<?>> completion);

    PlayerResearchDiscardToken captureResearchDiscardToken();

    default boolean hasUnsubmittedResearchDraft() {
        return false;
    }

    void loadSession(String saveId, PlayerResearchDiscardToken discardToken,
            Consumer<FormalCommandResult<?>> completion);

    default void loadSession(String saveId, Consumer<FormalCommandResult<?>> completion) {
        loadSession(saveId, captureResearchDiscardToken(), completion);
    }
}
