# Phase 2C.3 — Lao Wang Belief Characterization & Cognitive Contract Freeze Report

日期：2026-09-13  
目前分支：`codex/phase2b2-goal-aware-tactical-strategy`  
範圍：`actor.lao_wang`、Belief `OBSERVE_ONLY` characterization  
決策：**PASS — ACCEPT_COGNITIVE_V1；GOAL_AWARE NOT ACTIVATED；Phase2C.4 NOT STARTED**

## 1. Executive Result

Phase2C.3 完成了老王 V1 Belief 的 formal characterization、錯誤 belief／反證／衰減 fixture、
same-observation different-interpretation proof、bounded diagnostics 與 control-pair parity。
production 行為沒有因 Belief 改變；`OBSERVE_ONLY` 仍是唯一可啟用的 Belief mode。

整體 cognitive engine 分類為 `COHERENT_WITH_MINOR_LIMITATIONS`，接受 V1 cognitive contract
freeze。限制是 characterization 觀察，不是本 phase 自動修正理由：

- `buying_pressure_strengthening` 在多數長跑的 confidence saturation 偏高；
- `liquidity_tightening` 長期過於稀疏，常見 UNKNOWN rate ≥ 95%；
- 目前正式 extractor 主要產生 SUPPORT evidence，production contradiction coverage 仍有限。

上述項目沒有達到 all-UNKNOWN、all-saturated、single-source collapse、pathological oscillation、
lock-in、truth leakage 或 parity failure，因此不 reopen frozen policy，也不以 P&L 調參。

## 2. Baseline

Phase2C.3 開始前，Phase2C.2 verified baseline 為 `419 tests / 0 failures / 0 errors / 2 skipped`；
既有 dirty worktree 變更均保留，沒有 reset、revert 或重寫 golden evidence。

本 phase 以前已有的 production Belief domain、actor observation boundary、Lao Wang
observe-only runtime 與 Phase2B named-agent path 都視為既定依賴，本 phase 沒有重新設計它們。

## 3. Frozen Parameters

凍結的 V1 cognitive parameters：

| 類別 | V1 值／語意 |
|---|---|
| subject | `market` |
| propositions | 五個 `market.*.v1`，見第 5 節 |
| update | deterministic bounded signed support |
| support / contradiction gain | `0.26` / `0.42` |
| score cap | `1.0` |
| max up / down delta | `0.28` / `0.42` |
| unknown floor | `0.10` |
| default retention | `0.985`；event/news/own execution 有 category override |
| STALE / RETIRED | 12 / 48 observed ticks |
| capacity | 50 entries、每 key 3 contributors、trace 64、last evidence 16 |
| update cadence | 每 actor tick 一次；duplicate tick no-op |

這些值在 characterization 後 freeze；本 phase 沒有 sweep、A/B tuning 或依 P&L 選參數。

## 4. Formal Run Matrix

| Seed | Horizon | Control pair | Updates | Duplicate | Inventory/account/order parity |
|---:|---:|---:|---:|---:|---|
| 42 | 1,500 | PASS | 1,500 | 0 | PASS |
| 1,001 | 1,500 | PASS | 1,500 | 0 | PASS |
| 20,260,911 | 1,500 | PASS | 1,500 | 0 | PASS |
| 987,654 | 1,500 | PASS | 1,500 | 0 | PASS |
| 987,654 | 5,000 | PASS | 5,000 | 0 | PASS |
| 987,654 | 10,000 | PASS | 10,000 | 0 | PASS |

每一 tick 均比較 BELIEF_OFF control 與 OBSERVE_ONLY model 的 price、transaction count、
market inventory、所有 account snapshot 與 open-order structural fingerprint。

## 5. Proposition Frequency

`987654 × 10000` 的主要 state counts 如下；counts 是 characterizer 看到 proposition entry
後的 tick-state 計數，不是市場真值比例：

