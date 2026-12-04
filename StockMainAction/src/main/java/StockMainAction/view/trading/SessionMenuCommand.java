package StockMainAction.view.trading;

import java.util.Objects;

/**
 * Typed routing contract for the player-facing save/load menu actions.
 *
 * <p>The menu must carry an explicit command instead of a boolean so that a
 * load action cannot accidentally reuse save-dialog semantics or dispatch to
 * the save route.</p>
 */
public enum SessionMenuCommand {
    SAVE("儲存遊戲", "請輸入要儲存的存檔名稱"),
    LOAD("載入遊戲", "請輸入要載入的存檔名稱");

    private final String dialogTitle;
    private final String dialogPrompt;

    SessionMenuCommand(String dialogTitle, String dialogPrompt) {
        this.dialogTitle = dialogTitle;
        this.dialogPrompt = dialogPrompt;
    }

    public String dialogTitle() {
        return dialogTitle;
    }

    public String dialogPrompt() {
        return dialogPrompt;
    }

    /** Dispatches exactly one typed session action to the existing UI target. */
    public void dispatch(Target target, String slot) {
        Objects.requireNonNull(target, "target");
        switch (this) {
            case SAVE -> target.saveSession(slot);
            case LOAD -> target.loadSession(slot);
        }
    }

    /** Minimal seam used by production UI and headless routing tests. */
    public interface Target {
        void saveSession(String slot);

        void loadSession(String slot);
    }
}
