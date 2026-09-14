package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.integration.ControlCenterRefreshCoordinator;
import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** PDCC Swing MVP：獨立、唯讀、繼承呼叫端目前 LookAndFeel。 */
public final class ProjectDevelopmentControlCenterWindow extends JFrame {
    public static final Dimension DEFAULT_SIZE = new Dimension(1600, 900);
    public static final Dimension MINIMUM_SIZE = new Dimension(1280, 720);
    private static final List<String> PAGE_NAMES = List.of("Overview", "Workflow", "Phases",
            "Acceptance Criteria", "Review", "Routing", "Evidence");

    private final CardLayout cards = new CardLayout();
    private final JPanel content = new JPanel(cards);
    private final Map<String, JPanel> pages = new LinkedHashMap<>();
    private final JLabel primaryHeader = new JLabel();
    private final JLabel secondaryHeader = new JLabel();
    private final JLabel banner = new JLabel();
    private final JLabel statusBar = new JLabel();
    private final JButton refreshButton = new JButton("Refresh");
    private final OverviewPanel overviewPanel = new OverviewPanel();
    private final WorkflowPanel workflowPanel = new WorkflowPanel();
    private final PhasePanel phasePanel = new PhasePanel();
    private final AcceptanceCriteriaPanel acceptanceCriteriaPanel = new AcceptanceCriteriaPanel();
    private final ReviewPanel reviewPanel = new ReviewPanel();
    private final RoutingPanel routingPanel = new RoutingPanel();
    private final EvidencePanel evidencePanel = new EvidencePanel();
    private final ControlCenterRefreshCoordinator.Listener listener = new WindowListener();
    private ControlCenterRefreshCoordinator coordinator;
    private ProjectWorkflowViewModel currentViewModel;
    private boolean stale;

    public ProjectDevelopmentControlCenterWindow() {
        setTitle("Project Development Control Center");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(DEFAULT_SIZE);
        setMinimumSize(MINIMUM_SIZE);
        setLayout(new BorderLayout(0, 6));
        buildShell();
        showLoadingState();
    }

    public static List<String> pageNames() { return PAGE_NAMES; }
    public ControlCenterRefreshCoordinator.Listener listener() { return listener; }
    public void replaceCoordinator(ControlCenterRefreshCoordinator value) { this.coordinator = value; }
    public boolean isStale() { return stale; }
    public ProjectWorkflowViewModel currentViewModel() { return currentViewModel; }

    public void refresh() {
        if (coordinator != null) coordinator.refresh();
    }

    @Override
    public void dispose() {
        if (coordinator != null) coordinator.close();
        super.dispose();
    }

