package StockMainAction.view.ui;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertNotNull;

import org.junit.Test;

public class UiResourceManagerTest {
    @Test
    public void resolvesClasspathResourcesWithoutFilesystemAssumptions() {
        assertNotNull(UiResourceManager.locate("StockMainAction/view/ui/UiTokens.class"));
        assertNotNull(UiResourceManager.locate("/StockMainAction/view/ui/UiTokens.class"));
        assertNull(UiResourceManager.locate("icons/missing-orders.png"));
        assertNull(UiResourceManager.icon("icons/missing-orders.png"));
    }
}
