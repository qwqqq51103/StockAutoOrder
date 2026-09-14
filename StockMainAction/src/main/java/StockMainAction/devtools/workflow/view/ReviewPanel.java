package StockMainAction.devtools.workflow.view;

import StockMainAction.devtools.workflow.viewmodel.ProjectWorkflowViewModel;

import javax.swing.JPanel;
import java.awt.BorderLayout;

import static StockMainAction.devtools.workflow.domain.WorkflowTypes.FindingSeverity;

/** 顯示獨立 Review gate；未完成時保留 Unknown，而不是推導成零。 */
public final class ReviewPanel extends JPanel {
    public ReviewPanel() {
        setLayout(new BorderLayout());
        setMinimumSize(ViewPanelSupport.minimumPageSize());
        setViewModel(null);
    }

    public void setViewModel(ProjectWorkflowViewModel viewModel) {
        removeAll();
        if (viewModel == null) {
            add(ViewPanelSupport.scroll(ViewPanelSupport.emptyState("Review", "Loading review evidence...")), BorderLayout.CENTER);
            revalidate(); repaint(); return;
        }
        ProjectWorkflowViewModel.Review review = viewModel.review();
        String reviewStatus = ViewPanelSupport.status(review.status());
        String blocking = isUnknown(review.findingCounts().get(FindingSeverity.P0))
                || isUnknown(review.findingCounts().get(FindingSeverity.P1))
                ? "Blocking findings unknown" : "P0/P1 counts available";
        JPanel body = ViewPanelSupport.pageBody(new java.awt.GridLayout(0, 1, 0, 10));
        body.add(ViewPanelSupport.card("Review Gate", ViewPanelSupport.keyValueGrid(
                "Required", Boolean.toString(review.required()), "Reviewer Role", review.reviewerRole(),
                "Executor", review.executor(), "Status", reviewStatus,
                "Last Attempt", ViewPanelSupport.status(review.lastAttempt()),
                "Re-review", review.reReviewRequired() ? "Required" : "Not indicated",
                "P0", count(review, FindingSeverity.P0), "P1", count(review, FindingSeverity.P1),
                "P2", count(review, FindingSeverity.P2), "P3", count(review, FindingSeverity.P3))));
        if (review.status() != StockMainAction.devtools.workflow.domain.WorkflowTypes.ReviewStatus.COMPLETED) {
            body.add(ViewPanelSupport.emptyState("NOT REVIEWED / " + reviewStatus, blocking));
        }
        add(ViewPanelSupport.scroll(body), BorderLayout.CENTER);
        revalidate(); repaint();
    }

    private static String count(ProjectWorkflowViewModel.Review review, FindingSeverity severity) {
        return ViewPanelSupport.safe(review.findingCounts().get(severity));
    }

    private static boolean isUnknown(String value) {
        return value == null || value.isBlank() || "Unknown".equalsIgnoreCase(value);
    }
}
