# Phase 3B.10 E3A.7：Career 散戶平均帳務 getter fail-closed

## 狀態

`PENDING_ACCEPTANCE`。Career guard 已加入兩個 aggregate getters，位於讀取散戶清單/帳戶前；Legacy/Sandbox 計算區塊未變。Production compile 與 source checks 完成；未執行測試，動態相容仍待驗收。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RETAIL_AGGREGATE_GETTERS_FAIL_CLOSED`

## Goal

阻止 Career 呼叫端讀取 NPC 散戶平均可用現金與平均持股數。

## In Scope

- 在 `StockMarketModel.getAverageRetailCash()` 與 `getAverageRetailStocks()` 中，依固定 `isCareerInformationRestricted()` route 在任何散戶名冊/帳戶讀取前拒絕 Career。
- 保留 Legacy/Sandbox 既有計算邏輯與回傳結果。
- 更新 E3A.7 ADR implementation status、owner inventory、gaps 與本 Phase 證據。

## Out of Scope

- Controller/indicator callback 或 UI 遷移；目前 Career controller startup 仍有其他阻擋。
- 其他 NPC getter、ModelListener、玩家訂單/成交、撮合/帳務行為。
- Career launch、存檔/讀檔/恢復、E3B/E3C、E4、UI。
- 以 0、null 或估值取代 Career 散戶帳務；不得猜替代資料。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career 玩家資訊界線禁止一般呼叫端取得 NPC aggregate account data；沿用 constructor-fixed `mainForceDiagnosticRoute`。
- `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`：E3A.7 子階段不構成 Career Controller、persistence 或 playable loop 完成。

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` 已提供不可覆寫的固定 route 判斷。
- Career `notifyAccountState()` 與 Controller technical-indicator NPC display 已先隔離這些 aggregate consumers。
- 現有 Controller 建構子仍呼叫 `getAverageRetailCash()`；本 guard 會讓未遷移的 Career startup consumer fail closed。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：兩個 aggregate getters 增加 Career denial。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。

## Acceptance Criteria

1. Career 呼叫任一 getter 時，在讀取 `retailInvestors`、散戶 actor 或 account 前拋出 `IllegalStateException`。
2. 判斷僅使用固定 Career information route；不依 mutable `sessionOrigin`、UI、全域模式或 event state。
3. Legacy/Sandbox 原始 average 計算、順序與結果保持不變。
4. 不回傳 0/空值/估值作替代，不修改 Controller/UI/交易；不宣稱 Career Controller 因此可啟動。

## Test Strategy

- 依使用者要求，不新增或執行測試。
- 執行 production compile 與 source/diff checks；不啟動 UI、模擬或完整測試套件。
- Source search 未找到 `src/test` 直接呼叫這兩個 getter；動態 Legacy/Sandbox 相容仍未驗證。

## Expected Evidence

- Compile 成功。
- Source check 證明兩個 guard 都位於第一個 NPC 名冊/帳戶 read 之前。
- Legacy/Sandbox 的平均數計算區塊完全保留；本次目標 hunks 與文件更新限於列明範圍，既有 dirty work 不歸因此 Phase。
- 獨立 Reviewer 檢查目標方法、呼叫路徑、Phase AC 與相關差距文件，未發現 P0–P3。

## Implementation Evidence and Review

- `mvn -q -DskipTests compile` 成功；source check 確認兩個 guard 都在第一個散戶名冊/帳戶讀取前，Legacy/Sandbox 計算區塊未變；scoped `git diff --check` 通過。
- 獨立 Reviewer 未發現 P0–P3，並確認 Career Controller 建構子會在 cash getter fail closed；該啟動阻擋仍須在 Controller integration Phase 解決。
- 未執行測試或啟動模擬；Legacy/Sandbox 動態相容與 runtime 呼叫行為尚未驗收，所以本 Phase 維持 `PENDING_ACCEPTANCE`。

## Risks

- 未來若嘗試建立 Career Controller，建構子目前仍會在 `getAverageRetailCash()` 處 fail closed；需另遷移 Controller 資料來源，不可刪 guard 或猜一個初值。
- `getAverageRetailStocks()` 目前尚無 production caller；外部/反射呼叫同樣會被 Career guard 拒絕。

## Rollback

回退兩個 getter guards 會重新開放 NPC 散戶帳務 aggregate alias；Career launch/persistence 仍必須保持 gated，不得以預設平均值繞過。

## Open Questions

- 無新產品數值或玩法決策。未來 Career Controller initial retail cash 的來源留待 Controller/application integration Phase。

## Implementer Boundary

- 僅修改這兩個 getters 與列明的架構/進度文件；不修改 `StockMarketController`、UI、其他 getter、persistence 或交易行為。保留所有既有 dirty work。
