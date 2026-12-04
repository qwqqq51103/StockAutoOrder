package StockMainAction.devtools.uiqa;

import java.awt.Component;
import java.awt.Dimension;

/** Optional extension point for a component that can expose a side-effect-free preview. */
public interface SwingUiPreviewProvider {
    String id();

    Component createPreview();

    default Dimension defaultSize() {
        return new Dimension(1280, 720);
    }
}