| Proposition | SUPPORT | UNKNOWN | ACTIVE | STALE | RETIRED |
|---|---:|---:|---:|---:|---:|
| breakout genuine | 1,026 | 8,959 | 973 | 962 | 7,741 |
| breakout exhausted | 1,530 | 8,335 | 1,456 | 1,198 | 6,783 |
| buying pressure | 6,195 | 3,804 | 6,028 | 1,210 | 2,760 |
| selling pressure | 5,065 | 4,935 | 4,901 | 1,257 | 3,804 |
| liquidity tightening | 197 | 9,669 | 196 | 2,585 | 6,140 |

沒有 production `OPPOSE` state；這是因為 V1 extractor 的自然路徑目前用 SUPPORT evidence
描述目前 interpretation。OPPOSE／contradiction semantics 仍由 domain engine 與 fixture 覆蓋，
不允許用 truth comparator 代替。

## 6. Confidence Distribution

`987654 × 10000` 的 confidence histogram 摘要：

| Proposition | p50 | p90 | p95 | saturation rate | characterization |
|---|---:|---:|---:|---:|---|
| breakout genuine | 0.025 | 0.125 | 0.375 | 1.75% | HEALTHY |
| breakout exhausted | 0.025 | 0.275 | 0.525 | 1.57% | HEALTHY |
| buying pressure | 0.975 | 0.975 | 0.975 | 53.89% | SATURATED limitation |
| selling pressure | 0.125 | 0.975 | 0.975 | 42.69% | HEALTHY but high tail |
| liquidity tightening | 0.025 | 0.025 | 0.075 | 0% | TOO_SPARSE limitation |

壓力 proposition 的 saturation 沒有被誤判為 omniscience 或 P&L failure；它被列為未來
Goal consumer 必須尊重的 uncertainty／calibration risk。

## 7. Lifecycle Distribution

正式 run 觀察到 `UNKNOWN`、`ACTIVE`、`STALE`、`RETIRED` 四種 lifecycle。`987654 × 10000`
中，liquidity tightening 的 `STALE → ACTIVE` 沒有大量恢復，符合其 sparse evidence 特徵；
其他 proposition 可見有限的 recovery（例如 selling pressure 有 13 次）。

characterizer 同時記錄 evidence-driven transition 與 decay-only transition，避免將 quiet
tick 的自然衰減誤寫成新的 market story。

## 8. Contradiction

formal market runs 的 extractor contradiction count 為 0；這不是把「沒有 emit contradiction」
誤報成「不能 contradiction」。現況分為兩層：

1. production extractor：V1 mapping 目前以 bounded SUPPORT evidence 為主，沒有 production
   truth comparator，也不從未來價格自動製造 contradiction；
2. domain characterization fixture：以 support 後連續 contradiction evidence 驗證 engine
   可降低既有 conviction、離開原 stance，並保留同一 belief key。

這個差距列為 evidence coverage risk，不在本 phase 自動擴張 extractor。

## 9. Revision Latency

production runs 沒有 contradiction event，因此沒有誤造 production revision quantile。fixture
在 tick 1 形成 SUPPORT，tick 2–4 注入三次 contradiction，最終 `revised=true`；這只用來證明
domain revision path 存在，不是 production 市場預測結果。

## 10. Decay

synthetic fixture：

```text
start   = 0.260000
after10 = 0.223530
after30 = 0.142044
after60 = 0.000000
```

正式 runs 也觀察到大量 decay-only transitions、UNKNOWN、STALE 與 RETIRED。belief 不會在
單一 quiet tick 立刻消失，也不會永遠保持原 confidence。

## 11. Oscillation

所有 formal runs 的 `flip10` 與 `flip20` 都為 0；沒有看到短窗 SUPPORT／OPPOSE pathological
oscillation。單 tick contradiction 進 UNKNOWN hysteresis floor 的設計仍保留。

## 12. Lock-in

所有 formal runs 的 suspicious lock-in count 為 0。characterizer 使用「高 confidence、長時間
contradictory evidence、confidence 幾乎不降」的組合條件，不只用 age 判定 lock-in。

## 13. Evidence Attribution

