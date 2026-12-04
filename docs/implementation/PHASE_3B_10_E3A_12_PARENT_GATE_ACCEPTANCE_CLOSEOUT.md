# Phase 3B.10E3A.12：Career E3A parent gate acceptance closeout

## 狀態

`DONE_WITH_RESIDUAL_RISK` — 獨立 Reviewer 已確認 AC1–7 有既有 evidence 支持且沒有未解 P0/P1；文件列出的 P2 證據限制保留，Career persistence 維持 `UNSUPPORTED`。

## Phase ID 與 Goal

- **Phase ID：** `3B.10E3A.12`
- **Goal：** 將 E3A parent AC1–7 對回已完成的 E3A 子 Phase 與現存證據，清楚區分 E3A admission/preflight gate、E3B exact continuation、E3C strict durability，以及 E3A.7 information-boundary 的獨立待辦。

## Scope

### In Scope

- 只閱讀 E3A parent、已列出的子 Phase/reports、Career owner inventory 與相關 ADR。
- 逐項給出 parent AC1–7 的證據位置、結果與殘餘風險。
- 決定 E3A parent 是否符合 `DONE_WITH_RESIDUAL_RISK`；即使收尾，Career persistence capability 仍必須保持 `UNSUPPORTED`。

### Out of Scope

- 不修改 runtime、API、save wire、schema、fingerprint、repository capability、G-06／News latch 或 UI。
- 不重跑歷史測試、Maven build、並行壓力、OS filesystem tracing 或 UI acceptance。
- 不把 E3A parent closeout 當作 E3B DTO、E3C durability/restore-publish、E3A.7 Gate A/B 或 E4 完成。

## Architecture Decision Reference

