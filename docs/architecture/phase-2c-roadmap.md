# Phase 2C Roadmap — Belief Foundation to Controlled Activation

日期：2026-09-13  
目前狀態：**Phase2C.1 COMPLETE；Phase2C.2 ACCEPT_OBSERVE_ONLY；Phase2C.3 COMPLETE / ACCEPT_COGNITIVE_V1；Phase2C.4 COMPLETE / PASS_DESIGN；GOAL_AWARE NOT ACTIVATED**

本 roadmap 是 Phase2C 的 scope guard。它不會把後續 phase 寫成已完成，也不會 reopen Phase2B closure。

## Phase2C.1 — Belief Foundation Contract & Architecture

狀態：**COMPLETE**

交付：

- Belief foundation contract；
- domain model；
- information boundary；
- runtime flow；
- gap audit；
- ADR-BELIEF-STATE-OWNERSHIP；
- Phase2C roadmap；
- implementation／architecture report。

判定：沒有 production Java change、沒有 production behavior change、沒有 actor integration。P0=0；P1 prerequisites 已列明。

## Phase2C.2 — Observation Boundary and Belief Observe-only Slice

狀態：**IMPLEMENTED / ACCEPT_OBSERVE_ONLY；GOAL_AWARE NOT ACTIVATED**

目標：

- 先實作純 domain Belief value、update、decay、bounded store、BeliefView；
- 完成 actor-scoped observation adapter；
- 建立 public orderbook redaction 與 public event/news delivery seam；
- 選一名 actor 做 OBSERVE_ONLY；
- 保留 BELIEF_OFF control，證明 market/account/order/RNG fingerprint 不變。

必備 gate：

- false belief、contradiction、unknown、stale、retirement；
- same observation → different actor belief；
- immutable view／no raw reference；
- no-RNG-drift、no-account-mutation、no-price-write；
- formal UI／Career private-state isolation；
- fixed seed replay；
- bounded memory／runtime cost。

Phase2C.2 不把 BeliefView 接進 Goal，不開始全角色 migration。

已驗證：

- `actor.lao_wang` 是唯一 production actor；`BELIEF_OFF` 是預設，`OBSERVE_ONLY` 只在明確 opt-in 且下一 tick 套用。
- pure domain、observation boundary、public event/order redaction、post-settlement next-tick queue、control-pair parity、fixed-seed deterministic replay 與 `4×1500 + 987654/5000` support run 通過。
- `GOAL_AWARE` 未啟用；Belief 不影響 Goal／Tactical／Risk／Execution。
- 正式 Belief→Goal activation gate 尚未開始；Phase2C.4 只完成 contract design，沒有
  activation authorization。

## Phase2C.3 — First Actor Belief Characterization

狀態：**COMPLETE — ACCEPT_COGNITIVE_V1；GOAL_AWARE NOT ACTIVATED**

推薦第一名 actor：actor.lao_wang。

理由：

- Goal lifecycle／thesis invalidation 已有明確 contract，能驗證 Belief 與 thesis interpretation 的差異；
- 反證、錯誤判斷、contradiction 與 stale evidence 的 gameplay value 高；
- observe-only 可先不改 Lao Wang V1 execution；
- actor-scoped rollback 與既有 frozen behavior 邊界清楚。

候選排序：

1. actor.lao_wang：錯誤 thesis／反證價值最高；
2. actor.black_shark_capital：flow／liquidity evidence 對比強；
3. actor.kevin：已有 cadence／risk，整合回歸風險較高；
4. actor.yongsheng_investment：institutional reuse evidence 足夠，但 Belief contrast 較弱。

本 phase 只對一名 actor 完成 evidence／belief characterization 與 cognitive contract freeze，
沒有啟用任何 Belief-driven activation behavior。

已驗證：

- `actor.lao_wang` 五個 versioned propositions 的 mapping、confidence histogram、lifecycle、
  decay、wrong belief、hindsight alignment、competing belief、lock-in、oscillation 與
  cross-source dominance characterization；
- `42/1001/20260911/987654 × 1500`、`987654 × 5000`、`987654 × 10000` 的
  OBSERVE_ONLY control-pair parity、inventory/account/order fingerprint 與 deterministic replay；
- cognitive engine classification 為 `COHERENT_WITH_MINOR_LIMITATIONS`，接受
  `ACCEPT_COGNITIVE_V1`；pressure saturation、liquidity sparsity 與 production contradiction
  coverage 列為 residual risk，不在本 phase 自動 tuning；
- 詳細 contract：`docs/architecture/lao-wang-belief-cognitive-v1-contract.md`；
  詳細 evidence：`docs/implementation/phase-2c3-lao-wang-belief-characterization-report.md`。

## Phase2C.4 — Controlled Belief → Goal Contract Design

狀態：**COMPLETE — PASS_DESIGN；PRODUCTION BEHAVIOR UNCHANGED；GOAL_AWARE NOT ACTIVATED**

已完成前置條件：

- Phase2C.2 observe-only gate 通過；
- Phase2C.3 actor belief contract freeze（已完成，但不等於 activation authorization）；
- Goal 只可取得 immutable `BeliefView`，不得取得 mutable state；
- tick ordering／post-settlement queue／recursion guard 已完成 design；
- Career／Sandbox information boundary 已完成 design；
- actor-scoped rollback matrix 已完成 design；production `GOAL_AWARE` 仍保留 reserved guard。

