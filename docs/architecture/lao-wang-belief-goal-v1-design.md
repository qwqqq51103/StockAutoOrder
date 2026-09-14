# Lao Wang Belief → Goal V1 Design

日期：2026-09-13
狀態：**DESIGN SELECTED；SHADOW ONLY IN NEXT PHASE；GOAL_AWARE NOT ACTIVATED**
actor：`actor.lao_wang`
legacy binding：`RetailInvestor3`
personality：`CONTRARIAN`

## 1. Design intent

老王的 Cognitive V1 已能從公開市場痕跡形成可能錯誤的 `BeliefView`，但目前這個 view
在 pre-decision 後被丟棄，沒有改變 Goal 或交易行為。本文件定義下一階段如何把 Belief
限制在 Goal layer：Belief 可以影響「這個結果是否仍有 thesis、是否值得開始追求」，但
不能直接回答「現在買幾股、用什麼價格、是否進入風控、如何撮合」。

老王的反向投資個性不是一條保證獲利的規則。以下 mapping 是可被錯誤、衝突、過期與
市場反應推翻的 actor-specific interpretation；它不讀 future price、不用 truth comparator
修正，也不把任何 proposition 當成市場真相。

## 2. Lao Wang thesis vocabulary

### 2.1 BUILD_POSITION thesis

```text
LAO_CONTRARIAN_ACCUMULATE_WEAKNESS_V1
```

語意：公開市場看起來偏弱、過熱後失去延續性或賣壓增加時，老王認為 crowd 可能過度
悲觀，建立有限部位可能有反向價值；但這不是「看跌所以必買」，也不是「賣壓越大越安全」。

### 2.2 REDUCE_POSITION thesis

```text
LAO_CONTRARIAN_REDUCE_INTO_STRENGTH_V1
```

語意：已有部位時，若公開訊號顯示上行／買盤延續且 crowd 可能過度擁擠，老王可以把
曝險降回 account/exposure policy 允許的目標；這不是強制清倉，也不是看到一個 bullish
signal 就必然賣出。

### 2.3 Goal 與 thesis 的關係

`AgentGoal` 的 `BUILD_POSITION`／`REDUCE_POSITION` 仍是 settled asset outcome。上述
thesis 是 actor-private、versioned、bounded context，建議在未來以 `goalId + thesis`
關聯，而不是把 `BeliefView` 欄位塞進現有 `AgentGoal` record。Goal progress 仍由
`GoalProgressEvaluator` 讀 settled holdings 計算。

## 3. Proposition role mapping

以下是 Lao Wang V1 的 **goal-relative role**。`SUPPORT` 先是 Cognitive V1 對 proposition
的 stance；表格中的「primary／corroborating／contradiction」是 Lao Wang policy 的
二次解讀，不是把 stance 改寫成真值。

| frozen proposition | BUILD support | BUILD contradiction / counter-context | REDUCE support | REDUCE contradiction / counter-context | liquidity role |
|---|---|---|---|---|---|
| `breakout_exhausted` | **primary support**：延續性可能衰竭，符合逆向累積 thesis | buying weakness 可能已失去安全邊界；若只孤立出現仍不足以 invalidate | counter-context：可能不需要在強勢中減碼 | **primary contradiction**：減碼入強 thesis 的理由減弱 | 不影響 |
| `selling_pressure_strengthening` | **corroborating context**：群眾偏弱可支持逆向觀察，但不可單獨買入 | 若伴隨其他 collapse evidence，可降低新 Goal eligibility；不能單獨 invalidate | counter-context：賣壓增加時，減碼入強 thesis 變弱 | 可作 contradiction，但需新鮮且持續 | 不影響 |
| `breakout_genuine` | **contradiction**：上行延續與逆向累積 thesis 不一致 | 可作 persistent invalidate evidence，仍需 hybrid gate | **primary support**：可在強勢／延續中降低曝險 | 若與 exhaustion conflict，不足以單獨 replace | 不影響 |
| `buying_pressure_strengthening` | counter-context：crowd buying 使逆向累積的便宜性下降；saturated 時不得放大 | 不能單獨 invalidate | **corroborating context**：crowd strength 支持減碼入強 | 單獨 buying pressure 不足以建立／替換 REDUCE | 不影響 |
| `liquidity_tightening` | uncertainty only；不能當 primary support | 不能單獨 block／invalidate | uncertainty only；不能當 primary support | 不能單獨 block／invalidate | 可要求其他新鮮 confirmation，不能把 UNKNOWN 當 safe |

### 3.1 為什麼不直接使用 BUY / SELL

