# Phase 3B.10 E3A.7：Career 個人統計診斷隔離

## 狀態

`PENDING_ACCEPTANCE`。E3A.7 第七項產品規則已採納；本切片已改為固定分類碼的私有有界診斷緩衝區並通過 production compile／窄 source checks，獨立 Reviewer 未發現 P0–P3。動態隱私、overflow、Legacy/Sandbox parity 證據仍待完成；整體 Gate A 尚未完成，Gate B 未授權。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_PERSONAL_STATISTICS_DIAGNOSTIC_BOUNDARY`

## Goal

Career 的本人統計查詢／成交回呼不將原始例外文字或統計細節送入共用全域日誌；Legacy／Sandbox 保留既有日誌文字、分類及呼叫順序。

## In Scope

- `PersonalStatistics` detached `PlayerAccountFacts` 路徑改用 private、bounded、無一般 query route 的統計診斷緩衝區；只記錄固定分類碼，不保存例外、例外文字或帳務值。
- `PersonalStatisticsManager.fromPlayerAccountFacts()` 標記為 Career 本人統計路徑；該路徑的資訊訊息不寫入共用全域 logger，錯誤僅記固定分類碼。
- Career 統計摘要失敗時回傳安全錯誤結果，不要求玩家檢查共用日誌。
- GENERAL／Legacy／Sandbox 維持既有 `MarketLogger` level、文字、category 及呼叫點語義；logger singleton 僅在一般模式首次記錄時 lazy 初始化。
- 更新 E3A.7 parent、ADR、owner inventory、gap 與本 Phase evidence。

## Out of Scope

- Career logger UI、全域日誌視窗重設計、其他 controller/actor logger producer。
- 新增 Career diagnostics query/persistence 路徑，或改變統計、交易、撮合與帳務結果。
- E3A.7 Gate A/B 整體完成、Career 啟動、E3B/E3C、E4、UI 與存讀。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` §「已核准產品／資料語義」第 7 項：Career 玩家日誌只含核准公開事實、本人委託／成交與安全錯誤；敏感診斷留在可信內部路徑。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`：Gate A 先遷移可信 consumer；不以此切片宣告 Gate A/B 完成。

## Dependencies

- `PersonalStatistics.fromPlayerAccountFacts()` 已只持有 detached 本人帳務 facts supplier。
- `PersonalStatisticsManager.fromPlayerAccountFacts()` 是目前唯一 production Career factory callsite。
- Career persistence 仍 fail closed；沒有可供此切片使用的 Career player log/query contract。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/PersonalStatistics.java`
- `StockMainAction/src/main/java/StockMainAction/controller/PersonalStatisticsManager.java`
- E3A.7 ADR、parent Phase、owner inventory、`gaps.md` 與本 Phase 文件。

## Acceptance Criteria

1. detached player-facts 路徑不初始化或呼叫共用 `MarketLogger`，且不保留 `UserAccount`／`PersonalAI` 引用。
2. Career 統計路徑不將 exception/message、現金、部位、成交數量或價格送入共用日誌；私人診斷僅為固定分類碼、容量有限且無公開讀取路徑，滿載時標記不完整並丟棄。
3. Career 摘要錯誤結果不提示玩家查看共用日誌；統計錯誤仍維持現有 incomplete/fallback 語義。
4. GENERAL／Legacy／Sandbox 保留原 logger level、message、category 與控制流程。
5. 本切片不改交易、研究、統計數值、Career persistence、UI 或其他 producer，且不宣稱 E3A.7 Gate A/B、E3A 或 E4 完成。

## Test Strategy

- 依使用者「不要過度驗證」及本回合限制，不新增或執行測試。
- 執行 production compile、窄 source checks 與 scoped diff whitespace check；source evidence 不能替代 runtime／Legacy-Sandbox parity 驗收。

## Expected Evidence

- Career route gate 先於 `MarketLogger.getInstance()` 的 source evidence。
- 固定分類碼、bounded capacity、無讀取 accessor、無 raw exception/message 進入 Career buffer 的 source evidence。
- Production compile、scoped diff check 與明確列出的 runtime 驗收缺口。

## Risks

- Career 統計私有診斷目前沒有 query/export route，不能由一般玩家或一般日誌視窗查看；需等專用 trusted diagnostic contract。
- Career Controller/日誌視窗尚未成為受支援的啟動路徑；本切片不證明完整 Career logs UI 隔離。
- lazy logger 會將 Legacy／Sandbox singleton 初始化延後到首次一般日誌呼叫，但不改既有記錄內容與順序。

## Rollback

移除 Career route guard 會讓共享 logger 重新取得 Career 統計資料或錯誤文字，須同步重開 E3A.7 第七項邊界；不得以恢復原始錯誤訊息作為 Career 診斷替代。

## Open Questions

- 無待決產品語義；若要讓 Career 玩家查看診斷，須另定義可信且用途固定的日誌 contract。

## Implementer Boundary

只修改上述兩個統計類別與列明的文件；不得延伸到 `StockMarketController`、其他 logger producer、Career launch、UI 或 persistence。

## Implementation Evidence

- `mvn -q -DskipTests compile` 成功。
- Narrow source check 確認兩類都移除 eager static `MarketLogger` singleton、Career buffer 有 256-entry bound 及 incomplete marker。
- `git diff --check` 對兩個 Java source files exit 0；Git 僅提示 `PersonalStatistics.java` 工作樹內容將依既有 profile 保持 CRLF。
- 獨立 Reviewer 檢查程式碼與更新後文件，未發現 P0–P3。
- 沒有新增或執行測試，符合本回合「不要過度驗證」要求。Career runtime privacy、buffer overflow/append failure 與 Legacy/Sandbox parity 未動態驗證，因此 Phase 保持 `PENDING_ACCEPTANCE`。
