# Swing Visual Review

## Review levels

### Native review

When the environment can launch and control the native Swing application:

1. Start the application through its normal entry point.
2. Open the modified screen and let its initial data settle.
3. Inspect the relevant minimum size plus `1280x720`, `1440x900`, and
   `1920x1080` where supported.
4. Resize and drag split-pane dividers. Check clipping, overlap, alignment,
   whitespace, scroll position, table readability, focus, and disabled/busy
   states.
5. Check light/dark theme if the screen supports both.

Record screenshots or a reproducible manual observation when available.

### Autonomous offscreen review

The default engineering path is the project-local autonomous runner:

```text
powershell -ExecutionPolicy Bypass -File skills/java-swing-ui/scripts/run_autonomous_swing_qa.ps1
```

It discovers candidate roots, renders without showing a native window, explores
tabs/splitters/tables, and writes `artifacts/ui-qa/run-NNN/`. Read a default
resolution PNG, a minimum or preferred-size PNG, and at least one generated
state PNG with the image inspection tool. Also read `report.json` and
`ui-report.json`; generated files alone are not visual acceptance.

The offscreen path is the primary visual QA because it is deterministic and
does not require the production simulation. A nonzero inspector issue count is
a warning or failure to review, not a reason to ignore the screenshot.

### Engineering-only review

If the autonomous runner cannot compile or create a safe preview root, run the
static checker, focused unit/layout tests, and compile as appropriate. Explicitly
report the missing evidence (`Visual QA: NOT AVAILABLE` or `NO_SAFE_PREVIEW_ROOT`);
do not promote component construction alone to visual acceptance.

Native window control remains a separate evidence level. Report
`Native: NOT EXECUTED` when the production window was not safely launched.

## Small-screen validation case

`OrderEntryPanel` is the default small existing screen for validating this
Skill. Review its `BorderLayout` shell, `GridBagLayout` form, tokenized field
height, order-type enablement, estimate/status feedback, busy state, and EDT
callbacks. Its fixed field width is a form usability constraint and should be
reviewed rather than blindly removed.

## Checklist

- Layout hierarchy has no accidental overlap or clipped primary action.
- P0 market/player/order controls remain reachable at the minimum size.
- Tables and text feeds scroll and retain bounded data.
- Labels, numeric values, buttons, and status messages have clear hierarchy.
- Resize behavior preserves semantic proportions and user-adjustable dividers.
- Focus, keyboard navigation, disabled, busy, empty, stale, error, and success
  states are coherent.
- Career data does not leak Sandbox/debug truth.
- No late worker/listener callback mutates a closed or stale screen.
