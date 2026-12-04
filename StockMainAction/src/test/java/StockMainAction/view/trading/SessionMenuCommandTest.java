package StockMainAction.view.trading;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/** Headless regression tests for production and standalone save/load routing. */
public class SessionMenuCommandTest {

    @Test
    public void saveAndLoadCommandsDispatchToDistinctRoutes() {
        RecordingTarget target = new RecordingTarget();

        SessionMenuCommand.SAVE.dispatch(target, "save-slot");
        SessionMenuCommand.LOAD.dispatch(target, "load-slot");

        assertEquals(List.of("SAVE:save-slot", "LOAD:load-slot"), target.calls);
        assertNotEquals(SessionMenuCommand.SAVE, SessionMenuCommand.LOAD);
    }

    @Test
    public void dialogSemanticsDistinguishSaveAndLoad() {
        assertEquals("儲存遊戲", SessionMenuCommand.SAVE.dialogTitle());
        assertEquals("載入遊戲", SessionMenuCommand.LOAD.dialogTitle());
        assertEquals("請輸入要儲存的存檔名稱", SessionMenuCommand.SAVE.dialogPrompt());
        assertEquals("請輸入要載入的存檔名稱", SessionMenuCommand.LOAD.dialogPrompt());
    }

    private static final class RecordingTarget implements SessionMenuCommand.Target {
        private final List<String> calls = new ArrayList<>();

        @Override
        public void saveSession(String slot) {
            calls.add("SAVE:" + slot);
        }

        @Override
        public void loadSession(String slot) {
            calls.add("LOAD:" + slot);
        }
    }
}
