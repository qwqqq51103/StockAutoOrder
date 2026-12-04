# Phase 3B.7A — 玩家本人成交回顧

## Phase 狀態

- Phase ID：`3B.7A`
- 狀態：後端實作與定向驗證完成；獨立 Reviewer re-review 通過，無未解 P0／P1。
- Architecture Decision：[ADR：玩家本人成交回顧](../architecture/adr-player-trade-research-evidence-3b7a.md)。
- UI：本 Phase 只交付 backend query／command／domain；畫面與原生驗收最後再做。

## Goal

玩家可把自己目前場次、bounded transaction journal 已記錄的 settled fill 手動附到既有假設，標示支持、反證或背景並加註記，之後回研究冊檢視。此來源不保證列出每筆已結算 fill；關聯只表示玩家選擇回顧該記錄，不表示研究造成交易或系統驗證了假設。

## Architecture Decision Reference 與 Dependencies

- 沿用 [ADR：玩家本人成交回顧](../architecture/adr-player-trade-research-evidence-3b7a.md)及既有 [ADR：場次內玩家研究](../architecture/adr-player-research-3b4.md)。
- 依賴 Phase 3B.4 的 generation-scoped `PlayerResearchNotebook`、Phase 3B.5 的既有手動送單流程，以及 `GameSessionRuntime` lifecycle／generation boundary。
- 成交只能來自現有 `OrderBook` committed transaction journal；命令沿用 `FormalTradingCommandGateway`。不另外執行撮合、結算或交易。

## In Scope

1. 在既有研究冊加入 typed、detached 的玩家私人成交回顧；公開轉折證據維持原 DTO 與語義，私人 fill 使用獨立 DTO／option，避免混入 public journal。
2. 查詢目前場次可附加的玩家 fill；來源窗口與正式玩家成交 projection 一致，最多最近 100 筆玩家可見成交。窗口內必須同時符合：
   - 交易是目前 model 中可確認對應已結算 fill 的 live、已記錄 `Transaction`，不是 restored transaction；此 bounded journal 可能因 post-trade recording failure 遺漏已結算 fill，不能宣稱為完整交易帳本。
   - 買賣雙方恰好一方是目前 `PersonalAI`；非本人或雙邊都是本人者排除。
   - tick 非負、價格為 finite positive、成交量為正。
   - 交易 ID 在可見窗口中恰好出現一次；缺失、重複或無法重驗時 fail closed。可見窗口內的單一重複 ID 將該 ID 的所有候選排除；若 transaction ID uniqueness contract 本身被證實失效，才 reopen ADR。
3. 查詢與附加使用 `GameSessionRuntime.withCurrentSession(expectedGeneration, ...)`，在 runtime lifecycle lock 與 model lifecycle boundary 內讀取、重驗及修改研究；不得在鎖外保留 model reference。附加前重查 generation、假設與交易來源，再複製 bounded immutable snapshot。欄位為 generation、交易 ID、symbol、玩家方向、價格、成交量、tick、counterparty display label 與 label 狀態。
4. Counterparty label 上限為 120 Unicode code points；空值、「未記錄身分」或舊資料 fallback「未記錄身分（舊資料）」記為 `UNKNOWN`，超限截斷記為 `UNVERIFIED_TRUNCATED`，其餘記為 `UNVERIFIED`。所有 label 狀態都不得當成 actor identity 或公開 attribution。
5. 每一筆部分成交視為獨立 fill。相同 `(generation, transactionId)` 不可重複附加到同一假設；不同假設可各自引用。來源之後離開可見窗口時保留已附加 snapshot，並標示目前來源不可取得。
6. 公開與私人證據合計沿用每個假設 32 筆上限。新增／移除回顧會遞增既有 research revision，並遵守現有 generation、discard-token 與 Load 防遺失閘門。
7. successful Load publish 新 generation 並清除研究與回顧；failed Load 保留目前 generation 內容。新建 `GameSessionRuntime` 從 generation 1 與空研究冊開始。本 Phase 不新增 in-process New Game 路由；若日後加入，須另訂原子 session replacement 與研究重置語義。新資料不寫入 Persistence V1。
8. 只新增後端 query、command 與 domain 支援，不改任何 Swing component、layout、timer 或 UI acceptance。

