# Phase 2B.4F.1 — Lao Wang Goal-direction Behavior Contract Review

## Review metadata

- Phase：`Phase 2B.4F.1`
- Review date：2026-09-13
- Review scope：只審查 Lao Wang candidate path 的 Goal-direction 行為；不修改 production behavior。
- Candidate actor：`actor.lao_wang`
- Legacy binding：`RetailInvestor3`
- Personality：`BotPersonality.CONTRARIAN`
- Review status：`REVIEW`
- Activation decision：本階段不接受目前 WAIT contract 作為 V1 activation contract；需要先完成 Goal lifecycle / thesis invalidation 設計。

本階段的結論不是「Goal-aware runtime 的 Option 2 沒有實作」，而是「Option 2 已經形成可觀測且可回滾的 runtime path，但目前的 Goal persistence 在長時間相反 tactical evidence 下過強」。因此這是一個行為契約與產品設計 gate，並非本階段 production implementation failure。

本階段沒有新增 `docs/architecture/lao-wang-v1-behavior-contract.md`：該文件只在目前行為被判定為 `CURRENT_BEHAVIOR_ACCEPTABLE` 時建立；本次 verdict 不符合建立條件。

## 1. Executive Verdict

### 1.1 結論摘要

| 問題 | 結論 |
|---|---|
| Phase2B.4F.1 review | `REVIEW` |
| WAIT 行為 | `PATHOLOGICAL`（不是因為單次 WAIT，而是持續相反 evidence 下的 active/no-progress lock-in） |
| Goal persistence | `TOO_STRONG` |
| Persistent contrary evidence | `HIGH` |
| Contrarian personality | `PRESERVED` |
| Goal lifecycle gap | `MATERIAL` |
| Thesis invalidation | `NEEDED_BEFORE_V1` |
| Current WAIT contract | `DO_NOT_ACCEPT` |
| Lao Wang V1 | `NEEDS_GOAL_DESIGN` |

### 1.2 最重要的 evidence

正式五次 run（四個 1500 ticks，加上 `987654` 的 5000 ticks）共觀察 11,000 個 tick、29 個 Goals、3,312 個 WAIT episodes。WAIT episode 本身全部只有 1 tick，但這是因為 source `HOLD` 會切斷相鄰的 opposite-direction episode，不代表 Goal 已恢復可執行：

- 3,312 個 WAIT episodes 中只有 28 個在 20 ticks 內重新出現 `ALLOWED`，比例 `0.8454%`。
- 五個 Goal-level diagnostic windows 被判定為 potential lock-in。
- 最長 no-progress Goal 為 `987654 @ 5000` 的 `Goal1`，達 4,957 ticks。
- 同一 Goal 在 5,000 ticks 結束仍為 `ACTIVE`，settled progress 停在 1,200 shares。
- aggregate WAIT duration 的 `p50/p95/max` 都是 1；episode duration 很短，但 Goal-level persistence 很長。

因此，單看「WAIT 不會連續很多 tick」會得到錯誤結論；正確分析單位是 Goal-level contrary-evidence window，而不是只有相鄰 tactical action 的 episode。

## 2. Current Intentional Divergence

### 2.1 Candidate 與 legacy 的刻意差異

目前 candidate 將 Goal direction 放在 tactical execution 之前：

- `BUILD_POSITION + normal BULLISH BUY`：可形成 `ALLOWED`。
- `BUILD_POSITION + normal BEARISH SELL`：形成 `WAIT`，保留 BUILD Goal，不執行相反方向的 SELL。
- `REDUCE_POSITION + normal BEARISH SELL`：可形成 `ALLOWED`。
- `REDUCE_POSITION + normal BULLISH BUY`：形成 `WAIT`。
- source `HOLD`、低信心、數量為零、不可執行或 execution no-op：形成 `HOLD`。
- risk / resource / existing execution gate 可形成各自的 risk 或 feasibility 結果，不被誤記為 Goal direction WAIT。

這個差異是有意設計，不是 `GoalDirectionCompatibility` 將字串 `BLOCKED_BY_GOAL` 改成 `WAIT`。新 path 實際經過：

```text
LaoWangRuntime
  -> NamedAgentRuntime
  -> LaoWangGoalPolicyAdapter
  -> LegacyRetailTacticalPolicyAdapter
  -> LaoWangRiskPolicyAdapter
  -> GoalAwareRetailExecutionStrategy
  -> ExecutionProposal
  -> OrderIntent
  -> existing Retail execution gateway
```

