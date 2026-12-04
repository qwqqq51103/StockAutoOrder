# Phase 3B.8B — 老王五檔深度影子比較

## Phase 狀態

- Phase ID：`3B.8B`
- 狀態：實作、定向驗證及 Reviewer Gate 完成；正式讓五檔深度影響 Belief 仍為 Pending。
- Architecture Decision：[ADR：Phase 3B.8B 老王五檔深度影子比較](../architecture/adr-lao-wang-depth-pressure-shadow-3b8b.md)
- Implementer：Main Agent；本專案未設 Project Worker。
- 原生 Windows UI 驗收：依使用者要求延後至玩法完成後。

## Goal

在老王既有 pre-decision observation 中，同 tick 對照舊委託失衡與匿名五檔深度，並在記憶體中最多保留一筆 shadow 診斷結果，以確認新舊樣本何時產生不同候選方向；不改變 NPC 的 Belief、Goal 或交易行為。

## In Scope

- 新增純計算 `LaoWangDepthPressureShadowComparator`。
- 兩側均 `AVAILABLE` 且兩側均有價位時，以 `double` 累加最多五檔剩餘量，計算 `(買量 - 賣量) / (買量 + 賣量)`。
- 舊失衡與可比較的新深度使用嚴格 `> 0.18`、`< -0.18` 候選方向分類；等於門檻時為 `NEUTRAL`。門檻只供探索性比較，未校準為新政策。
- 深度狀態分別保留可比較、不可用、雙側空及買側／賣側單側空；不可比較時不產生深度方向或失衡值。
- 僅在 Belief runtime 啟用時，計算並保留最多一筆 package-local shadow 結果。
- mode boundary reset 與 restore continuation 清除結果；不納入 `RuntimeState`。
- 新增定向測試、更新 Gap，並建立本 Phase 規格與實作報告。

## Out of Scope

- 修改 `LaoWangBeliefExtractor`、`ActorBeliefEngine`、Goal、訂單、交易、撮合、帳務、價格、RNG 或其他 actor。
- 建立或送入 Evidence；把新深度餵入 Belief／Goal／交易；調整既有 Belief V1 門檻或飽和政策。
- 玩家辨識、Attention、公開情報 journal、Persistence schema／continuation state、Career/Sandbox UI 或原生 UI 驗收。
- 宣稱 G-06 已完成。

## Architecture Decision Reference

沿用 [ADR：Phase 3B.8B 老王五檔深度影子比較](../architecture/adr-lao-wang-depth-pressure-shadow-3b8b.md)。實作不得跨越 ADR 的 Reopen Trigger。

## Dependencies

- Phase 3B.8A 已把 immutable `PublicMarketDepthObservation` 接入老王 `ActorObservation`。
- 老王 Belief Cognitive V1 contract 凍結既有前五筆委託量的失衡 evidence 語義；五檔價位聚合是不同樣本。
- 舊失衡與兩側深度由現有分開取得的快照形成，沒有跨側原子一致性保證。

## Affected Modules / Files / Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangDepthPressureShadowComparator.java`：純計算比較器與 bounded immutable 結果型別。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangBeliefRuntime.java`：啟用模式下計算、保留單筆診斷，並在 reset／restore 清除；不改 `RuntimeState`。
- 新增 comparator 定向測試；擴充 `StockMainAction/src/test/java/StockMainAction/model/agent/LaoWangBeliefRuntimeTest.java`。
- 更新 `docs/architecture/gaps.md` §2.32，G-06 保持缺少。
- 新增 `docs/implementation/PHASE_3B_8B_LAO_WANG_DEPTH_PRESSURE_SHADOW_REPORT.md`。

## Acceptance Criteria

1. 可比較的有效深度會回傳五檔失衡值及探索性方向；比較器只讀 DTO scalar／enum／levels，不接觸訂單、owner 或玩家資料。
2. 任一側 `UNAVAILABLE` 時回傳不可用狀態且沒有深度方向；AVAILABLE 雙側空及單側空各有明確狀態，均沒有深度方向，不解讀為中性。
3. 舊／新方向分類均採嚴格門檻；恰等於正負 `0.18` 時為 `NEUTRAL`。
4. `BELIEF_OFF` 不計算；啟用模式最多留一筆結果；mode reset 與 restore continuation 後結果為空。
5. 相同 observation 有無 shadow 比較，不改變既有 evidence、Belief view、更新／重複更新計數、診斷 trace 與 `RuntimeState`；Goal／交易未接入 shadow 的結果由呼叫鏈與 diff source review 確認。
6. G-06 仍記錄缺少，原生 UI 驗收仍延後。

## Test Strategy

- 執行 comparator 與 `LaoWangBeliefRuntimeTest` 定向測試，涵蓋方向分歧、availability／空側、`±0.18` 邊界、大數量浮點累加，以及 BELIEF_OFF、runtime 狀態不變、reset／restore 清除。
- 執行 `git diff --check`；檢查本 Phase diff 未跨入 ADR 禁止模組。
- 不執行全專案測試、long-run、replay 或 UI 驗收。

## Expected Evidence

- 定向測試的測試數與結果。
- 每項 Acceptance Criteria 的結果與必要 source review 證據。
- 本 Phase 檔案的 Git diff；無未記錄 Scope Creep。
- 獨立 Reviewer Gate 結果。

## Risks

- `double` 對 `long` 數量總和是近似值。
- 舊委託樣本與五檔價位樣本，以及買賣側 snapshot，並非同一原子時點。
- 舊 `±0.18` 僅作方向對照，不能視為新五檔 policy 校準結果。
- 若診斷結果被連接到 Belief、Goal、交易、公開 UI 或 persistence，會改變 ADR／合約範圍，必須停止並重新開 Architecture Gate。

## Rollback

移除比較器、runtime 單筆暫存與呼叫、定向測試、本 Phase 文件及 §2.32 紀錄即可；無持久資料需遷移。

## Open Questions

正式五檔 evidence 的 threshold／saturation、空側及 unavailable 語義、來源去重與 provenance、舊存檔續跑和 rollback 相容性，留待後續 Architecture Decision，不阻擋本 shadow-only Phase。玩家辨識、Attention window／decay 與觀察者差異仍未決。

## Implementer Boundary

Main Agent 僅修改上述比較器、`LaoWangBeliefRuntime`、定向測試、Gap、Phase 規格與報告。不得修改 `LaoWangBeliefExtractor`、Belief engine、Goal、交易、Persistence、public intelligence journal、其他 actor 或 UI；如發現實作需要跨越該範圍，停止並回報。
