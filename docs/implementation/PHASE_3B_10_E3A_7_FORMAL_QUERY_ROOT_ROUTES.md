# Phase 3B.10 E3A.7 Gate A：Formal Trading 固定用途查詢

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-13）。固定用途 query 的 source AC 與指定行為驗收已完成；定向測試 9/9 通過，獨立複審未發現 P0–P3。單側 unavailable 與併發壓力未動態驗證，列為殘餘風險。本 Phase 不代表 Gate A 或 E3A.7 完成。

## Goal

將 `FormalTradingQueryFacade.snapshot()` 與 `readWorkspace(cursor)` 從公開 `withCurrentSession(Function<StockMarketModel, ...>)` 遷移至 `GameSessionRuntime` 兩個固定用途查詢。每次查詢都在同一 root lifecycle → model lifecycle 鎖邊界內，以單一 captured generation 組裝 detached DTO；不接受呼叫端 callback，也不向呼叫端暴露 model。

保留兩種查詢各自現有的讀取範圍、結果、游標重設與失敗語義；不得將 `snapshot()` 改成 `readWorkspace().trading()`。

## In Scope

- 新增固定用途 runtime API：formal snapshot 與 formal workspace 各一個。
- `snapshot()` 保留既有 trading aggregate，不額外讀取 workspace transition history 或 research workspace。
- `readWorkspace(cursor)` 保留 trading、public market intelligence、participant activity、transition history 與 research 聚合及 cursor rebase 行為。
- 兩種查詢均使用同一 captured generation；account、player trade history、transition history 與 research 不得混代。
- 每次查詢僅呼叫一次 `captureFormalTradingOrderBookFacts()`，共用同次 OrderBook side copies。
- Career `FormalTradingOrderBookFacts.legacyBestBidVolume/legacyBestAskVolume` 改取同次 public book 的對應側 `bestPriceVolume()`；availability 仍由對應 public side 保留。Legacy／Sandbox 維持第一筆委託量語義，record/API 形狀不變。
- 保留 `FormalTradingQueryFacade.preview()` 離線 preview supplier 路徑。

## Out of Scope

- 封閉或修改公開 `GameSessionRuntime.withCurrentSession(Function)`；runtime 自身、Controller 與其他 consumers 後續另遷移。
- Career 全面 raw-access denial、Gate B，或宣稱 E3A.7 隱私邊界閉合。
- Career UI 啟動、視覺驗收、save/load、publish/swap、E3B/E3C continuation。
- 修改 `FormalTradingViewSnapshot`／`FormalTradingWorkspaceView` DTO 形狀、研究產品規則、V1/V2 wire 或存檔格式。
- 修改 Legacy／Sandbox 查詢值或 `legacyBest*Volume` 欄位型別。

## Architecture Decision Reference

- [ADR：E3A.7 Career raw-information boundary closure](../architecture/adr-career-information-boundary-e3a7.md)：Career 使用固定用途 typed query，generation 檢查位於 root lock；可信 consumers 遷移後才封鎖任意 model callback。
- [E3A.7 parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)：Gate A consumer inventory 與 Gate A／Gate B 順序。
- Architect 子決策：snapshot/workspace 使用兩個固定用途 root query；同一 root → model lifecycle 鎖序與同一 captured generation；snapshot 不委派給 workspace；保留單次 OrderBook side copies；不接受 caller callback／不回傳 model。
- 已核准公開最佳量規則：Career 只回傳同價位聚合量；Legacy／Sandbox 保持舊第一筆量語義。

## Dependencies

- `GameSessionRuntime.withCurrentSession(...)` 已提供 root lifecycle lock → `model.withSessionLifecycle(...)` 鎖序，但 callback 目前收到 live model。
- 實作前，`FormalTradingQueryFacade.snapshot()` 與 `readWorkspace(cursor)` 都透過該 callback 組裝；workspace 另聚合公開情報、participant activity、cursor history 與 research。
- 實作前的 `capture()` 會重新讀 `runtime.currentGeneration()`，再讀 player account 與 trade history；目前 projector 改用 root 內捕獲的 generation 傳入 model facts 組裝。
- `StockMarketModel.captureFormalTradingOrderBookFacts()` 同次 capture 產出 public depth 與 player working orders；不得拆成兩次擷取。
- 實作前，`FormalTradingOrderBookFacts` public record 的 Career legacy volume 欄位可能暴露第一筆 raw NPC order 量；目前已改用同次 capture 的 public 最佳價聚合值。

## Affected Modules／Files／Contracts

