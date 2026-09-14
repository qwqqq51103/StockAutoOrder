package StockMainAction.devtools.workflow.parser;

import java.util.List;
import java.util.Map;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;

public record ParsedToml(Map<String, String> allowedValues, List<String> errors, ParseStatus parseStatus) {
    public ParsedToml {
        allowedValues = Map.copyOf(allowedValues == null ? Map.of() : allowedValues);
        errors = List.copyOf(errors == null ? List.of() : errors);
    }
}