凍結 mapping 如下：

| Evidence source | 主要 proposition | Provenance examples |
|---|---|---|
| `PUBLIC_MARKET` | breakout genuine／reversal exhausted | `price_action.trend`、`price_action.reversal` |
| `DERIVED_PUBLIC` | breakout exhausted／liquidity tightening | `price_action.exhaustion`、`liquidity.spread_depth` |
| `PUBLIC_ORDER_BOOK` | buying／selling pressure | `order_book.buy_pressure`、`order_book.sell_pressure` |

`OWN_EXECUTION`、`OWN_POSITION`、public event/news source 在本 V1 extractor 中不負責創造上述
五個 proposition 的主判斷；own facts 只透過 next-tick primitive observation boundary 存在。

## 14. Evidence Dominance

characterizer 增加 cross-proposition effective-source aggregate，避免把「每個 proposition
有一個主要來源」誤判成 whole-engine single-signal collapse：

| Run | Dominant source | Dominance |
|---|---|---:|
| 42 × 1500 | `PUBLIC_MARKET` | 0.756522 |
| 1001 × 1500 | `PUBLIC_MARKET` | 0.820755 |
| 20260911 × 1500 | `PUBLIC_MARKET` | 0.750000 |
| 987654 × 1500 | `PUBLIC_MARKET` | 0.724576 |
| 987654 × 5000 | `PUBLIC_MARKET` | 0.792865 |
| 987654 × 10000 | `PUBLIC_MARKET` | 0.724049 |

最高值低於 plan 的 `>95%` review threshold；engine-level evidence dominance 判定 HEALTHY。
各 proposition 的單一來源 dominance 是 frozen mapping 的預期結果，不能單獨解讀成 model
collapsed。

## 15. Proposition Redundancy

`BREAKOUT_GENUINE` 與 `BREAKOUT_EXHAUSTED` 的 co-active interval 很少：1500-tick runs 為
0–38，5000／10000 runs 為 25；co-active 時沒有 opposite stance，且 same stance ratio 為
1.0。由於共同 active 的樣本量低，不能宣稱它們高度冗餘；本 phase 只記錄，不刪除 proposition。

## 16. Competing Beliefs

兩個 breakout propositions 可以同時存在，但不是被壓成單一 market score。formal trace 顯示
它們分別由 trend、reversal／overheat evidence 形成，低頻 co-active 是可見的 cognitive
conflict boundary；沒有 production comparator 替 actor 決定哪一個才是真。

## 17. Wrong-belief Cases

formal runs `wrongBelief=OBSERVED`。代表性實際 trace：

- seed 42：`breakout_exhausted` SUPPORT 後，60-tick resolution 的價格上升 `+0.55`；
- seed 1001：`breakout_exhausted` SUPPORT 後，價格上升 `+0.85`；
- seed 987654：`breakout_genuine` SUPPORT 後，60-tick 價格變化 `-0.35`。

wrong belief 是預期的 actor cognition 行為，不是需要以 P&L tuning 消除的錯誤。

## 18. Hindsight Alignment

hindsight 只對具有明確 resolution rule 的 breakout propositions 做 descriptive accounting：

- breakout genuine：各 formal run 約 `0.888889–1.000000`，10000 run 為 `0.933333`；
- breakout exhausted：各 formal run 約 `0.666667–1.000000`，5000 run 為 `0.863636`、
  10000 run 為 `0.838710`。

這不是 belief accuracy，也不是 activation KPI；存在 misalignment 與 wrong case，且沒有
future data leak 證據。pressure／liquidity 不以任意 hindsight truth rule 評分。

## 19. Cognitive Trace Examples

trace 僅來自 actual observation、actual evidence 與 actual transition，例如：

```text
tick 22  breakout_genuine  UNKNOWN:0.094645
       evidence=PUBLIC_MARKET / price_action.trend
       after=SUPPORT:0.111673 / ACTIVE

tick 63  breakout_genuine  SUPPORT:0.116626
       evidence=[]
       after=UNKNOWN:0.094385 / STALE
```