    private void buildShell() {
        JPanel header = new JPanel(new BorderLayout(10, 4));
        JPanel headerText = new JPanel(new GridLayout(2, 1, 0, 3));
        primaryHeader.setFont(primaryHeader.getFont().deriveFont(Font.BOLD, 15f));
        headerText.add(primaryHeader);
        headerText.add(secondaryHeader);
        header.add(headerText, BorderLayout.CENTER);
        refreshButton.addActionListener(event -> refresh());
        header.add(refreshButton, BorderLayout.EAST);
        header.setBorder(BorderFactory.createEmptyBorder(8, 12, 2, 12));

        JPanel north = new JPanel(new BorderLayout(0, 4));
        north.add(header, BorderLayout.NORTH);
        banner.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(new Color(190, 120, 40)),
                BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        banner.setVisible(false);
        north.add(banner, BorderLayout.CENTER);
        add(north, BorderLayout.NORTH);

        JPanel sidebar = new JPanel(new GridLayout(0, 1, 0, 3));
        sidebar.setPreferredSize(new Dimension(200, 0));
        sidebar.setMinimumSize(new Dimension(180, 0));
        sidebar.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 6));
        for (String pageName : PAGE_NAMES) {
            JButton button = new JButton(pageName);
            button.setHorizontalAlignment(JButton.LEFT);
            button.addActionListener(event -> cards.show(content, pageName));
            sidebar.add(button);
        }
        JPanel sideShell = new JPanel(new BorderLayout());
        sideShell.add(sidebar, BorderLayout.NORTH);
        add(sideShell, BorderLayout.WEST);

        pages.put("Overview", overviewPanel);
        pages.put("Workflow", workflowPanel);
        pages.put("Phases", phasePanel);
        pages.put("Acceptance Criteria", acceptanceCriteriaPanel);
        pages.put("Review", reviewPanel);
        pages.put("Routing", routingPanel);
        pages.put("Evidence", evidencePanel);
        for (Map.Entry<String, JPanel> page : pages.entrySet()) content.add(page.getValue(), page.getKey());
        content.setBorder(BorderFactory.createEmptyBorder(0, 0, 0, 8));
        add(content, BorderLayout.CENTER);

        statusBar.setBorder(BorderFactory.createEmptyBorder(5, 12, 7, 12));
        add(statusBar, BorderLayout.SOUTH);
    }

    private void showLoadingState() {
        primaryHeader.setText("Project: Loading... | Execution Path: Unknown | Current Phase: Unknown | Status: Loading");
        secondaryHeader.setText("branch Unknown | HEAD Unknown | snapshot Unknown | warnings Unknown");
        statusBar.setText("READ-ONLY | Loading project workflow snapshot...");
        refreshButton.setEnabled(false);
    }

    private void applySnapshot(ProjectWorkflowViewModel snapshot) {
        currentViewModel = snapshot;
        stale = false;
        overviewPanel.setViewModel(snapshot);
        workflowPanel.setViewModel(snapshot);
        phasePanel.setViewModel(snapshot);
        acceptanceCriteriaPanel.setViewModel(snapshot);
        reviewPanel.setViewModel(snapshot);
        routingPanel.setViewModel(snapshot);
        evidencePanel.setViewModel(snapshot);
        updateHeader(snapshot);
        banner.setVisible(false);
        refreshButton.setEnabled(true);
    }

    private void updateHeader(ProjectWorkflowViewModel snapshot) {
        ProjectWorkflowViewModel.Header header = snapshot.header();
        String repository = header.repositoryState();
        String dirty = header.dirty() ? "DIRTY" : repository;
        primaryHeader.setText("Project: " + ViewPanelSupport.safe(header.projectName())
                + " | Path: " + ViewPanelSupport.safe(header.executionPath())
                + " | Phase: " + ViewPanelSupport.safe(header.phaseId())
                + " | Stage / Status: " + ViewPanelSupport.stage(snapshot.workflow())
                + " | " + dirty + " | READ-ONLY");
        secondaryHeader.setText("branch " + ViewPanelSupport.safe(header.branch())
                + " | HEAD " + ViewPanelSupport.safe(header.head())
                + " | snapshot " + ViewPanelSupport.timestamp(snapshot.freshness().generatedAt())
                + " | warnings " + snapshot.warnings().size());
        updateStatus(snapshot);
    }

    private void updateStatus(ProjectWorkflowViewModel snapshot) {
        boolean pending = snapshot.evidence().stream().anyMatch(item -> item.provenance()
                == StockMainAction.devtools.workflow.domain.WorkflowTypes.EvidenceProvenance.PENDING);
        String evidenceState = pending ? "Current + Pending evidence" : "Current evidence";
        statusBar.setText("READ-ONLY | Snapshot " + ViewPanelSupport.timestamp(snapshot.freshness().generatedAt())
                + " | " + snapshot.warnings().size() + " warnings | " + evidenceState);
    }

    private void showStaleFailure(Throwable failure) {
        stale = true;
        banner.setText("STALE — Refresh failed. Last good snapshot remains visible. "
                + "Details are available through normalized evidence warnings.");
        banner.setVisible(true);
        refreshButton.setEnabled(true);
        if (currentViewModel == null) statusBar.setText("READ-ONLY | Refresh failed | No snapshot available");
        else statusBar.setText("READ-ONLY | STALE | Last good snapshot "
                + ViewPanelSupport.timestamp(currentViewModel.freshness().generatedAt()));
    }

    private final class WindowListener implements ControlCenterRefreshCoordinator.Listener {
        @Override public void onLoading() {
            refreshButton.setEnabled(false);
            statusBar.setText(currentViewModel == null ? "READ-ONLY | Loading project workflow snapshot..."
                    : "READ-ONLY | Refreshing snapshot...");
        }

        @Override public void onSnapshot(ProjectWorkflowViewModel snapshot) { applySnapshot(snapshot); }

        @Override public void onFailure(ProjectWorkflowViewModel staleSnapshot, Throwable failure) {
            if (currentViewModel == null && staleSnapshot != null) applySnapshot(staleSnapshot);
            showStaleFailure(failure);
        }
    }
}