`GoalDirectionCompatibility` 仍可供 compatibility mode 使用，但本 review 的 candidate normal-decision path 由 `GoalAwareRetailExecutionStrategy` 組合 Goal、TacticalAssessment 與 Risk。

### 2.2 WAIT 與 HOLD 的正式語意

| Disposition | 語意 | 是否代表 Goal 仍有方向性？ |
|---|---|---:|
| `WAIT` | Goal 仍有效，tactical assessment 有意義，但當前市場方向與 Goal 不相容；暫不送出相反方向交易 | 是 |
| `HOLD` | 沒有可執行 tactical proposal、source HOLD、低信心、不可執行、no-op 或其他 execution feasibility 原因 | 不一定 |
| `ALLOWED` | Goal 與 tactical action 相容，且 risk / resource / execution gate 通過 | 是 |

本次資料證明 WAIT 與 HOLD 在 runtime trace 中是可分辨的：aggregate 有 3,312 個 WAIT ticks 與 7,493 個 HOLD ticks，且 candidate diagnostics 沒有把兩者合併成單一 blocked counter。

## 3. Goal Lifecycle

### 3.1 Goal 建立順序與 ownership

Goal 在 tactical source decision 前由 Goal policy / `NamedAgentRuntime` 依 account / exposure / contrarian state 建立或維持；不是收到 BUY/SELL 後才反推一個 Goal。Goal progress 使用 settlement observation / `GoalProgress`，沒有使用未成交 pending order 或價格變化冒充進度。

Lao Wang runtime 不擁有第二個 Account、Portfolio 或 OrderBook：

- stable identity：`actor.lao_wang`
- legacy actor：同一個 `RetailInvestor3`
- account owner：同一個 `RetailInvestorAI`
- matching：既有 `OrderBook`
- accounting：既有 `UserAccount` / `AccountLedger`

### 3.2 Formal run lifecycle aggregate

| Runs | Goals | Completed | Aborted | Replacement events | Active at end |
|---:|---:|---:|---:|---:|---:|
| 5 | 29 | 15 | 9 | 9 | 5 |

`Replacement events` 是在新 Goal 取代舊 Goal 時觀察到的 replacement count；這些 replacement 同時造成前一個 Goal 的 abort state。沒有發現 Goal 永久停在不可辨識的未定義 state，但也沒有足夠的 thesis invalidation / timeout state 讓長時間反向 evidence 能結束或重建 Goal。

### 3.3 Representative Goal records

以下是 harness 對每個 unique Goal state 所做的摘要；不是只記錄最後一個 tick：

| Run | Goal | Goal type | Target delta | 結束狀態 | Settled progress | Execution evidence | Review relevance |
|---|---|---|---:|---|---:|---|---|
| 42 @ 1500 | `actor.lao_wang.goal.1` | `BUILD_POSITION` | 18,000 | `ACTIVE` | 2,437 | 24 accepted / 22 fills | 之後長期 SELL→WAIT，仍未 invalidated |
| 1001 @ 1500 | `goal.1` | `BUILD_POSITION` | 18,036 | `ABORTED` / replaced at 948 | 10,504 | 46 accepted / 41 fills | 有少量 compatible re-entry，最後由 replacement 結束 |
| 1001 @ 1500 | `goal.17` | `BUILD_POSITION` | 372 | `ACTIVE` | 0 | 0 accepted / 1 fill observed | 44 次 opposite evidence 後仍未重新 ALLOWED |
| 20260911 @ 1500 | `goal.1` | `BUILD_POSITION` | 18,036 | `ABORTED` / replaced at 949 | 7,560 | 12 accepted / 21 fills | 沒有 compatible re-entry，靠 replacement 結束 |
| 20260911 @ 1500 | `goal.9` | `BUILD_POSITION` | 1,396 | `ACTIVE` | 0 | 0 accepted / 0 fills | 126 次 opposite evidence 後仍 active/no-progress |
| 987654 @ 1500 | `goal.1` | `BUILD_POSITION` | 18,000 | `ACTIVE` | 1,200 | 14 accepted / 14 fills | 472 次 opposite evidence，沒有 re-entry |
| 987654 @ 5000 | `goal.1` | `BUILD_POSITION` | 18,000 | `ACTIVE` | 1,200 | 14 accepted / 14 fills | 1,616 次 opposite evidence，仍 active/no-progress |