report 沒有用事後故事替換原始 evidence；`PHASE2C3_TRACE` 由測試直接輸出。

## 20. Same Observation Different Interpretation

固定同一 observation：`trend=0.40`、`RSI=78`、`volatility=0.06`、wide spread／positive
imbalance。

- Lao Wang contrarian extractor targets：`breakout_exhausted`、`breakout_genuine`、
  `buying_pressure_strengthening`、`liquidity_tightening`，其中 exhaustion = SUPPORT；
- reference continuation policy 只送出 `breakout_genuine` SUPPORT，`breakout_exhausted`
  absent。

這證明 actor interpretation policy 不等於同一組 raw observation 的固定真值翻譯。

## 21. Determinism

seed 42 × 1500 的兩次 observe-only replay digest 完全相同：

```text
bd72f162b637a6ff685022c556aa0ef692d633e23abb3692106b62295fea5919
```

比較內容包含每 tick Belief fingerprint 與 last-evidence fingerprint；沒有新增 Random draw。

## 22. Bounded State

formal output 每次皆為 `maxEntries=5` vocabulary entries、`maxTrace=64`、`maxEvidence=5`
實際證據（contract bound 為 16），且 `pendingDropped=0`。production runtime 沒有新增
every-belief-every-tick list；characterizer 以 bounded accumulator、ring trace 與 pending cap
收集摘要。

## 23. Behavior Parity

六個 formal control pairs 全部 PASS。OBSERVE_ONLY 的唯一 intentional difference 是 actor-local
private Belief state、bounded diagnostics 與 next-tick own execution queue；price、成交、
OrderBook、account、holding、inventory、Goal progress 與 execution route 均不變。

## 24. RNG

characterization、digest、diagnostic projection 與 evidence sorting 沒有使用 Random。fixed seed
market fingerprint 與 belief/evidence replay 均 PASS；不把 diagnostics sampling 插入 actor RNG。

## 25. Information Boundary

production engine 不讀 truth comparator、future event、其他 actor private state、raw order/account
reference 或完整 OrderBook snapshot。正式 UI／Career projection 不取得 Belief diagnostics；
package-local accessor 只服務 test/support。BeliefView 不會穿透至 Goal/Tactical/Risk/Execution。

## 26. Regression

回歸範圍包含：

- Lao Wang legacy／observe-only／runtime timing；
- Kevin Goal-aware、cadence、rollback 與 regression tests；
- Black Shark parity／rollback／long-run；
- Yongsheng institutional reuse／rollback／information boundary；
- existing OrderBook、AccountLedger／UserAccount、inventory、UI boundary、strategy tests。

最終全 Maven 結果見第 27 節與最終回報欄位 AH。

## 27. Policy Health

| Proposition / dimension | Result | 判定 |
|---|---|---|
| breakout genuine | forms、decays、wrong cases、no lock-in | HEALTHY |
| breakout exhausted | forms、competes、hindsight non-perfect | HEALTHY |
| buying pressure | active but high confidence saturation | REVIEW — non-blocking limitation |
| selling pressure | active；long high tail but not all saturated | HEALTHY with watch item |
| liquidity tightening | evidence exists but long-run sparse | REVIEW — non-blocking limitation |
| cross-source dominance | 0.724049–0.820755 | HEALTHY |
| oscillation / lock-in | flip10/20=0；suspicious lock-in=0 | HEALTHY |

Whole engine = `COHERENT_WITH_MINOR_LIMITATIONS`，不是 `UNUSABLE` 或 `NEEDS_RECONCILIATION`。

## 28. Cognitive V1 Decision

**ACCEPT_COGNITIVE_V1**。接受理由：belief 實際形成、wrong belief 實際存在、decay／lifecycle
有效、fixture 可 revision、無 lock-in／pathological oscillation、cross-engine evidence 未被
單一 source 壓扁、state bounded、deterministic、information boundary 與 behavior parity 保持。

