package StockMainAction.devtools.workflow.parser;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;

public record ParsedMarkdown(String title, Map<String, List<String>> sections,
                             Map<String, String> metadata, List<ChecklistItem> checklist,
                             List<MarkdownTable> tables, ParseStatus parseStatus) {
    public ParsedMarkdown {
        title = title == null ? "" : title;
        Map<String, List<String>> sectionCopy = new LinkedHashMap<>();
        (sections == null ? Map.<String, List<String>>of() : sections)
                .forEach((key, value) -> sectionCopy.put(key, List.copyOf(value)));
        sections = Map.copyOf(sectionCopy);
        metadata = Map.copyOf(metadata == null ? Map.of() : metadata);
        checklist = List.copyOf(checklist == null ? List.of() : checklist);
        tables = List.copyOf(tables == null ? List.of() : tables);
    }

    public record ChecklistItem(boolean checked, String text, int line, String section) {
        public ChecklistItem(boolean checked, String text, int line) {
            this(checked, text, line, "root");
        }
    }
    public record MarkdownTable(List<String> headers, List<List<String>> rows, int line, String section) {
        public MarkdownTable(List<String> headers, List<List<String>> rows, int line) {
            this(headers, rows, line, "root");
        }

        public MarkdownTable {
            headers = List.copyOf(headers);
            rows = rows.stream().map(List::copyOf).toList();
            section = section == null || section.isBlank() ? "root" : section;
        }
    }
}