`selling_pressure_strengthening → BUY` 與 `buying_pressure_strengthening → SELL` 都是
不安全的 shortcut。前者可能是逆向機會，也可能是基本面崩壞；後者可能是 crowd 過熱，
也可能是健康突破初期。Belief policy 只能提供 Goal thesis evidence；真正的 directional
tactical action 仍由既有 tactical source／adapter 產生。

## 4. Goal creation contract

Goal creation 必須同時滿足三組條件：

### 4.1 Account candidate

既有 `LaoWangGoalPolicyAdapter` 的 exposure／account policy 先判斷是否存在可行
`BUILD_POSITION` 或 `REDUCE_POSITION` candidate。它必須檢查：

- settled cash、available cash、settled shares、available shares；
- frozen assets 與已有 open order；
- target delta 是否為正且可執行；
- 不能裸空、不能合成 holdings、不能由 Belief 填補資源。

若沒有 account candidate，結果是 `NO_GOAL`，不因 Belief signal 建新 Goal。

### 4.2 Thesis evidence

candidate direction 必須經 actor-specific mapping：

- BUILD：至少一個 `breakout_exhausted` primary support，並由新鮮的
  `selling_pressure_strengthening` 或其他合約允許的 independent context corroborate；
- REDUCE：至少一個 `breakout_genuine` primary support，並由新鮮的
  `buying_pressure_strengthening` 或其他 independent context corroborate；
- primary／corroborating 都必須是 ACTIVE、非 conflict、非 saturation sole trigger；
- `UNKNOWN`、`STALE`、`RETIRED` 不能完成此 gate；
- `liquidity_tightening` 只能作 uncertainty guard，不是必要的全局安全旗標。

第一版 shadow 使用 `2 consecutive + 3 qualifying ticks / 8-tick window` 的 provisional
envelope。若只看到一個 proposition，即使 confidence=1.0，也只記 `INSUFFICIENT_CONFIRMATION`。

### 4.3 Stability and anti-thrash

candidate 還必須通過：

- current Goal absent 或已在前一 tick terminal；
- same-direction 50 tick cooldown；
- cross-direction 3 stable eligible ticks / 8 tick window；
- 沒有 risk pause、open-order obstruction 或 execution feasibility failure；
- 不在同一 tick 由 Belief decision 再進一次 Goal creation。

## 5. Goal keep / invalidation contract

### 5.1 KEEP

以下都維持 current Goal `KEEP`，不因缺資料自行殺 Goal：

- Belief 全部 UNKNOWN；
- Belief 只有 STALE／RETIRED；
- supporting evidence 不足 persistence gate；
- conflicting active evidence；
- saturated buying pressure 但沒有獨立 corroboration；
- sparse liquidity；
- tactical 暫時相反但 existing tactical invalidation gate 尚未達標；
- tactical 是 HOLD 或 normal opposite signal 仍在 WAIT semantics 內。

`KEEP` 不等於一定要下單；同一 tick execution layer 仍可因 tactical／risk 產生 WAIT、
HOLD 或 defensive maintenance。

### 5.2 INVALIDATE

只有以下 unified gate 都成立時，才可對 current Goal 產生 `INVALIDATE`：

1. Goal 尚未由 settled progress 完成；
2. 對 current Goal 的 contradiction role 已是 ACTIVE、新鮮且非 conflict-only；
3. contradiction 至少連續 3 個合格 tick，且 bounded 8-tick window 至少 3 個合格 tick；
4. settled `GoalProgress` 沒有達到 meaningful progress guard；
5. saturated pressure 不是唯一 Goal authority；
6. Risk 不是 active／recovering／fallback freeze；
7. unified coordinator 尚未在同一 tick 產生其他 terminal lifecycle decision。

BUILD 的 persistent `breakout_genuine`（可搭配 buying pressure）可以成為 thesis
contradiction；REDUCE 的 persistent `breakout_exhausted` 或 selling pressure 可以使
減碼 thesis 失去支持。但任何一個 signal 都不能自動把 Goal 變成 opposite Goal。

### 5.3 Tactical reconciliation

既有 `LaoWangGoalLifecyclePolicy` 的 opposite tactical accumulator 保留為 Phase2B
compatibility evidence。在新的 composite path：

- 它輸出 typed continuation signal，不直接呼叫 Goal mutation；
- signal 可作為 unified invalidation 的一個 channel 或作為 execution correction；
- Belief channel 不會覆蓋 tactical channel；
- completion、risk freeze、settled progress、same-tick separation 的 priority 由一個
  coordinator 統一處理。

這讓 Phase2B 的 pathological lock-in protection 不會因 Belief coverage sparse 而消失，
也避免兩個 policy 各自維護不同 cooldown／terminal state。

## 6. WAIT / HOLD / no Goal examples

