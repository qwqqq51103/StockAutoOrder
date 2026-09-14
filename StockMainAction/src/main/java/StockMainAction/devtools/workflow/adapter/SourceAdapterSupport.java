package StockMainAction.devtools.workflow.adapter;

import StockMainAction.devtools.workflow.domain.AdapterResult;
import StockMainAction.devtools.workflow.domain.EvidenceRecord;
import StockMainAction.devtools.workflow.domain.SnapshotWarning;
import StockMainAction.devtools.workflow.parser.MarkdownArtifactParser;
import StockMainAction.devtools.workflow.parser.ParsedMarkdown;
import StockMainAction.devtools.workflow.parser.ParsedToml;
import StockMainAction.devtools.workflow.parser.TomlArtifactParser;
import StockMainAction.devtools.workflow.reader.ArtifactReader;
import StockMainAction.devtools.workflow.reader.RawArtifact;
import StockMainAction.devtools.workflow.registry.ArtifactReference;

import java.util.ArrayList;
import java.util.List;
import static StockMainAction.devtools.workflow.domain.WorkflowTypes.*;

final class SourceAdapterSupport {
    private final ArtifactReader reader;
    private final MarkdownArtifactParser markdownParser;
    private final TomlArtifactParser tomlParser;

    SourceAdapterSupport(ArtifactReader reader, MarkdownArtifactParser markdownParser, TomlArtifactParser tomlParser) {
        this.reader = reader; this.markdownParser = markdownParser; this.tomlParser = tomlParser;
    }

    AdapterResult<List<ParsedArtifact>> parse(List<ArtifactReference> references) {
        List<ParsedArtifact> parsed = new ArrayList<>();
        List<EvidenceRecord> evidence = new ArrayList<>();
        List<SnapshotWarning> warnings = new ArrayList<>();
        ParseStatus aggregate = ParseStatus.PARSED;
        for (ArtifactReference reference : references) {
            AdapterResult<RawArtifact> read = reader.read(reference);
            evidence.addAll(read.evidence()); warnings.addAll(read.warnings());
            if (read.value() == null) { aggregate = weaker(aggregate, read.parseStatus()); continue; }
            if (isToml(reference)) {
                ParsedToml toml = tomlParser.parse(read.value().text());
                parsed.add(new ParsedArtifact(reference, read.value(), null, toml));
                evidence.add(parserEvidence(reference, read.value(), toml.parseStatus()));
                aggregate = weaker(aggregate, toml.parseStatus());
                if (toml.parseStatus() == ParseStatus.PARSE_ERROR)
                    warnings.add(new SnapshotWarning(WarningSeverity.WARNING, "TOML_PARSE_ERROR",
                            "Registered TOML artifact could not be parsed", List.of("evidence:" + reference.id())));
            } else {
                ParsedMarkdown markdown = markdownParser.parse(read.value().text());
                parsed.add(new ParsedArtifact(reference, read.value(), markdown, null));
                evidence.add(parserEvidence(reference, read.value(), markdown.parseStatus()));
                aggregate = weaker(aggregate, markdown.parseStatus());
            }
        }
        return new AdapterResult<>(List.copyOf(parsed), evidence, warnings, aggregate);
    }

    private static boolean isToml(ArtifactReference reference) {
        if (reference.resolvedPath() != null && reference.resolvedPath().getFileName().toString().toLowerCase().endsWith(".toml"))
            return true;
        if (reference.expectedPath() != null && reference.expectedPath().getFileName().toString().toLowerCase().endsWith(".toml"))
            return true;
        return switch (reference.artifactType()) {
            case GLOBAL_CONFIG, PROJECT_CONFIG, AGENT_CONFIG, RUNTIME_ROUTING -> true;
            default -> false;
        };
    }
    private static EvidenceRecord parserEvidence(ArtifactReference reference, RawArtifact raw, ParseStatus status) {
        return new EvidenceRecord("evidence:" + reference.id() + ":parse", "ARTIFACT_PARSE",
                "PARSER", raw.sourcePath().toString(), reference.id(), reference.provenance(), status,
                EvidenceVerificationStatus.NOT_VERIFIED, raw.observedAt(), null, "",
                status == ParseStatus.PARSED ? "Registered artifact parsed" : "Registered artifact parse result: " + status,
                List.of());
    }
    private static ParseStatus weaker(ParseStatus current, ParseStatus next) {
        return rank(next) > rank(current) ? next : current;
    }

    private static int rank(ParseStatus status) {
        return switch (status) {
            case PARSE_ERROR -> 6;
            case UNAVAILABLE -> 5;
            case UNSUPPORTED -> 4;
            case MISSING -> 3;
            case PARTIAL -> 2;
            case UNKNOWN -> 1;
            case PARSED -> 0;
        };
    }
}