- [ADR：Career E3A 一致擷取與嚴格儲存閘門](../architecture/adr-career-persistence-e3a.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [E3A parent Phase](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md)
- [Career continuation owner/mutation inventory](../architecture/career-continuation-owner-inventory.md)

## Dependencies

- E3A.1–E3A.11 的 implementation/source inventory 與各自已記錄的驗收結果。
- E3A.11 獨立 review PASS；該切片只完成 Events/News disabled-owner source row。
- 使用者已採納的存檔大小、歷史保留與平台初值；Career production storage capability 目前固定 `UNSUPPORTED`。

## Affected Files／Contracts

- `docs/implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase closeout record。
- 不修改 production source 或 persistence contract。

## Parent AC1–7 Evidence Matrix

| Parent AC | 對應既有證據 | Closeout disposition |
|---|---|---|
| AC1 — Career accounts 唯一 gate、freeze/unfreeze/restore/settlement admission、batch 順序 | E3A.1；`CareerAccountMutationGateTest`、lifecycle 與 persistence gate 的定向結果；`AccountLedger.settleTrades` 保留 `ledgerSequence` 排序 | **PASS with residual**：已知帳戶/settlement 路徑完成；monitor lock-order 退化未被並行反序輸入測試證明，保留 E3A.1 P2 |
| AC2 — 一次性 capture permit、engine-before-account lock order、不可外洩 mutable owner | E3A.6 permit/core probe 與相鄰 gate 結果；source 確認 root→model→model OrderBook→engine→account→ledger 順序 | **PASS with residual**：exclusive lease 後組裝途中故障釋鎖只做 `try-with-resources`／`finally` source review，未故障注入，保留 E3A.6 P2 |
| AC3 — `CHECKPOINT_PENDING` 期間持續拒絕 tick/order/account/research/actor mutation；未知 commit latch | E3A.1、E3A.3、E3A.4、E3A.6 定向證據與 parent 已記錄的 state-invariance checks | **PASS with residual**：直接 gate/state invariance 已驗；scheduler 暫拒 tick 後週期持續性沒有 concurrency stress，保留 E3A.3 P2 |
| AC4 — `UNSUPPORTED` preflight 在 repository/filesystem side effect 前拒絕 | E3A.5、E3A.6 與 2026-11-13 filesystem follow-up；service/repository spy、lazy repository、預置 slot 名稱與 bytes unchanged | **PASS with residual**：本地 repository operation/slot mutation 已驗；未做 OS 層 syscall trace，不能宣稱 Windows filesystem isolation 或 durability proof |
| AC5 — 所有 active owner/setter/alias source inventory；未封閉項目時 persistence 維持 unsupported | E3A.8 committed trade、E3A.9 intelligence/activity、E3A.10 NPC、E3A.11 Event/News，加上 owner inventory 其餘列與 E3A.1–7 admission slices | **PASS WITH RESIDUAL**：E3A.8–.11 完成 owner-family source crosswalk；owner inventory 已把早期 partial notes 標為歷史狀態。Institutional no-session profile API 沿用已採納的 tombstone boundary，沒有 repo 內 production caller；外部 caller 與 Legacy/Sandbox 直接呼叫相容性仍 source-only，列 P2。Stock/Analyzer receipt invalidity variants 未動態驗證，列 P2；沒有已知 Career bypass。Career exact owner DTO/history 仍留 E3B，任何未支持 continuation state 都維持 fail closed |
| AC6 — G-06/News 舊 persistence latch 與 V1/V2 contract 相容 | E3A.5／E3A.6 gate regression 與 `StockMarketModelNewsLifecycleTest`／V1/V2 phase evidence；本 Phase 無 runtime/wire diff | **PASS**：既有受限 operation 維持拒絕，未改 save wire/fingerprint/latch |
| AC7 — strict backend 未證明前 save/load/restore/publish 關閉 | `GameSaveRepository` capability 預設 `UNSUPPORTED`；E3A.5 service preflight 與 E3A.11 owner map；Career service route 仍 fail closed | **PASS**：本結論只表示關閉閘門有效，不表示可以存檔或已完成 E3C |

## Closeout Disposition

- **E3A parent：**標示 `DONE_WITH_RESIDUAL_RISK`。Independent Reviewer 確認 AC1–7 有既有 evidence 支持且沒有未解 P0/P1。AC5 source map 已列完；Institutional API 外部 caller／Legacy-Sandbox 相容性與 receipt-invalidity variants 的動態證據列為 P2 residual，不代表已證實 bypass。
- **Career persistence：**繼續 `UNSUPPORTED`；不新增 save/load/restore/publish 能力。
- **E3B/E3C：**仍是完整 Career continuation DTO/history、cross-owner restore 與 strict Windows durability 的後續 gate。
- **E3A.7 Gate A/B：**屬 Career information exposure/consumer acceptance 的獨立 gate，不能因 E3A capture gate 收尾而宣告完成。

## Test Strategy 與 Expected Evidence

- 不新增、不執行測試或 build；本 slice 只核對既有 evidence 及文件間狀態。
- Evidence recorded：AC1–7 各自連至既有 E3A child/report/source；AC5 source map 與未動態驗證的 P2 residual 分列；Independent Reviewer 確認 parent 可用 residual-risk 狀態收尾。
- 若發現 repository 外 Legacy/Sandbox caller 必須依賴舊 no-session direct-read semantics，須重開對應 ADR/Phase；目前 bounded repository scan 未找到該 caller。

## Risks

- 過往測試結果是歷史記錄，本 Phase 不重跑；它們只在原始 Phase 的 scope 與結果內成立。
- Institutional no-session API 的外部 Java caller 相容性與 Legacy/Sandbox 直接呼叫 parity 未作本 Phase 動態驗證，列為 P2 residual；若發現 repository 外相容契約，須重開對應 decision/Phase。
- E3A parent 收尾不會解除對完整 continuation DTO、歷史、strict durability、restore/publish 或 E4 gameplay 的依賴。

## Rollback

若 closeout review 發現任一 AC 不成立，回復 parent 為 `IN_PROGRESS`、保留相關 storage capability `UNSUPPORTED`，並將缺口建立為獨立 owner Phase；不修改 runtime 或既有 save bytes。

## Open Questions / Pending Gates

- 若未來發現 repo 外 Institutional profile API consumer，需重新評估其 Legacy/Sandbox no-session compatibility 並觸發 ADR reopen。
- Stock/Analyzer receipt thread/in-flight-map/epoch/purpose invalidity variants 維持 source-only P2；不擴大為本次測試工作。
- Independent Reviewer 已確認 AC1–7 的既有結果與 residual 記錄充分，沒有未解 P0/P1；closeout review 已完成。
- E3B 架構決策仍須明訂每個 owner 的 immutable DTO/revision、stable identity、history ownership、一致 capture/restore；不得直接沿用測試 snapshot。
- E3C strict backend、可信 restore/publish 與 Career close checkpoint 尚未開始。

## Implementer Boundary

- 只准許 documentation closeout；不得開啟 Career persistence，也不得順手修復或重構其他 E3A owner。
- 不以「沒有測試失敗」或歷史 PASS 數字推導未測範圍已驗收。
