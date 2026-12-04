# Phase 3B.6 — 公開情報特性化與 V1 語義凍結

## Phase 狀態

- Phase ID：`3B.6`
- 狀態：實作及定向驗證完成；Reviewer re-review 未發現未解 P0／P1；Engineering Gate PASS。
- 範圍：凍結既有 L1 public market signal、L2 anonymous participant activity 與 simulation-owned journal 的 V1 語義；不調整生產行為。
- UI：本 Phase 無 UI 修改；原生 Windows UI 驗收仍 Deferred，最後再做。
- 架構決策：沿用 [ADR-0001](../architecture/decisions/ADR-0001-market-and-information-truth.md)。本 Phase 不改 public contract、Persistence V1、OrderBook 或帳務邊界。

## Goal

彙整已完成的 seeded long-run、保留上限、重播、query cadence 與 save/load generation 證據，明確界定「訊號不是事實真相或交易保證」，並凍結玩家可見的公開情報 V1 語義。這是證據與合約凍結階段，不是訊號調參或新增玩法階段。

## In Scope

1. 重用 Phase 3B.1、3B.2、3B.3.4A.1 已完成的 characterization 與 runtime 證據，不重跑長跑矩陣。
2. 固定列出 public signal、anonymous activity、freshness、history completeness、retention 與 session generation 的 V1 行為。
3. 為 `expiresTick` 邊界補一個直接測試：到期 tick 保留為 `AGING`，下一 tick 移除。
4. 將 false positive、stale、unknown、partial 的可驗證意義與限制寫入此報告及 `gaps.md`。

## Out of Scope

- 不更動 signal/activity threshold、expiry、retention default 或 pattern 語義。
- 不啟用 `PARTIAL`／`IDENTIFIED` attribution，不引入 hidden-truth oracle 或自動判定假設真假。
- 不修改 persistence、OrderBook、AccountLedger、NPC 行為、交易建議或 Swing UI。
- 不重跑完整 Maven suite、21,000／16,000-tick 長跑矩陣，或原生 UI 驗收。

## Dependencies 與影響範圍

- 架構／玩法依據：[ADR-0001](../architecture/decisions/ADR-0001-market-and-information-truth.md)、[Phase 3B 設計 §18](../design/PHASE_3B_PLAYER_MARKET_INTELLIGENCE.md) 及 [GDD 第九章](../gdd/09-next-phase-gameplay-plan.md)。
- 沿用的來源與測試：`model/intelligence`、`model/intelligence/activity`、`application/intelligence`、`persistence/session`；直接新增的測試只在 `PublicMarketSignalEngineTest`。
- 文件：本報告與 [architecture gaps §2.28](../architecture/gaps.md)。
- Implementer boundary：只可整理文件及新增直接合約測試；不得改動任何 production behavior。

## 凍結的 V1 合約

### L1 public market signal

- 僅由公開成交、價格／K 線、五檔聚合、成交流與公開事件 facts 推導；不讀取 actor owner、Goal、Belief、Memory、Portfolio 或未送出委託。
- 固定類型：`PRICE_TREND`、`VOLATILITY_CONDITION`、`VOLUME_SURGE`、`TRADE_FLOW_PRESSURE`、`ORDER_BOOK_IMBALANCE`、`SPREAD_CONDITION`、`LIQUIDITY_THINNESS`、`LARGE_TRADE_ACTIVITY`。
- `bias` 固定為 `UP`、`DOWN`、`BUY_PRESSURE`、`SELL_PRESSURE`、`BALANCED`、`NEUTRAL`、`UNKNOWN`；`condition` 固定為 `NORMAL`、`ELEVATED`、`LOW`、`TIGHT`、`WIDE`、`THIN`、`UNKNOWN`。
- `strength` 固定為 `WEAK`／`MODERATE`／`STRONG` 的序位強度，不是機率；`evidenceQuality` 固定為 `LOW`／`MEDIUM`／`HIGH`，描述樣本品質，不表示正確率。
- 每一類最多一個 current signal；同語義觀察會 coalesce。過期依 simulation tick 判斷，不使用 wall clock。
- `expiresTick` 當 tick 仍保留且 freshness 為 `AGING`；只有 `tick > expiresTick` 才移除並計入 expiry。`CURRENT`／`AGING` 是單一 signal 的 freshness，不代表整段歷史完整。
- L1 transition history 上限為 256 筆。
- Freshness vocabulary 為 `CURRENT`、`AGING`、`EXPIRED`；journal transition kind 為 `ACTIVATED`、`CHANGED`、`EXPIRED`、`REACTIVATED`，layer 為 `L1_MARKET_SIGNAL` 或 `L2_PARTICIPANT_ACTIVITY`。

