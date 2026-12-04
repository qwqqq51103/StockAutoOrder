# StockMainAction Swing Design System

This reference records the current project baseline. It supports incremental
UI work; it is not permission to rewrite legacy screens or to introduce a new
UI framework.

## Tokens

The primary source is `StockMainAction.view.ui.UiTokens`.

| Concern | Current token/policy |
| --- | --- |
| Spacing | `4 / 8 / 12 / 16 / 24` (`SPACE_1` through `SPACE_5`) |
| Form field height | `FIELD_HEIGHT = 28` |
| Table row height | `TABLE_ROW_HEIGHT = 24`; compact row `22` |
| Table header height | `TABLE_HEADER_HEIGHT = 26` |
| Account summary | `ACCOUNT_SUMMARY_HEIGHT = 58` |
| Formal minimum | `FORMAL_MIN_WIDTH = 1120`, `FORMAL_MIN_HEIGHT = 720` |
| Body font | Microsoft JhengHei, plain 13 |
| Section font | body font, bold 14 |
| Market value | body font, bold 18 |
| Numeric font | Monospaced, plain 13 |

Use the named constants in new formal/player-facing components. If a legacy
screen has different dimensions, preserve it unless the task explicitly owns
that migration.

## Semantic colors

The project uses Taiwan market convention: market rise/buy is red and market
fall/sell is green. The canonical names are `MARKET_UP`, `MARKET_DOWN`,
`MARKET_NEUTRAL`, `INFO`, `SUCCESS`, `WARNING`, and `ERROR`.

Surface, text, border, input, elevated, selection, and muted text colors come
from `UiTokens.Palette` and its light/dark defaults. Use the semantic name or
palette value rather than repeating RGB literals in each component.

Color never carries meaning alone. Pair it with a sign, label, direction word,
icon, or other accessible text. Do not reuse market red/green for unrelated
error, actor, or debug meanings without an explicit semantic token.

## Hierarchy

For the formal trading workspace, the stable visual order is:

1. Header: market summary and player's own summary.
2. Main workspace: chart, order book, and order entry.
3. Detail tabs: account/position, working orders, trades, public market
   intelligence, and public participants.
4. Status: operation result, public event, stale/loading/error feedback.

Career P0 information is price/chart, order book/tape, player's own position and
order entry, important public actor activity, and market intelligence. News,
actor detail, working orders, risk, hypotheses, history, and research are
progressive-disclosure surfaces.

## Density and dimensions

The app is a desktop trading terminal. Favor compact, scannable groups over
large dashboard cards and decorative whitespace. MainView's current legacy
baseline is `1600x900` with minimum `1100x700`; the formal right sidebar uses a
preferred width near `320` and a minimum near `300`. These are constraints to
verify, not universal values for every dialog.

Use `WindowSizing` for screen-aware initial sizing. Use `pack()` for dialogs
whose content determines their size, and cap a dialog to usable screen bounds.

## States

Every data-heavy component should have a deliberate empty, loading, stale,
error, and disabled state where the workflow can reach it. A missing snapshot is
not permission to display raw model state or to invent a success value.
