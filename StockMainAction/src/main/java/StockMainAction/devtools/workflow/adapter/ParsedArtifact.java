package StockMainAction.devtools.workflow.adapter;

import StockMainAction.devtools.workflow.parser.ParsedMarkdown;
import StockMainAction.devtools.workflow.parser.ParsedToml;
import StockMainAction.devtools.workflow.reader.RawArtifact;
import StockMainAction.devtools.workflow.registry.ArtifactReference;

public record ParsedArtifact(ArtifactReference reference, RawArtifact raw,
                             ParsedMarkdown markdown, ParsedToml toml) { }