### L2 anonymous participant activity 與 journal

- 固定 activity type：`LARGE_CAPITAL_ACTIVITY`、`MOMENTUM_CHASING_ACTIVITY`、`ABSORPTION_ACTIVITY`、`CONCENTRATED_SELLING_ACTIVITY`、`LIQUIDITY_PROVISION_ACTIVITY`、`LIQUIDITY_WITHDRAWAL_ACTIVITY`。
- Activity bias 固定為 `BUY_SIDE`、`SELL_SIDE`、`TWO_SIDED`、`MIXED`、`NEUTRAL`、`UNKNOWN`；每一類最多一個 current activity，bounded transition history 上限為 256 筆。
- V1 attribution 一律為 `UNKNOWN`。`PARTIAL` 與 `IDENTIFIED` 僅為未啟用的未來邊界；不得以 market pattern、衝突數或大單直接宣稱角色身份。
- 每個 completed simulation tick 由 `GameSessionRuntime` 擁有的 journal 至多產生一次 L1/L2 與轉折；query/read 只讀 immutable projection，不推進市場或 intelligence state。
- Transition identity 為 `(generation, sequence)`。預設 journal 保留上限是 512 筆或 600 simulation ticks，並以 `droppedCount`／completeness 說明資料淘汰；這是可調 retention policy，不是永久平衡規則。
- intelligence journal 是 `DERIVED_REBUILDABLE`，不存入 Persistence V1。successful Load／New Game 使用新 generation；舊 generation cursor 不讀取新 session 的 records。

### 玩家解讀邊界

- **False positive**：目前沒有獨立的 hidden-truth／outcome 標籤，所以不能計算 precision、recall 或 false-positive rate。candidate、activation、conflict、expiry 次數都不是 false-positive 數。
- **Stale**：單一 signal 在到期 tick 為 `AGING`，之後移除並產生 expiry transition；history cursor 的 `complete=false`／`droppedCount>0` 表示歷史被 retention 淘汰，與 signal stale 是不同狀態。
- **Unknown**：`UNKNOWN` bias 或 participant attribution 代表公開證據不足以定向／歸因，不得以猜測補值。
- **Partial**：缺少必要輸入時只回報 typed insufficient/deferred，不能合成 signal；`PARTIAL` attribution 目前未啟用，不能當作 unknown 的自動升級。
- 所有 signal/activity 都是市場痕跡與可檢驗線索，不等於角色意圖、未來價格方向、假設真偽或獲利保證。

## Acceptance Criteria 與證據

