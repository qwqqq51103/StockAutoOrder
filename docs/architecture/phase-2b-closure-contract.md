# Phase 2B Closure Contract

狀態：**CLOSED after Phase 2B.4G**

Phase 2B 的 scope 是受控的 named-agent runtime reuse，而不是全角色 migration 或完整
玩法 domain completion。Closure 只在 Kevin、Black Shark、Lao Wang、Yongsheng 的各自
actor-scoped evidence 通過後成立；不代表 Phase2C 已啟動。

## 1. Accepted profiles

| Actor / family | Stable identity | V1 state | Startup |
|---|---|---|---|
| Kevin / Retail | `actor.kevin` | FROZEN V2 | LEGACY |
| Black Shark / Institutional FOREIGN | `actor.black_shark_capital` | ACCEPT_V1 | LEGACY |
| Lao Wang / Retail | `actor.lao_wang` | ACCEPT_V1 | LEGACY |
| Yongsheng / Institutional INVESTMENT_TRUST | `actor.yongsheng_investment` | ACCEPT_V1 | LEGACY |

每個 actor 的 candidate mode 都是 actor-scoped composition switch；沒有 global startup migration。

## 2. Common closure invariants

- `OrderBook` 是唯一 matching engine。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth。
- price 只能由 actual fill 改變。
- Goal progress 只讀 settled holdings。
- stable identity 不變，沒有第二個 Trader／Account／Portfolio。
- candidate／legacy 都共用 existing execution gateway、partial fill、rejection、cancel、
  frozen resource 與 inventory validation。
- diagnostics 不新增 Random draw；private Goal／Tactical／Risk state 不進正式 UI。

## 3. Closure boundary

已完成：

- common named-agent runtime 的受控跨 Retail／Institutional reuse evidence；
- WAIT／HOLD／ALLOWED semantics 分離與 actor-specific compatibility；
- actor-scoped rollback、fixed-seed parity、long-run stability、information boundary；
- common Institutional adapter/runtime boundary 的 targeted cleanup。

未完成且不屬 Phase 2B closure：

- universal cadence／risk recovery／Goal taxonomy；
- Belief、Memory、Relationship、Career persistence、玩家 Attention；
- 林國雄、Alpha Trading、其他 institutional actor 的 migration／activation；
- startup default 或 global behavior migration。

## 4. Next gate

Phase2C 仍是 **NOT_STARTED**。推薦下一階段是先建立 Belief Foundation／reconciliation
contract，並沿用本 closure 的 information、account、OrderBook 與 deterministic gates；不得
把 Phase2B actor-specific thresholds 直接泛化成產品全域規則。
