# Phase：E3B.26 Career Black Shark Belief owner

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Architect 已複審 E3B.26 addendum 與六項 bounded source gates。Owner-only DTO、capture seam、root/model permits 已接線，production compile 通過；一般 Reviewer 與 Terra Max 獨立 source review 均為 `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2。AC6 field-level crosswalk、AC8–10 結果對照、gaps.md 敘述與同步方法文字均已修正並複審。動態 alias、permit replay、lock interleaving、非空 owner state、failure injection、diagnostics continuation、cross-owner 一致性、Legacy/Sandbox parity 與累積工作樹完整 diff 歸屬仍未驗證，保留為 residual；若發現 trusted Career instance 有 repo 可達 mutable alias，立即停止並重開架構判定。

## Bounded Source Gate Crosswalk (static)

| Gate | Static evidence | Result / limitation |
|---|---|---|
| Trusted root and Career alias | `GameSessionRuntime.createCareer()` uses the trusted history bootstrap (`GameSessionRuntime.java:2655-2685`); `currentModel()` rejects information-restricted sessions (`:2696-2707`). `StockMarketModel.getBlackSharkRuntimeForVerification()` calls `rejectCareerNpcOwnerAlias()` (`StockMarketModel.java:7736-7738,8177-8181`). | PASS for repo public root/model routes. A stale pre-root or repo-external reference remains a residual; if a trusted Career instance exposes a reachable mutable alias during implementation, stop and reopen. |
| Belief field writers | Runtime fields are private (`BlackSharkBeliefRuntime.java:41-54`); mutators (`requestMode`, `applyModeAtTick`, `observePreDecision`, own-submission/fill/queue, settlement, restore) are synchronized on that runtime (`:87-322`). Career ticks hold model lifecycle (`StockMarketModel.java:5059-5090`), and committed-trade publication checks the same-thread lifecycle and receipt (`:6902-6945`). Engine is private and exact capture is synchronized (`ActorBeliefEngine.java:100-115`). | PASS for repository source routes and the existing model capture cut. No new writer or alias is added by this Phase. |
| Restore / lock order | Root operations hold root lifecycle before `withRootModelLifecycleLocked()` (`GameSessionRuntime.java:4195-4238`); model owner capture holds `simulationLifecycleLock` before child calls (`StockMarketModel.java:10264-10339`). `assertRestoreMutationAllowed()` is non-blocking: it checks `Thread.holdsLock(simulationLifecycleLock)` and rejects any non-RESTORING or root-owned model (`StockMarketModel.java:9107-9118`). | PASS for static lock design: root → model → runtime monitor → engine monitor; reverse restore route fails fast. Dynamic interleaving is unverified. |
| Mode / identity / News | Model mode cache defaults to `BELIEF_OFF` (`StockMarketModel.java:237`); Career setter uses actor-configuration admission (`:7672-7681`). Bootstrap binds `actor.black_shark_capital` to the FOREIGN adapter (`:4844-4860`); the named-agent validator checks the wrapper against `institutionalInvestors.get(0)` and FOREIGN identity (`:10646-10680`). Career Event/News owner capture requires `CAREER_EVENT_ISOLATION` with no News/Event runtimes or latched state (`:9330-9355`). | PASS with fail-closed checks in new capture: model cache, runtime requested mode and runtime active mode must all be `BELIEF_OFF`; verify exact actor object binding to `institutionalInvestors.get(0)` and participant identity; preserve actual `processedNewsIds`; do not enable News. |
| Diagnostics exclusion | `reportedBeliefDuplicateUpdateCount` only forwards Belief duplicate metrics to Goal diagnostics (`BlackSharkRuntime.java:181-201`); the diagnostic APIs are hidden by Career alias guards and are not read by decision selection. | PASS for non-decision diagnostics scope. Full diagnostics continuation remains a residual. |
| Failure representation | `observePreDecision()` drains `nextTickExecutions` before subsequent extraction/capacity work (`BlackSharkBeliefRuntime.java:151-168`). Capture must copy current values as they stand and must not reconstruct lost observations or assert the model tick was all-or-nothing. | PASS for representing the current owner cut; queue loss on an earlier failed observation is not reconstructed. Dynamic failure injection is unverified. |

Architect source-gate review: six gates accepted on 2026-11-15; no unresolved P0/P1. These are source-only findings; they do not prove runtime permit replay, external alias absence, or concurrent lock behavior. No tests were run; production compile passed on the final source after correcting the package and identity accessor references.

### Field-level source crosswalk (static)

| Authoritative field | Writer(s) | Reader(s) | Monitor / Career admission | DTO destination |
|---|---|---|---|---|
| Engine continuation: policies, update cursors/counters and belief entries | Constructor fixes policies/state (`ActorBeliefEngine.java:32-37`); `updateAtMostOnce*()` updates belief state; reset and restore-only writers are `reset()`, `restoreState()` and `restoreContinuationState()` (`:40-90,117-231`). | Subsequent updates and `currentView()` derive snapshots from the same state (`:53-98`); exact copy uses `captureContinuationState()` (`:100-110`). | Runtime calls run under the synchronized `BlackSharkBeliefRuntime` monitor; engine operations/capture are synchronized. Career capture holds root then model lifecycle and reaches runtime→engine in that order. | `RuntimeState.engineState` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `actorId`, `maxBeliefEntries`, `maxContributorsPerKey` | Constructor assigns fixed identity and capacities (`BlackSharkBeliefRuntime.java:57-84`). | Observation identity checks, capacity/update policy and diagnostic snapshots (`:129-140,223-227,330-334`). | Immutable after construction; capture validates fixed Black Shark identity under trusted root/model capture permits. | `RuntimeState.actorId`, `maxBeliefEntries`, `maxContributorsPerKey` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `activeMode` / `requestedMode` | `requestMode()` and `applyModeAtTick()`; restore-only continuation also assigns both (`BlackSharkBeliefRuntime.java:87-110,269-270`). | Mode getters, `updatesBelief()`, and runtime capture (`:112-115,245-252,330-334`). | Runtime monitor; Career model mode setter uses actor-configuration admission, and tick applies the requested mode within model lifecycle (`StockMarketModel.java:7672-7681,5059-5090`). | Separate `RuntimeState.activeMode` and `requestedMode` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Model cached `blackSharkBeliefRuntimeMode` | Default/initialization and Career configuration setters (`StockMarketModel.java:237,3243,7672-7681`). | Bootstrap request, mode query, capture guard and returned snapshot (`:4860,7657-7669,10281-10339`). | Career setter is actor-configuration admitted; capture holds model lifecycle plus root/model permits and requires `BELIEF_OFF`. | Snapshot `modelCachedMode` (`CareerBlackSharkBeliefOwnerSnapshot.java:87-110`). |
| Runtime `lastView` | `observePreDecision()` stores the update result; reset and restore-only paths can replace it (`BlackSharkBeliefRuntime.java:127-176,256-281,319-327`). | `currentView()` and `observePreDecision()` return it when no update occurs (`:141,229`). | Runtime monitor; normal Career observation is inside model TICK lifecycle. Restore-only writes require restore authorization and are not part of this capture route. | Detached `RuntimeState.lastView` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59,128-144`). |
| Runtime `lastEvidence` | `observePreDecision()` stores the exact evidence list; reset/restore-only paths replace it (`BlackSharkBeliefRuntime.java:127-176,256-281,319-327`). | No other production behavior read was found in this source owner; the exact capture seam reads it directly (`:245-252`). | Runtime monitor; normal writer is within the model TICK lifecycle. | `RuntimeState.lastEvidence` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `lastObservationTick` | Successful `observePreDecision()`, reset, and restore-only path (`BlackSharkBeliefRuntime.java:127-176,256-281,319-327`). | Rejects backward/duplicate observations and feeds capture (`:142-150,245-252`). | Runtime monitor; Career observations are TICK-admitted; restore-only path remains separate. | `RuntimeState.lastObservationTick` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `lastSubmissionObservationTick` | `recordOwnSubmission()`, reset, and restore-only path (`BlackSharkBeliefRuntime.java:182-196,256-281,319-327`). | Suppresses duplicate submission observations at the same tick and feeds capture (`:187-192,245-252`). | Runtime monitor; Career order submission follows the existing model command path; committed-fill observations are published through the receipt/lifecycle path. | `RuntimeState.lastSubmissionObservationTick` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `currentTickExecutions` | `recordOwnSubmission()`, `recordSettledFill()`, and `queueOwnExecution()` append through `queueInternal()`; `onAfterSettlement()` removes/moves entries; restore clears/refills, reset clears, and `trimQueue()` may drop entries (`BlackSharkBeliefRuntime.java:182-220,256-281,305-327`). | `onAfterSettlement()` consumes the current queue; diagnostics and capture read its contents (`:214-227,245-252`). | Runtime monitor; submission and committed-fill routes use the existing model command and trade-receipt lifecycle boundaries. | Ordered `RuntimeState.currentTickExecutions` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `nextTickExecutions` | `onAfterSettlement()` appends moved entries; `observePreDecision()` clears after copying; restore clears/refills, reset clears, and `trimQueue()` may drop entries (`BlackSharkBeliefRuntime.java:127-168,214-220,256-281,305-327`). | `observePreDecision()` consumes the copied queue before evidence extraction; capture copies the current contents (`:151-168,245-252`). | Runtime monitor; Career tick/settlement uses model lifecycle. Capacity failure after the queue is drained is represented as the current raw state, not reconstructed. | Ordered `RuntimeState.nextTickExecutions` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |
| Runtime `processedNewsIds` | `observePreDecision()` commits delivered IDs after a nonduplicate update; restore-only path clears them (`BlackSharkBeliefRuntime.java:127-176,256-281`). | Duplicate filtering and capacity check in observation; capture copies current membership (`:158-168,245-252`). | Runtime monitor; Career News remains disabled by the E3B.R2 policy gate; IDs are copied as actual state, not inferred from mode. | `RuntimeState.processedNewsIds` (`CareerBlackSharkBeliefOwnerSnapshot.java:47-59`). |

