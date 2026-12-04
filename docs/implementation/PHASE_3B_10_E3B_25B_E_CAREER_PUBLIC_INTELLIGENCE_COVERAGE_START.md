# Phase：E3B.25B-E Career Public-Intelligence Coverage Start Metadata

## 狀態

`DONE_WITH_RESIDUAL_RISK`。2026-11-16 Architect 以 E3B.25B targeted ADR clarification 固定 coverage-start 的來源與表示：trusted fresh journal 的 immutable constructor `initialTick`，owner snapshot revision 3 欄位 `coverageStartTick`。Runtime 與 focused tests 已完成；production compile 通過，兩個 focused test classes 10/10 通過。Owner-snapshot evidence 確認空 archive baseline、revision 3、可信 journal 初始值相等、首次 transition sequence 1、unknown-origin capture 拒絕與後續 baseline 不變；archive component test 確認零筆 completed pass 不增加 high-water。獨立 Phase Reviewer 結果 `PASS_WITH_RESIDUAL`，無未解 P0–P3；AC7 文件標籤 P3 已修正並複審關閉。D 的 authority `finally` 修正已完成並經獨立 Reviewer `PASS_WITH_RESIDUAL`，不在本 Phase 重做。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B-E
- **Goal：**把 trusted fresh Career journal 安裝時的 model tick 作為獨立、不可變的 coverage baseline 傳入 detached owner snapshot，讓空 archive 與零筆 pass 也保留安裝 cut。

## In Scope

1. `SimulationOwnedPublicIntelligenceJournal` 以 private final 欄位保存 constructor `initialTick` 為 `coverageStartTick`。
2. 只透過既有 root/model exact binding、capture permit 與 quiescent capture 路徑傳遞該值至 `CareerPublicIntelligenceOwnerSnapshot`。
3. Owner snapshot 新增 `coverageStartTick` 欄位與 accessor，revision 從 2 升至 3；capture 檢查 `0 <= coverageStartTick <= stamp.simulationTick()` 且不晚於 `journal.lastProducedSimulationTick()`。
4. 用 focused evidence 證明空 archive、零筆 completed pass 與首筆 transition 後的 baseline 行為；coverage completeness 繼續依現有 drop/source 語義。
5. 更新本 Phase 與 E3B.25B parent、owner inventory、gap、GDD progress、E1–E4 index 的狀態與 evidence。

## Out of Scope

- 不重做 E3B.25B-D 的 authority `finally` revoke；保留 D 目前已 re-review 的 code 與 evidence。
- 不改 producer order、transition records、archive sequence/high-water、retention、drop、pass completion 或 `TransitionArchiveMetadata` public record/constructor。
- 不把 `UNKNOWN`／`INCOMPLETE` coverage 升級成 complete；不從 current tick、first archive entry 或 `lastCompletedPassTick` 反推 baseline。
- 不開啟 Career storage、save/load、restore、publish、journal replacement/rebind 或 all-owner frame。
- 不改 V1/V2、Legacy、Sandbox、G-06、News、撮合、玩法、UI，不新增一般 journal API、callback 或 production test seam。

## Architecture Decision Reference

- [E3B.25B coverage-start representation 與 authority finalization addendum](../architecture/adr-career-exact-continuation-e3b.md)
- [E3B.25B-D trusted producer wiring Phase](PHASE_3B_10_E3B_25B_D_CAREER_PUBLIC_INTELLIGENCE_PRODUCER_WIRING.md)，其 authority-finally affected-AC re-review 為 `PASS_WITH_RESIDUAL`。
- [E3B.25B parent owner Phase](PHASE_3B_10_E3B_25B_CAREER_PUBLIC_INTELLIGENCE_HISTORY_OWNER.md)

## Dependencies