### 3.4 Lifecycle gap

目前有 completion、abort、replacement 的一般 lifecycle，但沒有一個明確的「原 Goal thesis 已被長期觀測推翻」狀態。若不引入 Belief / Memory，本 gap 仍可用最小的 Goal-level invalidation / expiry contract 處理；本 review 不在本階段實作。

判定：`LIFECYCLE_GAP = MATERIAL`。

## 4. Goal Episode Metrics

### 4.1 Per-run overview

| Seed | Horizon | Goals | Completed | Aborted | Replaced | Active end | WAIT episodes | WAIT ticks | WAIT share | HOLD ticks | ALLOWED ticks | Accepted orders | Fills | Settled progress |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 | 1,500 | 1 | 0 | 0 | 0 | 1 | 470 | 470 | 31.3333% | 998 | 24 | 24 | 22 | 2,437 |
| 1,001 | 1,500 | 17 | 11 | 5 | 5 | 1 | 346 | 346 | 23.0821% | 1,046 | 86 | 86 | 77 | 23,625 |
| 20260911 | 1,500 | 9 | 4 | 4 | 4 | 1 | 408 | 408 | 27.2000% | 1,073 | 16 | 16 | 29 | 10,835 |
| 987,654 | 1,500 | 1 | 0 | 0 | 0 | 1 | 472 | 472 | 31.4667% | 1,010 | 14 | 14 | 14 | 1,200 |
| 987,654 | 5,000 | 1 | 0 | 0 | 0 | 1 | 1,616 | 1,616 | 32.3200% | 3,366 | 14 | 14 | 14 | 1,200 |
| **Aggregate** | **11,000** | **29** | **15** | **9** | **9** | **5** | **3,312** | **3,312** | **30.1118%** | **7,493** | **154** | **154** | **156** | **39,297** |

`Settled progress` 是 run 中觀察到的 GoalProgress settled share delta 總量，不是市值收益，也不是 accepted order volume。

## 5. WAIT Episode Metrics

### 5.1 Per-run WAIT episodes

| Seed | Horizon | Count | p50 | p75 | p95 | p99 | Max | Average | Exit counts |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|
| 42 | 1,500 | 470 | 1 | 1 | 1 | 1 | 1 | 1.000000 | `OTHER=469`, `END_OF_RUN=1` |
| 1,001 | 1,500 | 346 | 1 | 1 | 1 | 1 | 1 | 1.000000 | `OTHER=345`, `END_OF_RUN=1` |
| 20260911 | 1,500 | 408 | 1 | 1 | 1 | 1 | 1 | 1.000000 | `OTHER=405`, `GOAL_REPLACED=2`, `END_OF_RUN=1` |
| 987,654 | 1,500 | 472 | 1 | 1 | 1 | 1 | 1 | 1.000000 | `OTHER=471`, `END_OF_RUN=1` |
| 987,654 | 5,000 | 1,616 | 1 | 1 | 1 | 1 | 1 | 1.000000 | `OTHER=1,616` |
| **Aggregate** | **11,000** | **3,312** | **1** | **1** | **1** | **1** | **1** | **1.000000** | `OTHER=3,306`, `END_OF_RUN=4`, `GOAL_REPLACED=2` |

### 5.2 Exit semantics

本次沒有把 WAIT episode 的 `OTHER` 直接解讀成「Goal 已恢復」。大多數 `OTHER` 是下一個 source assessment 變成 `HOLD`，所以 contiguous opposite tactical episode 結束，但 Goal 仍可沒有進度；真正的 compatible `ALLOWED` re-entry 另行統計。

因此，aggregate exit reason 沒有 `TACTICAL_BECAME_COMPATIBLE` 並不表示沒有任何 compatible tick，而是表示 compatible tick 沒有以該 episode exit classification 成為主要結束原因；re-entry 必須用另一個明確的 latency / within-N-ticks 指標判斷。

## 6. WAIT Duration Distribution

### 6.1 觀察結果

```text
WAIT episode count = 3,312
p50 = 1 tick
p75 = 1 tick
p95 = 1 tick
p99 = 1 tick
max = 1 tick
average = 1.000000 tick
```

### 6.2 解讀限制

