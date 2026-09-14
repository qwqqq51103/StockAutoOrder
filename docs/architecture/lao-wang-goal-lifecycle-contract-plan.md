# Lao Wang Goal Lifecycle / Thesis Invalidation Contract Plan

## 文件狀態

- 對應 Phase：`Phase 2B.4F.2`
- 性質：Product Behavior Contract Design + Architecture Specification
- 設計狀態：`DESIGNED`（Phase 2B.4F.2）
- Implementation 狀態：`IMPLEMENTED — PASS`（Phase 2B.4F.3 fixed-seed validation）
- 目標 actor：`actor.lao_wang`
- Legacy binding：`RetailInvestor3`
- Personality：`CONTRARIAN`
- Startup default：`LEGACY`
- Kevin V1：`FROZEN`
- Black Shark V1：`ACCEPTED`
- Phase2C：`NOT_STARTED`

本文件只定義下一個 implementation phase 可以實作的行為契約。Phase 2B.4F.2 不修改
`src/main/java`、不改變正式 runtime 行為、不做 activation、不引入 Belief／Memory／
Relationship。

## Phase 2B.4F.3 implementation result

- Phase 2B.4F.3 已完成 Goal lifecycle / thesis invalidation implementation 與 fixed-seed validation。
- 實作報告：docs/implementation/phase-2b4f3-lao-wang-goal-lifecycle-implementation-report.md。
- 實作只啟用 actor.lao_wang 的 candidate route；Lao Wang startup default 仍為 LEGACY，V1
  尚未自動升格為 ACCEPTED。
- Kevin V1 維持 FROZEN、Black Shark V1 維持 ACCEPTED、Global default 維持 LEGACY，
  Phase2C 維持 NOT_STARTED。
- 4 組 1500 tick 與 987654／5000 tick fixed-seed implementation gate 通過；未執行下一個
  activation gate 的正式長跑決策。
- 原始 Phase 2B.4F.2 設計推理與 threshold replay evidence 保留不變；本段只記錄
  Phase 2B.4F.3 的實作結果。

## 1. Design decision summary

### 1.1 Lifecycle state

採用：

```text
reuse existing ABORTED state
+
structured GoalTerminationReason.THESIS_INVALIDATED_OPPOSITE_EVIDENCE
```

不新增 `INVALIDATED` lifecycle state。`INVALIDATED` 是 termination reason，不是第二個
與 `ABORTED` 平行的 terminal state。這保留目前 `CREATED → ACTIVE/PAUSED → terminal`
的最小 state vocabulary，並讓 legacy／Phase2B compatibility path 不必認識新 state。

### 1.2 Opposite evidence model

採用 `HYBRID`：

```text
non-contiguous actionable opposite evidence
+
confidence-weighted pressure
+
meaningful settled-progress timer
+
minimum evidence age
```

第一個可實作的 V1 starting envelope 為：

```text
oppositeEvidenceCount >= 300
weightedOppositePressure >= 180
ticksSinceMeaningfulProgress >= 500
oppositeEvidenceAge >= 500
```

這些數值是 behavior envelope 的設計輸入，不是 P&L tuning、不是 magic success KPI，也
不是本階段 activation approval。implementation phase 必須重新以固定 seed 驗證並保留
可調整設定邊界。

### 1.3 Evidence accumulation and decay

- 只累積 `TacticalAssessment.actionable() == true` 且方向與 Goal 相反的 BUY／SELL。
- `HOLD` 永遠不是 opposite evidence。
- evidence 不以 contiguous WAIT episode 為單位；`SELL → HOLD → SELL` 仍屬同一 Goal
  的跨 tick evidence stream。
- 每次 opposite assessment：`oppositeEvidenceCount += 1`，
  `oppositePressure += confidence`。
- `ALLOWED` 的 compatible tactical 使 pressure 減半，但不把 lifetime count 歸零。
- meaningful settled progress 使 pressure 乘以 `0.75`，並重設 no-progress timer。
- compatible 但因 resource／risk 而未能 `ALLOWED` 時，不視為已成功復原，不自動降低
  pressure。
