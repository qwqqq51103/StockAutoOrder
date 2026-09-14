# Phase 2B Closure Report

日期：2026-09-13
Closure decision：**CLOSE**
Next phase：**Phase2C — Belief Foundation**
Phase2C status：**NOT_STARTED**

## 1. Closure Question

問題：

> Can multiple persistent named actors safely live on the same foundation?

答案：**YES**。目前已由四個 actor-scoped evidence profile 證明 shared foundation、
actor-specific behavior、single market/account truth、deterministic execution、rollback 與
information isolation 可以同時成立。

## 2. Accepted Profiles

| Actor | Family | Stable identity | V1 status | Startup |
|---|---|---|---|---|
| Kevin | Retail / BREAKOUT | `actor.kevin` | FROZEN V2 | `LEGACY` |
| Lao Wang | Retail / CONTRARIAN | `actor.lao_wang` | ACCEPTED | `LEGACY` |
| Black Shark Capital | Institutional / FOREIGN | `actor.black_shark_capital` | ACCEPT_V1 | `LEGACY` |
| Yongsheng Investment | Institutional / INVESTMENT_TRUST | `actor.yongsheng_investment` | ACCEPT_V1 | `LEGACY` |

各 actor 的 candidate／compatibility route 是 actor-scoped；沒有 global startup migration，也
沒有建立第二個 Trader、Account、Portfolio、matching engine 或 accounting truth。

詳細 Yongsheng evidence 見
[phase-2b4g-yongsheng-institutional-reuse-report.md](phase-2b4g-yongsheng-institutional-reuse-report.md)。

## 3. What Is Proven

- Named identity 可持久綁定到既有 delegate，不因 runtime composition 變動。
- Retail 與 Institutional family 都有至少兩名 named actor 的受控 runtime evidence。
- Goal、Tactical、Risk、Execution、settlement observation 與 actor-private support boundary
  可以分開；`WAIT` 與 `HOLD` 語意不混淆。
- candidate 與 legacy 可以用 actor-scoped mode rollback，且維持同一帳戶、持倉、OrderBook、
  transaction 與 market truth。
- 固定 seed 的 decision、cadence、order、cancellation、transaction、account、market trace
  可以重播；diagnostics 不新增 architecture／random draw。
- `OrderBook` 是唯一 matching engine；`UserAccount`／`AccountLedger` 是唯一 writable
  accounting truth；price 只在 actual committed fill 後改變。
- Goal progress 只用 settled holdings；private Goal、Tactical、Risk、未送出 intent 不進正式 UI。

## 4. What Remains Actor-specific

Closure 不把差異消除成一個 universal actor：

- Kevin 保留其 frozen cadence、risk recovery 與 Goal-aware V1 contract。
- Lao Wang 保留其 CONTRARIAN lifecycle／thesis invalidation contract。
- Black Shark 保留 FOREIGN profile、event role、cadence 與 institutional policy。
- Yongsheng 保留 INVESTMENT_TRUST profile、event role、cadence、sizing、account limits 與
  不採 Kevin pause recovery 的 contract。

這些差異應存在於 adapter、policy、source、type profile 或 actor-scoped configuration，
不是以大型 actor switch 塞回 NamedAgentRuntime。

## 5. Explicitly Deferred

以下不屬 Phase2B closure：

- Lin Guo Xiong MainForce migration。
- Alpha Trading MarketMaker migration。
- 其他 institutional actor 或全部 NPC migration。
- universal cadence、universal risk、universal lifecycle、完整 mandate universe。
- Belief、Memory、Relationship、Attention、Career persistence。
- UI redesign、startup default migration、multi-stock、margin、short。

Lin 與 Alpha 是不同 family；不能為了 closure 把 phase/story state 或 two-sided quote／inventory
management 強行吸收進目前 common runtime。

## 6. Truth Ownership and Rollback

```text
Actor policy / source / private runtime support
        |
        v
ExecutionProposal -> OrderIntent
        |
        v
existing Trader gateway -> OrderBook -> UserAccount / AccountLedger
        |
        v
settlement observation -> actor-private progress / trace
```

三種相容／回滾路徑均保留：

1. Legacy：原始 actor decision route。
2. Phase2B compatibility：既有 compatibility adapters 與未啟用 actor 的 legacy-safe path。
3. Phase2B.2 goal-aware：Goal + Tactical + Risk 組合後產生 proposal／intent 的 opt-in path。

回滾只切 composition route，不重建帳戶、不複製 order state、不重算價格、不補 synthetic fill。
Yongsheng 與 Black Shark 的 startup 都仍為 `LEGACY`。

## 7. Evidence Gate

| Gate | Result |
|---|---|
| Kevin V1 stability / regression | PASS |
| Lao Wang V1 acceptance / regression | PASS |
| Black Shark V1 acceptance / regression | PASS |
| Yongsheng 4×1500 parity | PASS |
| Yongsheng 5000 legacy/candidate parity | PASS |
| Yongsheng 10000 candidate stability | PASS |
| Deterministic replay / RNG ownership | PASS |
| Account / settlement / OrderBook / market invariants | PASS |
| Information boundary | PASS |
| Actor-scoped rollback | PASS |
| Final Maven suite | `406 tests / 0 failures / 0 errors / 2 skipped` |
| Compile | PASS |
| `git diff --check` | PASS |

## 8. Phase2C Entry Contract

下一階段固定為：

```text
Observation
  -> Evidence
  -> Belief
  -> Goal evaluation
```

Phase2C 必須：

- opt-in，而不是自動改變已 accepted actor；
- actor-scoped，而不是把 Belief truth 變成 global truth；
- rollback-safe，並維持既有 information boundary；
- 沿用 `OrderBook`、`UserAccount`／`AccountLedger`、settled-only progress 與 deterministic
  execution invariants；
- 先建立 Belief Foundation contract／reconciliation，再開始個別 actor integration。

本報告只宣布 Phase2B closure 與 Phase2C readiness；**沒有開始 Phase2C implementation**。

## 9. Final Closure Decision

```text
AD Phase2B Closure = CLOSE
AE Phase2C = READY / NOT_STARTED
AF Lin Guo Xiong = DEFERRED
AG Alpha Trading = DEFERRED
AH Recommended Next = Phase2C Belief Foundation
```

Phase2B 在此停止，不再為了追求所有 actor 相同實作而新增 Phase2B actor 或 generic cleanup。
