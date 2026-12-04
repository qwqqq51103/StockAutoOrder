# Phase 3B.10 E3A.7：Career `sendInfoMessage()` 派送隔離

## 狀態

`PENDING_ACCEPTANCE`。Career route 已於 EDT 排程前結束；GENERAL listener dispatch 保持原始路徑。Production compile、source check 與獨立 Reviewer 已完成，未發現 P0–P3；未執行測試，動態相容與 listener/EDT 行為仍待驗收。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_SEND_INFO_MESSAGE_ISOLATION`

## Goal

Career 不透過一般 `sendInfoMessage(String)` listener 派送任意文字；Legacy/Sandbox 保留既有 EDT listener 行為。

## In Scope

- 僅調整 `StockMarketModel.sendInfoMessage(String)`：依 model 建構時固定的 Career information route，在 `runOnEdt` 前直接 return。
- 更新 E3A.7 ADR implementation status、owner inventory、gaps 與本 Phase 證據。

## Out of Scope

- `addTransaction()` 直接呼叫 `onInfoMessage` 的公開成交摘要。
- `OrderSubmissionResult.failureReason` 的 safe-error contract。
- 其他 ModelListener callbacks、公開 listener list、Controller/View、Career launch、玩法或交易流程。
- UI、存檔/讀檔/恢復、E3B/E3C、E4。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` §「Career diagnostics and legacy ModelListener boundary」：Career 必須在派送端隔離任意資訊字串；玩家日誌限制於核准公開事實、本人委託/成交與安全錯誤結果。
- 沿用 immutable `mainForceDiagnosticRoute` / `isCareerInformationRestricted()`；不新增 public message type、callback、產品數值或通知契約。

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` 是 final 且依 constructor-fixed route 決定。
- Career NPC aggregate ModelListener payload、Controller NPC-truth consumer 與 raw OrderBook View callback 已分別採用窄隔離；Career 啟動仍 gated。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：`sendInfoMessage(String)` 的 Career dispatch guard。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件。

## Acceptance Criteria

1. Career 在呼叫 `runOnEdt` 前 return，不列舉或呼叫 `listeners`。
2. Guard 使用 constructor-fixed Career route，不依賴 mutable `sessionOrigin`、UI 狀態、全域模式或呼叫端提供的分類。
3. Legacy/Sandbox 保持 `runOnEdt(() -> listeners.forEach(listener -> listener.onInfoMessage(message)))` 原始派送、payload 與時序。
4. 不改 `addTransaction()` 直接 listener callback、其他 callbacks、交易、風控或 UI；不宣稱全部 ModelListener 路徑已隔離。

## Test Strategy

- 依使用者要求，不新增或執行測試。
- 執行 production compile 與 source/diff check；不啟動 UI、模擬或全套測試。
- Legacy/Sandbox EDT 相容、Career callback suppression 與直接成交摘要路徑未經動態驗證。

## Expected Evidence

- Compile 成功。
- Source check 顯示 Career guard 位於 `runOnEdt` 之前，唯一一般派送 lambda 與 payload 順序未變。
- 本次目標 hunk 與文件更新只涉及 `sendInfoMessage` guard 和列明文件；`StockMarketModel.java` 與架構文件仍有既有 dirty hunks，不歸因本 Phase。獨立 Reviewer 未發現未解 P0/P1。

## Implementation Evidence

- `mvn -q -DskipTests compile` exit 0。
- Source check 確認 guard → return → `runOnEdt` 順序，並確認目前僅保留兩個 direct `listener.onInfoMessage` callsites：此方法的 GENERAL lambda 與 `addTransaction()` summary path。
- Scoped `git diff --check` exit 0；`gaps.md` 有既有 LF/CRLF profile 提示，沒有 whitespace error。
- 獨立 Reviewer No findings（未發現 P0–P3）。未新增或執行測試，未驗證 Legacy/Sandbox 動態 EDT 相容、Career callback suppression 或 direct trade-summary generation/lifecycle。

## Risks

- Career 透過此方法送出的所有訊息均不派送，包括 NPC 冷卻/決策原因與設定提示；依核准規則，它們仍需由 typed public fact 或 safe-error route 表達才能供玩家使用。
- `addTransaction()` 有獨立直接 listener path，未受本 guard 保護；generation/lifecycle 保證尚未驗證。

## Rollback

只回退 `sendInfoMessage()` Career guard 與本 Phase 文件更新，並重新標記該任意字串出口未隔離。Career 啟動保持 gated；不可用隱藏 View 代替 dispatch isolation。

## Open Questions

- 本切片無待決產品數值。直接成交摘要與 exception-text safe-error 各自需要獨立資料流/通知規格。

## Implementer Boundary

- 僅改 `sendInfoMessage()` 的 Career guard；保留所有其他 dirty work 與 callbacks，不改 ModelListener contract 或 UI。
