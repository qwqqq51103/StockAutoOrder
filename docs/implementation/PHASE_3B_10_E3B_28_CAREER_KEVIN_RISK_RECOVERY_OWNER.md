# Phase 3B.10 E3B.28：Career Kevin RiskRecoveryPolicy continuation owner

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Revision-1 detached owner snapshot 已實作；production compile、focused test 3/3 與獨立 implementation review `PASS_WITH_RESIDUAL` 均完成，DTO 路徑 P2 經文件 re-review `PASS` 關閉。Career save/load/restore/publish、E3C 與 gameplay mode 均維持關閉或原狀。

## Phase ID

`PHASE_3B_10_E3B_28_CAREER_KEVIN_RISK_RECOVERY_OWNER`

## Goal

為 Kevin coordinator、`KevinRiskPolicyAdapter` 與 `GoalAwareRetailExecutionStrategy` 共用的同一個 `RiskRecoveryPolicy` 建立 exact、immutable、owner-only capture，使未來 all-owner continuation 能保留原始 risk recovery episode state，而不改變目前決策。

## In Scope

- 新增固定 identity `CAREER_KEVIN_RISK_RECOVERY/PRIMARY`，綁定 `actor.kevin`／`RETAIL_INVESTOR:4`，revision 1；metadata 固定為 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。
- 一次捕捉 shared policy 的 `requiredStableTicks`、`maxPauseTicks`、`trackedGoalId`、`stableTicks`、`lastEvaluationTick` 及 nullable `lastEvaluation` 的所有欄位。
- 由同一 policy monitor 內複製原始值；不得 normalize、重算、推導或把 sentinel／nullable 值改成其他語義。若沿用 `RiskRecoveryPolicy.StateSnapshot`，必須以 source proof 證明它不改變任何可達值；否則新增只供 owner-copy 的 exact seam。
- 透過 trusted root → model lifecycle → Kevin coordinator → policy monitor 的 thread-bound、one-use、exact-bound capture authority；錯誤或重播 permit 必須在讀取 owner 前拒絕。
- 證明 goal-aware strategy 與 risk adapter 使用同一個 policy instance，且 owner capture 只保存一次。
- 更新 E3B ADR、owner inventory、`gaps.md`、Career E1–E4 主規格與 GDD §12 進度。

## Out of Scope

- 不改 `RiskRecoveryPolicy.evaluate()`、`reset()`、Risk／Goal／mode／tactical 決策、參數初值、tick、RNG、委託或帳務行為。
- 不改 E3B.20 NamedAgentRuntime Goal/mode owner、E3B.27 cadence/support/tactical owner，亦不納入 diagnostics、其他 NPC 或完整 Kevin state。
- 不新增一般 public raw getter、玩家 query、restore setter、all-owner frame、save/load/publish 或 persistence capability。
- 不改 Legacy／Sandbox、UI、News、OrderBook 或 E3A.7 raw-information gate。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`：E3B.28 RiskRecoveryPolicy owner addendum。
- `docs/architecture/adr-career-day-lifecycle-e0.md`：Career lifecycle／capture lock-order boundaries。
- `PHASE_3B_10_E3B_20_CAREER_NAMED_AGENT_RUNTIME_OWNER.md`：Goal/mode owner separation。
- `PHASE_3B_10_E3B_27_CAREER_KEVIN_CADENCE_SUPPORT_OWNER.md`：preceding Kevin owner; Risk is explicitly excluded there.

## Dependencies

- E3B.20 named runtime Goal/mode owner and E3B.27 Kevin cadence/support/tactical owner remain independent and already implemented.
- Trusted Career root, immutable Career identity, model lifecycle capture boundary and private `KevinGoalCoordinator` must be active and match the existing owner snapshot route.
- New Career currently defaults Kevin to `LEGACY`; this capture preserves an owner for exact continuation and does not claim the RiskRecoveryPolicy currently changes fresh Career gameplay.

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/agent/CareerKevinRiskRecoveryOwnerSnapshot.java` (new detached DTO)
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/RiskRecoveryPolicy.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
- Focused owner-capture test under `StockMainAction/src/test/java/StockMainAction/`
- E3B ADR, continuation owner inventory, `gaps.md`, Career E1–E4 master specification, GDD §12 and this Phase.

## Acceptance Criteria

