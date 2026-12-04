# Swing Component Rules

## Forms and actions

Use an aligned form layout for labels and fields. Keep BUY/SELL and
LIMIT/MARKET state visually explicit; disable or clear fields that are not
valid for the selected order type. Show estimates as estimates, never as a
guaranteed execution price.

Primary actions should be visually distinct but use the shared palette and
consistent height. Secondary, destructive, disabled, busy, rejected, and
success states need readable text. Familiar actions may use icons, but an
unfamiliar icon needs a tooltip or accessible name.

## Tables

Use `UiTableSupport.configure` for formal/player-facing tables unless a
component contract documents why it cannot. The current shared policy provides
24px rows, 26px headers, a sorter, non-reorderable headers, compact spacing,
hidden grid lines, and right-aligned monospaced numeric columns.

Choose column widths by content rather than averaging every column:

- identifiers and short status: compact;
- names: moderate;
- descriptions and intelligence text: expandable;
- price, quantity, percentage, and dates: stable numeric widths;
- actions: compact and discoverable.

Check selection, empty state, stale/loading state, sorting, scroll behavior,
renderer alignment, and keyboard focus. Do not hide important state in color
alone.

## Tabs and scroll regions

Use tabs for related P1/P2 detail views that do not all need to be visible at
once. Keep the primary market, player, and trading actions in the main
workspace. Wrap variable-length text and history in a scroll pane with a
bounded data window.

## Charts

Chart panels consume the existing immutable presentation projection. They do
not rebuild authoritative candle history from trades, price labels, or UI state.
Keep chart presentation bounded and preserve the last valid dataset when a
refresh projection is invalid.

## Feedback and empty states

Prefer in-place status feedback for routine market activity. Use a modal dialog
only when the player must confirm or resolve a consequential action. State
messages should identify whether data is loading, unavailable, stale, rejected,
failed, or successful.

## Information boundary

Formal/Career tables and tooltips may show public market facts, public actor
descriptions, the player's own account/orders/trades, and typed operation
results. They must not display private NPC goal, belief, strategy, memory,
relationship, portfolio, future intent, or debug truth. Sandbox truth belongs in
an explicitly gated debug surface.
