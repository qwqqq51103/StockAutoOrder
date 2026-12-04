package StockMainAction.view.ui;

import java.awt.Image;
import java.net.URL;
import javax.swing.ImageIcon;

/** Classpath-only resource lookup for Swing assets. */
public final class UiResourceManager {
    private UiResourceManager() {
    }

    public static URL locate(String resourcePath) {
        if (resourcePath == null || resourcePath.isBlank()) return null;
        String normalized = resourcePath.startsWith("/")
                ? resourcePath.substring(1) : resourcePath;
        return UiResourceManager.class.getClassLoader().getResource(normalized);
    }

    public static ImageIcon icon(String resourcePath) {
        URL resource = locate(resourcePath);
        return resource == null ? null : new ImageIcon(resource);
    }

    public static Image image(String resourcePath) {
        ImageIcon icon = icon(resourcePath);
        return icon == null ? null : icon.getImage();
    }
}