- `HOLD` 不增加、不清除、不重設 opposite evidence。
- 不允許一次 compatible BUY／SELL 將 `100` 次 opposite evidence 直接重設為零。

`weightedOppositePressure` 的最低品質門檻 `180` 約等於 300 次、平均 confidence
0.60 的 evidence；它用來避免低信心雜訊單獨觸發 invalidation。confidence 只作為
evidence quality，不被解讀成客觀勝率。

### 1.4 No-progress model

```text
progress = GoalProgress.progressShares()
          = settled holdings derived progress
```

不得使用 pending order、accepted order、frozen asset、mark-to-market 或 price change
刷新 progress。

meaningful progress 定義為：

```text
meaningfulProgressDelta = max(1, ceil(targetDeltaShares * 1%))
```

相對比例讓不同 target size 使用同一語意；`+1 share` 不會在大型 Goal 上永久刷新
no-progress timer。`progressRatio = settledProgress / targetDelta` 是 diagnostics 與
比較欄位，不取代 settled progress truth。

### 1.5 Goal age and expiry

Expiry 與 thesis invalidation 分離。V1 採：

```text
ONLY_AS_SAFETY_BACKSTOP
maxActiveGoalAge = 3,000 active ticks
```

`GOAL_EXPIRED` 不表示 thesis 被證明錯誤，只表示 Goal 在有限 runtime 內沒有結束；它
是避免沒有足夠 opposite evidence 的零進度 Goal 永久存在的最後防線。`PAUSED` 的風險
時間不應被誤算成普通 active tactical age；若未來 Lao Wang 使用 risk pause，應凍結
lifecycle age 與 evidence accumulation，不引入 Kevin 的 RiskRecovery semantics。

Primary invalidation 仍必須由 opposite evidence + no-progress + evidence age 觸發；
expiry 不得取代它，也不得因一個 `HOLD` 或單次 tactical signal 終止 Goal。

### 1.6 Re-entry and anti-thrash

- compatible `ALLOWED` 只表示原 Goal 可再次執行，不代表完成。
- `ALLOWED` 降低 decaying pressure，但不清除 lifetime opposite count。
- thesis invalidation tick 只終止原 Goal，不在同一 decision 建立新 Goal。
- 下一個 tick 才能進行正常 Goal proposal evaluation。
- 同方向 Goal 在 invalidation 後至少有 `50 ticks` 的 actor-local re-evaluation cooldown；
  這是 Goal lifecycle hysteresis，不是 Kevin trade cadence，也不延伸到其他 actor。
- cooldown 期間允許記錄公共市場狀態與既有 execution maintenance，但不得建立同方向
  的新 Goal；若未來出現不同方向的正常 Goal proposal，仍須經一般 Goal policy 與風控。
- repeated invalidation 必須留下 episode counter 與 reason，不可靜默循環。

因此 anti-thrash 選項為 `COOLDOWN`，並以 one-tick separation + same-direction cooldown
組成最小必要防線。

## 2. Domain definitions

### 2.1 Completion

`COMPLETED` 表示 Goal objective 已由 settled holdings 達成，例如 BUILD 的 target
settled shares reached。它是成功結果，不是 thesis invalidation。

### 2.2 Thesis invalidation

`THESIS_INVALIDATED_OPPOSITE_EVIDENCE` 表示：

```text
Goal objective 尚未完成
AND
持續、可執行、具一定信心的相反 tactical evidence 已累積
AND
settled progress 已停滯
AND
evidence 已維持足夠時間
```

它只結束原 Goal，不自動將 `BUILD_POSITION` 變成 `REDUCE_POSITION`，也不自動將
`REDUCE_POSITION` 變成 `BUILD_POSITION`。

### 2.3 Replacement

`REPLACED` 表示 Goal policy 找到較高優先級或不同目的的 Goal。它不是 thesis 被反證。
Replacement 必須能指出新 Goal 的建立原因與舊 Goal 的終止 reason；若是 thesis gate
觸發，優先記錄 `THESIS_INVALIDATED_OPPOSITE_EVIDENCE`，不得只寫成 generic replaced。

### 2.4 Abort and failure