這個分布受到 legacy tactical source 的 `HOLD` cadence 影響：source `SELL` 與 source `HOLD` 交錯時，WAIT episode 被切碎。它不能直接當作 Goal persistence 的分布，也不能用來證明「沒有 lock-in」。Goal-level persistent contrary window 才是本 review 的主要 gate evidence。

## 7. Re-entry

### 7.1 Within-N ticks

| Run | WAIT episodes | Any later compatible re-entry | <=1 tick | <=3 ticks | <=5 ticks | <=10 ticks | <=20 ticks | <=20 ratio |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 42 @ 1500 | 470 | 0 | 0 | 0 | 0 | 0 | 0 | 0.0000% |
| 1001 @ 1500 | 346 | 279 | 0 | 8 | 8 | 18 | 28 | 8.0925% |
| 20260911 @ 1500 | 408 | 0 | 0 | 0 | 0 | 0 | 0 | 0.0000% |
| 987654 @ 1500 | 472 | 0 | 0 | 0 | 0 | 0 | 0 | 0.0000% |
| 987654 @ 5000 | 1,616 | 0 | 0 | 0 | 0 | 0 | 0 | 0.0000% |
| **Aggregate** | **3,312** | **279** | **0** | **8** | **8** | **18** | **28** | **0.8454%** |

`Any later compatible re-entry` 可包含超過 20 ticks 的 later event；因此它不應與 `<=20 ticks` 比例混用。只有 28 / 3,312 在 20 ticks 內回到 ALLOWED，且五次正式 run 中有三次完全沒有 later compatible re-entry。

## 8. Persistent Contrary Evidence

### 8.1 Diagnostic definition

本次 test-only diagnostic 對每個 Goal 建立一個 evidence window，而不是對每個碎片化 WAIT episode 計算：

```text
oppositeEvaluations >= 10
AND Goal 在 window 結束時仍為 ACTIVE
AND first opposite evidence 後沒有 compatible ALLOWED
AND first opposite evidence 後 no-progress >= 10 ticks
```

這不是 runtime threshold，也沒有寫入 production policy；只用來判斷目前 contract 是否會把 Goal 鎖在不再前進的方向。

### 8.2 Goal-level evidence

| Run / Goal | First–last opposite tick | Opposite assessments | Max consecutive | Confidence | Compatible ALLOWED after first | Progress first→last | End state | No-progress after first | potential lock-in |
|---|---:|---:|---:|---|---:|---:|---|---:|---:|
| 42 / `goal.1` | 93–1,500 | 470 | 1 | .650→.650 | 0 | 2,437→2,437 | ACTIVE | 1,408 | Yes |
| 1,001 / `goal.1` | 93–946 | 256 | 1 | .650→.560 | 18 | 1,787→10,504 | ABORTED | 746 | No |
| 1,001 / `goal.17` | 1,209–1,500 | 44 | 1 | .870→.650 | 0 | 0→0 | ACTIVE | 292 | Yes |
| 20260911 / `goal.1` | 90–948 | 250 | 1 | .650→.650 | 0 | 7,560→7,560 | ABORTED | 859 | No |
| 20260911 / `goal.9` | 1,059–1,500 | 126 | 1 | .904→.650 | 0 | 0→0 | ACTIVE | 442 | Yes |
| 987654 / `goal.1` @ 1500 | 49–1,500 | 472 | 1 | .800→.650 | 0 | 1,200→1,200 | ACTIVE | 1,452 | Yes |
| 987654 / `goal.1` @ 5000 | 49–4,998 | 1,616 | 1 | .800→.650 | 0 | 1,200→1,200 | ACTIVE | 4,952 | Yes |

### 8.3 Why max consecutive is only 1

`maxConsecutiveOpposite=1` 是 source cadence 的結果，不是 contrary evidence 很弱：連續 SELL 中間經常插入 source HOLD，因此 contiguous consecutive counter 被切斷；但同一 Goal 的跨 tick window 仍累積 44、126、250、470 或 1,616 次 opposite assessments。這正是只看 WAIT episode 或 consecutive run 會漏掉的 lock-in pattern。

判定：`PERSISTENT_CONTRARY_EVIDENCE = HIGH`。

## 9. No-progress Goals

### 9.1 最長 no-progress

