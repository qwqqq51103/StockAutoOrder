# Phase 3B.10 E3A.7：Career 未證明公開的事件事實回報不可用

## 狀態

`PENDING_ACCEPTANCE`。目前 `capturePublicMarketEventFacts()` 直接讀取 `ScenarioEventEngine.frame()` 與內部 history，來源沒有公開/送達標記。Career 先回報 `UNAVAILABLE`；Legacy／Sandbox 保持原投影。此切片只處理一項 Gate A 來源隔離，整體 Gate A 尚未完成，Gate B 未授權。Compile/source checks 通過，獨立 Reviewer 無 P0–P3；動態驗收未完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_EVENT_FACTS_UNAVAILABLE`

## Goal

Career 公開行情／研究 projection 不把無法證明已公開或已送達的 live event-engine state 當成公開事件；來源在未來建立 typed delivery facts 後才能恢復可用事件資料。

## In Scope

- `StockMarketModel.capturePublicMarketEventFacts()` 在讀取 `ScenarioEventEngine` 前，依 constructor-fixed Career information route 回傳既有 `PublicEventFacts.unavailable()`。
- Legacy／Sandbox 繼續依 `getMarketEvents()`、`frame()`、`history()` 產生原事件投影。
- 更新 E3A.7 parent、ADR、gaps、owner inventory 與本 Phase 證據。

## Out of Scope

- `ScenarioEventEngine` 事件選取、RNG、tick、價格影響、News、WorldEvent 與事件揭露時機。
- Career 新的 event delivery store、message、API、publish/listener 或玩家新聞行為。
- UI、存檔/讀檔/restore、E3B/E3C、Career 啟動與整體 Gate A/B 完成。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：Career 不公開未公開事件真值，公開資料必須由已核准 typed source 提供。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md` §「Product decisions」：event-engine source 若無法證明公開/送達，需回報 unavailable。
- 沿用 `FactAvailability.UNAVAILABLE`，不新增公開資料 schema 或產品規則。

## Dependencies

- `PublicMarketFactFrame.PublicEventFacts.unavailable()` 已表示來源不可用，與空事件 history 分離。
- `isCareerInformationRestricted()` 為 constructor-fixed route，不依 mutable session mode。
- Career event engine 沒有已確認的 delivered-event source；該 source 留待獨立玩法/架構 Phase。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：`capturePublicMarketEventFacts()`。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件。

## Acceptance Criteria

1. Career 於讀取 `getMarketEvents()`／`ScenarioEventEngine` 前回傳 `PublicEventFacts.unavailable()`。
2. Legacy／Sandbox 的既有 event frame、description、history、availability 與 projection 行為不變。
3. PublicMarketFactProvider、formal trading snapshot 等 consumer 取得不可用狀態，不會把 unavailable 改成空事件或假公開事件。
4. 不改事件狀態/RNG/交易、News、tick、玩家公開資訊契約、UI 或 persistence。
5. 本 Phase 只關閉單一 Career event source；不宣稱整體 Gate A、Gate B、E3A 或 E4 完成。

## Test Strategy

- 依使用者要求，不新增或執行測試。
- 執行 production compile 與窄 source checks；檢查 Career guard 在讀取 engine 前，Legacy/Sandbox 分支原樣保留。
- 未執行 runtime event delivery／Legacy-Sandbox parity 測試時，維持 `PENDING_ACCEPTANCE`。

## Expected Evidence

- Career guard 出現在 `getMarketEvents()`／`frame()`／`history()` 前，回傳既有 unavailable projection。
- Compile/source/diff checks 結果、獨立 Reviewer 結果，以及未動態驗證事項。

## Risks

- Career 公開事件欄位在 delivered-event typed source 建立前會顯示 unavailable，玩家不能從此 query 讀取 scenario event title/description/history。
- 其他 Career consumers 若繞過此 projection 直接呼叫受限 raw event getter，需維持另外的 Career boundary；本切片不封閉 getter。

## Rollback

移除 Career unavailable guard 會重新把未標示公開/送達的 engine state 暴露成公開資料，須同步將此 gap 重新標為開放；不得把 event engine truth 假稱為已送達新聞。

## Open Questions

- 無待決產品數值。若 Career 要顯示事件，後續 Phase 需定義 source-owned delivered facts 與 tick/generation 的公開邊界。

## Implementer Boundary

只修改 `capturePublicMarketEventFacts()` Career 分支與列明文件；不改 event engine、News、交易、RNG、UI、Career 啟動或 persistence。

## Implementation Evidence

- `mvn -q -DskipTests compile` 成功。
- Narrow source check 確認 Career `PublicEventFacts.unavailable()` 分支位於 `getMarketEvents()`／`frame()`／`history()` 前，舊投影仍保留在 General path。
- Scoped `git diff --check` exit 0；`gaps.md` 僅有 LF→CRLF profile 提示，無 whitespace error。
- 獨立 Reviewer 無 P0–P3。未新增或執行測試。Career event unavailable semantics 與 Legacy／Sandbox runtime parity 未動態驗證，故維持 `PENDING_ACCEPTANCE`。