| scenario | Goal decision | execution meaning |
|---|---|---|
| BUILD current Goal + normal BEARISH tactical | `KEEP` | `WAIT`，因 Goal 仍有效但方向不相容 |
| REDUCE current Goal + normal BULLISH tactical | `KEEP` | `WAIT` |
| current Goal + source HOLD／low confidence／no-op | `KEEP` | `HOLD` |
| no Goal + account BUILD candidate + only UNKNOWN | `NO_GOAL` | 不產生 execution intent |
| no Goal + account candidate + conflict | `NO_GOAL` | 不產生 execution intent |
| current Goal + belief contradiction below gate | `KEEP` | tactical 仍可 WAIT/HOLD/ALLOWED |
| current Goal + belief invalidation gate pass | `INVALIDATE` | terminal zero-intent outcome；不 reverse |
| paused Goal + risk unresolved | `PAUSE` | bounded defensive maintenance only |
| paused Goal + risk stable resolved + thesis still valid | `RESUME` | 回到 normal evaluation；不是同 tick replacement |

## 7. Uncertainty, saturation and conflict examples

### 7.1 UNKNOWN is not safe

若 `liquidity_tightening` 沒有 snapshot，interpreter 輸出：

```text
liquidityRole = UNOBSERVED
liquiditySafety = NOT_ESTABLISHED
soleBlock = false
soleSupport = false
```

它不會被轉成「流動性安全」，所以 `liquidity UNKNOWN treated SAFE = 0`；但也不會把
所有 existing Goal 強制 pause。

### 7.2 Saturated buying pressure

若 `buying_pressure_strengthening` confidence 接近 1.0，而其他 proposition UNKNOWN：

```text
buyingPressure = CORROBORATION_ONLY
saturatedPressureSoleGoalDecision = 0
Goal decision = KEEP 或 NO_GOAL（依是否已有 Goal）
```

不能因飽和值高就建立 REDUCE，也不能因同一值讓 BUILD 立即 INVALIDATE。

### 7.3 Conflicting breakout beliefs

若 `breakout_genuine` 與 `breakout_exhausted` 都 ACTIVE 且達到 provisional band：

```text
conflictState = CONFLICTED
no current Goal -> NO_GOAL
current Goal -> KEEP
```

只有後續新鮮 evidence 將其中一方從 conflict 中穩定分離，才重新計算 persistence。

## 8. Wrong-belief semantics

Phase2C.5 必須提供 synthetic fixture：讓老王收到與 hindsight truth 不一致的 BeliefView，
但不把 truth 傳入 policy。預期行為是：

- interpreter 依 BeliefView deterministic 產生 `GoalEvidenceAssessment`；
- coordinator 依 bounded policy deterministic 產生 `GoalDecision`；
- 不回頭修正 Belief，不比較 future price，不將結果標記為「系統自動知道錯了」；
- 若 wrong Belief 導致 `CREATE`／`KEEP`／`INVALIDATE`，這是允許的角色失誤；
- test 只驗證 deterministic decision、boundary 與 rollback，不驗證 hindsight profitability。

## 9. Actor-scoped activation matrix

| mode | Lao Wang Belief | Goal effect | other actors |
|---|---|---|---|
| `BELIEF_OFF` | 不更新、不讀取 | 完全既有 route | 不變 |
| `OBSERVE_ONLY` | 更新 immutable view | view 丟棄；Goal 不變 | 不變 |
| `GOAL_SHADOW` | 更新並計算 shadow evidence/decision | actual Goal/account/order/market 不變 | 不變 |
| `GOAL_AWARE` | 更新並讀取 view | Phase2C.5 parity 後才另行 activation | 不變 |

本設計只選定 `GOAL_SHADOW` 作下一 implementation phase 的 target；沒有把它寫入目前
`BeliefRuntimeMode`，也沒有解除目前 `GOAL_AWARE` reserved guard。

## 10. Phase2C.5 shadow success metrics

每一個 actor／seed／horizon 必須保留 bounded aggregate，至少包括：

- proposed `CREATE`、`KEEP`、`INVALIDATE`、`REPLACE`、`PAUSE`、`RESUME`、`NO_GOAL`；
- each rate per 1000 ticks；
- Goal lifetime、same-direction cooldown、cross-direction stabilization duration；
- belief/tactical conflicts、uncertainty blocks、wrong-belief decisions；
- saturated buying pressure sole Goal decision（要求 exact 0）；
- sparse liquidity sole block；
- `liquidity UNKNOWN treated SAFE`（要求 exact 0）；
- STALE sole create/invalidate（要求 exact 0）；
- RETIRED contribution（要求 exact 0）；
- same-tick opposite Goal（要求 exact 0）；
- Goal oscillation、reversal、replacement churn、completion-first violations；
- canonical pause interval trace與max-pause fallback state。

正式 UI 不顯示上述 private counters；它們只供 test/support diagnostics。
