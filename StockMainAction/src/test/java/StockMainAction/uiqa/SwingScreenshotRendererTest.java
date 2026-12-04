package StockMainAction.uiqa;

import StockMainAction.devtools.uiqa.SwingScreenshotRenderer;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import org.junit.Test;

import static org.junit.Assert.assertTrue;

public class SwingScreenshotRendererTest {
    @Test
    public void rendersNonBlankPngWithoutShowingWindow() throws Exception {
        JPanel panel = new JPanel(new BorderLayout());
        panel.setName("test-render-root");
        panel.add(new JLabel("Rendered UI"), BorderLayout.NORTH);
        panel.add(new JButton("Safe action"), BorderLayout.CENTER);
        Path output = Files.createTempDirectory("swing-ui-render").resolve("screen.png");

        SwingScreenshotRenderer.RenderedScreenshot rendered =
                SwingScreenshotRenderer.render(panel, new Dimension(320, 180), output);

        assertTrue(Files.exists(output));
        assertTrue(Files.size(output) > 0);
        assertTrue(rendered.paintedPixels() > 0);
    }
}
