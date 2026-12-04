package StockMainAction.uiqa;

import StockMainAction.devtools.uiqa.SwingUiExplorer;
import java.awt.CardLayout;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JPanel;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class SwingUiExplorerTest {
    @Test
    public void exploresTabsSplitPositionsAndTableSelectionWithoutClickingButtons() throws Exception {
        JPanel root = new JPanel();
        JTabbedPane tabs = new JTabbedPane();
        tabs.setName("main-tabs");
        JPanel first = new JPanel();
        first.add(new JTable(new Object[][] {{"value"}, {"value-2"}}, new Object[] {"column"}));
        JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JPanel(), new JPanel());
        split.setName("content-split");
        first.add(split);
        tabs.addTab("Overview", first);
        tabs.addTab("Details", new JPanel());
        root.add(tabs);
        JPanel cards = new JPanel(new CardLayout());
        JPanel cardOne = new JPanel();
        cardOne.setName("card-one");
        JPanel cardTwo = new JPanel();
        cardTwo.setName("card-two");
        cards.add(cardOne, "one");
        cards.add(cardTwo, "two");
        root.add(cards);
        List<String> renderedStates = new ArrayList<>();

        SwingUiExplorer.ExplorationResult result = SwingUiExplorer.explore(
                root, renderedStates::add);

        assertTrue(result.states().stream().anyMatch(state -> state.kind().equals("TAB")));
        assertTrue(result.states().stream().anyMatch(state -> state.kind().equals("SPLIT")));
        assertTrue(result.states().stream().anyMatch(state -> state.kind().equals("CARD")));
        assertTrue(result.states().stream().anyMatch(state -> state.stateId().equals("table-selection")));
        assertTrue(result.states().stream().anyMatch(state -> state.stateId().equals("table-data")));
        assertTrue(result.states().stream().anyMatch(state -> state.stateId().equals("table-scroll")));
        assertEquals(result.states().size(), renderedStates.size());
        assertTrue(result.interactives().stream().anyMatch(item -> item.kind().equals("JTable")));
    }
}
