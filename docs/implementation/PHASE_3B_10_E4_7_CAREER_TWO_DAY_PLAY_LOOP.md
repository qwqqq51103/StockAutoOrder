# Phase 3B.10 E4.7：Career 兩日玩法循環整合

## Phase ID 與狀態

`PHASE_3B_10_E4_7_CAREER_TWO_DAY_PLAY_LOOP` — `DONE_WITH_RESIDUAL_RISK`（2026-11-17）

## Goal

用一個固定 seed，經現有 Career root 與正式查詢／命令入口走完兩日記憶體玩法循環：公開觀察、建立假設、附加實際公開證據、玩家 LIMIT 委託與真實撮合、每日收盤回顧及隔日延續。

## In Scope

- 固定 seed／clock 的 trusted Career root 與正式 `FormalTradingQueryFacade`／`FormalTradingCommandGateway`。
- 每日使用既有 root tick 路徑推進 1,200 個 logical ticks，完成正式 close、查詢摘要並 advance 到次日。
- 用 OrderBook 實際對手盤成交玩家 LIMIT 委託；由正式查詢確認本人委託／成交，再把實際成交或公開來源附加到玩家假設。
- 以 `CareerPlaySession.start()` 做一次短 scheduler smoke，確認 root-owned scheduler 能推進 tick 並正常關閉。

## Out of Scope

- UI／CLI、Career repository／save-load／restore／publish、News、第二 scheduler、新 production API、20–30 日長跑及市場規則或 NPC 調校。
- 不透過測試直接改正式價格、偽造成交／研究證據、指定勝負或讀取 NPC 私有狀態。

## Architecture Decision Reference

- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [E4.2 in-memory Career host ADR](../architecture/adr-career-play-session-host-e4.md)
- E4.1–E4.6 正式 Career query、command、研究、交易日、收盤摘要與推測切片。
- 不新增 Architecture Decision；沿用現有 root tick 與正式 facade 契約。

## Dependencies

- E1/E2 交易日循環、E4.1–E4.6、trusted `GameSessionRuntime.createCareer()` root、研究 notebook 與玩家成交歷史。
- `CareerStorageCapability` 仍為 `UNSUPPORTED`；本 Phase 僅證明同一記憶體場次。

## Affected Modules / Files / Contracts

- 新增 `GameSessionRuntimeCareerPlayableLoopTest`。
- 修正 `CareerPlaySession.start()`：trusted root 建立後啟動既有 root scheduler；若啟動失敗，沿用既有 root close 清理。
- 使用 `GameSessionRuntime`、`CareerPlaySession`、`FormalTradingQueryFacade`、`FormalTradingCommandGateway`、玩家研究與既有 OrderBook／close-history 契約。
- 僅在既有契約內發現缺陷時，才可最小修改對應 runtime code。

## Acceptance Criteria

1. 固定 seed／clock 的兩日流程可重現；每日恰好推進 1,200 個交易 tick，並以正式命令完成 close 與 next-day advance。
2. 玩家從 detached formal workspace 讀取公開市場觀察，建立自己的假設，並只附加由正式 query 提供的實際公開證據。
3. 玩家透過正式 gateway 送出 LIMIT 委託；下一個真實 root tick 由 OrderBook 撮合，正式玩家成交查詢與已確認日的 LIMIT 歷史均能讀到同一筆成交。成交價只能來自撮合結果。
4. 每日可查完整收盤摘要；同一 trusted root／generation、玩家資產、假設及其證據跨日保持一致，且次日可再次下單。
5. 短 host scheduler smoke 透過 `CareerPlaySession.start()`、正式命令與查詢確認至少一個 root-owned tick 推進，再正常關閉。
6. 若固定 seed 未產生可用公開證據、可成交對手盤或成功 close，測試必須明確失敗；不得注入假證據、偽造撮合或把不完整狀態當成功。

## 執行結果與 Review

- `CareerPlaySession.start()` 原先只依賴 root claim 時帶入的 scheduler 狀態；fresh Career model 未先啟動 model scheduler，因此 host 實際沒有啟動 root scheduler。現在 host 明確呼叫既有 `startAutoPriceFluctuation()`，並保留啟動失敗清理。
- 玩家 LIMIT 委託接受後先留在 OrderBook；測試推進下一個真實 tick，再以正式玩家成交查詢及已確認日的 LIMIT 歷史核對同一 order ID 的 ACCEPTED／FILL。
- 跨日核對正式帳戶快照、root generation 與假設欄位；public／trade evidence 的 source、role、note 均逐項比對。`sourceCurrentlyRetained` 是有限近期來源的動態欄位，不要求跨日固定。
- 次日委託價格取自正式 workspace 的市場價格，驗證可再次透過 gateway 下單，不假設市場一定存在 best bid。
- `mvn -q -Dtest=GameSessionRuntimeCareerPlayableLoopTest test`：**2/2 通過**，含兩日循環與 host scheduler smoke；此命令同時編譯受影響 production/test sources。未跑 full suite、stress、UI 或 20 日長跑。
- 獨立窄幅 review 與複審均 `PASS`，無未解 P0–P2。沒有新增 production API、scheduler、假成交、假證據或 NPC 私有狀態讀取。

## Residual Risk

- 只證明同一記憶體場次兩日循環；Career save/load/restore/publish 仍不可用（`CareerStorageCapability=UNSUPPORTED`），不代表 20–30 日保留與續玩已驗收。
- Career ID 沒有正式玩家 query 投影；本測試以同一 trusted root 及 generation continuity 驗證身分延續，固定 lineage 由 source review 證實。
- 原生 UI 與 Career 正式應用入口仍留到玩法完成後處理。

## Risks

- 市場初期可能尚無匿名公開 evidence 或可撮合對手盤；測試不得繞過真實 producer／OrderBook。
- `CareerPlaySession.start()` 會啟動既有 scheduler；測試需在任何手動 root tick 前停止它。
- 兩日循環不證明 20–30 日 retention，也不提供跨程序續玩。

## Rollback

回退本 Phase 的 `CareerPlaySession.start()` scheduler 啟動修正並移除整合測試；不得修改或清空任何正式 Career 資料，也不回退既有 E4 runtime API。

## Open Questions / Stop Conditions

無新增產品數值。若不能安全停用既有 scheduler、正式 facade 無法完成操作、固定 seed 無法從正式市場來源取得 evidence／對手盤，或必須新增 production API 才能驅動 tick，停止該項並記錄來源缺口；不得放寬既有邊界。

## Implementer Boundary

只新增兩日玩法循環整合測試與必要的最小 contract 修正；不得加入 UI、CLI、News、存檔、其他 actor 行為或長期壓力驗證。完成後交獨立 Reviewer。