| AC | 結果 | 證據與範圍 |
|---|---|---|
| 1. Seeded L1 長跑及 bounded state 可追溯 | PASS | [3B.1 report](PHASE_3B_1_PUBLIC_MARKET_INTELLIGENCE_REPORT.md) 記錄 21,000 ticks；seed `987654 × 10,000` 的 current signal 上限為 8、L1 transition 上限 256。journal 512 records／600 ticks 的政策與實際保留數據見 [3B.3.4A.1 report](PHASE_3B_3_4A_1_SIMULATION_OWNED_PUBLIC_INTELLIGENCE_JOURNAL.md)。此處重用既有報告，不重跑。 |
| 2. L2 長跑／衝突與稀疏現象有記錄 | PASS | [3B.2 report](PHASE_3B_2_PARTICIPANT_ACTIVITY_REPORT.md) 記錄 16,000 ticks；`LIQUIDITY_WITHDRAWAL_ACTIVITY` 稀疏或未出現、部分 pattern conflict-heavy，列為 calibration evidence，不視為成功率。 |
| 3. query cadence 不改變權威輸出，重播 deterministic | PASS | [3B.3.4A.1 report](PHASE_3B_3_4A_1_SIMULATION_OWNED_PUBLIC_INTELLIGENCE_JOURNAL.md) 記錄 no-query／不同 query cadence 的市場與 journal fingerprints 相同，以及 deterministic generation/sequence。 |
| 4. retention 與 save/load generation 有界且隔離 | PASS | 同上 journal report：512 records／600 ticks、completeness metadata、successful Load 新 generation；[runtime tests](../../StockMainAction/src/test/java/StockMainAction/application/intelligence/PublicMarketIntelligenceRuntimeTest.java) 覆蓋 replay、Load reset 與舊 cursor 隔離。 |
| 5. unknown、insufficient、匿名 attribution 不洩漏 private truth | PASS | [3B.1／3B.2 reports](PHASE_3B_1_PUBLIC_MARKET_INTELLIGENCE_REPORT.md) 與 [3B.2 boundary tests](../../StockMainAction/src/test/java/StockMainAction/model/intelligence/activity/ParticipantActivityBoundaryTest.java)；`PARTIAL`／`IDENTIFIED` 未啟用。 |
| 6. expiry tick 邊界明確 | PASS | `PublicMarketSignalEngineTest#signalsExpireBySimulationTickAndNotWallClock` 新增 `expiresTick` 當下 `AGING` 及下一 tick 移除斷言；本次單一測試方法通過，`1 test / 0 failures / 0 errors`。 |
| 7. accuracy／false-positive claims 有明確限制 | PASS | 沒有 outcome oracle；本報告明定不得由 activation、conflict 或 expiry 數推導準確率，也不宣稱盈利或訊號等於真相。 |
| 8. 無 production contract 或 UI scope 變更 | PASS | production code、Persistence V1、交易／撮合／帳務與 UI 均未改；原生 UI acceptance 維持 Deferred。 |

## Test Strategy 與執行結果

- 重用已記錄的 characterization/runtime 證據；不再執行 21,000／16,000 tick 長跑或完整 Maven suite。
- 本次只執行：`mvn -q "-Dtest=PublicMarketSignalEngineTest#signalsExpireBySimulationTickAndNotWallClock" test`。
- 結果：`1 test / 0 failures / 0 errors / 0 skipped`。
- 未執行 full `mvn test`、原生 UI、人工點擊、performance benchmark 或新的 hidden-truth accuracy study。

## 風險、Rollback 與後續

- 已知 P2：部分 L1 signal active ratio 偏高；L2 pattern 有 conflict-heavy、稀疏及 evidence-not-ready 分布。它們是待產品／平衡決策的觀察值，這個 freeze 不調參。
- 512 records／600 ticks 是具名可調政策；日後若玩家研究需要不同回看窗口，應以實際容量與閱讀需求另開 phase。
- 若未來要開啟 `PARTIAL`／`IDENTIFIED` 或計算準確率，必須先提出可驗證的 public identity/outcome evidence 與新 information contract，再做 architecture review；不得將 debug truth 混入 Career projection。
- Rollback：本 Phase 無 production 行為變更；可獨立撤回本報告、`gaps.md` §2.28 及新增的到期邊界斷言。
- 下一階段候選應依 GDD 第九章缺口重新立 Phase spec。named actor attribution 會擴張目前凍結的 public information contract，必須先經 Architecture Decision；本報告不預先授權該擴張。

## Open Questions

- 本 Phase 沒有阻擋實作的 open question；目前的 512 records／600 ticks 僅凍結為 named/configurable defaults，不承諾為永久相容常數。
- 是否開啟 `PARTIAL`／`IDENTIFIED` attribution 留給後續 Phase 決定；若選擇擴張，需先確認可對玩家公開的身份證據，再完成 Architecture Decision 與新 Phase spec。

## Reviewer Gate

- Reviewer 檢查 Phase spec 完整性、AC 證據定位、語義邊界與 scope；修正報告狀態及 AC1 證據來源標示後 re-review。
- 結果：未發現未解 P0／P1；Engineering Gate：**PASS**。已知 calibration observations 保留為 P2，不阻擋此 freeze。
