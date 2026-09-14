# Lao Wang V1 Behavior Contract

## 1. Status and decision

本文件是 Phase 2B.4F.4 activation gate 通過後的 Lao Wang V1 frozen behavior
contract。

- Activation decision：**ACCEPT_V1**。
- Runtime status：**ACCEPTED candidate profile**；不是 global product default。
- Startup default：**LEGACY**。
- Scope：`actor.lao_wang`、既有 `RetailInvestor3` binding、CONTRARIAN personality。
- 本文件凍結可被後續 phase 依賴的行為邊界，不代表 Belief、Memory、Relationship、
  cross-day persistence 或其他 actor migration 已完成。

Phase2B.4F.4 的正式 evidence 為：

- 42 / 1500
- 1001 / 1500
- 20260911 / 1500
- 987654 / 1500
- 987654 / 5000
- 987654 / 10000 stability run

全部通過 activation gate；同一 candidate 的 42 / 1500 replay fingerprint 也一致。

## 2. Identity and ownership

| 項目 | Frozen contract |
|---|---|
| Stable actor identity | `actor.lao_wang` |
| Legacy trader binding | `RetailInvestor3` |
| Owner object | 既有 `RetailInvestorAI` instance |
| Account | owner 原有 `UserAccount` / `AccountLedger` |
| Portfolio truth | owner 原有 settled holdings |
| Private lifecycle owner | actor-local `LaoWangGoalLifecyclePolicy` |

不建立第二個 Trader、Account、Portfolio 或 matching path。Goal lifecycle policy 不擁有
帳務、持股、價格、委託或撮合狀態。

## 3. Runtime modes and rollback

Lao Wang 保留三種可回滾模式：

1. **Legacy**：既有 Lao Wang / RetailInvestor3 execution route。
2. **Phase2B compatibility**：保留既有 compatibility behavior 與 adapter。
3. **Phase2B.2 goal-aware**：使用 Goal、TacticalAssessment、Risk 與
   GoalAwareRetailExecutionStrategy 的新 route。

V1 ACCEPT 只接受第三種 route 作為 actor-scoped frozen profile；不把它升格成全域預設。
切回 Legacy 不會切換帳務、持股、OrderBook 或 stable identity。

## 4. Canonical runtime flow

每個市場 tick 的 actor-private path 為：

1. 從既有 market observation 與 settled `AccountSnapshot` 形成 runtime input。
2. 確認目前 Goal；只在沒有可用 Goal 時建立新的 Goal。
3. 對 stateful tactical source 做一次 source evaluation。
4. 將 legacy `BotDecision` 透過 adapter 正規化成 `TacticalAssessment`。
5. 由 Lao Wang risk adapter 形成 `RiskAssessment`。
6. `GoalAwareRetailExecutionStrategy` 組合 Goal、TacticalAssessment、Risk，形成
   `ExecutionProposal`。
7. `LaoWangGoalPolicyAdapter` 將相同的 Goal／settled progress／tactical／risk／proposal
   交給 actor-local lifecycle policy。
8. 若 lifecycle outcome 是 CONTINUE，保留 WAIT、HOLD 或 ALLOWED 的原本 semantics。
9. 若 Goal terminal，寫入 structured termination reason，當 tick 回傳 zero-intent HOLD，
   不在同一 tick 建立 replacement Goal。
10. 非 terminal 的 ALLOWED proposal 才進入既有 prepared-intent／execution gateway。
11. 既有 OrderBook 處理 submit、matching、partial fill、cancel 與 settlement。
12. settlement 後才以 settled holdings 更新 GoalProgress。

這條 route 是真正的 Option 2 composition，不是把
`GoalDirectionCompatibility.BLOCKED_BY_GOAL` 重新命名成 WAIT。新 route 的 normal
decision engine 是 Goal-aware strategy；`GoalDirectionCompatibility` 只保留給
Phase2B compatibility mode。

## 5. Frozen Goal contract

### 5.1 Goal types

- `BUILD_POSITION`：建立 settled position。
- `REDUCE_POSITION`：降低 settled position。

