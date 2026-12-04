# Phase 3B.10 E3A.7 — Career last-known indicator getter denial

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_CAREER_LAST_KNOWN_INDICATOR_GETTER_DENIAL` — `DONE_WITH_RESIDUAL_RISK` (2026-11-13)

## 目標

阻止 Career 呼叫者直接從公開 scalar getter 讀取不帶 generation、availability 或來源 tick 的 last-known MACD/K 值。同時保留 NPC 讀取相同快取值，以及 General、Legacy、Sandbox、detached `RESTORING` 的 getter 行為與 virtual dispatch。

## 範圍內

- 在 `StockMarketModel.getLastMacdHist()`、`getLastK()` 開頭使用 constructor-fixed Career information check；Career 呼叫在讀取快取前以既有安全 `IllegalStateException` 拒絕。
- 新增 package-scoped internal helpers：Career 直接讀取既有快取；非 Career 呼叫原 public virtual getter。
- 遷移已確認的 model snapshot、Main Force、RetailInvestorAI 呼叫點。
- 更新 E3A owner inventory，記錄公開 getter 拒絕、helper 限制與 NPC cache 語義。

## 範圍外

- 指標算法、快取更新時點／數值、NPC 決策順序或輸入值。
- fresh Career sample query、Career persistence／restore、Legacy snapshot wire 或 UI。
- `GameSessionSnapshotService` 的 Legacy snapshot assembler；Career capture 必須繼續在它讀取 scalar getter 前拒絕。

## 架構決策依據

- [Career 指標樣本 ADR 與 Career getter denial addendum](../architecture/adr-career-public-technical-indicator-samples.md)。
- 使用者已採納重開 ADR 並封鎖 Career 直接 getter；Architect 複核 addendum 通過。

## 依賴

- `StockMarketModel.isCareerInformationRestricted()` 是 constructor-fixed 資訊路由，不得以可變 session origin 代替。
- Career snapshot capture 仍由 `captureTechnicalIndicatorsState()` 先行拒絕；Career persistence 維持 fail closed。

## 受影響模組、檔案與契約

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：兩個 public getter、package-scoped helpers、`createBotMarketFrame()` 與 `createInstitutionalMarketSnapshot()`。
- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`：所有已確認的 MACD/K 決策與診斷讀取點。
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java`：所有已確認的 MACD/K 讀取點。
- `docs/architecture/career-continuation-owner-inventory.md`：指標快取與查詢邊界。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_LAST_KNOWN_INDICATOR_GETTER_DENIAL.md`。
- 相鄰不變路徑：`GameSessionSnapshotService` 的 Legacy assembler 不變；fresh Career sample query 與 metadata 不變。

## 驗收條件

1. Career 直接呼叫兩個 public getter，皆在讀取 backing cache 前以 `IllegalStateException` 拒絕；不回傳 NaN、fresh sample 或 last-known scalar。
2. 兩個 internal helpers 為 package-scoped，不增加 public model getter。
3. Career helper 回傳原本的 backing cache 值；不讀 freshness sample，也不改變 NPC 決策時間、值或 cache 更新。
4. General、Legacy、Sandbox 與 detached `RESTORING` 保留 public getter 簽章／回傳行為；helper 經原 public virtual getter 讀取，保留子類覆寫 dispatch。
5. 所有已確認的 model、Main Force、RetailInvestorAI 呼叫點改走 helper，包含診斷路徑。
6. Legacy snapshot assembler 不變；Career capture gate 必須在 scalar getter 求值前拒絕。
7. 本 Phase 不更改 E3B continuation，不改 fresh sample query，不開啟 Career save/load。

## 驗收結果

1. **PASS** — Career 直接呼叫兩個 public getter 均收到 `IllegalStateException`；測試先寫入可辨識 cache 值，再確認 public getter 不回傳該值。
2. **PASS** — Production helpers 為 package-scoped，沒有新增 public model getter。
3. **PASS** — Career helpers 回傳相同 backing cache 值；另外執行一個 Career admitted tick，確認 actor 決策路徑在 public getter 拒絕後仍能完成且未凍結交易日。
4. **PASS** — 子類 sentinel 證明非 Career virtual dispatch；detached `RESTORING` 保留還原值；Legacy／News Sandbox getter 與 helper 保持可用。
5. **PASS** — Production caller scan 確認模型快照、Main Force、RetailInvestorAI 決策與診斷 consumer 都走 helpers；剩餘直接呼叫只在 Legacy snapshot assembler。
6. **PASS** — Legacy assembler 未修改；其 capture 先呼叫 `captureTechnicalIndicatorsState()`。既有 Legacy snapshot capture 方法與 Career getter denial 測試通過。
7. **PASS** — 沒有更動 E3B continuation、fresh sample query、save/load 或 UI。

## 測試策略與證據

- `mvn -q '-Dtest=StockMarketModelCareerLastKnownIndicatorGuardTest' test`：5/5 通過。
- `mvn -q '-Dtest=GameSessionSnapshotCaptureTest#captureIsDetachedValidatedAndSemanticallyRepeatable' test`：1/1 通過。
- 獨立 Reviewer 複審：PASS，沒有未解 P0／P1；未發現範圍或相容性缺陷。
- 未執行完整 Maven suite 或原生 UI；兩者不屬本 Phase 驗收範圍。

## 風險

- 漏遷移任何 Career consumer，會使 NPC／診斷路徑撞上 getter denial。
- 非 Career helper 若直接讀 backing field，會破壞子類 virtual dispatch。
- 用錯 session-origin 判斷可能誤擋 detached `RESTORING`。
- Package helper 是程式碼邊界，不是同 JVM 安全沙箱；未知外部 Career 呼叫者會由取得值改為收到拒絕。

## 回復方式

成對回退兩個 Career getter guard、兩個 helper 與所有遷移呼叫點。保留 fresh sample query 與 Career persistence gate，不以舊 cache 取代新鮮查詢。

## 未決問題

沒有待使用者決定的問題。若發現未列出的 production consumer、capture 順序不同，或必須改變 `RESTORING`／virtual dispatch 語義，停止並重新檢視 ADR。

## Implementer 邊界

只修改本 Phase 列出的兩個 getter guard、package-scoped helpers、確認過的 model／MainForce／RetailInvestorAI consumers、owner inventory 與本 Phase 文件。不得修改 `GameSessionSnapshotService`、cache 算法／更新點、NPC 決策／數值、fresh sample query、UI、save wire、Career restore 或 E3B。

## 實作狀態

- `mvn -q -DskipTests compile`：通過。
- Production caller scan：模型快照、Main Force 與 RetailInvestorAI 已改用 package-scoped helpers；剩餘直接 public getter 呼叫只在 Legacy snapshot assembler，Career capture 仍先由 `captureTechnicalIndicatorsState()` 拒絕。
- 獨立 Reviewer：PASS，未發現 P0–P3。
- 窄範圍動態驗收與 Legacy snapshot capture：6/6 通過；Phase 狀態為 `DONE_WITH_RESIDUAL_RISK`。

## 殘餘風險

- Package helper 是程式碼邊界，不是同 JVM 安全沙箱；未知外部 Career getter 呼叫者會收到已核准的拒絕。
- Career actor tick 只以一個固定 seed 驗證；不代表完整長跑或整體 Career 玩法已驗收。