## Out of Scope

- 啟用具名 NPC activity、`PARTIAL`／`IDENTIFIED` attribution，或讀取 `TransactionAttributionIndex`。
- 把私人 fill 放進 public transition journal、NPC projection 或市場共同可見資訊。
- 由 counterparty 字串推定 `AgentIdentity`，或由系統自動評分、修正假設、改 confidence/status。
- 建立假設與交易之因果歸屬、自動交易、交易建議或新的下單條件。
- 修改 OrderBook、AccountLedger、價格、委託生命週期、NPC 行為、RNG、tick 順序或 Persistence V1／snapshot／codec。
- 使用 restored fills、跨 generation／跨存檔回顧，或在本 Phase 做 UI。
- 新增 in-process New Game lifecycle route／UI；目前啟動新場次會建立新的 model/runtime，並非既有 runtime 內的 generation reset。

## Affected Modules／Files／Contracts

- `application/research`：`PlayerResearchNotebook`、`PlayerResearchHypothesisView`、`PlayerResearchWorkspaceView`、`PlayerResearchEvidenceOption/Snapshot/View`；新增獨立 private trade option、snapshot、view 欄位與 attach/remove domain operation。
- `application/formal`：`FormalTradingQueryFacade`、`FormalTradingWorkspaceView`、`FormalTradingCommandGateway`；新增目前 generation 可附加 fill projection 與 generation-bound 命令。
- `persistence/session`：`GameSessionRuntime` 中的 generation、model lifecycle 重驗與 research revision 更新；不修改 persistence schema。
- `model/core`：只讀 `Transaction` committed journal 與目前 `PersonalAI` object identity；不修改撮合或交易模型。
- Tests：research notebook、formal query、gateway、runtime generation／Load boundary 及副作用測試。
- Docs：本 Phase spec、對應 implementation report 與 `docs/architecture/gaps.md`。

### Implementer Boundary

只實作本 Phase 列出的 current-generation private-fill query／snapshot／command；保留既有 public evidence DTO、交易與 persistence 邊界。若 live player ownership、ID 唯一性、tick 或 fill 數值無法在 runtime lifecycle boundary 驗證，停止該來源路徑，不得 fallback 到 restored ID 或 counterparty label。

## Acceptance Criteria

1. 查詢只回傳符合來源窗口、generation、live player ownership、有效成交欄位與唯一 ID 條件的已記錄 fill；不得宣稱 bounded journal 完整涵蓋所有已結算成交。
2. query 與 attach command 使用 `GameSessionRuntime.withCurrentSession(expectedGeneration, ...)`，在 runtime lifecycle lock 與 model lifecycle boundary 重新驗證假設、generation 與 fill；過期、已淘汰、不唯一或不符合規則的來源被拒絕，研究內容與 revision 不變。
3. 附加內容是 immutable detached snapshot，不持有 `Transaction`、`Order`、`Trader`、`UserAccount` 或 attribution object。
4. 玩家可用既有 `PlayerEvidenceRole` 選擇 `SUPPORTS`／`CONTRADICTS`／`CONTEXT` 並加註記；同一假設不能重複附加同一 fill；公開與私人來源合計最多 32 筆。
5. 新增與移除證據均更新 research revision；來源淘汰後已附加快照仍可讀，並清楚表示來源目前不在可選窗口。
6. successful Load publish 新 generation 並清除研究與回顧；failed Load 保留原 generation 內容。新 runtime 從 generation 1 與空研究冊開始；本 Phase 不新增或宣稱存在既有 runtime 內的 New Game 路由，且不增加存檔欄位。
7. 查詢、附加與移除不改市場、價格、OrderBook、AccountLedger、委託、成交或 NPC state，也不觸發假設自動評估。
8. 私人成交回顧不會被標成 public transition；對手方文字只標示未驗證／未知／截斷，不映射成角色身份。
9. 本 Phase 沒有 UI 修改；報告不得宣稱玩家已可由正式畫面操作此來源。

## Test Strategy／Expected Evidence

