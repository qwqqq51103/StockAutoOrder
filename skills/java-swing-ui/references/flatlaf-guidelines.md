# FlatLaf and Theme Guidelines

## Single startup policy

`UiThemeBootstrap.installDefault()` is the startup entry point. The current
product default is dark FlatLaf with system Look-and-Feel fallback when FlatLaf
cannot be installed. Do not add a second startup LAF policy in a screen.

## Shared palette

Use `UiTokens` and `UiTokens.Palette` for surfaces, text, borders, inputs,
selection, semantic market colors, and typography. Use
`UiPresentationSupport.applyTree` when a player-facing subtree needs palette
application. Use `UiThemeManager` only through its existing compatibility
contract and keep UIManager defaults centralized.

Avoid per-window copies of RGB values, fonts, or Look-and-Feel mutation. A
chart renderer may need explicit series colors, but those colors should map to
the project semantic convention and remain readable in both themes.

## Theme changes

Apply theme changes on the EDT and call the existing component-tree update path.
Check tables, viewports, text fields, combo boxes, tabs, borders, disabled
states, and status messages after a theme change. Do not use a theme toggle as a
reason to modify market or account state.

## Dependencies

Do not add another UI framework or new FlatLaf dependency for a component that
the current Maven project can already support. If a dependency change is ever
needed, treat it as a separate scope decision with compile and runtime
evidence.
