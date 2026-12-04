# Autonomous Swing QA Contract

## Runtime boundary

The implementation lives in `StockMainAction.devtools.uiqa` and is invoked by
`StockMainAction.uiqa.AutonomousSwingQaTest`. It is a test/devtools boundary;
the production entry point remains unchanged.

The runner sets `ui.preview=true`, uses the test classpath, creates components
on the EDT, and renders them into `BufferedImage`. It never calls the normal
market simulation entry point. Top-level `JFrame` and `JDialog` candidates are
skipped unless a `SwingUiPreviewProvider` explicitly supplies a side-effect-free
component.

## Automatic discovery

`SwingUiDiscovery` scans Java source without a hand-maintained screen registry.
Each candidate records:

- fully qualified class name and source path;
- `FRAME`, `DIALOG`, or `PANEL` kind;
- no-argument constructor and `main` signals;
- `invokeLater`, `setContentPane`, tab, split, card, and dialog signals;
- declared `setName` identities and direct constructor references.

`SwingUiImpactAnalyzer` combines `git diff HEAD`, staged changes, and untracked
files. Shared token/theme changes are `GLOBAL`; view/helper changes are
`SHARED`; other changes are `LOCAL`. The analyzer is intentionally conservative:
an over-inclusive candidate list is safer than missing a shared screen.

## Safe exploration

`SwingUiExplorer` walks the component tree and records a stable path from
`Component#getName` plus a class/index fallback. It observes controls and
records their metadata. It may select tabs, iterate `CardLayout` cards, move
split dividers, select a table row, and capture empty-table state. It does not
invoke arbitrary action listeners. Text matching classifies destructive or
transactional controls as `NEVER_CLICK`; an explicit preview dialog marker is
recorded as preview-only rather than clicked implicitly.

Viewport, layered, overlay, cell-renderer, glass-pane, and look-and-feel
implementation components are treated as special structures. The explorer
must not turn those implementation details into product screens.

## Artifact layout

Every run is written to `artifacts/ui-qa/run-NNN/`:

```text
ui-registry.json       static source candidates
affected-ui.json       changed files, inferred scope, affected candidates
ui-manifest.json       static registry plus runtime roots, controls, and states
ui-report.json         per-resolution geometry, component metrics, and issues
report.json            final machine-readable summary and regression deltas
before/                previous run after, or same-run initial pass
after/                 current rendered pass
```

The default resolution matrix is `1280x720`, `1366x768`, `1440x900`, and
`1920x1080`, plus positive minimum and preferred dimensions. A small minimum
size is retained as evidence even when it reveals a real clipping problem.
When a previous run exists, the runner loads its component summary, compares
root reachability and counts, and hashes PNGs by relative path. The report
distinguishes unchanged, changed, added, and removed screenshots from a
regression warning; a changed screenshot alone is evidence to review, not an
automatic failure.

## Repair loop

The agent may perform at most three loops:

1. Run the wrapper and identify concrete geometry or visual evidence.
2. Read representative PNGs with the image inspection tool and inspect JSON.
3. Apply only safe, in-scope repairs.
4. Recompile, rerun focused tests, rerun the wrapper, and read before/after PNGs.

No loop is allowed to silently change market, accounting, matching, strategy,
security, persistence, or information-boundary ownership. If a preview cannot
be created safely, the report must say `NO_SAFE_PREVIEW_ROOT` or
`NOT_AVAILABLE`; synthetic screenshots do not count as a successful product
preview.

## Evidence interpretation

`report.json` can be `PASS` while native review is `NOT_EXECUTED`; these are
different evidence levels. A nonzero layout issue count changes the overall
status to `WARNING`, even when screenshots were rendered. P0/P1 findings block
completion until repaired or explicitly escalated with residual risk.