只執行新增或直接受影響的定向測試，不跑全專案測試、seeded long-run 或原生 UI。

- **Notebook**：不可變 snapshot、重複拒絕、公開與私人證據共用 32 筆上限、移除與 revision、來源淘汰後仍保留已附加快照。
- **Query／Gateway**：以現有 gateway 成交產生 fill、查詢 option 並手動附加；覆蓋非本人、雙邊本人、restored、舊 generation、已淘汰、不唯一 ID 與無效欄位拒絕。
- **Runtime**：generation／revision 閘門、successful Load 清除、failed Load 保留及新 runtime 初始空研究冊。沒有 in-process New Game route 可供本 Phase 驗收。
- **副作用**：附加／移除前後比對市場 tick、價格、帳戶、OrderBook、交易筆數及 NPC 狀態不變。
- **Label bound**：在既有 DTO 單元測試內覆蓋兩種未知 fallback、120 code point 截斷標籤與 unverified 狀態。
- **重播**：比較交易經濟欄位與 command outcome，不要求 UUID locator 跨 seed 相同。
- **Expected Evidence**：AC 對照表、精簡 targeted test 結果、source/gateway/runtime lifecycle review、diff scope 與 residual risk。

## Risks

- 對手方文字可能是類別或 fallback；只有 display label，不具身份證據。所有 label 都需帶未驗證狀態。
- Transaction journal 是 bounded post-trade record，可能因 post-trade recording failure 遺漏已結算 fill；本 Phase 只提供已記錄來源，不宣稱完整交易清單。若不能確認候選記錄對應已結算 fill，fail closed；若 ID uniqueness contract 被證實失效，重新開啟 ADR。
- Fill UUID 是本場次 locator，不是跨 seed replay identity；不得餵入 RNG 或 simulation branch。
- 玩家研究目前只在場次記憶體保存；切換 generation 會丟棄研究回顧，這是既有 ADR 語義，不在此擴大為跨存檔資料。
- 現有 `PlayerResearchDecisionReferencePanel` 與 `OrderEntryPanel` 只讀 public `evidence()`；本 Phase 新增的 private records 不會出現在舊畫面，畫面也可能低估證據數。此 Phase 沒有 UI 入口；UI phase 必須單獨接入並明確顯示來源區分，不能宣稱既有畫面已呈現所有 research evidence。
- **尚未重現的 source-tracing inference**：snapshot 用 `actor.personal`，正式成交 query fallback 比對 `PERSONAL`，restore 後玩家歷史可能漏列。此 Phase 排除 restored fills；不得宣稱已重現或順手修復。

## Rollback

移除本 Phase 新增的 private-fill DTO、query／command、notebook 回顧欄位與 tests 即可；若移除共享成交窗口 helper，須同時將 `FormalTradingQueryFacade` 還原為原本最近 100 筆 projection 邏輯。無需轉換存檔；既有 public evidence、OrderBook、AccountLedger 及研究 session semantics 保持原樣。

## Open Questions

- 標籤長度與狀態已固定為本 spec 的 DTO contract：最多 120 code points；unknown／unverified／unverified-truncated 三態。
- 目前沒有 in-process New Game route；若後續新增，需明確決定新場次建立、runtime generation 及研究重置的原子邊界，不可假設建立新 runtime 等同既有 runtime 的 generation 遞增。
- 若實作發現無法證明 current live journal record 對應已結算 fill，或無法安全唯一地重驗 candidate，依 fail-closed 行為拒絕；不擴大到 restored history。bounded journal 的缺漏不作完整性保證。

## Reviewer／Implementation Gate

- ADR 與本 Phase spec 必須先由 Reviewer 確認無未解 P0／P1，再開始 implementation。
- 若實作需要改 public signal／L2 attribution、Persistence V1、transaction identity contract、OrderBook 或 NPC behavior，暫停相關工作並重新開啟 Architecture Decision。
- 實作後 Reviewer 已完成全 Phase re-review：無未解 P0／P1，Engineering Gate PASS。P2 證據限制與未執行項目記於 implementation report；它們不代表 bounded journal 完整、restored exclusion branch 已直接測試、NPC cognition 已快照或 replay 已驗證。
