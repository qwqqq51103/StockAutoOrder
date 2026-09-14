package StockMainAction.devtools.workflow;

import StockMainAction.devtools.workflow.parser.*;
import StockMainAction.devtools.workflow.normalize.SecretRedactor;
import org.junit.Test;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.ParseStatus;
import static org.junit.Assert.*;

public class ArtifactParserTest {
    @Test
    public void centralizedMarkdownParserReadsKnownStructuresAndRedactsSecrets() {
        String markdown = "# Phase 9.4\n- **Status**: INCOMPLETE\n## Acceptance Criteria\n- [x] registry works\n"
                + "| Field | Value |\n| --- | --- |\n| token | token=secret-value |";
        ParsedMarkdown parsed = new MarkdownArtifactParser().parse(markdown);
        assertEquals(ParseStatus.PARSED, parsed.parseStatus());
        assertEquals("INCOMPLETE", parsed.metadata().get("status"));
        assertTrue(parsed.checklist().get(0).checked());
        assertTrue(parsed.tables().get(0).rows().get(0).get(1).contains("[REDACTED]"));
        assertFalse(parsed.tables().get(0).rows().get(0).get(1).contains("secret-value"));
    }

    @Test
    public void tomlUsesFormalParserAndReturnsOnlyAllowlistedFields() {
        ParsedToml parsed = new TomlArtifactParser().parse("model = \"gpt-test\"\nmodel_reasoning_effort = \"medium\"\napi_key = \"secret\"\n");
        assertEquals(ParseStatus.PARSED, parsed.parseStatus());
        assertEquals("gpt-test", parsed.allowedValues().get("model"));
        assertEquals("medium", parsed.allowedValues().get("model_reasoning_effort"));
        assertFalse(parsed.allowedValues().containsKey("api_key"));
        assertFalse(parsed.allowedValues().containsValue("secret"));
    }

    @Test
    public void malformedTomlIsNotGuessed() {
        ParsedToml parsed = new TomlArtifactParser().parse("model = [unterminated");
        assertEquals(ParseStatus.PARSE_ERROR, parsed.parseStatus());
        assertTrue(parsed.allowedValues().isEmpty());
    }

    @Test
    public void tomlRedactsPrefixedCredentialValuesAndKeepsMissingRoutingFieldsUnknown() {
        ParsedToml parsed = new TomlArtifactParser().parse(
                "role = \"planner\"\nname = \"client_secret = 'quoted secret'\"\naccess_token = \"hidden\"\n");
        assertEquals("client_secret = [REDACTED]", parsed.allowedValues().get("name"));
        assertFalse(parsed.allowedValues().containsKey("access_token"));
        assertFalse(parsed.allowedValues().containsKey("model"));
        assertFalse(parsed.allowedValues().containsKey("reasoning"));
        assertFalse(parsed.allowedValues().toString().contains("quoted secret"));
        assertFalse(parsed.allowedValues().toString().contains("hidden"));
    }

    @Test
    public void redactorCoversCompoundCredentialNames() {
        String redacted = SecretRedactor.redact(
                "OPENAI_API_KEY = \"compound-secret\" AWS_SECRET_ACCESS_KEY=\"access-secret\"");
        assertFalse(redacted.contains("compound-secret"));
        assertFalse(redacted.contains("access-secret"));
        assertTrue(redacted.contains("[REDACTED]"));
    }

    @Test
    public void markdownRequiresCompatibleClosingFence() {
        ParsedMarkdown parsed = new MarkdownArtifactParser().parse(
                "# Outside\n````java\n## Hidden\n- [x] hidden\n```\n## Still Hidden\n````\n## Visible\n");
        assertTrue(parsed.checklist().isEmpty());
        assertFalse(parsed.sections().containsKey("hidden"));
        assertTrue(parsed.sections().containsKey("visible"));
    }
}