1. The DTO has a fixed owner kind, revision, actor/participant binding, trusted origin and capture stamp; it contains no live root/model/actor/runtime/policy/permit reference.
2. All policy configuration and runtime fields are copied exactly, including nullable `lastEvaluation`, exact `trackedGoalId`, tick sentinel, and every `Evaluation` value. The copy does not use evaluation, reset, setter, normalization or reconstructed configuration.
3. Source evidence proves `KevinRiskPolicyAdapter` and `GoalAwareRetailExecutionStrategy` share the exact same policy instance and that capture reads it once under the accepted lock order.
4. Invalid/stale/cross-root/wrong-thread/replayed permits fail closed before policy field reads; every permit is revoked in `finally`.
5. Repeated capture does not change policy fields, Goal/mode, strategy, tick, RNG, orders, accounts or diagnostics; no OrderBook/account lock is acquired.
6. Legacy/Sandbox and current Career gameplay behavior remain unchanged. Career persistence remains `UNSUPPORTED`; E3C restore must recreate one policy instance shared by both consumers and combine it with the independently captured Goal/mode owner.
7. The focused test and production compile pass; the independent Reviewer finds no unresolved P0/P1. Full Maven suite, UI and stress testing are out of scope.
8. This Phase closes only one owner; it does not claim complete Kevin/NPC continuation, all-owner frame, E3C, Career persistence or playable-loop completion.

## Test Strategy

- Add one focused owner test class for exact non-empty state, null/sentinel state, immutable detached copy, no runtime mutation, shared-instance binding, and invalid/replayed authority.
- Run only that focused class and `mvn -q -DskipTests compile`; do not run the full Maven suite, UI or stress tests.
- Use source inspection to confirm capture call order, no gameplay call from capture, exact mode separation, and no new public player-facing query.

## Expected Evidence

- Source crosswalk for every field and every writer; exact identity proof for the shared policy instance.
- Focused test result, production compile result, scoped diff check and independent review.
- Updated owner inventory identifies the DTO as owner-only, `UNKNOWN_UNPROVEN`／`INCOMPLETE`, and not connected to all-owner frame or storage.

### Exact raw-state source proof

- `RiskRecoveryPolicy.StateSnapshot` is not used as the owner-copy intermediate: its constructor strips `trackedGoalId` and rejects negative `stableTicks`.
- `evaluate()` increments `stableTicks` and writes `lastEvaluationTick` before constructing `Evaluation`; `Evaluation` rejects a negative counter. If the increment overflows, the policy can retain that partially updated raw state while the evaluation call fails. The owner path now uses package-private `captureOwnerState()` under the same policy monitor and the DTO preserves that raw counter.
- Normal `trackedGoalId` writers initialize it to empty, use `requireNonBlank(...).strip()` during evaluation, and accept only the normalized `StateSnapshot` value on restore. The exact seam still copies the field directly and does not depend on normalization.

## Risks

- Reusing the normalized `StateSnapshot` without reachability proof could silently change raw state.
- Capturing through both consumer references could duplicate one mutable owner or observe inconsistent state.
- Capturing while holding policy and then acquiring coordinator/model locks could introduce lock inversion.
- This owner-only capture does not itself make Career playable or persist any state.

## Rollback

Remove only the new DTO, capture permits/seams, focused test and this Phase's progress references. Do not change live policy state, decision logic, Career storage latch or existing E3B.20/.27 owners.

## Open Questions

- No product values remain open. If source inspection finds the policy is not a single shared instance, a writer outside model lifecycle, or a lock order that cannot follow root → model → coordinator → policy, stop and reopen the Architecture Decision before implementation continues.

## Implementer Boundary

Modify only the files and documentation listed above. Preserve all pre-existing dirty and untracked work. Do not add restore/persistence integration or change gameplay behavior.


## Implementation Evidence (2026-11-16)

- Added the detached revision-1 owner DTO and exact synchronized raw-copy seam; the capture reads the coordinator's single policy reference shared by the strategy and adapter.
- Production compile passed with `mvn -q -DskipTests compile`.
- Focused test passed 3/3 with `mvn -q -Dtest=GameSessionRuntimeCareerKevinRiskRecoveryOwnerSnapshotTest test`, including a raw negative counter fixture and cross-root/replay rejection.
- Independent implementation review returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1; it found one P2 DTO-path error, corrected it, and docs-only re-review returned `PASS` with no unresolved P0–P3. Full Maven, dynamic lock/permit interleavings, live multi-day Career behavior, Legacy/Sandbox parity, all-owner consistency and dirty-tree phase attribution remain unverified.
- This slice does not enable gameplay mode, Career storage, restore, all-owner continuation, E3C, E4 or UI; overall Career remains not playable.