- `ABORTED` 是現有 terminal state；reason 決定為何停止追求。
- `FAILED` 保留給 execution／system failure，不用來包裝正常 thesis invalidation。
- `RESOURCE_UNAVAILABLE` 是 execution proposal／risk outcome，不是本 V1 的 Goal
  termination reason；資源不足不等於 thesis 已被反證。

### 2.5 WAIT and HOLD

```text
WAIT = Goal valid + meaningful opposite tactical + invalidation gate not reached
HOLD = no actionable tactical proposal / source HOLD / low confidence / no-op / feasibility block
```

WAIT 會累積 Goal-level evidence；HOLD 不會累積 opposite evidence。

## 3. Allowed information boundary

Lifecycle evaluation 只能使用 runtime 已有且 actor 可取得的資料：

- `TacticalAssessment`：action、actionable、confidence、observed tick、source reason。
- `GoalProgress`：settled holdings、progress shares、remaining shares、completed。
- `AgentGoal`：Goal type、target、activation、state、owner identity。
- own `AccountSnapshot`、own open-order summary、own execution result。
- public market observation 與 tick/time。
- actor-local lifecycle state。

禁止讀取：

- other actor Goal／Strategy／Belief／Memory／Portfolio；
- hidden event truth 或 future state；
- 玩家不可見的 global oracle；
- 由 lifecycle policy 直接讀取 `OrderBook` mutable truth 或直接寫帳務。

## 4. Proposed runtime flow

implementation phase 應維持既有 tick order，新增的 lifecycle decision 僅插在
Goal-aware candidate path：

```text
T tick begins
  → read settled AccountSnapshot
  → evaluate existing Goal progress / completion first
  → ensure current Goal (no post-invalidation same-tick replacement)
  → evaluate legacy tactical source once
  → normalize to TacticalAssessment
  → evaluate independent RiskAssessment
  → if risk pause/defensive state: freeze lifecycle evidence, use risk path
  → Goal lifecycle continuation evaluation
  → CONTINUE: GoalAwareRetailExecutionStrategy maps WAIT/HOLD/ALLOWED
  → INVALIDATE: ABORT current Goal with structured reason, emit zero new intent
  → EXPIRE: ABORT current Goal with GOAL_EXPIRED, emit zero new intent
  → CONTINUE execution: OrderIntent → existing Retail gateway → OrderBook
  → after settlement: evaluate settled GoalProgress
  → if target reached: COMPLETED wins over any pending lifecycle pressure
  → record private diagnostics / history
```

同一 tick 不可對同一 Goal 做兩次 lifecycle mutation。`TacticalAssessment` 只取同 tick
adapter cache，不得重複呼叫 stateful source。OrderBook、帳務與價格責任不變。

### 4.1 Deterministic precedence

1. 已由 settled holdings 達成 target：`TARGET_REACHED` / `COMPLETED`。
2. Risk active / PAUSED：risk state 保持獨立；凍結 thesis evidence，不改成
   `THESIS_INVALIDATED`。
3. 已存在的明確高優先級 replacement：`REPLACED`，但必須保留舊 Goal trace。
4. opposite evidence + no-progress gate：`THESIS_INVALIDATED_OPPOSITE_EVIDENCE`。
5. max active age backstop：`GOAL_EXPIRED`。
6. resource／open-order／execution gate：只產生 HOLD／existing maintenance outcome，
   不直接終止 thesis。

若同一觀察同時看似資源不足與 thesis gate 達標，resource 仍是 execution result；在
risk 未 active 的前提下，Goal termination reason 為 thesis invalidation。若是 risk
pause，先保持 PAUSED，待 risk path 結束後再重新評估。

## 5. State transition contract