The runtime source owner has no public mutable field access. Public mutator/capture entrypoints used here are synchronized; private queue/reset helpers execute while their calling entry holds the runtime monitor. Career-reachable writer routes are bounded by the existing root/model lifecycle, command, actor-configuration or committed-trade admission paths cited above. Repo-external aliases and dynamic lock interleavings remain unverified residuals.

## Phase ID 與 Goal

- **Phase ID：**`PHASE_3B_10_E3B_26_CAREER_BLACK_SHARK_BELIEF_OWNER`
- **Goal：**為 trusted Career 的 Black Shark 建立 detached、owner-only Belief snapshot，固定綁定 `actor.black_shark_capital`／`INSTITUTIONAL:FOREIGN:1`，保存實際狀態原值，不改變 Belief、News 或交易行為。

## In Scope

Architecture addendum 與 source gates 已複審通過；限本 owner-only scope：

1. 新增 `CAREER_BLACK_SHARK_BELIEF/PRIMARY` revision 1 immutable owner DTO，固定單一 `PRESENT` slot。
2. 建立 root permit＋model 核發的 actor child permit，沿 root→model→BeliefRuntime→ActorBeliefEngine 擷取；engine 沿用既有 synchronized seam，不新增 engine permit。
3. 逐欄保存下列 authoritative raw state，不正規化、不推導、不修補：
   - `ActorBeliefEngine.captureContinuationState()` 回傳的實際完整 continuation state 與 policies。
   - Belief runtime 的 actor ID、active/requested modes、`maxBeliefEntries`、`maxContributorsPerKey`、`lastObservationTick`、`lastSubmissionObservationTick`、`lastEvidence` 及實際 `lastView`。
   - model cached `blackSharkBeliefRuntimeMode`，與 runtime active/requested mode 分開保存。
   - current/next own-execution queues 的實際元素、各自邊界與原順序。
   - `processedNewsIds` 的完整實際成員；不因 `BELIEF_OFF` 假設為空。
