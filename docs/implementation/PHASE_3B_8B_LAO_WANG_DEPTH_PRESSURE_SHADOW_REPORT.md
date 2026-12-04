# Phase 3B.8B — 老王五檔深度影子比較實作紀錄

## Phase 狀態

- Phase ID：`3B.8B`
- 實作：完成。
- 定向驗證：通過，`8/8`。
- Reviewer Gate：PASS；無未解 P0／P1／P2。
- Architecture Decision：[ADR：Phase 3B.8B 老王五檔深度影子比較](../architecture/adr-lao-wang-depth-pressure-shadow-3b8b.md)
- Phase Specification：[Phase 3B.8B 規格](PHASE_3B_8B_LAO_WANG_DEPTH_PRESSURE_SHADOW_SPEC.md)
- 原生 UI 驗收：依使用者要求延後。

## 實作結果

- 新增純計算 `LaoWangDepthPressureShadowComparator`，讀取 legacy imbalance 與匿名 `PublicMarketDepthObservation`；只使用最多五檔剩餘量，以 `double` 計算五檔 imbalance。
- 比較器區分 `COMPARABLE`、`UNAVAILABLE`、`BOTH_SIDES_EMPTY`、`BUY_SIDE_EMPTY`、`SELL_SIDE_EMPTY`。不可比較時不輸出深度 imbalance 或方向；`±0.18` 僅為探索性參照，邊界值歸類為 `NEUTRAL`。
- `LaoWangBeliefRuntime` 只在 Belief 啟用時計算並保留單筆 package-local 結果；`BELIEF_OFF` 不計算。mode reset 與 continuation restore 清除結果；`RuntimeState` 沒有新增欄位。
- 沒有新增 Evidence 或修改 `LaoWangBeliefExtractor`、Belief engine、Goal、訂單、交易、Persistence、public journal 或 UI。`docs/architecture/gaps.md` 新增 §2.32；G-06 維持缺少。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| 1. 可比較深度的 imbalance 與候選方向 | PASS | `LaoWangDepthPressureShadowComparatorTest` 驗證新舊方向可分歧，且有效新深度有方向與比例；比較器僅消費 scalar／enum／immutable levels。 |
| 2. unavailable 與空側語義 | PASS | 同一測試分別驗證 unavailable、雙側空、買側空、賣側空，均不輸出深度方向。 |
| 3. 嚴格 `±0.18` 邊界 | PASS | 正負恰等於門檻時，legacy 與深度候選方向皆為 `NEUTRAL`；方向分歧 fixture 證明嚴格門檻外可分類。 |
| 4. BELIEF_OFF、單筆暫存、reset／restore 清除 | PASS | `LaoWangBeliefRuntimeTest` 驗證關閉模式不計算、診斷只回報最新 tick，restore 與 mode reset 均清除。 |
| 5. 不改 Belief 與 continuation 狀態 | PASS（定向測試＋source review） | 有無有效深度的相同 observation，其 last evidence、Belief view fingerprint、計數、trace 與 `RuntimeState` 相同；Goal／交易呼叫鏈未讀取 shadow 結果。 |
| 6. G-06 與 UI 狀態 | PASS | Gap §2.32 保持 G-06 缺少；程式未改 UI，原生驗收延後。 |

## 驗證

- `mvn -q '-Dtest=LaoWangDepthPressureShadowComparatorTest,LaoWangBeliefRuntimeTest' test`：`8 tests / 0 failures / 0 errors / 0 skipped`。
- 首次同一組測試有 `1` 項斷言失敗：測試直接比較沒有 value-based `equals` 的 `BeliefView` 物件；已改為比較 view fingerprint 及各 continuation 欄位，重跑後 `8/8` 通過。程式輸出及 view fingerprint 證明 Belief 行為一致。
- `git diff --check`：本 Phase 涉及 tracked files 的指定路徑 exit `0`；Git 僅回報 LF-to-CRLF informational warnings。新增檔案以 `rg -n '[\t ]+$'` 獨立檢查，沒有 trailing whitespace。
- 全專案 Maven suite、long-run、replay 與原生 UI 未執行，符合本 Phase 定向驗證範圍。

## Review 與修正

- Terra Max Reviewer Gate：**PASS**；無未解 P0／P1／P2。Reviewer 提出的 P3 為實作報告缺少 diff-check 記錄，已補上並完成文件範圍 re-review，無新增 finding。

## 限制與剩餘風險

- 數量總和以 `double` 累加 `long`，非常大數值存在精度近似。
- 舊前五筆委託樣本與新五檔價位樣本，以及買賣側 snapshots，沒有跨側原子一致性保證。
- 舊門檻不是新五檔 Belief policy 的校準結果；五檔正式進入 Belief、來源去重／provenance、空側 policy 及舊存檔相容性仍需後續 Architecture Decision。
- 本 Phase 不完成 PLAYER 辨識、Attention 或 G-06，也不包含任何 UI 驗收。

## Rollback

依 ADR 移除 comparator、runtime 單筆暫存與呼叫、對應定向測試、Phase 3B.8B 文件及 Gap §2.32；沒有持久資料需要遷移。
