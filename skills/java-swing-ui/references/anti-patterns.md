# Swing Anti-patterns and Severity

Severity follows the project-wide scale: P0 Critical, P1 Major, P2 Minor,
P3 Suggestion.

| Severity | Examples | Expected action |
| --- | --- | --- |
| P0 | Career exposes NPC private truth; UI bypasses a core authority and changes domain state | Stop and repair before completion |
| P1 | Blocking I/O/calculation on EDT; stale/closed screen can mutate a new session; resize hides a P0 action; unbounded refresh can exhaust memory | Repair in the current scope or mark the phase blocked |
| P2 | New `null` layout/absolute positioning; duplicated theme tokens; table columns with no content policy; missing scroll/empty state; unsafe listener/timer ownership with limited impact | Repair when scoped; otherwise record follow-up |
| P3 | Inconsistent spacing or typography; missing tooltip for an unfamiliar icon; secondary hierarchy polish | Fix when cheap or record residual risk |

## Static checker signals

The bundled checker reports conservative signals for `setLayout(null)`,
`setBounds`, fixed sizing, direct RGB/font literals, `Thread.sleep`,
`invokeAndWait`, `setSize`, and oversized UI classes. A signal is evidence for
manual review, not a proof of a defect.

## Safe exceptions

- A custom `LayoutManager2` may call `setBounds` inside `layoutContainer`.
- A bounded chart renderer may use explicit series paint values.
- A named `UiTokens` dimension may be returned by `setPreferredSize` or
  `setMinimumSize`.
- Legacy surfaces may retain old patterns while a focused change avoids
  expanding their blast radius.

When keeping an exception, explain its ownership and resize/lifecycle behavior
in the review result. Never suppress an information-boundary or domain-owner
violation merely because the code is legacy.