| Run | Goal | Max no-progress ticks | End state | 主要 observed cause |
|---|---|---:|---|---|
| 42 @ 1500 | `goal.1` | 1,457 | ACTIVE | BUILD Goal 對 SELL tactical 長期 WAIT，只有 24 ALLOWED ticks |
| 1,001 @ 1500 | `goal.1` | 795 | ABORTED / replaced | replacement 前有長段低進度，之後 Goal lifecycle 結束 |
| 20260911 @ 1500 | `goal.1` | 908 | ABORTED / replaced | replacement 前未恢復 compatible progress |
| 987654 @ 1500 | `goal.1` | 1,457 | ACTIVE | settled progress 1,200 後不再增加 |
| 987654 @ 5000 | `goal.1` | 4,957 | ACTIVE | 4,952 ticks 的 persistent opposite window，沒有 thesis invalidation |

Aggregate longest no-progress 為 **4,957 ticks**。本指標從 settled progress 的最後進展計算；accepted proposal、pending order、價格上升或 account mark-to-market 都不會被誤算為 Goal progress。

### 9.2 Active/no-progress lock-in

最嚴重的 active/no-progress 組合出現在：

- `987654 @ 5000 / Goal1`：ACTIVE、1,200 settled shares、14 accepted、14 fills，之後 1,616 次 opposite evidence。
- `42 @ 1500 / Goal1`：ACTIVE、2,437 settled shares、470 opposite evidence，沒有 compatible ALLOWED after first。
- `20260911 @ 1500 / Goal9`：ACTIVE、0 progress、126 opposite evidence。
- `1001 @ 1500 / Goal17`：ACTIVE、0 progress、44 opposite evidence。

這些不是單純「當 tick 沒有下單」，而是 Goal 生命週期缺少能在 thesis 不再合理時改變狀態的契約。

## 10. Longest Episodes

若以 episode 逐一排序，所有 WAIT episode 都只有 1 tick；因此真正有用的 longest ranking 是 Goal episode：

1. `987654 @ 5000 / Goal1`：active 5,000 ticks、no-progress 4,957 ticks、WAIT 1,616 ticks、settled progress 1,200。
2. `42 @ 1500 / Goal1`：active 1,500 ticks、no-progress 1,457 ticks、WAIT 470 ticks、settled progress 2,437。
3. `987654 @ 1500 / Goal1`：active 1,500 ticks、no-progress 1,457 ticks、WAIT 472 ticks、settled progress 1,200。
4. `20260911 @ 1500 / Goal1`：replacement 前 no-progress 908 ticks、250 opposite assessments。
5. `1001 @ 1500 / Goal1`：replacement 前 no-progress 795 ticks、256 opposite assessments；此 Goal 仍有 18 次 later compatible ALLOWED。

資料顯示 replacement 可以偶爾結束舊 Goal，但它不是一個由 thesis invalidation 明確觸發的可解釋 V1 contract。

## 11. Price Context

以下是 WAIT episode 起點之後的描述性 price return，不代表 WAIT 導致價格結果，也不構成交易建議或因果分析。

### 11.1 Aggregate price context

| Offset | Samples | Average return | p50 return | Min | Max |
|---:|---:|---:|---:|---:|---:|
| +5 ticks | 3,303 | 0.001875 | 0.002205 | -0.076923 | 0.126238 |
| +10 ticks | 3,293 | 0.004071 | 0.004854 | -0.076923 | 0.131188 |
| +20 ticks | 3,278 | 0.007931 | 0.009912 | -0.140065 | 0.165919 |
| +50 ticks | 3,232 | 0.021799 | 0.024129 | -0.280130 | 0.403292 |

### 11.2 Interpretation

不同 seed 的 return range 很寬，存在正負兩側極端值；因此不能從 aggregate average 推論「WAIT 是錯的」或「WAIT 成功避開損失」。這段資料的作用是保留 subsequent market context，讓下一階段 Goal lifecycle design 可以比較 invalidation 與市場反應，而不是把價格變動當作本階段的修正依據。

## 12. Legacy Counterfactual

本次只做 source-level counterfactual，不重跑一個人為合成的 legacy world：

- 在 candidate 中，`BUILD_POSITION + source SELL` 會被 Goal-aware strategy 正式映射為 `WAIT`。
- 在 legacy route，同一個 source `BotDecision` 會交給 legacy retail execution strategy；若 risk、cash、持股、open-order、execution gate 都通過，原本的 SELL 方向仍可進入 legacy execution。
- 因為 Goal-aware path 會影響訂單是否產生與市場後續狀態，不能把 candidate 的 market state 複製給 legacy 後宣稱 exact parity。
- candidate 與 legacy 的世界結果不同，本身不是本 Phase 的 FAIL；真正的問題是 candidate 是否有足夠 lifecycle 機制避免 Goal 長期失去可執行性。