4. 更新 owner inventory、`gaps.md`、GDD 進度及 E1–E4 Phase index。

## Out of Scope

- 不啟用 Career Belief、News 或 Event；不變更 mode、Belief update、observer、queue、News delivery 或 decision behavior。
- 不修改現有 Belief writers、capacity failure 行為、交易、撮合、帳務、RNG 或 diagnostics。
- 不使用有損的 `BlackSharkBeliefRuntime.captureState()`、舊 `RuntimeState` 或 `BeliefView` 重建 raw state。
- 不保存整個 `BlackSharkBeliefDiagnostics` owner 的 metrics、trace、view、自有 `lastEvidence`、ticks 或 counters，也不保存 wrapper `reportedBeliefDuplicateUpdateCount`；這些都列為 diagnostics continuation residual。此排除不包含 `BlackSharkBeliefRuntime.lastEvidence` 或 engine counters，兩者仍須保存。不得從 engine duplicate counter 推算 wrapper cursor。
- 不接 all-owner frame、restore、save/load、publish、Career storage、一般 query 或任何 UI。
- 不修改 E3B.25B producer、failure freeze、scheduler、mutation admission 或 E3A lock sequence。

## Architecture Decision Reference

- [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)，E3B.26 addendum（`ADOPTED_FOR_E3B_26_OWNER_CAPTURE_ONLY`；Architect 已關閉六項 bounded source gates）。
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)。
- [Career E0 lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)。
- [Black Shark News reaction Phase](PHASE_3B_9D_3_BLACK_SHARK_NEWS_REACTION_SPEC.md)：Career News 維持 E3B.R2 disabled policy。

