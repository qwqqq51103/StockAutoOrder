package StockMainAction.application.formal;

import StockMainAction.persistence.repository.SaveId;
import StockMainAction.persistence.service.GameSessionPersistenceService;
import java.util.List;
import java.util.Objects;

/**
 * Application boundary for Save Manager inventory actions.  Listing and
 * deletion stay outside the Swing view and never expose repository paths.
 */
public final class FormalTradingSaveFacade {
    private final GameSessionPersistenceService persistence;

    public FormalTradingSaveFacade(GameSessionPersistenceService persistence) {
        this.persistence = Objects.requireNonNull(persistence, "persistence");
    }

    public List<SaveGameSummary> listSaves() {
        return persistence.listSaves().stream()
                .map(SaveGameSummary::from)
                .toList();
    }

    public void deleteSave(SaveId saveId) {
        persistence.deleteSave(Objects.requireNonNull(saveId, "saveId"));
    }
}
