package StockMainAction.view.trading;

import StockMainAction.application.formal.FormalTradingViewSnapshot;
import StockMainAction.view.formal.FormalTradingUiFormatter;
import StockMainAction.view.ui.UiPresentationSupport;
import StockMainAction.view.ui.UiTableSupport;
import StockMainAction.view.ui.UiTokens;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.LayoutManager2;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.ScrollPaneConstants;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableModel;

/** Compact read-only five-level book projection for the player-facing workspace. */
public final class OrderBookPanel extends JPanel {
    private static final int DISPLAY_LEVELS = 5;
    private final DefaultTableModel sellModel = model();
    private final DefaultTableModel buyModel = model();
    private final JTable sellTable = new JTable(sellModel);
    private final JTable buyTable = new JTable(buyModel);
    private final JLabel sellHeading = new JLabel("賣盤");
    private final JLabel buyHeading = new JLabel("買盤");
    private final JLabel bidLabel = new JLabel("買一 --", SwingConstants.CENTER);
    private final JLabel spreadLabel = new JLabel("價差 --", SwingConstants.CENTER);
    private final JLabel askLabel = new JLabel("賣一 --", SwingConstants.CENTER);
    private final JLabel title = new JLabel("五檔");

    public OrderBookPanel() {
        setName("trading-order-book");
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        title.setFont(UiTokens.SECTION_FONT);
        add(title, BorderLayout.NORTH);

        JPanel books = new JPanel(new ResponsiveBooksLayout());
        books.setName("trading-order-book-levels");
        books.add(side("賣盤", sellHeading, sellTable));
        books.add(side("買盤", buyHeading, buyTable));
        add(books, BorderLayout.CENTER);

        JPanel micro = new JPanel(new GridLayout(1, 3, 4, 0));
        micro.add(askLabel);
        micro.add(spreadLabel);
        micro.add(bidLabel);
        add(micro, BorderLayout.SOUTH);

        configure(sellTable, "trading-order-book-sell");
        configure(buyTable, "trading-order-book-buy");
        applyPalette();
        clear();
    }

    public void apply(FormalTradingViewSnapshot snapshot) {
        replaceSell(snapshot.sellLevels());
        replaceBuy(snapshot.buyLevels());
        double bid = snapshot.market().bestBid();
        double ask = snapshot.market().bestAsk();
        bidLabel.setText("買一 " + optionalPrice(bid));
        askLabel.setText("賣一 " + optionalPrice(ask));
        spreadLabel.setText("價差 " + optionalPrice(
                bid > 0 && ask > 0 ? ask - bid : Double.NaN));
    }

    public void clear() {
        replace(sellModel, List.of(), true);
        replace(buyModel, List.of(), false);
        bidLabel.setText("買一 --");
        spreadLabel.setText("價差 --");
        askLabel.setText("賣一 --");
    }

    public void applyPalette() {
        UiTokens.Palette palette = UiTokens.currentPalette();
        UiPresentationSupport.applyTree(this, palette);
        setBackground(palette.panel());
        title.setForeground(palette.text());
        sellHeading.setForeground(UiTokens.MARKET_DOWN);
        buyHeading.setForeground(UiTokens.MARKET_UP);
        sellTable.setForeground(UiTokens.MARKET_DOWN);
        buyTable.setForeground(UiTokens.MARKET_UP);
        askLabel.setForeground(UiTokens.MARKET_DOWN);
        bidLabel.setForeground(UiTokens.MARKET_UP);
        spreadLabel.setForeground(palette.mutedText());
    }

    private void replaceSell(List<FormalTradingViewSnapshot.OrderLevel> levels) {
        replace(sellModel, levels, true);
    }

    private void replaceBuy(List<FormalTradingViewSnapshot.OrderLevel> levels) {
        replace(buyModel, levels, false);
    }

    private static void replace(DefaultTableModel model,
            List<FormalTradingViewSnapshot.OrderLevel> levels, boolean sell) {
        model.setRowCount(0);
        List<FormalTradingViewSnapshot.OrderLevel> source = levels == null ? List.of() : levels;
        for (int row = 0; row < DISPLAY_LEVELS; row++) {
            int rank = sell ? DISPLAY_LEVELS - row : row + 1;
            int sourceIndex = rank - 1;
            FormalTradingViewSnapshot.OrderLevel level = sourceIndex < source.size()
                    ? source.get(sourceIndex) : null;
            model.addRow(new Object[] {
                (sell ? "賣" : "買") + rank,
                level == null ? "--" : FormalTradingUiFormatter.price(level.price()),
                level == null ? "--" : FormalTradingUiFormatter.volume(level.volume())
            });
        }
    }