本 phase 交付：

- `docs/architecture/belief-goal-contract.md`；
- `docs/architecture/lao-wang-belief-goal-v1-design.md`；
- `docs/architecture/belief-goal-runtime-flow.md`；
- `docs/architecture/phase-2c4-belief-goal-gap-audit.md`；
- `docs/implementation/phase-2c4-belief-goal-design-report.md`；
- single Goal decision owner、GoalThesis、GoalEvidenceAssessment、GoalDecision、
  UNKNOWN／STALE／RETIRED／saturation／sparse liquidity、risk pause、anti-thrash、
  canonical pause trace 與 Phase2C.5 test/metric contract。

本 phase 明確沒有：

- production Java implementation；
- `GOAL_SHADOW` mode wiring；
- Belief→Tactical／Risk／Execution／OrderIntent；
- formal 4×1500 + 5000 activation validation；
- 其他 actor、Memory、Relationship、Attention、Career 或 UI。

### Selected design decisions

- Belief consumer：Lao Wang actor-specific Goal interpreter；
- tactical reconciliation：Option B，Belief 與 Tactical 進 single composite Goal evidence
  ledger，最後只由一個 coordinator 產生 GoalDecision；
- Goal persistence：consecutive + bounded accumulated window + settled no-progress；
- same-direction cooldown：既有 50 ticks 保留；cross-direction 使用 3 stable eligible / 8；
- `GOAL_SHADOW`：選定為下一 phase target，但本 phase 不啟用。

### Definition of Done evidence

- production Java delta：0；production behavior difference：NONE；
- baseline full Maven tests：421 / 0 / 0 / 2；
- Phase2C.5 pure/shadow/parity/long-run/rollback test plan 已列出；
- P0=0、unresolved P1=0；remaining P2 risks 已在 gap audit 記錄。

## Phase2C.5 — Belief → Goal Shadow Implementation & Characterization

狀態：**IMPLEMENTED — SHADOW REVIEW；GOAL_AWARE NOT ACTIVATED**

已完成 immutable pure assessment、actor-scoped `GOAL_SHADOW`、bounded diagnostics、
control-pair parity、wrong-belief/conflict/anti-thrash fixtures、rollback 與
`4×1500 + 987654/5000` shadow characterization。實際 production default 仍是
`BELIEF_OFF`，`GOAL_AWARE` setter 仍拒絕。

本 phase 的 implementation correctness 已通過；Shadow V1 尚保留 characterization review：
formal run 的 uncertainty 仍接近全 tick，且 NO_GOAL 比例跨 seed 有明顯差異。這不改變
market/account/order/RNG parity，但在 Phase2C.6 前需要先完成 metrics interpretation／
activation review，不得把本 phase 的 shadow result 解讀成 GOAL_AWARE authorization。

詳細 contract：`docs/architecture/lao-wang-belief-goal-shadow-v1-contract.md`；
詳細 evidence：`docs/implementation/phase-2c5-lao-wang-belief-goal-shadow-report.md`。

## Phase2C.6 — Belief → Goal Activation Gate / Decision

狀態：**DEFERRED — WAITING FOR PHASE2C.5 SHADOW REVIEW；GOAL_AWARE NOT ACTIVATED**

本 phase 必須在 Phase2C.5 的 pure／shadow／parity／long-run evidence 完成後，另外取得
activation sign-off。至少包含：

- formal 4×1500 + 5000 activation validation；
- control pair、wrong-belief、conflict、anti-thrash、rollback 與 invariant regression；
- actor-scoped enablement、explicit rollback rehearsal 與 private-state boundary review；
- GOAL_AWARE 是否啟用的明確決策。

不得由 Phase2C.5 或 Phase2C.4 自動啟用，也不得在未完成 gate 前擴大到其他 actor。

## Phase2C.7 — Memory / Relationship / Career Persistence Seams

狀態：**DEFERRED**

只有在 Belief current inference 已證明後，才處理：

- Memory evidence source 與跨日 retention；
- Relationship 對 prior／evidence weight 的 deterministic influence；
- Attention 與 observation budget；
- Career snapshot／restore／migration；
- PlayerHypothesis 與正式玩家 information UX。

這些 domain 不得反向成為 Phase2C.2 的 hidden dependency。

## Stop conditions

任何 phase 遇到以下情況必須停止並回到 architecture review：

- Belief engine 讀全局 truth、其他 actor private state 或 future event；
- observe-only 改變既有 market／account／RNG fingerprint；
- Goal／Belief 在同一 tick 形成 hidden recursive decision；
- 正式 UI 洩漏 raw NPC Belief／confidence／evidence；
- state 無法 bounded、deterministic 或 versioned；
- 需要修改 OrderBook matching 或 UserAccount／AccountLedger truth ownership。

## Explicit exclusions

本 roadmap 不開始：

- 林國雄、Alpha Trading、其他未核准 actor；
- Kevin／Lao／Black Shark／Yongsheng 的 Belief behavior activation；
- Memory、Relationship、Attention、PlayerHypothesis implementation；
- Phase2D 或其他未定義 phase；
- production UI 顯示 NPC private inference；
- formal long-run activation gate before the relevant implementation phase。