pressure saturation、liquidity sparsity 與 production contradiction coverage 被明確寫入
contract／remaining risks，沒有被隱藏或自動 tuning。

## 29. Remaining Risks

- `buying_pressure_strengthening` 的高 saturation 可能讓未來 Goal consumer 過度信任 pressure；
- `liquidity_tightening` evidence sparse，不能把 UNKNOWN 解讀成 liquidity safe；
- production extractor contradiction coverage 尚未完整，不能直接宣稱 correction frequency；
- hindsight alignment 只適用於有明確 resolution rule 的 propositions；
- Belief 尚未 persistence、Memory、Relationship、Attention、Career save 或 UI projection；
- `lastEvidence` 是 bounded diagnostics seam，不是未來 Goal contract 的永久 raw evidence API。

以上風險不以單一角色 P&L、profit、return、win rate 或 competition score 解決。

## 30. Phase2C.4 Readiness

**READY_FOR_DESIGN_ONLY**。V1 Belief coherent enough for a future immutable-view consumer，但
readiness 不等於 activation authorization。`GOAL_AWARE` enum 仍不能啟用；Belief 不得直接進
Goal/Tactical/Risk/Execution。

Phase2C.4 開始前仍需另定：UNKNOWN／STALE／saturation／sparse 的 Goal policy semantics、
immutable view schema、tick recursion guard、OFF／OBSERVE_ONLY rollback 與 actor-only activation
gate。

## 31. Recommended Next

下一階段只建議：

`Phase2C.4 — Lao Wang Controlled Belief → Goal Contract Design`

先做 design、boundary、adapter 與測試規格；不得由本報告自動開始 production GOAL_AWARE、
strategy tuning、Memory、Relationship、Attention 或其他 actor migration。

## Implementation and Evidence Appendix

### 實際新增／修改 classes

本 phase 實際 production 修改：

- `StockMainAction.model.belief.BeliefDiagnosticSnapshot`：增加 bounded immutable
  `lastEvidence` projection，最多 16 筆；`empty` snapshot 同步初始化。
- `StockMainAction.model.agent.LaoWangBeliefRuntime`：每次 observe 保存當 tick 的 immutable
  evidence projection，mode reset 時清除，diagnostics 回傳 bounded evidence。

本 phase characterization test：

- `StockMainAction.model.LaoWangBeliefCharacterizationTest`；
- nested streaming helpers：`CharacterizationAccumulator`、`PropositionMetrics`、
  `ConflictMetrics`、`HindsightTracker`、`Digest` 等；不把 full tick history 放入 production。

### Test commands and results

- `mvn -q -DskipTests compile`：clean compile PASS。
- `mvn -q -Dtest=StockMainAction.model.LaoWangBeliefCharacterizationTest test`：PASS，
  2 tests、0 failures、0 errors、0 skipped；包含 4×1500、5000、10000 formal runs。
- Phase2C.2 parity／long-run targeted：PASS，3 tests、0 failures、0 errors、0 skipped。
- `mvn -q test`：PASS，`Tests run: 421, Failures: 0, Errors: 0, Skipped: 2`。
- `git diff --check`：PASS，exit code 0；僅有既有 LF/CRLF normalization warnings，沒有 whitespace error。
- final independent code review：PASS；沒有未解決 P0/P1，亦未發現超出本 phase
  characterization／contract-freeze scope 的新增 production decision path。

### Intentional behavior differences

只增加 bounded private diagnostic evidence projection；不增加交易決策、價格、成交、帳務、
OrderBook matching、Goal progress 或 UI output。這是本 phase 唯一 intentional runtime difference。

### Git diff summary

本 working tree 原先已含 Phase2B／Phase2C.1／Phase2C.2／named-agent 未提交變更；本次不把
aggregate `git diff --stat` 冒充成 Phase2C.3 純 diff。Phase2C.3 scoped delta 是：

- 2 個既有 production class 的 bounded diagnostics 修改；
- 1 個 characterization test class；
- 1 個 cognitive contract；
- 1 個 implementation report；
- roadmap／migration status 更新。