第一版不新增 EXIT、FORCED_EXIT、PANIC_SELL，也不因單一 tactical signal 建立新 Goal。

### 5.2 Lifecycle states and reasons

使用既有 Goal state：`CREATED`、`ACTIVE`、`PAUSED`、`COMPLETED`、`ABORTED`。

| Terminal state | Structured reason |
|---|---|
| `COMPLETED` | `TARGET_REACHED` |
| `ABORTED` | `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` |
| `ABORTED` | `GOAL_EXPIRED` |
| `ABORTED` | `REPLACED`（既有 replacement compatibility semantics） |

completion-first：同一 evaluation 若 settled progress 已完成，結果為
`COMPLETED + TARGET_REACHED`，不能被 thesis invalidation 或 expiry 覆寫。

### 5.3 Frozen numerical contract

| Parameter | Value | Meaning |
|---|---:|---|
| Opposite evidence count | 300 | lifetime actionable opposite observations |
| Weighted opposite pressure | 180.0 | confidence-weighted pressure |
| No-progress threshold | 500 ticks | since meaningful settled progress |
| Opposite evidence age | 500 ticks | first opposite evidence age |
| Max active Goal age | 3000 ticks | active logical age backstop |
| Same-direction recreation cooldown | 50 ticks | after same-direction terminal invalidation |
| Meaningful progress | `ceil(targetDelta * 1%)`, minimum 1 | settled share delta |
| Compatible pressure decay | 0.5 | only executable compatible re-entry |
| Progress pressure decay | 0.75 | only meaningful settled progress |

Thesis invalidation requires all four primary conditions simultaneously:

`oppositeCount >= 300` AND `weightedPressure >= 180` AND
`ticksSinceMeaningfulProgress >= 500` AND `oppositeEvidenceAge >= 500`.

HOLD 不增加、清除或衰減 opposite evidence，也不 refresh no-progress timer。
PAUSED／risk-frozen duration 不計入正常 active age，且 evidence／progress timers freeze。

## 6. Tactical mapping and execution semantics

### 6.1 Source normalization

legacy source action 只透過 adapter 轉成 generic `TacticalAction`／`TacticalAssessment`：

- source BUY → `TacticalAction.BUY`、BULLISH assessment。
- source SELL → `TacticalAction.SELL`、BEARISH assessment。
- source HOLD／無 actionable direction → `TacticalAction.HOLD`、neutral assessment。

Source confidence、quantity、order type、price offset、reason 與 risk disposition 仍保留在
assessment 所需的相容欄位；adapter 不讀取其他 actor private state 或未來事件。

### 6.2 Goal-aware matrix

| Goal | Tactical assessment | Risk / execution condition | Proposal |
|---|---|---|---|
| BUILD_POSITION | BUY / compatible | executable | ALLOWED，保留 BUY intent |
| BUILD_POSITION | normal SELL / opposite | Goal still valid | WAIT，zero intent，Goal ACTIVE |
| REDUCE_POSITION | SELL / compatible | executable | ALLOWED，保留 SELL intent |
| REDUCE_POSITION | normal BUY / opposite | Goal still valid | WAIT，zero intent，Goal ACTIVE |
| Any | HOLD / neutral | no actionable proposal | HOLD，zero intent |
| Any | compatible but low confidence / no-op / gate closed | not executable | HOLD，zero intent |
| Any | risk override / bounded defensive need | risk policy allows | risk-specific proposal；不假裝是 normal Goal progress |
| Any | four primary thesis gates pass | terminal transition | HOLD，zero intent，ABORTED + thesis reason |
| Any | active age reaches 3000 first | terminal transition | HOLD，zero intent，ABORTED + expiry reason |

WAIT 表示 Goal 仍有效且 tactical assessment 有意義，但目前方向不適合該 Goal。
HOLD 表示沒有可執行 tactical proposal、低信心、不可執行、no-op、terminal transition
或 execution gate closed。兩者不可互換。

### 6.3 Urgency and style

