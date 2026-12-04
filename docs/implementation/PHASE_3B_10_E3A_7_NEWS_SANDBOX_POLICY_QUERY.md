# Phase 3B.10 E3A.7 Gate A：Controller News Sandbox Policy Query

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-13）。固定用途 query 與兩處接線已實作，linked [acceptance child Phase](PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY_ACCEPTANCE.md) 以定向測試驗收標準 Legacy／News Sandbox／Career policy；獨立 Reviewer PASS，無 P0–P3。Workspace 外舊 getter subclass override 相容性未驗證。此 Phase 不代表其他 Controller callback 已遷移，也不代表 Gate A、Gate B 或 E3A.7 完成。

## Goal

將 Controller 對 `isNewsSandboxSession` 的兩處 session-policy 讀取改走固定用途 `GameSessionRuntime` query。Query 只回傳 boolean，不接受 callback、不回傳 model，也不由 `GameSettings` 推算 session policy。

## Current Evidence

- `StockMarketController` 建構時原先從 `currentModel()` 取得 model 後直接讀取 `isNewsSandboxSession()`；`applyGameMode()` 原先透過公開 `withCurrentSession(Function)` 查詢同一政策。
- `StockMarketModel.isNewsSandboxSession()` 是可覆寫 getter，讀取 model-owned `SANDBOX_EVENT_NEWS` policy。為避免 root/model locks 內 virtual-dispatch 到 subclass，新 root query 使用直接讀取 private final `sessionGamePolicy` 的 `isNewsSandboxSessionPolicy()` final accessor。Career 使用 `CAREER_EVENT_ISOLATION`；News Sandbox policy 與 Controller 的 `GameMode` 不相同。
- `GameSessionRuntime` 已有 private `withRootOwnedSession` lifecycle helper；本 query 可沿 root → model lifecycle lock 路徑讀取政策。
- 同一 Controller 仍保存 `currentModel()` 回傳的 model reference；本 Phase 不遷移此 alias 或其他 raw model consumers。
- 原有五個 Controller callback callsites 中，只有 policy query 無副作用；本 Phase 已遷移該點，其餘四處 Main Force 手動設定、Elite Bots 設定及 event／retail tuning 需另行處理。

## In Scope

- 新增 `GameSessionRuntime.isCurrentSessionNewsSandbox()`，使用 private root-owned helper，回傳 model-owned policy boolean。
- 新增 `StockMarketModel.isNewsSandboxSessionPolicy()` public final accessor，直接讀取 private final session policy；保留既有可覆寫 `isNewsSandboxSession()` API 給舊呼叫端。
- 將 `StockMarketController` constructor 與 `applyGameMode()` 兩處 News Sandbox policy read 改用該 query。
- 保持標準 session factory 語義：News Sandbox 回傳 true；Career 與其他非 News Sandbox 場次回傳 false。新 query 依 private final session policy 判斷，不採用舊 virtual getter override，也不得用 `gameSettings.getMode() == GameMode.SANDBOX` 推算 session policy。
- 更新 parent Phase／`docs/architecture/gaps.md`，記錄本 query 的遷移與仍未完成的 callbacks。

## Out of Scope

- Controller view、模式選單、按鈕、版面、UI acceptance 或正式 Career UI 啟動。
- `currentModel()`、Controller 保存的 model reference、其他 model getters、listeners、diagnostics、`updateCompetition()` 或其他 raw consumers。
- Main Force 手動 phase／lock／replace command。
- Elite Bots API、Career 使用方式、人數、身份、策略與 RNG cadence。
- Event parameters／retail strategy tuning API 或 Career NPC difficulty 規則。
- 宣稱其他 Controller callback 已遷移，或宣稱 Gate A、Gate B、E3A.7 完成。

## Architecture Decision Reference

- [ADR：Career model lifecycle callback boundary](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md)
- [ADR：E3A.7 Career raw-information boundary](../architecture/adr-career-information-boundary-e3a7.md)
- [E3A.7 parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)

## Dependencies

- 使用 `GameSessionRuntime` private root-owned helper 與 root → model lifecycle lock；不得繞回公開 `withCurrentSession(Function)`。
- Runtime query 透過 `StockMarketModel.isNewsSandboxSessionPolicy()` 讀取 private final policy；不呼叫可覆寫的 `isNewsSandboxSession()`。
- Lifecycle callback Phase 仍為 `PENDING_ACCEPTANCE`；本 query 的 source／compile evidence 不代替該 Phase 行為驗收。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：新增只回傳 boolean 的 fixed-purpose session policy query。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：新增直接讀取 private final policy 的 public final accessor；舊 public virtual getter 保留。
- `StockMainAction/src/main/java/StockMainAction/controller/StockMarketController.java`：改接建構與 `applyGameMode()` 兩處政策讀取。
- `docs/architecture/gaps.md` 與本 E3A.7 parent Phase：記錄已遷移 query 與剩餘 aliases。