## Dependencies

- E3A trusted Career root/model lifecycle admission 與 quiescent capture boundary。
- E3B.1 trusted Career identity；E3B.18 Institutional roster；E3B.20 named-agent runtime identity。
- E3B.R2 Career Event/News disabled-policy owner。
- E3B.25B **不是**本 Phase 依賴；其 Pending gates 維持原狀，本 Phase 不可替它補 writer 或放寬規則。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：root capture permit 發放、消耗與撤銷。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：trusted Career identity、roster/model mode 與 quiescent capture。
- `StockMainAction/src/main/java/StockMainAction/model/BlackSharkRuntime.java`：wrapper/runtime identity 與 diagnostics boundary（不得更改 diagnostics 行為）。
- `StockMainAction/src/main/java/StockMainAction/model/agent/BlackSharkBeliefRuntime.java`：owner-only raw copy seam。
- `StockMainAction/src/main/java/StockMainAction/model/belief/ActorBeliefEngine.java`：既有 exact continuation state seam。
- 新增 `CareerBlackSharkBeliefOwnerSnapshot` revision 1、root permit 與 model-issued runtime child permit；engine 沿用既有 synchronized exact continuation seam。
- `docs/architecture/adr-career-exact-continuation-e3b.md`、本 Phase、owner inventory、`docs/architecture/gaps.md`、`docs/gdd/09-next-phase-gameplay-plan.md`、`PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`。

## Acceptance Criteria