## 13. Contrarian Personality Preservation

### 13.1 Source action distribution

| Seed / horizon | BUY | SELL | HOLD |
|---|---:|---:|---:|
| 42 @ 1500 | 24 | 470 | 1,006 |
| 1,001 @ 1500 | 62 | 370 | 1,068 |
| 20260911 @ 1500 | 12 | 412 | 1,076 |
| 987654 @ 1500 | 14 | 472 | 1,014 |
| 987654 @ 5000 | 14 | 1,616 | 3,370 |
| **Aggregate** | **126** | **3,340** | **7,534** |

### 13.2 Source-to-outcome mapping

| Run | Compatible → ALLOWED | Opposite directional → WAIT | Other / HOLD → HOLD or non-directional path |
|---|---:|---:|---:|
| 42 @ 1500 | 24 | 470 | 1,006 |
| 1,001 @ 1500 | 86 | 346 | 1,068 |
| 20260911 @ 1500 | 16 | 408 | 1,076 |
| 987654 @ 1500 | 14 | 472 | 1,014 |
| 987654 @ 5000 | 14 | 1,616 | 3,370 |
| **Aggregate** | **154** | **3,312** | **7,534** |

在 actionable directional outcome 中，opposite direction 被 WAIT 的 suppression ratio 為：

```text
3,312 / (3,312 + 154) = 95.5568%
```

這不是所有 market tick 的 suppression ratio，也沒有把 source HOLD 當作被壓制的方向。Source 仍實際產生 BUY、SELL、HOLD，且同一 source action 會因 Goal direction 映射到 ALLOWED 或 WAIT；因此 personality 沒有被 common runtime 硬編成單一方向。

判定：`CONTRARIAN PERSONALITY = PRESERVED`。

## 14. Goal vs Tactical Balance

### 14.1 Balance 判斷

目前兩層責任是可辨識的：

- Goal 決定「希望完成什麼」以及可接受的方向。
- TacticalAssessment 決定「現在市場觀察到什麼方向、信心與 source reason」。
- Risk policy 決定能否在當前 exposure / open order / resource / safety context 執行。
- Goal-aware strategy 將三者組合為 ExecutionProposal。
- OrderIntent 只在 proposal 可執行時建立並交給既有 execution gateway。

因此，`GoalDirectionCompatibility` 沒有繼續作為新 path 的 normal-decision engine；新 path 確實是 Option 2。

### 14.2 Product imbalance

問題不在 tactical source 是否被讀到，而在 Goal 只有「繼續等待 compatible tactical」的正向路徑，缺少「evidence 已足以讓原 thesis 失效」的反向 lifecycle 路徑。結果是 tactical 層持續有資訊，卻不能使 Goal 轉入新的可解釋狀態。

判定：current balance 的架構分層是合理的，但 product contract 的 Goal persistence 太強。

## 15. Potential Lock-in

本次共有 **5 個** test-only potential lock-in windows：

1. `42 @ 1500 / Goal1`
2. `1001 @ 1500 / Goal17`
3. `20260911 @ 1500 / Goal9`
4. `987654 @ 1500 / Goal1`
5. `987654 @ 5000 / Goal1`

診斷條件不是 production behavior；它只是將以下組合標記出來：active Goal、長期 repeated opposite assessment、沒有 compatible ALLOWED、settled progress 沒有增加。因為五個正式 run 中每個都有至少一個符合 window，所以不能把它視為偶發單一 seed 雜訊。

判定：`POTENTIAL_LOCK_IN_EPISODES = 5`，且 evidence severity 為 `HIGH`。

## 16. Determinism

- Seed 42、1,500 ticks 的 candidate run 做 A/B replay，fingerprint 相同。
- source evaluation count 等於 horizon：每個 candidate tick 1 次。
- duplicate source evaluation count：0。
- harness 從 `LegacyRetailTacticalPolicyAdapter` 的同 tick cache 讀取原始 `BotDecision`，沒有為了報表重新呼叫 stateful source。
- 本 phase 沒有新增 Random draw；diagnostics threshold 與 counter 都是 deterministic calculation。