## Acceptance Criteria

1. 新 Runtime query 不接受 Supplier／Function，不回傳 model、policy object 或 live reference。
2. Query 在單一 root → model lifecycle boundary 讀取目前場次 private final model policy，經由 final accessor，無 virtual dispatch。
3. 標準 session factory 中 News Sandbox 回傳 true；Career 與其他非 News Sandbox session 回傳 false；結果不由 UI `GameMode` 或舊 getter override 推導。
4. Controller constructor 與 `applyGameMode()` 均使用新 query，不再以 `withCurrentSession(Function)` 讀取該 policy。
5. Controller 其他 raw model paths 與四個 callback callsites 不變，並保留為明確 follow-up。
6. 本 Phase 不宣稱 Controller 可啟動 Career，也不宣稱 Gate A／E3A.7 完成。

## Acceptance Status

- AC 1–4：靜態結構與 compile-only 已檢查接線及簽名；Legacy／News Sandbox／Career 標準場次回傳值由 linked acceptance child 以 1/1 定向測試驗收，獨立複審 PASS，無 P0–P3。
- AC 5–6：改動範圍／文件已保留明確界線；不代表其他 Gate 通過。
- AC 2–3 的實作另由 final accessor 靜態讀取 private final policy；workspace 外 subclass 相容性未驗證。Repository 內未找到舊 getter override。
- Terra Max 獨立靜態複審完成，指定範圍無未解 P0–P3。Runtime 原為 untracked，Controller 與 Model 含大量既存 dirty changes，無法只依 Git HEAD 獨立重建本 slice 完整前後 parity；Controller 的 mixed line endings 來源亦無法判定。
- 原生 UI、完整 Career 啟動及 runtime checks 未執行。

## Test Strategy

僅需定向驗收：Legacy、News Sandbox、Career 各檢查 boolean；source search 確認 Controller 兩處都走新 query、query 只回傳 boolean 且無 callback，model accessor 為 final 並直接讀 private final policy。原 implementation pass 依避免過度驗證要求未新增或執行測試；後續單一 targeted test 與 source scan 已記錄於 linked acceptance child。未執行其他測試或 UI。

## Expected Evidence

- Runtime query 簽名及 root → model lifecycle boundary。
- Controller 兩處政策讀取接線的 source search 結果。
- `mvn -q -DskipTests compile` 與 `git diff --check`。
- 行為測試與 Career UI/runtime 啟動未驗證事項列明；不得由本 Phase 宣稱 Gate A／E3A.7 PASS。

## Risks

- 若以 `GameSettings` mode 代替 model-owned policy，可能把畫面模式誤當 session policy。
- 若 query 繞回公開 callback，會重開 lifecycle callback 邊界。
- Controller 兩處查詢改以 private final session policy 為準，因此不再尊重外部 subclass 對舊 virtual getter 的 override；repo 內沒有找到 override，但 workspace 外 subclass 未知。新 public final accessor 也可能與外部同名方法衝突。
- Controller 仍保留 `currentModel()` 回傳值並使用其他 raw getters；本切片不封閉那些路徑。
- Career 尚無正式 Controller／UI 啟動入口；本 query 不會使 Career Controller 成為可用入口。

## Rollback

若 policy 值或鎖範圍不符，撤回 Runtime query 和兩處 Controller 接線；若 extension 相容性必須重新評估，Career Controller query 保持 gated，另立政策 contract。不得為恢復 Controller 行為重新開放任意 Function。Legacy／Sandbox 標準 factory policy 語義須保持。

## Open Questions

- Main Force 手動控制是否須由 runtime 強制 Sandbox-only、以及權威模式來源，未在本 Phase 決定。
- Elite Bots 的 Career roster、數量、身份、策略與 RNG cadence 尚無 GDD／ADR 決策；不得新增 Career configure API。
- Career event／retail difficulty tuning 尚未定案；不得以 BEGINNER／PRO／SANDBOX mapping 推導 Career 行為。

## Implementer Boundary

- 僅新增固定用途 News Sandbox query、改接 Controller 兩處 policy read、更新必要進度文件。
- 可覆寫的舊 getter 不得改為 final；新 final accessor 只能直接讀取 private final session policy。
- 不新增 Elite Bots、Main Force 或 event／retail config API；不修改 Controller UI、`currentModel()`、其他 raw aliases、Career launch、persistence／publish 或 Gate B。
- 若需要讀 UI mode、暴露 live model、改 Career roster／策略或改鎖序，停止並交 Architect／Planner。
