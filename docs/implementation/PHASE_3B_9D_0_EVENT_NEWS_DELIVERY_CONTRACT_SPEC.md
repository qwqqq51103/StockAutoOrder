# Phase 3B.9D.0：WorldEvent／News／delivery 結構接縫

## 狀態

ADR 已採用；本 Phase 限於可實作的獨立結構契約。它不啟用新聞玩法，也不代表 GDD Slice D 已完成。

## Phase ID

`3B.9D.0`

## Goal

建立彼此分離的世界事件真值、新聞 claim、收件者及 logical-tick delivery contract，並以 deterministic fixture 證明收件者只能取得已送達的消息。

## In Scope

- 新增獨立 immutable `WorldEvent`、`NewsItem`、`NewsRecipientId`、`NewsDeliveryPlan` 與 `DeliveredNews` contracts。
- 新增以 recipient 和 logical tick 查詢消息的純 `NewsDeliveryContract`；結果依 `(deliveredTick, sequence)` 穩定排序。
- 新增獨立 deterministic fixture，使用明確指定的 tick、sequence、消息與收件者，不註冊為產品事件。
- 允許沒有 `WorldEvent` 關聯的新聞 claim，例如未證實傳聞。
- 公開的 confirmation／clarification 僅表示消息中的公開聲明，不代表 Event domain 驗證其真偽。

## Out of Scope

- 不修改或接入 `StockMarketModel`、`ScenarioEventEngine`、`ActorObservation`、角色 adapters、NPC 決策、OrderBook、UI 或 persistence。
- 不新增 seeded world event、產品預設新聞或事件目錄項目。
- 不把 legacy `Frame`／`Effect` 改名為 `WorldEvent`／`News`。
- 不實作可信度分數、傳播機率、延遲分布、受眾規則、持續時間或消息消化行為。

## Architecture Decision Reference

- `docs/architecture/adr-event-news-separation.md`
- Legacy 事件與目前差距：`docs/architecture/gaps.md` §2.9、§2.10、§2.11。

## Dependencies

- World truth 與已送達 message projection 必須分離。
- News claim 可獨立存在，不要求建立相對應的 `WorldEvent`。
- Message 的公開狀態由訊息作者聲明，不得由隱藏真值推導。
- 本 Phase 不輸出 pending delivery plan，也不和實際遊戲 tick 共用。
- GDD §14 的事件原型、可信度、延遲、範圍、持續時間及消化條件均非本 Phase 實作輸入。

## Affected Modules／Files／Contracts

新增：

- `StockMainAction/src/main/java/StockMainAction/model/game/news/`
  - immutable domain DTOs 與 recipient/tick delivery contract。
- `StockMainAction/src/test/java/StockMainAction/model/game/news/`
  - deterministic fixture 與契約測試。

不得修改：

- `model/game/ScenarioEventEngine.java`、`MarketEventDefinition.java`。
- `model/StockMarketModel.java`、`model/belief/ActorObservation.java`。
- `model/agent/ActorObservationAdapter.java`、`BlackSharkObservationAdapter.java`。
- persistence、query facade、dashboard、UI、OrderBook 與帳務模組。

## Acceptance Criteria

1. News claim 不依賴 `WorldEvent` 存在；fixture 可建立無真事件對應的傳聞。
2. `CONFIRMATION`／`CLARIFICATION` 表示公開聲明，不代表系統驗證為真；`DeliveredNews` 不含 world-truth 或 truth-link 欄位。
3. 指定送達 tick 前，收件者查不到消息；tick 到達後，只能取得投遞給自己的消息。
4. 查詢結果只含已送達消息，不回傳 pending plan 或其他收件者的內容。
5. 同 tick 消息依穩定序號排序；相同 fixture 重複查詢得到相同順序，不依賴 wall clock 或不穩定容器迭代。
6. 新 contracts 不引用 legacy `Effect`；本 Phase 沒有接入既有遊戲路徑。

## Test Strategy

以獨立 Maven unit tests 驗證 AC，並編譯 Maven 專案。不啟動市場，不執行 legacy scenario、NPC、UI 或存檔流程。

## Expected Evidence

- 新增 DTO、delivery contract、fixture 與定向測試 diff。
- 定向測試涵蓋 claim 無真事件、confirmation 是聲明、recipient 隔離、tick 可見性及 stable ordering。
- 靜態 diff 證明沒有修改 legacy event、model、actor、UI、OrderBook、帳務或 persistence 路徑。

## Risks

- `DeliveredNews` 帶出 event ID、pending state 或 truth reference 會洩漏隱藏資訊。
- 由 hidden truth 自動設定 confirmation／clarification 會混淆聲明與事實。
- 以時間或不穩定迭代順序排序會破壞 seeded propagation 的可重現性。
- 單獨 DTO／fixture 容易被誤報為新聞玩法完成；report 與 Gap 必須標示這只是結構接縫。

## Rollback

刪除新增 news domain DTO、delivery contract、fixture 與對應測試；不得回滾或改動 legacy event／Effect。

## Open Questions

下階段由產品決定四類事件原型、新聞來源與可信度呈現、發布狀態語義、傳播延遲、可見範圍、收件者能力、消息持續時間、角色解讀、Career／Sandbox 邊界，以及任何會影響決策的新狀態如何 continuation 或 fail closed。

上述數值不得由工程自行補入。

## Implementer Boundary

僅新增 `model/game/news` 獨立契約與 deterministic fixture。不得連接實際世界事件、角色觀察或市場 tick；不得改 legacy Effect、actor 行為、UI 或 persistence。完成後只能宣告 **3B.9D.0 結構接縫完成**，不能宣稱 GDD Slice D 或新聞玩法已完成。
