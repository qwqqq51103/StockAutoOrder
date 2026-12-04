# Phase 3B.10 E3A.7：Career ModelListener account/trade payload isolation

## 狀態

`DONE_WITH_RESIDUAL_RISK`。固定用途的玩家帳戶 query 與 detached 公開成交 projection 已存在；本切片關閉這兩項資料的 Career 舊 `ModelListener` consumer。這只是 E3A.7 Gate A 的單項遷移/隔離，整體 Gate A 尚未完成，也不代表開始或完成整體 Gate B。Production compile、source checks、初次獨立複審及後續 2/2 定向 runtime acceptance 均完成；Reviewer re-review 已清除 sample attribution P2，無未解 P0–P3。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_REMAINING_MODEL_LISTENER_PAYLOAD_ISOLATION`

## Goal

Career 不再透過公開可變的舊 `ModelListener` 清單派送帳戶私人欄位或一般文字成交通知；對應的玩家帳戶 typed query 與公開成交 typed projection 繼續提供。這是逐 consumer 遷移，不是整體 raw-access denial gate。

## In Scope

- `StockMarketModel.notifyAccountState()` 對 constructor-fixed Career route 提早返回，且在讀取 NPC 或玩家帳戶欄位前完成判斷；玩家本人帳戶透過既有 fixed-purpose query 取得。
- `notifyTransactionAdded()` 在 Career 跳過舊 `onInfoMessage(String)` 成交摘要；保留 `PublicMarketTradeListener` 的 immutable public trade projection。
- 記錄 E3A.7 parent、ADR、owner inventory 與 gaps 的實作狀態。

## Out of Scope

- 公開價格、技術指標、成交量 typed/public callback、OrderBook signal、交易/撮合/帳務與玩家 trade fill 路徑。
- `sendInfoMessage()` 以外的訊息來源、safe-error DTO、logger/diagnostic sinks、listener 註冊或清單可變性重構。
- Career launch、session publish、save/load/restore、E3B/E3C、E4、原生 UI。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：§「Model、session 與 callback 邊界」及 §「Career diagnostics and legacy ModelListener boundary」。
- 沿用 constructor-fixed `mainForceDiagnosticRoute`／`isCareerInformationRestricted()`、`PlayerAccountSnapshot` query 與 `PublicMarketTradeFacts.TradeSample` projection；不新增通知契約或產品數值。

## Dependencies

- Career 玩家帳戶有用途固定的 immutable query；公開成交由 `PublicMarketTradeListener` 派送 detached trade facts。
- `StockMarketModel.listeners` 為公開可變清單，無法只靠 `addModelListener()` 信任註冊來源。
- Career launch 與 persistence 仍 gated；本 Phase 不啟用 Controller。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：`notifyAccountState()` 與 `notifyTransactionAdded()` Career dispatch。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件。

## Acceptance Criteria

1. Career `notifyAccountState()` 在讀取任何 actor/account getter 前返回，不派送 `onMarketStateChanged` 或 `onUserAccountUpdated`。
2. Career `notifyTransactionAdded()` 不派送舊 `ModelListener.onInfoMessage(String)` 成交摘要；`PublicMarketTradeListener` 仍收到同一筆 detached public trade projection。
3. Legacy／Sandbox 的帳戶 callback、直接成交文字 callback、payload、排程與相對次序保持原狀。
4. 不修改撮合、帳務、成交投影、玩家 fill、價格/指標更新或正式 query。
5. 不宣稱所有 `ModelListener` callback、整體 Gate A、Gate B、E3A、Career launch 或多日玩法完成。

## Test Strategy

- 原始實作增量只執行 production compile、窄 source check 與 scoped `git diff --check`；其後新增的定向 runtime evidence 由 [ModelListener payload acceptance child](PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_PAYLOAD_ACCEPTANCE.md) 提供。
- 該 acceptance child 直接插入公開 listener list，驗證 Career 私有帳務／任意文字 callback 抑制、typed public trade 投影，以及 Legacy／News Sandbox payload 與 callback order。
- acceptance test 會 flush Swing event queue；它不單獨證明 invokeLater 的排程時序、generation 綁定或 retired-model callback suppression。

## Expected Evidence

- Career route 在帳戶資料取值前離開 `notifyAccountState()`。
- 成交摘要 dispatch 受 immutable Career route 保護，typed public trade dispatch 與順序不變。
- Production compile/source check 結果、獨立 Reviewer 結果，以及未執行的動態驗證項目。

## Risks

- Career 不再透過舊 listener 更新玩家帳戶畫面或成交文字；未來 Career UI 必須使用正式 query 與 typed public trade view。
- listener 延遲/EDT generation 保證與全部 listener lifecycle 不在此 Phase；整體 Gate A 未完成、Gate B 尚未開始，Career launch 維持 gated。

## Rollback

移除兩個 Career dispatch guard 即恢復舊 listener 行為，並須重新將這兩個出口標為 Career 未隔離；不得以開啟 Career launch 作為回滾替代。

## Open Questions

- 無待決產品數值或公開資料語義。若要新增 Career listener notification，須先定義 immutable payload、generation 綁定及 retired-session delivery 規則。

## Implementer Boundary

僅修改 `notifyAccountState()` 與 `notifyTransactionAdded()` 的 Career listener dispatch，以及列明文件；不改 callback contract、撮合/帳務、Legacy／Sandbox、UI、Career 啟動或 persistence。

## Implementation Evidence

- `mvn -q -DskipTests compile` 成功。
- Narrow source check 確認 Career `notifyAccountState()` guard 在帳戶 getter/callback 前；`notifyTransactionAdded()` 仍先派送 detached public trade projection，Career guard 僅包住舊 `onInfoMessage` 成交摘要。
- Scoped `git diff --check` exit 0；Git 僅回報 `gaps.md` 原有 LF→CRLF 提示，沒有 whitespace error。
- 獨立 Reviewer 初次複審與 acceptance-child re-review 均無未解 P0–P3；定向測試 `StockMarketModelCareerListenerBoundaryTest` 為 **2/2 PASS**，在排空 pre-fill tick callback 並記錄樣本基準後，確認玩家部分成交新增的 buyer-initiated typed samples，其 `actualVolume` 總和等於 `ExecutionResult.filledVolume()`；同時驗證 Career 帳務／自由文字 callback 抑制與 Legacy／News Sandbox payload/order 相容。測試未獨立斷言 EDT scheduling timing、generation 綁定或 retired-model callback suppression；未來 Career view migration 亦未驗收。整體 Gate A 仍有其他 consumer migration 與 owner boundary 工作，Gate B 未開始。
