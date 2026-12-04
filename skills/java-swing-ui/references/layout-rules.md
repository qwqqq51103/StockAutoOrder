# Swing Layout Rules

## Preferred structure

Use layout managers to express semantic structure:

- `BorderLayout` for window shells and header/content/status bands.
- `GridBagLayout` for aligned label/field forms.
- `BoxLayout` for vertical or horizontal groups with controlled gaps.
- `GridLayout` only when cells genuinely share equal semantics.
- `CardLayout` for mutually exclusive views.
- `JSplitPane` for user-adjustable trading workspaces.
- `JScrollPane` around tables, text, lists, and detail feeds that can outgrow
  their viewport.

The formal trading pattern keeps chart space expandable while preserving a
usable order-book/order-entry sidebar. Detail tabs remain below the primary
workspace. A custom layout manager is valid when it owns a responsive semantic
relationship and exposes meaningful minimum/preferred sizes.

## Forbidden for new UI

Do not start new components with `setLayout(null)` or a collection of
`setBounds(...)` calls. Absolute coordinates do not adapt to font metrics, DPI,
localization, or window resizing.

The checker may report `setBounds` inside a custom `LayoutManager2`. That is a
manual-review item, not an automatic defect, when the bounds are calculated in
`layoutContainer`, the manager supplies minimum/preferred sizes, and tests cover
the responsive cases.

## Fixed dimensions

`setPreferredSize` and `setMinimumSize` are allowed when they communicate a
real constraint such as a 28px input field, a table header, a minimum sidebar,
or a formal window floor. Prefer a named `UiTokens` constant. A local literal
needs a short reason in the surrounding code or an existing component contract.

Avoid setting maximum sizes merely to force alignment. Let the parent layout
allocate free space unless the component is intentionally a compact control.

## Resize acceptance

For a player-facing screen, inspect at least the project's relevant minimum and
the desktop targets `1280x720`, `1366x768`, `1440x900`, and `1920x1080` when the
screen supports them. Check:

- P0 controls remain visible and usable.
- Chart, table, and scroll viewport receive the expandable area.
- Split-pane dividers remain draggable and do not collapse a required panel.
- Labels and buttons do not clip when fonts or text expand.
- Detail feeds scroll instead of growing the outer window indefinitely.
- A large window does not create unexplained empty bands or distort controls.

If the environment cannot create a native window, record the native visual
check as unexecuted and use hierarchy tests, layout-policy tests, minimum-size
assertions, and static review as the available evidence.

## Dialogs and windows

Construct and update Swing windows on the EDT. Prefer `pack()` plus explicit
minimum constraints for dialogs. Use `WindowSizing.fit`/`WindowSizing.apply`
for usable-screen-aware initial bounds. Do not let a fixed preferred size exceed
the usable screen or override a smaller user display.
