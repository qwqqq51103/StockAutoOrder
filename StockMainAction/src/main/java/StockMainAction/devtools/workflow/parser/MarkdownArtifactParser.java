package StockMainAction.devtools.workflow.parser;

import StockMainAction.devtools.workflow.normalize.SecretRedactor;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;

public final class MarkdownArtifactParser {
    private static final Pattern HEADING = Pattern.compile("^(#{1,6})\\s+(.+?)\\s*$");
    private static final Pattern CHECKLIST = Pattern.compile("^\\s*[-*]\\s+\\[([ xX])]\\s+(.+)$");
    private static final Pattern METADATA = Pattern.compile("^\\s*[-*]?\\s*\\*{0,2}([^:：]{1,80})\\*{0,2}\\s*[:：]\\s*(.+)$");
    private static final Pattern FENCE = Pattern.compile("^\\s*(`{3,}|~{3,})(.*)$");

    public ParsedMarkdown parse(String text) {
        if (text == null) return new ParsedMarkdown("", Map.of(), Map.of(), List.of(), List.of(), ParseStatus.PARSE_ERROR);
        String[] lines = text.split("\\R", -1);
        String title = "";
        String currentSection = "root";
        Map<String, List<String>> sections = new LinkedHashMap<>();
        Map<String, String> metadata = new LinkedHashMap<>();
        List<ParsedMarkdown.ChecklistItem> checklist = new ArrayList<>();
        List<ParsedMarkdown.MarkdownTable> tables = new ArrayList<>();
        sections.put(currentSection, new ArrayList<>());
        char fenceCharacter = 0;
        int fenceLength = 0;

        for (int i = 0; i < lines.length; i++) {
            String line = SecretRedactor.redact(lines[i]);
            String trimmed = line.trim();
            Matcher fence = FENCE.matcher(line);
            if (fenceCharacter != 0) {
                if (isClosingFence(fence, fenceCharacter, fenceLength)) {
                    fenceCharacter = 0;
                    fenceLength = 0;
                }
                continue;
            }
            if (fence.matches()) {
                String marker = fence.group(1);
                fenceCharacter = marker.charAt(0);
                fenceLength = marker.length();
                continue;
            }
            Matcher heading = HEADING.matcher(line);
            if (heading.matches()) {
                currentSection = normalizeHeading(heading.group(2));
                sections.computeIfAbsent(currentSection, ignored -> new ArrayList<>());
                if (title.isEmpty() && heading.group(1).length() == 1) title = heading.group(2).trim();
                continue;
            }
            Matcher check = CHECKLIST.matcher(line);
            if (check.matches()) checklist.add(new ParsedMarkdown.ChecklistItem(!check.group(1).isBlank(),
                    check.group(2).trim(), i + 1, currentSection));
            Matcher field = METADATA.matcher(line);
            if (field.matches()) metadata.putIfAbsent(normalizeHeading(field.group(1)), field.group(2).trim());
            if (isTableHeader(lines, i)) {
                List<String> headers = cells(line);
                List<List<String>> rows = new ArrayList<>();
                int start = i + 1;
                i += 2;
                while (i < lines.length && lines[i].trim().startsWith("|")) {
                    rows.add(cells(SecretRedactor.redact(lines[i]))); i++;
                }
                i--;
                tables.add(new ParsedMarkdown.MarkdownTable(headers, rows, start, currentSection));
                continue;
            }
            if (!line.isBlank()) sections.get(currentSection).add(line.trim());
        }
        ParseStatus status = title.isEmpty() && sections.values().stream().allMatch(List::isEmpty)
                ? ParseStatus.PARTIAL : ParseStatus.PARSED;
        return new ParsedMarkdown(title, sections, metadata, checklist, tables, status);
    }

    private static boolean isClosingFence(Matcher fence, char character, int minimumLength) {
        if (!fence.matches()) return false;
        String marker = fence.group(1);
        if (marker.charAt(0) != character || marker.length() < minimumLength) return false;
        return marker.chars().allMatch(value -> value == character) && fence.group(2).trim().isEmpty();
    }

    private static boolean isTableHeader(String[] lines, int index) {
        if (index + 1 >= lines.length || !lines[index].trim().startsWith("|")) return false;
        return lines[index + 1].trim().matches("^\\|?\\s*:?-{3,}.*");
    }

    private static List<String> cells(String line) {
        String body = line.trim();
        if (body.startsWith("|")) body = body.substring(1);
        if (body.endsWith("|")) body = body.substring(0, body.length() - 1);
        return java.util.Arrays.stream(body.split("\\|", -1)).map(String::trim).toList();
    }

    public static String normalizeHeading(String heading) {
        return heading.replace("**", "").trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }
}