1. E3B.25B-D trusted fresh-root journal installation、root/model capture permits 與 owner-only capture boundary。
2. E3B.25B targeted ADR clarification 的 revision 3 representation 與 provenance constraints。
3. Career storage 持續為 `UNSUPPORTED`，故本 Phase 不涉及 persisted format migration。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`：保存 immutable constructor baseline，從既有 trusted capture 呼叫傳遞。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`：revision 2→3、新增 baseline 欄位與 accessor、邊界驗證。
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerPublicIntelligenceOwnerSnapshotTest.java`：檢查空 archive、revision 3、baseline provenance 與後續 transition 不變性。
- `StockMainAction/src/test/java/StockMainAction/application/intelligence/CareerPublicIntelligenceTransitionArchiveTest.java`：提供零筆 completed pass 不改 archive high-water 的 evidence。
- 本 Phase、parent Phase、owner inventory、`docs/architecture/gaps.md`、`docs/gdd/09-next-phase-gameplay-plan.md` 與 E1–E4 Phase index。

## Source Crosswalk

- `GameSessionRuntime` trusted fresh-root claim 在鎖內以 `model.getTimeStep()` 建立 journal；這是安裝 baseline 的可信來源。
- 同一 root 的 Career public-intelligence owner capture 透過 root capture permit 與 model permit 後呼叫 journal 的 owner-snapshot copy。
- Journal constructor 已檢查 `initialTick >= 0`；本 Phase 將同一來源另存為 private final `coverageStartTick`，並保留可變 `lastProducedSimulationTick` 原用途。
- Snapshot 現為 revision 3 並有獨立 baseline；`TransitionArchiveMetadata` 仍只描述 archive pass-local 狀態，不承載安裝來源。
- 現有 archive 空狀態 high-water 為 0；零筆 pass 有既有 focused test；首筆 transition sequence 從 1 開始。

## Acceptance Criteria

1. Journal 的 private final `coverageStartTick` 精確等於 trusted constructor `initialTick`；不得讀取或推導自 `lastProducedSimulationTick`、目前 tick、首筆事件或 `lastCompletedPassTick`。
2. 只有既有 trusted root/model capture route 能產生含 baseline 的 owner snapshot；capture 驗證 `0 <= coverageStartTick <= snapshot.simulationTick()` 且 `coverageStartTick <= journal.lastProducedSimulationTick()`，並保留現有 CareerId、generation、symbol 與 permit binding。
3. Snapshot revision 為 3 並有獨立 `coverageStartTick()` accessor；`TransitionArchiveMetadata` public record constructor 與欄位完全不變。
4. 初始空 archive 的 baseline 等於 journal 安裝 tick、archive high-water 為 0；零筆 completed pass 不改 baseline，archive high-water／sequence 不增加；首次 transition sequence 為 1，新增 transition 後 baseline 保持不變。
5. 加入 baseline 不改變 completeness：`rootTransitionHistoryCoverage()` 依既有 dropped count 回 `UNKNOWN`／`INCOMPLETE`；L1、L2 與 depth coverage 維持固定 `UNKNOWN`。缺少 trusted install provenance 的舊、外部或未知 lineage 不補 0、不猜 tick、不回填；unknown-origin Career root 的 owner capture 必須 fail closed，若此類 lineage 可進入 revision 3 owner constructor，停止並回報。
6. Career storage 保持 `UNSUPPORTED`；不改 V1/V2、Legacy/Sandbox、producer behavior、public archive metadata 或 UI。
7. D authority-finally 修正及其 `PASS_WITH_RESIDUAL` affected-AC re-review evidence 原樣保留；parent AC6/8/12 只在本 Phase 適用 AC 完成並 review 後更新。

## Acceptance Results

| AC | 結果 | Evidence／限制 |
|---|---|---|
| AC1 constructor baseline | `PASS` | Journal 新增 private final `coverageStartTick`，建構時直接賦值 `initialTick`；不讀可變 `lastProducedSimulationTick`。 |
| AC2 trusted capture/provenance | `PASS_WITH_RESIDUAL` | 只由既有 Career root/model permits 呼叫 journal capture；DTO 接收同一 final 欄位並驗證不晚於 captured tick 與 journal last-produced tick。未做 repo 外 alias 或動態鎖交錯測試。 |
| AC3 revision/accessor/metadata contract | `PASS` | DTO revision 為 3 並提供 `coverageStartTick()`；未改 `TransitionArchiveMetadata` record。 |
| AC4 empty/zero-entry/first-transition invariants | `PASS_WITH_RESIDUAL` | Owner test 驗空 archive/high-water 0、baseline 與 journal final 值相同，首次 transition sequence 1 且 32 個後續 tick 後 baseline 不變；archive test 驗零筆 completed pass 不增加 high-water。未新增 production seam 動態連結 journal baseline 與 component zero-entry pass。 |
| AC5 completeness/unknown lineage | `PASS_WITH_RESIDUAL` | `rootTransitionHistoryCoverage()` 仍只依 `droppedCount` 回 `UNKNOWN`／`INCOMPLETE`；L1/L2/depth 維持固定 `UNKNOWN`。Unknown-origin test 斷言 CareerLineage 是 `UNKNOWN`／`INCOMPLETE` 並拒絕 owner capture；沒有合成舊存檔 lineage 的資料通道，source review 顯示 owner constructor仍只由 trusted permit 呼叫。 |
| AC6 compatibility/scope | `PASS` | 本 Phase 只變更 journal baseline與owner DTO revision，不改 storage、archive metadata、producer、Legacy/Sandbox、玩法或 UI。 |
| AC7 D evidence preservation／parent handoff | `PASS_WITH_RESIDUAL` | D authority-finally 修正及其 `PASS_WITH_RESIDUAL` affected-AC re-review 記錄保持原樣；Reviewer 核對 runtime/test SHA-256 與 D Phase 記錄相符，D failure-gate test 為 12/12。E 獨立 review 完成；parent AC6/8/12 已依 E evidence 更新，等待 parent AC1–12 整體複審。 |

## Test Strategy／Expected Evidence

- 只執行 `mvn -q -DskipTests compile` 與兩個指定 focused test classes：`GameSessionRuntimeCareerPublicIntelligenceOwnerSnapshotTest`、`CareerPublicIntelligenceTransitionArchiveTest`；不跑全套 Maven、UI、stress 或桌面驗收。
- 執行結果：最新 production compile 通過；`GameSessionRuntimeCareerPublicIntelligenceOwnerSnapshotTest` 4/4、`CareerPublicIntelligenceTransitionArchiveTest` 6/6，合計 10/10。
- Owner-snapshot 測試覆蓋初始空 archive、revision 3、baseline 等於 journal 保存的 trusted constructor tick、第一筆 transition sequence 1、unknown-origin CareerLineage `UNKNOWN`／`INCOMPLETE` 與 capture 拒絕，以及多個後續 tick 後 baseline 不變。
- Archive 測試證明零筆 completed pass 不增加 high-water；搭配 private final 欄位與唯一 trusted capture 呼叫鏈證明 baseline 不隨 producer pass 更新。
- 若無法在不新增 production seam 的前提下動態建立 owner-level 零筆 pass，記錄 evidence 上限，不擴大 production API。
- 獨立 Reviewer 核對 revision/getter、baseline provenance、未知 lineage、archive metadata contract、AC 對照、focused evidence 與 scope。

## Review Record

- 獨立 Phase Reviewer（2026-11-16）：`PASS_WITH_RESIDUAL`，無未解 P0–P3；AC7 標籤 P3 修正後已複審關閉。核對兩個 focused Surefire XML 為 4/4 + 6/6，0 failure/error/skipped；production compile 依既有執行紀錄確認，未重跑。
- Reviewer 範圍：E Phase、兩個 production classes、兩個 focused test classes、相關 ADR／進度文件與 D finally 證據保留；沒有重做 D 整體審查。
- Residual：owner-level zero-entry eligible producer pass 未在不新增 production seam 下動態注入；以 archive component zero-entry pass 測試與 private-final source invariant 支持，明確保留為 residual。

## Risks

- 錯用可變 `lastProducedSimulationTick` 會使 coverage start 隨 pass 漂移。
- 把安裝 baseline 放進 archive pass metadata 會改變明確排除的 public contract。
- 以 0 或目前 tick 補未知來源會錯誤暗示 coverage completeness。
- `coverageStartTick` 只界定 trusted journal 安裝 cut；不涵蓋 bootstrap、raw market history 或整個 model tick 原子成功，也不提供 save/load 能力。
- 工作樹含既有大量修改；完整 Phase-only Git attribution 可能受限，需依定位 source、測試與文件 evidence 報告。

## Rollback

停止應用並退役相關 live roots 後，只回退 E 的 baseline 欄位、snapshot revision、focused tests 與進度文件；保留 D 的 final revoke 修正及其複審紀錄。無存檔格式 migration。回退後所有無可信 baseline 的狀態維持 `UNKNOWN`／`INCOMPLETE`，不得補值或重播歷史。

## Open Questions／Stop Conditions

目前無待產品決策。遇下列情況即停止相關實作，不得自行補設計：

- trusted capture 無法在既有 exact binding/quiescent boundary 取得同一 journal baseline；
- baseline 為負、晚於 authoritative snapshot tick，或未知 lineage 可進入 owner constructor；
- 需要更改 `TransitionArchiveMetadata` constructor、擴大一般 journal API、增加 caller callback 或新增 production test seam；
- 實作要求改變 authority、producer order、lock order、coverage completeness 或 storage/rebind semantics。

## Implementer Boundary

只可修改本 Phase 列出的 journal、owner snapshot、兩個 focused test classes 及必要 Phase/progress 文件。不得改動 D 的 authority/failure code 或擴展到其他 owners、persistence、玩法及 UI。超出此範圍時停止並回報。
