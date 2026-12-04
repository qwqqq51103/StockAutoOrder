package StockMainAction.devtools.uiqa;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Headless Swing renderer backed by BufferedImage and Component#printAll. */
public final class SwingScreenshotRenderer {
    private SwingScreenshotRenderer() {
    }

    public record RenderedScreenshot(Path path, int width, int height, long paintedPixels) {
        public java.util.Map<String, Object> toMap() {
            var result = new java.util.LinkedHashMap<String, Object>();
            result.put("path", path.toString());
            result.put("width", width);
            result.put("height", height);
            result.put("paintedPixels", paintedPixels);
            return result;
        }
    }

    public static RenderedScreenshot render(Component component,
            Dimension size,
            Path output) throws Exception {
        if (component == null) {
            throw new IllegalArgumentException("component must not be null");
        }
        if (size == null || size.width <= 0 || size.height <= 0) {
            throw new IllegalArgumentException("size must be positive");
        }
        final RenderedScreenshot[] result = new RenderedScreenshot[1];
        SwingUiEdt.runAndWait(() -> result[0] = renderOnEdt(component, size, output));
        return result[0];
    }

    private static RenderedScreenshot renderOnEdt(Component component,
            Dimension size,
            Path output) throws IOException {
        component.setSize(size); // swing-ui-checker: allow window-set-size
        if (component instanceof Container container) {
            layoutRecursively(container);
        }
        component.validate();

        BufferedImage image = new BufferedImage(size.width, size.height, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = image.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,
                    RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setColor(background(component));
            graphics.fillRect(0, 0, size.width, size.height);
            component.printAll(graphics);
        } finally {
            graphics.dispose();
        }

        Path normalized = output.toAbsolutePath().normalize();
        Files.createDirectories(normalized.getParent());
        ImageIO.write(image, "png", normalized.toFile());
        return new RenderedScreenshot(normalized, size.width, size.height, paintedPixels(image));
    }

    private static void layoutRecursively(Container container) {
        container.doLayout();
        for (Component child : container.getComponents()) {
            if (child instanceof Container childContainer) {
                layoutRecursively(childContainer);
            }
        }
    }

    private static Color background(Component component) {
        Color background = component.getBackground();
        return background == null ? new Color(248, 249, 251) : background;
    }

    private static long paintedPixels(BufferedImage image) {
        long painted = 0;
        int background = image.getRGB(0, 0);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if (image.getRGB(x, y) != background) {
                    painted++;
                }
            }
        }
        return painted;
    }
}