判定：`DETERMINISM = PASS`。

## 17. Hard Invariants

本 review harness 對每次 run 驗證：

- `OrderBook` 仍是唯一 matching engine；沒有新增第二個撮合器。
- `UserAccount` / `AccountLedger` 仍是 writable accounting truth；沒有由 Goal 或 diagnostics 寫入帳務。
- 價格維持有限且正值，沒有由 actor policy 直接改價。
- `actor.lao_wang` stable identity 未變。
- legacy binding 仍是 `RetailInvestor3`。
- 沒有第二個 Trader、Account 或 Portfolio。
- market inventory 在 run 中保持守恆。
- account available/frozen cash 與 stocks 沒有出現負值。
- Goal progress 取 settled observation，且 progress 不為負。
- private Goal / Tactical / Risk state 只在 runtime diagnostics/test trace；本 phase 沒有把真值接到正式 UI。

判定：`HARD INVARIANTS = PASS`。

## 18. Maven

### 18.1 已執行命令

在 `C:\Users\chiat\Desktop\自動掛單版本\StockMainAction` 執行：

```text
mvn -q -DskipTests compile
mvn -q -Dtest=LaoWangGoalDirectionReviewTest test
mvn -q test
git diff --check
```

### 18.2 結果

| Check | Result |
|---|---|
| Compile | PASS |
| Targeted Lao Wang review test | PASS；1 run，0 failures，0 errors，0 skipped |
| Full Maven test | PASS；383 tests，0 failures，0 errors，2 skipped |
| `git diff --check` | PASS；只出現既有工作樹的 line-ending warning，沒有 whitespace error |

Full test 中包含 Lao Wang characterization、rollback、runtime parity 與本 review test；沒有因本 phase 產生 failure 或 error。

## 19. Product Interpretation

### 19.1 WAIT 是否健康？

單次 WAIT 的語意是健康且符合已簽核決策：它清楚表示「Goal 還有效，但目前市場方向不適合執行」。問題是 WAIT 沒有被一個可接受的 Goal lifecycle 終止條件包住。當 opposite evidence 持續存在、settled progress 不再增加、Goal 仍 ACTIVE 時，WAIT 從短期 tactical patience 變成長期 product lock-in。

因此本報告將整體 current WAIT behavior 判定為 `PATHOLOGICAL`，但不是要求刪除 WAIT；是要求補上 Goal-level thesis invalidation / expiry / replacement contract。

### 19.2 是否需要 thesis invalidation？

判定：`NEEDED_BEFORE_V1`。

理由：

- 只靠 source HOLD 分段，無法表示 Goal 已恢復。
- 只靠 natural completion，對無法再取得 compatible execution 的 Goal 不足。
- 只靠 replacement，不足以讓原因可解釋，也不保證所有 seed 都會 replacement。
- 這不必然需要 Phase2C 的 Belief / Memory / Relationship；可以先設計 bounded Goal lifecycle contract，並把未來 richer belief system 留在後續 phase。

## 20. Recommended V1 Contract

### 20.1 三個選項評估

| Option | 意義 | 本次判斷 |
|---|---|---|
| A — Accept current WAIT | 直接接受目前 Goal persistence | 不接受；會把已觀察到的 active/no-progress lock-in 帶入 V1 |
| B — Accept with lifecycle follow-up | 先啟用，再承諾補 thesis invalidation | 不接受為本次 activation gate；material gap 不宜以 follow-up note 放行 |
| C — Do not accept | 暫不接受 current behavior，先完成 Goal lifecycle design | **建議** |

### 20.2 Recommended contract

`Q = DO_NOT_ACCEPT`。

在 V1 activation 前至少需要一個已簽核的 Goal-level policy，明確規定：

- prolonged opposite evidence 如何影響 Goal lifecycle；
- no-progress 與 WAIT 是否共用或分離計時；
- compatible re-entry 的最小條件與 bounded timeout；
- replacement / abort / invalidation 的 diagnostic reason；
- 不得自動把 BUILD 改成 REDUCE，不得新增 forced exit GoalType，不得因單一 tactical signal 建立新 Goal；
- 若仍維持 PAUSED / defensive maintenance，必須與 Goal direction WAIT 的語意分開。

本報告只提出 gate 結論，不在本 phase 實作上述 policy。

