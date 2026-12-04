# Phase：E3B.25B-C Career Transition Archive 與 Preflight Primitive

## 狀態

`DONE_WITH_RESIDUAL_RISK`。獨立 Phase 規格複審已關閉先前 P1/P2；新增 archive DTO revision 2 驗收。此子 Phase 沿用已採納的 E3B.25B ADR，不重開架構決策。Runtime 已建立 detached archive/preflight 元件、snapshot revision 2 與 root-private preparation/pass scaffolding 修正；production compile 通過，三個 focused test classes 11/11 通過。獨立實作複審 `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2；Reviewer 發現的 10/10 與 11/11 文件不一致已修正。不得宣稱 live tick 已記錄 transitions、producer 雙寫已驗證或 source confirmed-prefix 已接通；後續必須另開 producer-wiring Phase。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B-C
- **Goal：**建立 private Career transition archive、14-slot/sequence/timeStep 預檢、reservation lifecycle 與 detached owner state，並使 root-private preparation/failure authority scaffolding 符合 ADR。
- **完成邊界：**驗收 archive/preflight 元件自身的行為；不改正式 `runSimulationTick()`／`SimulationOwnedPublicIntelligenceJournal.produce()` producer 呼叫鏈。不以元件測試推論 live source/archive 雙寫、tick 後失敗分類或 Career history 完整。

## In Scope

1. 在 `SimulationOwnedPublicIntelligenceJournal` 的 private state 中保存不可變 transition values 的 append-only archive；不沿用目前 bounded query deque 的淘汰規則，也不新增公開 archive getter 或 mutable alias。
2. 以 package-private archive component 承載容量、sequence range、pass reservation、archive append/high-water 與 `IN_DOUBT` metadata；現階段只驗證元件內部契約。
3. 在任何 archive/sequence reservation 前，使用 root 建立時已配置的 preparation holder 設定 exact preparation identity。Holder 不得在 preparation 開始時配置新 identity object；它須綁定當前 root、原 model/journal、CareerId、generation、建立執行緒與 checked preparation stamp。
4. Eligible tick 的 detached preflight primitive 預檢最多 14 個 archive reference slots、sequence range 與下一個 `int timeStep`。對 `archiveSize + 14`、`nextSequence + 14`、preparation/pass stamp 與 timeStep 使用 checked arithmetic；overflow 在任何 tick 或 sequence 消耗前拒絕。
5. Logical reservation 不改 next sequence、archive entries 或 archive high-water。`ensureCapacity` 可保留擴大的 backing array；只有確認未消耗 candidate、未改 high-water 且 authority 已撤銷，才可取消並標記 `PREVENTED`。
6. Candidate sequence/pass stamp 必須先寫入已配置 primitive pending state，之後才能建立 candidate record。archive component 自己只能將 archive append 已確認的序號推進 archive high-water；這不代表 source append 已確認或 producer prefix 完整。
7. 更新 Career public-intelligence owner snapshot，加入 immutable detached archive/pass metadata。Stable identity 明確由 `(CaptureStamp.careerId, PRODUCER_KIND, PRODUCER_INSTANCE, record.sequence)` 組成；record.generation 是 generation-bound technical provenance，不屬於 stable key。coverage 在正式 producer 接線前一律維持 `UNKNOWN`／`INCOMPLETE`。
8. 修正 B scaffolding：failure authority 在 preflight 通過後、model tick 前核發；僅在 pass 已標 `TICK_STARTED` 後可消耗。移除呼叫端 `cleanupConfirmed` boolean；PREVENTED 由實際 reservation、candidate sequence、high-water 及 authority 清理狀態判定。Emergency fallback 必須驗證 exact preparation identity 或 active pass identity。

## Out of Scope

- 將 archive writer 接入 `GameSessionRuntime.runSimulationTick()` 或 `SimulationOwnedPublicIntelligenceJournal.produce()`；不改正式 producer 雙寫順序。
- 宣稱或驗收 source append 與 archive append 的原子性、source-confirmed prefix、live tick 後 failure classification、scheduler PREVENTED/IN_DOUBT 執行結果；這些由後續 producer-wiring Phase 驗收。
- Career save/load、restore、publish、replacement/rebind、E3C、E4、UI。
- 修改現有 bounded journal queries、research lookup、Legacy/Sandbox、G-06/News、交易撮合、帳務或其他 history owners。
- 新增 transition 配額、靜默 drop、摘要或回收已消耗 sequence。
- public failure trigger、test seam、一般 owner API、caller callback 注入。

## Architecture Decision Reference

- [E3B exact-continuation ADR，E3B.25B addendum](../architecture/adr-career-exact-continuation-e3b.md)：Decision 1、3、5–8 與 Preflight Admission/Clean Refusal Contract。
- [E3B.25B parent Phase](PHASE_3B_10_E3B_25B_CAREER_PUBLIC_INTELLIGENCE_HISTORY_OWNER.md)：producer wiring 必須等 archive/prefix 與其餘 source/authority gates 完成。
- [E3B.25B-B failure gate](PHASE_3B_10_E3B_25B_B_CAREER_HISTORY_FAILURE_GATE.md)：history latch、account alias drain 與 scheduler sticky-stop 的既有實作。
- E3B.25B ADR 不需重開；改變 14-slot 上界、stable identity、sequence/high-water、coverage、failure classification、retry 或 lock order 時停止並依 reopen trigger 重審。

## Dependencies

- E3B.25A source/failure crosswalk 已完成。
- E3B.25B-A ADR addendum 已採納。
- E3B.25B-B latch/account drain/scheduler gate 已實作；本 Phase 修正其受影響的 private preparation/pass contract，並對相應 B AC re-review。
- Fresh trusted root 在 journal 安裝後才開始本 owner coverage；model bootstrap 不回填。
- 現有 producer vocabulary 為 8 個 L1 signal types 加 6 個 L2 activity types，合計上界 14；新增 source/type 不能靜默超出。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`：private archive state、archive owner snapshot fields、sequence/reservation metadata；保留現行 `produce()` 呼叫路徑與 query semantics。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`：immutable detached archive/pass DTO、revision 2 與 stable-key crosswalk。
- 新增 package-private `CareerPublicIntelligenceTransitionArchive.java`：checked reservation、append-only archive values、archive high-water 與 lifecycle metadata，不提供外部一般 API。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：preallocated preparation holder、tick前 permit issue／tick-start後 consume、identity-checked fallback；不在正式 tick 呼叫此 scaffolding。
- 專用 journal/archive focused tests；更新 `GameSessionRuntimeCareerHistoryFailureGateTest`。
- E3B.25B-B Phase、parent Phase、`docs/architecture/gaps.md` 與 GDD progress 更新本 Phase 結果及尚未接線的 producer gate。

## Source Crosswalk 與明確限制

- Trusted `GameSessionRuntime.createCareer` 在 root claim 期間安裝 private journal，完成 binding 後才啟動 scheduler；coverage 起點只限該 journal 安裝後的輸出，bootstrap 不回填。
- `publicIntelligenceJournal` 是 root private field；目前查詢只回 detached projection/history/list/metrics。這只證明 fresh trusted root 的已檢查路徑；不證明未來 publish/replacement/rebind。
- 現行 `runSimulationTick()` 在 model tick 後才呼叫 `produce()`；`produce()` 逐步變更 L1/L2、source transitions、views、tick 與 counters。目前沒有 archive、pass reservation 或 live source-confirmed prefix。
- B 的 `prepareCareerHistoryPass` 等 helper 沒有 production tick caller；目前 issue helper 要求 `TICK_STARTED`，pre-tick outcome 接受 `cleanupConfirmed` boolean，且沒有先於 reservation 的預配置 preparation identity。本 Phase 修正 scaffolding，但仍不接 live caller。
- current Career storage `UNSUPPORTED` 會在 replacement 前拒絕 journal 替換；E3C 開啟 replacement/rebind 時另行審查。

## Acceptance Criteria

1. **Private detached archive：**archive 僅能由 journal private/package-private owner 路徑操作；不新增 public getter、mutable alias、callback 或一般 failure API。既有 query deque 與 query 結果不變。
2. **Stable identity：**每筆 archive value 與 stable key 一對一；stable key 精確使用 `(CaptureStamp.careerId, PRODUCER_KIND, PRODUCER_INSTANCE, record.sequence)`。`record.generation` 保留為 technical provenance，不用來替代 CareerId 或 stable sequence。
3. **Preflight arithmetic：**reservation 對 `archiveSize + 14`、`nextSequence + 14` 及下一個 `int timeStep` 做 checked overflow 預檢。若 source vocabulary 不再恰為 8+6，拒絕 reservation並回報規格差異，不靜默放寬 14。
4. **Clean reservation/cancellation：**成功 reservation 最多取得 14 個 reference slots；不消耗 sequence、不改 archive/high-water。容量預檢失敗只有在能確認 archive entries、sequence/high-water 與 logical reservation 均未改變時才可分類為 clean refusal；結果不明須標 `IN_DOUBT` 並走 exact preparation fallback。確認取消時 state 保持原值；已擴大的 backing capacity 可保留。
5. **Archive-local append state：**candidate sequence/pass stamp 先寫入預配置 primitive pending state；append 保持 producer order，archive high-water 只在 archive component 確認 append 後推進。此結果只能稱為 archive-local high-water，不能稱為 source-confirmed prefix。
6. **Ambiguous archive state：**若 archive component 已記錄 candidate 後無法確認 append/cleanup，metadata 保留已確認 archive 前綴並標示 `IN_DOUBT`；不能 retry/replay 或回收已消耗 sequence。此 Phase 不宣稱能觸發 root live latch。
7. **Pass lifecycle：**metadata 能區分 no reservation、reserved/prepared、completed、confirmed `PREVENTED` 與 `IN_DOUBT`；零 transition pass 可在元件測試中完成。正式 root no-op probe 與 scheduler 重試語義留待接線 Phase。
8. **Preallocated exact preparation identity：**root holder 在 reservation 前已存在，不配置 preparation identity object；stamp 單調 checked、綁 exact root/model/journal/CareerId/generation/current thread。preflight 完成後、model tick 前核發 one-use authority；僅 TICK_STARTED 後可消耗。錯綁/重播只拒絕，不 latch 其他 root。
9. **PREVENTED/fallback evidence：**移除 `cleanupConfirmed` caller boolean。PREVENTED 由具體 reservation、candidate-consumption、high-water 與 authority 撤銷狀態驗證；cleanup 不明時 exact preparation identity，tick-start後則 exact active-pass identity 驅動 emergency fallback。Fallback 保持既有 root/model lock boundary。
10. **Detached snapshot/coverage：**snapshot revision 由 1 遞增至 2；複製 archive/pass metadata 與 stable identity values，immutable 且不暴露 mutable alias，並由 focused test 證明。正式 producer 尚未接線時，root transition coverage 不得標為 COMPLETE。
11. **Scope/evidence：**focused tests 只證明 archive/preflight component 與 private scaffolding；不得宣稱正式 tick/source/archive dual-write、producer prefix、scheduler failure behavior 或 playable save/restore 已完成。`runSimulationTick()` 和 `produce()` 正式連線未變。
12. **B re-review：**對 B 中 permit timing、preparation identity、PREVENTED 與 fallback 受影響 AC 完成獨立 re-review，無未解 P0/P1。

## Test Strategy／Expected Evidence

- Archive component focused tests：最多 14-slot reservation、`size + 14` overflow、sequence overflow、timeStep exhaustion、capacity grow/cancel、record order/archive high-water、zero-entry pass、IN_DOUBT metadata、stable identity mapping 與 detached snapshot。
- B focused test 更新：permit 在 tick 前可建立但不可提前消耗；preparation holder 早於 reservation；PREVENTED 從實際清理狀態判定；fallback exact identity。
- 在 `StockMainAction/` 執行 production compile 與上述 focused test classes；不執行 full suite、UI、壓力測試或 live producer failure injection。
- 獨立 Reviewer 逐項檢查 ADR compliance、immutable snapshot、checked arithmetic、sequence/prefix 狀態命名、B re-review、Git diff/scope 與 residual risks。
- producer double-write、source-confirmed prefix、tick前 no-op/admission integration、scheduler PREVENTED/IN_DOUBT 執行證據留給下一個 producer-wiring Phase。

## Risks

- Detached archive 本 Phase 沒有 live writer；它不能證明實際 Career tick 已記錄完整，parent Phase 必須保持 pending。
- Append-only archive 增加記憶體使用；本 Phase 不得猜 transition cap 或靜默摘要。
- Payload allocation、VM/process 終止仍不受 in-memory latch 保證。
- Existing worktree 有大量既有變更/未追蹤檔案，可能限制整體 baseline diff attribution；不得回復或清理它們。

## Rollback

先停止應用並退役 live roots，再移除本 Phase 的 archive/preflight owner 與 private scaffolding 修正；不 hot-remove live latch，不回滾已完成 tick/成交。保留現行 bounded query 與 Career storage `UNSUPPORTED` 行為。

## Open Questions／Stop Conditions

- 無待決 gameplay 數值；14-slot 上界與 stable identity 沿用已採納 ADR。
- 若需要 transition 配額/摘要/靜默 drop，或改變 producer order、coverage、sequence/retry/failure/lock semantics，停止並重開 ADR。
- 若要把 C 標成正式 producer coverage、source-confirmed prefix 或 Career 完整歷史，必須另立 producer-wiring Phase 並逐筆驗證雙寫與 latch。
- 若 snapshot 無法 detached/immutable，或唯一方案要暴露一般 public owner API，本 Phase 保持 Pending。
- E3C 開啟 journal replacement/rebind 前重新審 owner transfer、sequence 與 coverage。

## Implementer Boundary

只修改上述 private journal/archive state、Career owner snapshot、`GameSessionRuntime` private preparation/pass scaffolding、Phase 專用測試與相關進度文件。禁止接正式 producer、改 UI、Career persistence、research lookup、撮合/帳務、Legacy/Sandbox 或其他 history owners。

## Runtime implementation 與暫定驗收結果（2026-11-16）

| AC | 結果 | Evidence／限制 |
|---|---|---|
| 1–2 Private archive／stable identity | `PASS_COMPONENT_ONLY` | journal 持有 package-private append-only archive；snapshot revision 2 使用 `(CareerId, CAREER_ROOT_PUBLIC_INTELLIGENCE, PRIMARY, sequence)` stable key，record generation 僅驗證 provenance。Archive 值與 snapshot entries 均為 immutable detached lists。無 live producer writer。 |
| 3–4 Checked preflight／14-slot bound | `PASS_COMPONENT_ONLY` | `archiveSize + 14`、`nextSequence + 14`、`timeStep + 1` 均 checked；slot 數對照現行 L1/L2 enum vocabulary 8+6，不一致即拒絕。Focused tests 涵蓋三種 overflow 與 slot 上界；不代表正式 tick 已做 reservation。 |
| 5–7 Reservation／candidate／pass state | `PASS_COMPONENT_ONLY` | logical reservation 不改 entries/high-water；candidate sequence/pass stamp 先寫 primitive pending fields；archive-local high-water 僅在 archive append 後增加；zero-entry pass、PREVENTED 與 IN_DOUBT metadata 已測。不得稱為 source-confirmed prefix。 |
| 8–9 Root identity／failure permit | `PASS_PRIVATE_SCAFFOLDING_ONLY` | root constructor 先配置可重用 identity holder；checked stamp 綁 exact root/model/journal/CareerId/generation/thread。Permit 在 preflight-pass 狀態、tick 前核發，`TICK_STARTED` 前不可使用；只有明確 `NO_MUTATION_CONFIRMED` 或已清除 reservation 且 size/sequence/high-water 完全未變才會 PREVENTED。未回報結果或 cleanup 不符會走 exact-stamp emergency fallback。該 helper 尚無 production tick caller。 |
| 10 Detached snapshot／coverage | `PASS_COMPONENT_ONLY` | capture 回 revision 2 detached archive/pass metadata；測試驗證空 archive、高水位 0、stable key 與 immutable copy。Coverage 維持 `UNKNOWN`／`INCOMPLETE`，沒有 COMPLETE 狀態。 |
| 11 Scope／verification | `PASS` | `mvn -q -DskipTests compile` 通過；archive、failure gate 與 owner snapshot 三個 focused test classes 共 11/11 通過。`runSimulationTick()` 仍是 model tick 後呼叫原 `produce(model)`；本 Phase 沒有接 archive writer。 |
| 12 B re-review | `PASS_WITH_RESIDUAL` | 獨立 Reviewer 複審 AC3、AC9、AC10、AC12 與 B 受影響 gate；確認兩項初審 P2 已關閉、snapshot integration test 已納入，無未解 P0/P1/P2。Reviewer 發現的 P3（測試總數不一致）已修正；完整 dirty-tree baseline attribution、producer wiring 與動態故障／併發行為仍是 residual。 |

Phase 結果為 `DONE_WITH_RESIDUAL_RISK`。本階段只完成 detached archive/preflight 元件與 private scaffolding，沒有正式 producer writer；live source/archive dual-write、source-confirmed prefix、tick 後 failure path、Career storage 與 UI 均未因此完成。
