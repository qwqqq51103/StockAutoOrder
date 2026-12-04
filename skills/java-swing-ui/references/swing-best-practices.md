# Swing Best Practices for StockMainAction

## Event Dispatch Thread

Create, mutate, and dispose Swing components on the EDT. Use
`UiThread.runOnEdt` or `SwingUtilities.invokeLater` at callback boundaries.
Do not use `invokeAndWait` from code that may already be on the EDT.

Do not run persistence, file I/O, model capture, query/command execution,
large calculations, or `Thread.sleep` on the EDT. Use the existing executor or
worker pattern and publish a typed result back to the EDT.

## Refresh cadence

High-frequency market callbacks must be coalesced or throttled. Prefer
`UiUpdateCoordinator`, `SwingUpdateCoalescer`, or the component's existing
bounded timer. Do not create one unbounded Swing timer per tick or append
unbounded history/components for every update.

When refreshing a table or chart, apply one coherent snapshot on the EDT. Avoid
clear-and-rebuild sequences that expose an empty intermediate frame unless the
component contract explicitly requires it.

## Lifecycle and session changes

Every worker, timer, listener, and scheduled callback needs an owner and a
close/dispose path. Formal screens use session/generation or binding-epoch
guards so an old snapshot cannot write into a newly loaded session. Closing a
screen must fail closed: no late UI mutation, no duplicate listener, and no
worker leak.

## Domain boundary

Use immutable query projections for view data and command gateways for actions.
The presentation layer formats and displays results; it does not decide
matching, settle accounts, create a second candle truth, or inspect private NPC
state.

## Testing

Prefer focused tests for formatter, view model, table model, layout policy,
minimum/preferred dimensions, coalescing, stale generation, close race, and
empty/error states. Maven Surefire runs headless tests, so those tests provide
engineering evidence but cannot prove native font metrics, mouse resizing, or
visual comfort.