- `application/formal/FormalTradingQueryFacade.java`：live `snapshot()`／`readWorkspace(cursor)` 改呼叫 runtime 固定用途 API；保留 preview、公開簽名與既有 DTO。
- `persistence/session/GameSessionRuntime.java`：新增兩個固定用途 query；在 root lock 內擷取 model 與 generation，並在同一 model lifecycle lock 下組裝 detached DTO。
- `persistence/session/FormalTradingSnapshotProjector.java`（或等價 package-private helper）：從 model capture facts 建立既有 formal trading DTO；不得公開 caller-supplied model callback。
- `model/StockMarketModel.java`：同次 OrderBook side capture 中，Career legacy volume 欄位改取 public book 最佳價聚合量；Legacy／Sandbox 原值維持不變。
- `model/intelligence/FormalTradingOrderBookFacts.java`：保持 record/API 形狀；文件說明 Career 與 Legacy／Sandbox 的欄位語義及 availability 來源。

## Acceptance Criteria

1. Runtime 對外僅新增 snapshot 與 workspace 兩個固定用途 query；不接受任意 callback、不回傳 live model。
2. 每次 query 在 root → model lifecycle 鎖內只 capture 一次 `SessionGeneration`；結果中的 generation 欄位一致。
3. `snapshot()` 維持既有輸出，不透過 `readWorkspace().trading()`，不額外查 transition history 或 research；既有 player trade history、public event projection 仍保留。
4. `readWorkspace(cursor)` 保留游標行為：null 或不同 generation 從目前 generation 起點讀取；回傳 history generation 不符時，仍以目前 generation 起點重讀。
5. 每次 query 僅呼叫一次 `captureFormalTradingOrderBookFacts()`，public depth 與 player working orders 使用同次 side copies。
6. Career `legacyBestBidVolume/legacyBestAskVolume` 等於同次 public book 對應側的最佳價聚合量；Legacy／Sandbox 仍等於目前第一筆委託量。
7. Career 對 unavailable side 保留 `UNAVAILABLE`；不得將 unavailable 偽裝成成功擷取的空簿。Career 結果不得含 raw NPC 最佳委託量。
8. DTO 不帶 live model、account、Trader、Order 或 Transaction 參照；preview supplier 行為不變。
9. 本 Phase 不宣稱公開 `withCurrentSession`、其他 raw getters 或 E3A.7 隱私邊界已閉合。

## Test Strategy

Acceptance 應以定向測試涵蓋：snapshot/workspace generation 一致、snapshot/workspace 讀取範圍分離、cursor rebase、同代 tick/symbol、Career 同價多筆掛單聚合量、Legacy／Sandbox first-order 相容、unavailable side 狀態、DTO detached 與 preview supplier。

原始 implementation pass 遵循「不要過度驗證」要求，未新增或執行測試；行為 AC 當時保持未驗證。本次 acceptance follow-up 只在下列兩個既有 test classes 補 Career 與相容性必要證據，並只執行這兩個類別；不跑全套測試或 UI。

## Expected Evidence

- facade 兩個 live query 不再呼叫公開 `withCurrentSession(Function)`。
- runtime query 簽名不接受 callback，且 generation capture／root→model lock 範圍可定位。
- source 檢查每條 query 路徑只執行一次 formal OrderBook capture。
- `mvn -q -DskipTests compile`、指定兩個測試類別結果、`git diff --check` 與獨立 Reviewer 結果。
- 未執行的行為、相容性與併發檢查逐項列為未驗證；完成本 Phase 不代表 Gate A／E3A.7 通過。

## Acceptance Results (2026-11-13)

1. **通過（source）：**本 Phase 的 formal snapshot/workspace 只走固定用途 query；Facade 不再經此路徑使用 caller callback 或取得 live model。
2. **通過（source＋定向測試）：**兩種 query 在 root → model lifecycle 邊界內使用已捕獲 generation；Career snapshot/workspace 的 generation 與來源 tick assertion 通過。
3. **通過（source）：** snapshot 仍只組 trading aggregate；workspace 才讀 public intelligence、activity、transition history 與 research，沒有改成 `readWorkspace().trading()`。
4. **通過（source＋定向測試）：** workspace cursor generation 不符時重設到目前 generation 起點；Career stale-cursor case 通過。history generation 不符的第二層 fallback 以 source 檢查確認。
5. **通過（定向測試）：** Career 同價多筆委託的最佳價數量聚合為 5；GENERAL 與 News Sandbox 的 legacy 欄位仍回傳第一筆委託量 2。
6. **通過（定向測試＋source）：** Career 雙側 unavailable 會保留 `UNAVAILABLE` 並回傳空列表；只測雙側同時 unavailable，單側 unavailable 路徑僅以 source 檢查確認。
7. **通過（定向測試＋source）：** Career snapshot 的 DTO list 不可變，後續下單不會改寫既有 snapshot；record 欄位型別與公開投影未帶 live model/account/order/trader 參照，並由既有型別檢查測試及 source shape 確認。
8. **通過（source）：** preview supplier 路徑與 DTO/API 形狀未變；Career unavailable 狀態沒有被投影成成功的空簿。
9. **通過（文件範圍）：** 本 Phase 僅驗收固定 query 路由與相關公開最佳量投影，不宣稱公開 callback、其他 raw aliases、Gate A/B 或 E3A.7 隱私邊界已閉合。