V1 不另增只供顯示的 `ExecutionUrgency`／`ExecutionStyle` 語意。既有 proposal／intent
欄位只有在能透過 SmartOrderPlanner 或既有 execution mapping 改變 order type、price、
quantity、market-vs-limit 或 defensive execution semantics 時才生效。檢查時應以實際
OrderIntent／Order／fill evidence 為準，而不是只看 diagnostics enum。

## 7. Lifecycle, invalidation and anti-thrash

- 同一 Goal／tick lifecycle evaluation 只執行一次並 cache outcome。
- Invalidation tick 不建立新 Goal。
- Invalidation tick 不建立 opposite Goal。
- Invalidation tick 不產生新的 trading intent。
- `BUILD_POSITION` 不自動轉成 `REDUCE_POSITION`；反之亦然。
- 同方向 Goal 在 50 tick cooldown 內不可 recreation。
- terminal Goal 的 history state 不得復活或回到 ACTIVE。
- 既有 open orders 交由既有 order maintenance；不增加 Goal-owned order attribution。

## 8. Evidence and activation gate

正式 acceptance matrix：

| Seed | Horizon | Purpose |
|---:|---:|---|
| 42 | 1500 | formal deterministic reference |
| 1001 | 1500 | recoverable Goal reference |
| 20260911 | 1500 | cross-regime formal reference |
| 987654 | 1500 | formal pathological context |
| 987654 | 5000 | pathological Goal1 resolution |
| 987654 | 10000 | candidate stability only |

Acceptance hard evidence：

- `987654 / 5000 / Goal1` 在 horizon 前以
  `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` 終止。
- `1001 / 1500 / Goal1` 未被 primary 300-count gate 提前殺死，且存在 compatible
  settled progress evidence。
- formal runs 都出現 WAIT、HOLD、ALLOWED。
- contrarian source 觀察到 BUY、SELL、HOLD，且 source evaluation exactly once。
- same-direction cooldown、same-tick replacement、auto reverse、invalidation-tick intent
  均為 0。
- active-end classification 沒有 `SUSPICIOUS_LOCKIN`。
- 42 / 1500 replay 的 goal、tactical、proposal、lifecycle、orders、transactions、
  accounts、market fingerprint 一致。

Expiry 在本次 activation matrix 沒有自然觸發，因此 expiry correctness 由既有 pure
policy／implementation contract test 覆蓋；不可把本次 run 報告成已觀察到 GOAL_EXPIRED。

## 9. Account, market and information invariants

- `OrderBook` 是唯一 matching engine。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- Price 只能由實際成交改變。
- Goal progress 只使用 settlement 後 settled holdings。
- market inventory run 前後守恆。
- cash、frozen cash、shares、frozen shares 不得為負。
- 不新增 architecture／diagnostics random draw。
- `actor.kevin` identity 不變，不建立第二個 Trader／Account／Portfolio。
- Career／正式 UI 不得洩漏 Goal、Strategy、Tactical、Risk、Memory、Belief、未送出
  order 或 private lifecycle diagnostics。
- 其他 Retail、Kevin、Black Shark 與 Institutional actor 不因 Lao Wang acceptance
  自動繼承 Lao Wang thresholds、cooldown、thesis policy 或 risk recovery。

## 10. Scope boundary after acceptance

本 contract 不授權以下工作：

- 把 Lao Wang V1 切成 startup default。
- 將 Lao Wang lifecycle policy 泛化成所有 actor 的共用數值。
- Phase2C Belief／Memory／Relationship。
- 林國雄、老王以外尚未批准的 actor migration，或 Alpha Trading。
- 自動 fallback resume、BUILD→REDUCE 或 forced exit。
- 更改 OrderBook、帳務、價格形成與 settled progress ownership。

下一個建議 phase 是 `Phase2B.4G — Yongsheng Institutional Reuse`；Phase2C 建議在
Yongsheng reuse proof 後再開始，以先完成第二個 Retail personality 與 institutional
family 的受控 runtime reuse 證據。