1. Capture 僅接受 active trusted `NEW_CAREER` root、bootstrap 完成且 quiescent 的正確 model；核對 CareerId、generation、origin、day、phase/epoch、tick、symbol、model、runtime、engine 與固定 actor/participant identity。
2. Owner identity 固定為 `actor.black_shark_capital`／`INSTITUTIONAL:FOREIGN:1`；缺漏、重複、錯 slot、錯型別或錯綁 fail closed。
3. Engine state 必須直接來自 `ActorBeliefEngine.captureContinuationState()`；不得以旧 `RuntimeState`、view projection、預設值或重算邏輯代替。
4. DTO 分欄保存 actual `lastView`、actual engine continuation、runtime active/requested mode、model cached mode、`lastEvidence`、兩個 tick、current/next queues、兩個 capacity 欄位與 `processedNewsIds`。Engine 的每筆 belief 必須保留 `firstObservedTick`、`lastEvidenceTick`、`lastContradictedTick`，以及原始 key、score、category 和 contributor 順序。保留 null/present、原始值及 queue 順序，不 clamp、清空、合併、重排或 deduplicate。
5. Capture 只保存當下實際 owner state，不假設 engine/view/ticks 一定相等，也不修復狀態。若於既有 root/model/runtime/engine capture boundary 無法取得一致且可 detached 表示的 raw state，拒絕 capture；不得將未取得欄位寫成完整空值。
6. Source crosswalk 證明每個欄位的 writer／reader、Career 可達 alias、mode setter、News processing、own-execution、committed fill、restore-only path 與 lifecycle/admission boundary；確認既定 root→model→runtime→engine 鎖序沒有 repo 可達反向取得或未序列化 writer。無法證明即維持 Pending，不得自行改鎖序或補 writer gate。
7. `reportedBeliefDuplicateUpdateCount` 與 diagnostics 排除須有 source evidence 證明它們只影響非決策診斷。若無法證明，或發現參與 gameplay decision，停止本 Phase 並重開 Architecture Decision；不得從 engine duplicate count 推導 cursor。
8. Root/model/runtime 的 permits private-constructor、one-use、thread-bound，綁 exact parent/owner、CareerId、generation 與 capture stamp；使用前後驗證 stamp，且在 `finally` 撤銷。Engine 沿用既有 synchronized `captureContinuationState()` seam，由 runtime monitor 內單向呼叫；不新增 engine permit 或 shared-engine API。Child monitor 內不可回取 model/root、callback、I/O 或取得 OrderBook lock。
9. Career News 仍依 E3B.R2 disabled；不新增 Career Belief／News behavior。`BELIEF_OFF` 不得用來推導 queue 或 `processedNewsIds` 為空。
10. Snapshot immutable/detached，不包含 live runtime、engine、actor、wrapper 或 mutable collection alias；owner metadata 維持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。
11. 不加入 all-owner frame、restore、save/load、publish；`CareerStorageCapability` 保持 `UNSUPPORTED`。Legacy、Sandbox、V1/V2、E3B.25B 與 UI 行為不變。
12. Architect 複審落文件版 addendum；一般獨立 Reviewer 與指定 Terra Max Reviewer 均須完成且無未解 P0/P1/P2，方可標 Done。

### Acceptance results

| AC | Result | Evidence boundary |
|---|---|---|
| 1 | PASS | Bounded source review confirms trusted active Career, bootstrap/quiescent cut, bound identity and capture stamp checks. |
| 2 | PASS | Fixed Black Shark actor and FOREIGN:1 participant binding fail closed on mismatch. |
| 3 | PASS | Capture uses `ActorBeliefEngine.captureContinuationState()` directly; legacy lossy projection is not substituted. |
| 4 | PASS | DTO keeps engine state, actual view/evidence, modes, ticks, queues, capacities and processed IDs separate and detached. |
| 5 | PASS_WITH_RESIDUAL | Capture copies the actual owner cut, rejects invalid/incomplete bindings and performs no state repair; failure injection was not run. |
| 6 | PASS | Completed field-level writer/reader/monitor/admission/DTO crosswalk; static call-chain review only. |
| 7 | PASS | Diagnostics counter exclusion is source-backed and recorded as an incomplete diagnostics-continuation residual. |
| 8 | PASS_WITH_RESIDUAL | Permit bindings, one-use checks, stamps, `finally` revocation and static root → model → runtime → engine lock order passed source review; replay/thread behavior and concurrent interleavings were not dynamically tested. |
| 9 | PASS | E3B.R2 keeps Career News disabled; queues and processed News IDs are copied as actual state and are not inferred empty from `BELIEF_OFF`. |
| 10 | PASS_WITH_RESIDUAL | DTO copies its values and collections without live actor/runtime aliases; metadata remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. Repo-external alias absence is not dynamically proven. |
| 11 | PASS_WITH_RESIDUAL | No all-owner frame, restore or storage connection was added on the reviewed paths; Legacy/Sandbox parity and whole dirty-tree attribution remain unverified. |
| 12 | PASS | Architect addendum review and independent general/Terra Max reviews are complete; no unresolved P0/P1/P2. |