## 21. Recommended Next

建議下一個獨立、需 product sign-off 的 phase 為：

```text
Phase 2B.4F.2 — Lao Wang Goal Lifecycle / Thesis Invalidation Contract Design
```

該 phase 應先產出 contract、state matrix、expiry / invalidation diagnostics、rollback boundary 與 acceptance criteria；完成後才重新做 activation gate。不得在本次 review 結束後自動開始 Phase2B.3、Phase2C、Belief、Memory、Relationship 或其他 named actor migration。

### Final required status

- A. Phase2B.4F：`REVIEW`
- B. Current WAIT Behavior：`PATHOLOGICAL`
- C. Goal Persistence：`TOO_STRONG`
- D. WAIT Episodes：`3,312`
- E. WAIT Duration：`p50=1 / p95=1 / max=1 tick`
- F. Re-entry <=20：`28 / 3,312 = 0.8454%`
- G. Persistent Contrary Evidence：`HIGH`
- H. Longest No-progress Goal：`4,957 ticks`
- I. Potential Lock-in Episodes：`5`
- J. Contrarian Personality：`PRESERVED`
- K. Goal Lifecycle Gap：`MATERIAL`
- L. Thesis Invalidation：`NEEDED_BEFORE_V1`
- M. Source Exactly Once：`PASS`
- N. Determinism：`PASS`
- O. Hard Invariants：`PASS`
- P. Maven：`383 tests / 0 failures / 0 errors / 2 skipped`
- Q. Recommended Contract：`DO_NOT_ACCEPT`
- R. Lao Wang V1：`NEEDS_GOAL_DESIGN`
- S. Startup Default：`LEGACY`
- T. Kevin V1：`FROZEN`
- U. Black Shark V1：`ACCEPTED`
- V. Phase2C：`NOT_STARTED`
- W. Recommended Next：`Phase2B.4F.2 — Lao Wang Goal Lifecycle / Thesis Invalidation Contract Design`

## Intentional behavior differences

- Candidate `BUILD_POSITION + SELL` 會 `WAIT`；legacy 在 gate/resource 允許時可執行 SELL。
- Candidate `REDUCE_POSITION + BUY` 會 `WAIT`；這是與 BUILD/REDUCE Goal direction 一致的對稱規則。
- Source `HOLD` 會切碎 WAIT episode，因此 episode duration 不能代表 Goal persistence。
- 本 phase 只有 source-level legacy counterfactual，沒有 exact legacy world parity。
- 本 phase 沒有新增 production fallback、thesis invalidation、GoalType 或 forced exit。

## Information boundary

本 phase 新增的 `LaoWangGoalDirectionReviewTest` 與本報告只用於 analysis / validation。正式 UI 沒有顯示 Lao Wang 的 private Goal、TacticalAssessment、RiskAssessment、source reason 或 potential lock-in state；Career information boundary 未被放寬。

## Git diff summary

本 phase 直接新增／修改：

- `C:\Users\chiat\Desktop\自動掛單版本\StockMainAction\src\test\java\StockMainAction\model\LaoWangGoalDirectionReviewTest.java`
  - analysis-only candidate harness；加入五次正式 run、Goal lifecycle、WAIT/re-entry、contrary evidence、no-progress、price context、determinism 與 invariant assertions。
- `C:\Users\chiat\Desktop\自動掛單版本\docs\implementation\phase-2b4f1-lao-wang-goal-direction-review.md`
  - 本 review report。

本工作樹同時包含前面 Phase2B.4F 與更早 phase 的既有 production / documentation changes；本 phase 沒有回復、重寫或擴大那些變更，也沒有修改 Lao Wang production policy。

## Remaining risks

1. Goal 沒有 thesis invalidation / expiry contract，這是 activation 前的 material risk。
2. WAIT episode 被 source HOLD 分段；後續 contract 必須以 Goal-level evidence 為主，不能只依 contiguous WAIT。
3. 本次 fixed seed sample 用於 review gate，不等同正式 4×1500 + 5000 activation campaign；正式 activation validation 仍未啟動。
4. GoalProgress、account snapshot 與 settlement callback 的 tick timing 需要在下一個 lifecycle design phase 釐清，但本次沒有發現 invariant violation。
5. Report 沒有模擬 legacy 的另一個平行世界；若產品要求收益或價格 exact comparison，必須另行簽核實驗設計。