| Current state | Condition | Next state | Structured reason | New intent |
|---|---|---|---|---|
| CREATED | normal activation | ACTIVE | none | no lifecycle intent |
| ACTIVE | target settled reached | COMPLETED | `TARGET_REACHED` | no new lifecycle intent |
| ACTIVE | opposite gate below threshold | ACTIVE | none | `WAIT` / existing strategy result |
| ACTIVE | source HOLD | ACTIVE | none | `HOLD` |
| ACTIVE | opposite gate reached | ABORTED | `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` | none |
| ACTIVE | max active age reached | ABORTED | `GOAL_EXPIRED` | none |
| ACTIVE | higher-priority Goal selected | ABORTED | `REPLACED` | next Goal only after separation rule |
| ACTIVE | risk trigger | PAUSED | existing risk cause | bounded risk path only |
| PAUSED | risk unresolved | PAUSED | existing risk cause | defensive maintenance only if separately allowed |
| PAUSED | risk resolved | ACTIVE | none | normal evaluation resumes |
| any terminal | next policy evaluation | no mutation of terminal Goal | terminal reason retained | no same-tick reuse |

`BUILD_POSITION` invalidation 永不自動建立 `REDUCE_POSITION`；`REDUCE_POSITION` invalidation
永不自動建立 BUILD，也不觸發 market sell／market buy／forced exit。

## 6. Structured termination reason contract

V1 只新增真正需要的 lifecycle reasons：

| Reason | Applies to | Meaning |
|---|---|---|
| `TARGET_REACHED` | COMPLETED | settled Goal objective reached |
| `THESIS_INVALIDATED_OPPOSITE_EVIDENCE` | ABORTED | persistent contrary tactical evidence + no progress |
| `GOAL_EXPIRED` | ABORTED | bounded active-age safety backstop |
| `REPLACED` | ABORTED | explicit higher-priority Goal replacement |

`MANUAL_ABORT`、`RESOURCE_UNAVAILABLE`、完整 universal reason universe 暫不納入本 contract。
既有 FAILED state 保留，但不因本 phase 扩大其語意。

implementation 可將 reason 存入 immutable `AgentGoal` terminal snapshot，或以同等
traceable immutable `GoalTermination` event 與 Goal history 關聯；不得只以字串 log
替代 structured value。

## 7. Threshold evidence model

### 7.1 Gate formula

```text
oppositeCount >= 300
AND weightedOppositePressure >= 180
AND ticksSinceMeaningfulProgress >= 500
AND evidenceAge >= 500
```

其中：

- `oppositeCount` 跨 HOLD 保留，作為 evidence breadth。
- `weightedOppositePressure` 由 actionable opposite confidence 加總並依 compatible
  ALLOWED／meaningful progress 衰減，作為 evidence quality / persistence。
- `ticksSinceMeaningfulProgress` 只看 settled Goal progress。
- `evidenceAge` 是 first qualifying opposite assessment 到目前 tick 的 elapsed ticks。

### 7.2 Why not raw count only

Raw count 能克服 source cadence fragmentation，但沒有 quality 與 no-progress guard。
單獨使用會讓高頻、低品質或仍在正常進度中的 Goal 過早 invalidation。

### 7.3 Why not weighted score only

Legacy confidence 尚未證明是跨 seed／跨 actor 校準機率。只用 score 會讓少量高信心
signal 過度擁有 termination authority，因此必須保留 count floor。

### 7.4 Why not time window only

老王 source 的 HOLD cadence 會讓 meaningful opposite action 稀疏；窄時間窗可能把
真實 persistent contrary evidence 切掉。evidence age 是最低 persistence 條件，不是
唯一證據來源。

## 8. Goal policy ownership and generic port decision

決定：`New Generic GoalLifecyclePolicy = DEFER`。

理由：目前只有 Lao Wang 需要這一套 thesis invalidation semantics；Kevin V1 已 frozen，
Black Shark V1 也有不同的 family semantics。現在新增 universal interface 會把
Lao Wang 的數值與 invalidation semantics 偽裝成所有 actor 的共通契約。

下一個 implementation phase 的最小形狀：

```text
LaoWangGoalPolicyAdapter
  - propose(...)
  - evaluateProgress(...)
  - evaluateContinuation(...)
```

若 `NamedAgentRuntime` 需要共用呼叫點，優先在現有 `AgentGoalPolicy` 增加 default
continuation hook，default 行為為 `CONTINUE`，不要新增第二套 generic lifecycle port。
真正的 evidence accumulator／threshold owner 應是 Lao Wang actor policy 的 private
state machine 或純 evaluator，不得寫死在 `NamedAgentRuntime`。

## 9. Open orders and execution safety