## Test Strategy

依「不要過度驗證」要求，不新增或執行測試。本 Phase 最終 source 已通過一次 production compile：`mvn -q -DskipTests compile`；一般獨立 Reviewer 與 Terra Max re-review 均為 `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2。Compile 與靜態 review 不代表動態 alias、permit replay、failure injection 或 lock interleaving 已驗證。

## Expected Evidence

- Architect 複審後的 E3B.26 ADR addendum。
- 逐欄 source table：authoritative field、writer、reader、monitor/admission、DTO 欄位。
- `captureState()` 與 `captureContinuationState()` 的有損／raw 差異證據。
- Career alias、writer、restore-only、mode/identity 與 diagnostics crosswalk。
- Production compile output、scoped source review、AC1–12 結果、一般獨立 Reviewer 與 Terra Max re-review 結果。
- 明確記錄未做的動態驗證與 Career storage 仍 unsupported。

## Risks

- Engine continuation、actual `lastView`、lastEvidence、queue 與 News IDs 可能由不同路徑更新；只複製 projection 會丟失原始差異。
- `observePreDecision()` 可能於例外前已消耗 queue；capture 不得重建已不存在的歷史資料或修補狀態。
- 若排除 diagnostics/wrapper cursor，後續 diagnostics continuation 不完整；不得將 owner coverage 說成完整 Black Shark continuation。
- Repo 外 alias、reflection 與動態 permit/lock interleaving 無法由 bounded source review 完全證明。
- E3B.25B 未完成的 transition history/failure gates 不因本 owner 解除；E3C、E4 與 Career playable loop 仍待完成。

## Rollback

移除本 Phase 新增的 DTO、permits、capture seam 與文件更新；不回復 gameplay state、不改既有 bytes。回退後此 owner 維持未覆蓋，未來 all-owner frame 必須 fail closed；Career storage 維持 `UNSUPPORTED`。

## Open Questions／Stop Conditions

沒有待決玩法或數值決策；Architect 已關閉本 Phase 的六項 bounded source gates。以下動態事項保留為 residual，不宣稱已驗證：

- repo 外 alias／反射與非空 owner state 未動態檢查；若實作或後續驗收發現 trusted Career instance 存在可達 mutable alias，立即停止並重開架構判定。
- Permit replay、錯綁與多執行緒 lock interleaving 未跑動態驗收；owner-only DTO 尚不接 restore。
- `reportedBeliefDuplicateUpdateCount` 與 diagnostics continuation 被明確排除，後續診斷狀態不完整；不得從 engine counter 推導替代。
- Capture 只接受 model cached、runtime active、runtime requested 三種 mode 全為 `BELIEF_OFF`，並要求 Career Event/News disabled policy 與固定 `FOREIGN:1` identity。
- Capacity 失敗先前已清掉的 queue 不會重建；snapshot 表示 capture cut 的當下實際值，不宣稱 model tick all-or-nothing。

任何 repo 可達的 lifecycle 外 writer、反向鎖序、diagnostics gameplay reader、Career Belief/News 啟用需求、跨 owner restore 或資料契約改變，均交回 Architect；不得無聲擴大 scope。

## Implementer Boundary

AD addendum 與 bounded source crosswalk 已通過 Architect review；本次由 Main Agent 直接完成 owner-only revision 1 DTO、root/model/runtime permits、copy seam 與指定進度文件，並通過一般 Reviewer 及 Terra Max scoped source review。不得啟用 Career Belief/News、修改 writers/diagnostics/queue failure 行為、變更 E3B.25B/E3A 鎖序、接 all-owner frame、restore、storage、E3C、E4 或 UI。