## Current Execution Evidence

- `mvn -q -DskipTests compile` 通過；原始 implementation 的 `git diff --check` exit 0，只有工作樹既有 LF／CRLF 提示。
- 定向命令 `mvn -q "-Dtest=FormalTradingQueryFacadeTest,FormalTradingWorkspaceQueryTest" test`：**9 tests, 0 failures, 0 errors, 0 skipped**。
- 獨立 Terra Max 複審指定 Career snapshot、GENERAL／News Sandbox 相容與 Career workspace 三個測試範圍：未發現 P0、P1、P2 或 P3，無阻擋項。
- Reviewer residuals：單側 unavailable 未動態測試；未執行併發壓力驗證。兩個新增／擴充測試檔原先未納入 Git，無可比對的版本前差異。
- Acceptance 僅修改兩個測試檔及本 Phase 文件；沒有改 production source，未跑全套 Maven 測試或 UI。

## Acceptance Follow-up (2026-11-12)

- Test-only scope stayed within `FormalTradingQueryFacadeTest.java` and `FormalTradingWorkspaceQueryTest.java`; no production source or instrumentation seam was changed.
- Career snapshot and workspace cases cover generation/tick, detached output, Career best-price aggregation, unavailable status, and stale-cursor rebase. GENERAL and News Sandbox first-order `legacyBest*Volume` compatibility is also covered.
- Fixed-purpose API shape, snapshot/workspace scope separation, lock/generation capture, and one formal OrderBook facts capture per path were verified by source inspection; no production counter was added.
- Only `mvn -q "-Dtest=FormalTradingQueryFacadeTest,FormalTradingWorkspaceQueryTest" test` was run for this follow-up; concurrent stress and single-side unavailable behavior remain unverified.

## Risks

- 以 workspace `.trading()` 取代 snapshot 會額外讀 history/research 並改變失敗語義。
- nested runtime query 重新讀 generation 或 journal 會混代。
- 分開擷取 public depth 與 player working orders 會混入不同 side-copy 狀態。
- Career legacy volume 若仍取首張 NPC 委託，會洩漏單筆量；若以 0 隱藏卻抹除 availability，會把 unavailable 誤呈為空簿。
- 修改 Legacy／Sandbox 的 first-order 行為會破壞既有 query 相容性。
- 移除 facade callback 不代表公開 `withCurrentSession` 或其他 model aliases 已封閉。

## Rollback

- 若固定 query 或 DTO 一致性不符，停用新 Career query 並維持 Gate A `PENDING`；不得新增 getter guard 或宣稱隱私邊界完成。
- Career `legacyBest*Volume` 保持安全聚合值，不得回退 raw 第一筆量。
- Legacy／Sandbox first-order 行為、DTO/API 形狀、persistence wire 與 Career persistence fail-closed 不變。

## Open Questions

- 無產品值待決。
- `captureFormalTradingOrderBookFacts()` 仍是 public model method；本 Phase 修正其 Career 數量欄位，但不關閉 model alias、`withCurrentSession`、`currentModel()`、`withSessionLifecycle()` 或其他 raw access。

## Implementer Boundary

- 僅實作 formal snapshot/workspace 固定用途 runtime query、facade 接線及 Career `legacyBest*Volume` 修正。
- 不封閉公開 `withCurrentSession`，不遷移 Controller/介入服務，不開 Career UI、publish 或 persistence。
- 不把 snapshot 轉送至 workspace；不接受 caller callback，不回傳、暫存或向 facade 暴露 live model。
- 發現 DTO 形狀、鎖序、跨側一致性或 publish 權限需變更時，停止並回到 Architect／Planner。