    private static DefaultTableModel model() {
        return new DefaultTableModel(new Object[] {"檔位", "價格", "數量"}, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    private static void configure(JTable table, String name) {
        table.setName(name);
        table.setPreferredScrollableViewportSize(new Dimension(
                300, DISPLAY_LEVELS * UiTokens.COMPACT_TABLE_ROW_HEIGHT
                        + UiTokens.TABLE_HEADER_HEIGHT));
        UiTableSupport.configure(table, 1, 2);
        table.setRowHeight(UiTokens.COMPACT_TABLE_ROW_HEIGHT);
    }

    private static JPanel side(String title, JLabel heading, JTable table) {
        BookSidePanel panel = new BookSidePanel(title, heading);
        JScrollPane scroll = new JScrollPane(table);
        scroll.setVerticalScrollBarPolicy(ScrollPaneConstants.VERTICAL_SCROLLBAR_NEVER);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setPreferredSize(new Dimension(300,
                DISPLAY_LEVELS * UiTokens.COMPACT_TABLE_ROW_HEIGHT
                        + UiTokens.TABLE_HEADER_HEIGHT));
        // Keep the full five-row vertical height as a hard requirement, but let
        // the production responsive layout narrow each side when it has to
        // place sell and buy books side-by-side.  The preferred width remains
        // wide enough for the normal desktop layout.
        scroll.setMinimumSize(new Dimension(0,
                DISPLAY_LEVELS * UiTokens.COMPACT_TABLE_ROW_HEIGHT
                        + UiTokens.TABLE_HEADER_HEIGHT));
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private static final class BookSidePanel extends JPanel {
        private final JLabel heading;

        private BookSidePanel(String title, JLabel heading) {
            super(new BorderLayout(4, 0));
            this.heading = heading;
            heading.setText(title);
            heading.setFont(UiTokens.BODY_BOLD_FONT.deriveFont(13f));
            add(heading, BorderLayout.NORTH);
        }

        private void setCompact(boolean compact) {
            heading.setVisible(!compact);
        }
    }

    /**
     * Presentation-only layout for the two five-level books.
     *
     * On a normal desktop height the sell book remains above the buy book,
     * matching the established visual hierarchy.  When the production host
     * cannot provide that vertical space, both books become columns so every
     * row remains visible without introducing a vertical scrollbar or changing
     * the projected data.
     */
    private static final class ResponsiveBooksLayout implements LayoutManager2 {
        private static final int GAP = 4;

        @Override
        public void addLayoutComponent(Component component, Object constraints) {
            // No per-child constraints are required.
        }

        @Override
        public void addLayoutComponent(String name, Component component) {
            // No per-child constraints are required.
        }

        @Override
        public void removeLayoutComponent(Component component) {
            // Stateless layout.
        }

        @Override
        public Dimension preferredLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            int width = 0;
            int height = 0;
            int visible = 0;
            for (Component child : parent.getComponents()) {
                if (!child.isVisible()) continue;
                Dimension preferred = child.getPreferredSize();
                width = Math.max(width, preferred.width);
                height += preferred.height;
                visible++;
            }
            if (visible > 1) height += GAP * (visible - 1);
            return new Dimension(insets.left + insets.right + width,
                    insets.top + insets.bottom + height);
        }

        @Override
        public Dimension minimumLayoutSize(Container parent) {
            Insets insets = parent.getInsets();
            int width = 0;
            int height = 0;
            int visible = 0;
            for (Component child : parent.getComponents()) {
                if (!child.isVisible()) continue;
                Dimension minimum = child.getMinimumSize();
                width += minimum.width;
                height = Math.max(height, minimum.height);
                visible++;
            }
            if (visible > 1) width += GAP * (visible - 1);
            return new Dimension(insets.left + insets.right + width,
                    insets.top + insets.bottom + height);
        }

        @Override
        public Dimension maximumLayoutSize(Container parent) {
            return new Dimension(Integer.MAX_VALUE, Integer.MAX_VALUE);
        }

        @Override
        public float getLayoutAlignmentX(Container parent) {
            return 0.5f;
        }

        @Override
        public float getLayoutAlignmentY(Container parent) {
            return 0.5f;
        }

        @Override
        public void layoutContainer(Container parent) {
            Insets insets = parent.getInsets();
            int width = Math.max(0, parent.getWidth() - insets.left - insets.right);
            int height = Math.max(0, parent.getHeight() - insets.top - insets.bottom);
            Component[] children = visibleChildren(parent);
            if (children.length == 0) return;

            for (Component child : children) {
                if (child instanceof BookSidePanel side) side.setCompact(false);
            }
            int verticalHeight = 0;
            for (Component child : children) verticalHeight += child.getPreferredSize().height;
            verticalHeight += GAP * Math.max(0, children.length - 1);
            boolean horizontal = height < verticalHeight;
            for (Component child : children) {
                if (child instanceof BookSidePanel side) side.setCompact(horizontal);
            }
            if (!horizontal) {
                int y = insets.top;
                for (Component child : children) {
                    int childHeight = child.getPreferredSize().height;
                    child.setBounds(insets.left, y, width, childHeight);
                    y += childHeight + GAP;
                }
                return;
            }

            int columnWidth = Math.max(0,
                    (width - GAP * Math.max(0, children.length - 1)) / children.length);
            int x = insets.left;
            for (int index = 0; index < children.length; index++) {
                Component child = children[index];
                int childWidth = index == children.length - 1
                        ? Math.max(0, insets.left + width - x)
                        : columnWidth;
                child.setBounds(x, insets.top, childWidth, height);
                x += childWidth + GAP;
            }
        }

        @Override
        public void invalidateLayout(Container target) {
            // No cached layout state.
        }

        private static Component[] visibleChildren(Container parent) {
            return java.util.Arrays.stream(parent.getComponents())
                    .filter(Component::isVisible)
                    .toArray(Component[]::new);
        }
    }

    private static String optionalPrice(double value) {
        return Double.isFinite(value) && value > 0
                ? FormalTradingUiFormatter.price(value) : "--";
    }
}