本 V1 不新增 Goal-owned order attribution，也不在 invalidation 時由 lifecycle policy
直接 cancel order：

```text
invalidate Goal
→ stop creating new intents for that Goal
→ existing open orders remain under existing order maintenance
```

原因：目前尚未證明每一張既有 open order 都可靠帶有 Goal ownership；偷偷建立 mapping
會擴大 scope。若未來 stale order 造成安全問題，另開 execution/order-maintenance
decision，不由 thesis invalidation 偷渡。

Invalidated BUILD 不 market sell；invalidated REDUCE 不 market buy；不 forced liquidation，
不直接寫 AccountLedger、不直接改價格、不直接操作 OrderBook。

## 10. Information and persistence scope

- lifecycle state 只保留 runtime duration；不做跨日 persistence。
- Career UI 不顯示 `THESIS_INVALIDATED` 的 NPC 內心語意；只能顯示玩家可觀察的市場
  痕跡／成交／委託結果。
- Sandbox／Debug 未來可顯示 exact reason，但本 phase 不實作 UI。
- private Goal／Tactical／Risk state 不進正式 UI ViewModel。

## 11. Implementation boundary for the next phase

允許的 future implementation scope：

1. 新增最小 structured termination reason value。
2. 在 Lao Wang actor policy 擁有 evidence accumulator、decay、threshold 與 cooldown。
3. 在 candidate path 加入一次性的 continuation evaluation hook。
4. 對 invalidation 做 ABORTED terminal transition 與 one-tick separation。
5. 提供 actor-private diagnostics：count、pressure、no-progress、age、reason、cooldown。
6. 建立 pure policy tests 與 fixed-seed integration tests。

明確 out of scope：

- 修改 OrderBook／AccountLedger／UserAccount truth。
- 改造 Kevin cadence／RiskRecovery。
- 新增 GoalType、EXIT、FORCED_EXIT、PANIC_SELL。
- 自動 BUILD↔REDUCE 方向翻轉。
- Belief／Memory／Relationship／EvidenceGraph。
- 跨日 save/load、Career UI、第三 actor、Phase2C。

## 12. Acceptance criteria for implementation phase

future implementation 必須證明：

- `WAIT` 在 threshold below 時仍存在且不被刪除。
- single opposite signal 不會 invalidation。
- HOLD 不會增加 opposite evidence。
- SELL/HOLD/SELL cadence 仍會累積同一 Goal 的 evidence。
- selected envelope 能終止 `987654 @ 5000 / Goal1` 類型 lock-in。
- `1001 @ 1500 / Goal1` 類型 recoverable Goal 不會被 selected envelope 過早殺死。
- zero-progress Goals 有可解釋的 invalidation 或 expiry path。
- completion 優先於 invalidation。
- invalidation 不自動翻轉方向、不建同 tick 新 Goal、不改帳務、不取消／新增非必要訂單。
- same-direction recreation 受 50-tick actor-local cooldown 約束。
- fixed seed deterministic、沒有新增 Random draw。
- OrderBook、AccountLedger、settled-only progress、identity、rollback 與 information
  boundary regression 全部通過。

## 13. Rollback

Implementation 後保留三種 actor-local mode：

```text
LEGACY
PHASE2B_COMPATIBILITY
PHASE2B.2_GOAL_AWARE
```

Thesis invalidation 只在 Lao Wang goal-aware candidate path 開啟；rollback 不重建 Trader、
Account、Portfolio 或 OrderBook，不回寫 price，不補造 transaction，不改其他 Retail。

## 14. Reopen triggers

重新開啟本 design / architecture gate 的情況：

- 想新增 `INVALIDATED` 為獨立 lifecycle state；
- 想把 threshold／cooldown 升格為所有 actor 的 generic policy；
- 想取消 Goal-owned orders 或引入 forced liquidation；
- 想以 Belief／Memory 作為 V1 prerequisite；
- 想跨日持久化 evidence accumulator；
- 想讓 invalidation 自動建立相反方向 Goal；
- fixed-seed implementation 仍出現 pathological lock-in 或 thrashing；
- 需要改變 tick order、Random ownership、settlement timing、OrderBook 或帳務責任。
