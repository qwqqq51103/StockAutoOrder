package StockMainAction.devtools.workflow.adapter;

import StockMainAction.devtools.workflow.domain.AdapterResult;
import StockMainAction.devtools.workflow.parser.MarkdownArtifactParser;
import StockMainAction.devtools.workflow.parser.TomlArtifactParser;
import StockMainAction.devtools.workflow.reader.ArtifactReader;
import StockMainAction.devtools.workflow.registry.ArtifactReference;

import java.util.List;

public final class ProjectArtifactAdapter {
    private final SourceAdapterSupport support;

    public ProjectArtifactAdapter(ArtifactReader reader, MarkdownArtifactParser markdown, TomlArtifactParser toml) {
        support = new SourceAdapterSupport(reader, markdown, toml);
    }

    public AdapterResult<ProjectProjection> adapt(List<ArtifactReference> references) {
        AdapterResult<List<ParsedArtifact>> result = support.parse(references);
        return new AdapterResult<>(new ProjectProjection(result.value()), result.evidence(), result.warnings(), result.parseStatus());
    }

    public record ProjectProjection(List<ParsedArtifact> artifacts) {
        public ProjectProjection { artifacts = List.copyOf(artifacts); }
    }
}
