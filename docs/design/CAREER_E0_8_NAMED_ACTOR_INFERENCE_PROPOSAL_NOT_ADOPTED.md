# Career E0-8 Named-Actor Inference Product Decision

## Status

`ADOPTED_BALANCED` (2026-11-17). The user selected the Balanced bundle and accepted delivery of the latest completed, confirmed public frame to Kevin before his next eligible model tick. E0-8 fixes Lin Guo-Xiong as the public inference subject and Kevin as the first actor who may misread the same behavior. The adopted values authorize E4.6 implementation; they do not authorize raw actor attribution, Career persistence, News, or UI.

## Proposed evidence boundary

- Use only detached Career-safe anonymous `ParticipantActivitySignal` / L1 public fact projections and confirmed public transition references. Signal attribution remains `UNKNOWN`.
- Never use Trader or actor-registry truth to score evidence, link observations across ticks, or answer the player. The roster may supply a neutral hypothesis label only.
- Do not feed raw `PublicMarketActivityEvent`, raw OrderBook/Transaction records, order or actor IDs, G-06 PLAYER attribution, or private participant data into the inference.
- Keep the player's manual hypotheses/research separate from a derived player-safe candidate, and keep Kevin's observation, belief, cursor, memory, and execution state actor-local. Neither side reads the other's state.
- Model tick runs before the same tick's public intelligence publication. The proposed safe input to Kevin is therefore the latest completed and confirmed public frame available before that tick; newly confirmed information arrives no earlier than the next eligible tick. Missing, incomplete, truncated, stale, or unconfirmed input means `UNAVAILABLE`/`INSUFFICIENT`, never a negative inference.
- Kevin may act only through his own Career Goal/Risk/OrderIntent/OrderBook route. Implementation must use a Kevin-only Career capability, not toggle the global Career Goal-aware migration flag. This proposal does not alter other actors, Sandbox/News policy, or guarantee an order or fill.

## Scoring convention used by the proposed presets

- Evidence is a bounded heuristic score, never a calibrated probability or identity confirmation.
- A qualifying anonymous signal contributes by strength: `WEAK=1`, `MODERATE=2`, `STRONG=3`; `LOW` evidence quality contributes zero. Count each activity type at most once per confirmed source tick.
- Candidate support uses repeated buy-side absorption/liquidity-provision evidence. Public evidence pointing away from that pattern subtracts the same strength score, but never proves another actor's identity.
- A candidate requires both the score threshold and the minimum distinct source ticks/activity types. Incomplete coverage does not lower the threshold or imply no activity.
- Kevin computes a separate actor-local score from the same confirmed public source. He may interpret repeated buy-side absorption plus a rising public price trend as breakout chasing; he does not receive the player's Lin candidate or research.

## Adopted initial-value bundle

Values are in logical ticks. One trading day has 1,200 ticks. Confidence labels describe evidence strength, not a probability.

| Parameter | Adopted Balanced value |
|---|---:|
| Rolling evidence window | 120 logical ticks |
| Lin candidate score threshold | 6 |
| Minimum distinct source ticks | 3 |
| Minimum activity types | 2 |
| Medium / strong evidence bands | 9 / 13 |
| No-support delay before decay | 60 logical ticks |
| Score decay after delay | −1 per 30 ticks |
| Kevin misread score threshold | 5 |
| Kevin rising-price confirmation window | 24 logical ticks |
| Minimum distinct ticks before Kevin can react | 2 |

For all bundles, the top band still says only “strong public evidence for a possible Lin pattern”; the system never says Lin is confirmed. Kevin's reaction is eligible when his separate score and rising-price condition pass, then his existing risk and order admission rules decide whether an intent proceeds.

## Adopted decision

The Balanced bundle is adopted as adjustable initial values, with Kevin receiving only the latest completed and confirmed frame before his next eligible tick. Keep the source list, grouping, duplicate suppression, expiry, and failure behavior in the E4 Phase acceptance criteria. Reopen this decision before adding raw per-order traces, same-tick delivery, calibrated probability, or direct actor attribution.
