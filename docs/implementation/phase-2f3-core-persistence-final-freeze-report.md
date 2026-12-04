# Phase 2F.3 — Core Foundation & Persistence V1 Final Freeze Report

日期：2026-09-20
Phase：`2F.3`
性質：audit、reconciliation、freeze manifest；本 phase 沒有新增 production Java 或 test code。

## 1. Executive result

結果：`PASS_FINAL_FREEZE`。

本次 audit 沒有發現需要立即修復的 P0/P1。Core Foundation V1 與 Persistence V1 均可凍結；Formal UI foundation 可進入「以 adapters 實作」的後續規劃，但本 phase 不實作 UI、不接 Save/Load button、不啟用 autosave，也不改 Production default。

## 2. Baseline and scope

本 phase 重新閱讀並核對：

- core foundation freeze audit／manifest；
- RNG continuation、order sequence continuation、snapshot state inventory；
- snapshot capture、detached restore、atomic publish、deterministic continuation；
- versioned codec、repository、disk continuation contracts 與 Phase2F.2A～2F.2D reports；
- `StockMarketModel`、`OrderBook`、`AccountLedger`、`GameSessionRuntime`、persistence adapters 與 UI/controller handoff。

本次 full suite baseline/final：`570 tests, 0 failures, 0 errors, 2 skipped`。

## 3. Final decisions

| Item | Decision |
| --- | --- |
| Phase2F.3 | `PASS_FINAL_FREEZE` |
| Core Foundation V1 | `CORE_FOUNDATION_V1_FROZEN` |
| Persistence V1 | `PERSISTENCE_V1_FROZEN` |
| Formal UI foundation | `READY_FOR_FORMAL_UI_WITH_ADAPTERS` |
| P0 | `0` |
| P1 | `0` |
| P2 | `10 non-blocking residuals` |
| Production default | `BELIEF_OFF` |
| Production Java changes in this phase | `0` |
| Test code changes in this phase | `0` |

## 4. Frozen authority chain

```text
Observable Market
→ Observation
→ Evidence
→ Belief
→ Goal
→ TacticalAssessment
→ RiskAssessment
→ ExecutionProposal
→ OrderIntent
→ OrderBook
→ Settlement
```

- `OrderBook` 是唯一 matching engine；restore 只建立 detached world，publish 後才成為 current session 的 matcher。
- `UserAccount / AccountLedger` 是唯一 writable accounting truth；沒有第二個 account、portfolio 或 settlement writer。
- Price 只在 OrderBook committed fill 後改變；capture、restore、codec、publish 不製造價格或交易。
- `OrderSequenceAllocator` 屬於每個 world 的 `OrderBook`；active sequence、high-water mark 與 FIFO continuation 有明確 owner。
- stable actor identity 與 actor binding 維持；Belief、Goal、Risk、Tactical、Execution 的責任沒有被 persistence adapter 改寫。
- Goal progress 仍只使用 settled holdings；Goal create／T+1、pause／resume、completion-first 與 existing actor rollback mode 維持。

## 5. Belief／Goal／Risk／Execution boundary

Persistence V1 只保存並重建既有 production state，不新增 cognition authority：

- Belief 是 actor-private；不得直接建立 Risk、ExecutionProposal、OrderIntent、Order 或 Trade。
- Goal 是 actor lifecycle owner 的 state；T+1 pending state 與 terminal history 以 snapshot adapter 延續。
- Risk／RiskRecoveryPolicy 仍是 pause／recovery authority。
- `GoalAwareRetailExecutionStrategy` 不讀 `BeliefView`、`BeliefSnapshot`、`BeliefKey` 或 Goal thesis。
- `OrderIntent → Order`、`Order → Trade` 與 settlement 邊界未被 save/load shortcut 繞過。
- Career／Formal UI 不可顯示 raw Belief、confidence、GoalThesis、private GoalDecision、private Risk 或尚未送出的 Order。

## 6. Snapshot／restore／publish audit

| Check | Evidence | Result |
| --- | --- | --- |
| capture boundary | POST_SETTLEMENT `GameSessionRuntime.captureSnapshot()` | PASS |
| detached reconstruction | `GameSessionSnapshotRestoreService` + cross-domain validator | PASS |
| current session isolation | detached object 在 publish 前不進 current root | PASS |
| generation check | stale generation 在 commit 前拒絕 | PASS |
| atomic publish | current reference + generation 批次切換 | PASS |
| corrupt／invalid input | fail closed，原 session 不變 | PASS |
| restore replay | restore 不 run tick、不 submit、不 match、不 settle | PASS |
| silent repair | validator 只 reject，不補值、不改寫 truth | PASS |
| post-publish listener | controller rebind old/new model listener；failure 不危險回滾 B | PASS |

## 7. Codec／repository／disk continuation audit

V1 codec 使用 `STOCK_GAME_SAVE`、UTF-8 JSON、envelope/schema `1/1`、SHA-256 canonical payload、bounded input 與 typed failure。repository 使用 same-directory temp、file force、atomic replace、best-effort directory force、bounded `SaveId` 與 same-slot JVM serialisation。unknown field 可忽略，但 required field、unknown enum、wrong version、checksum mismatch、truncated／oversized／path traversal 均 fail closed。

正式 disk matrix：

| Run | Result |
| --- | --- |
| `42 × 500 → 1500` | `PASS` |
| `1001 × 500 → 1500` | `PASS` |
| `20260911 × 500 → 1500` | `PASS` |
| `987654 × 500 → 1500` | `PASS` |
| `987654 × 2500 → 5000` | `PASS` |
| `987654 × 5000 → 10000` | `PASS` |
| fake-clock downtime `24h` | `PASS` |

這些是 fresh-runtime same-JVM continuation proof；不把它擴大宣稱為 forked process crash recovery、跨 process locking 或 absolute power-loss durability。

## 8. Static audits

| Audit | Result | Interpretation |
| --- | --- | --- |
| Gameplay Random leak | `0` | 沒有新增未註冊 gameplay RNG；actor-owned stateful streams 維持。`BotStrategyEvaluator` 的 `Random` 是離線 evaluator，UUID 是 opaque metadata。 |
| Static mutable gameplay owner | `0` | 未找到 static market、account、portfolio、Goal、Belief、RNG 或 sequence owner；UI/logging singleton 是 P2 lifecycle state。 |
| Wall-clock gameplay leak | `0` | tick／belief／goal／persistence continuation 不以 wall clock 作 authority；Elite `nanoTime` 只 throttle optional API request。 |
| Object identity persistence dependency | `0` | session reference、object identity、snapshot ID、UUID、capture time 不進 canonical continuation fingerprint。 |
| Persistence replay | `0` | load path 不重新執行 prefix。 |
| Silent repair | `0` | invalid snapshot reject，不在 validator／restore 中偷偷修補。 |
| Information boundary | `PASS` | production UI/controller 未引用 raw private cognition type。 |

## 9. Formal UI readiness

`GameSessionRuntime` 已提供唯一 current session、generation、tick/capture/publish boundary，以及：

- `executeMarketBuyResult`／`executeMarketSellResult`；
- `executeLimitBuyResult`／`executeLimitSellResult`；
- `cancelAllOrders`；
- matching mode route；
- session listener。

`StockMarketController.onSessionPublished(...)` 已重新綁定 model、transaction、order listeners 與 MainView model。`GameSessionPersistenceService.save(...)` 與 `loadAndPublish(...)` 已存在，但尚未由 Formal UI facade 接線。故 readiness 是 `READY_FOR_FORMAL_UI_WITH_ADAPTERS`，不是 UI complete。

詳細 matrix 見 `docs/architecture/formal-ui-foundation-readiness.md`。

## 10. Intentional non-changes

- 沒有修改 `OrderBook`、`AccountLedger`、price mutation、matching 或 settlement authority。
- 沒有修改 Cognitive V1、Belief proposition、Goal envelope、Risk policy 或 actor default。
- 沒有新增 global Random、UUID gameplay input、wall-clock gameplay rule 或第二個 session root。
- 沒有新增 UI facade、autosave、cloud save、Career、Memory、Relationship、Attention、Phase2G 或其他 actor migration。
- 沒有為了增加 test count 而新增測試；本 phase 只重跑既有 evidence。

## 11. P2 residual risks

1. 跨 process 同 slot lock 尚未宣稱。
2. directory fsync 在部分平台回報 `PLATFORM_LIMITED`。
3. `gameBuildVersion=UNKNOWN` 的 release provenance policy 尚待正式化。
4. 64 MiB save budget 的長期容量策略尚待決定。
5. forked OS crash-injection／真正 process restart proof 尚未建立。
6. legacy plain `Random` injected constructor 的 continuation compatibility guard 尚待收斂；非 default stateful path 維持 fail-closed。
7. Order／Trade UUID 的 opaque identity persistence／schema policy 尚待正式化；不得成為 gameplay decision input。
8. Formal UI immutable query／command facade 尚未接線。
9. post-publish viewer／listener rebind 與 persistence UX 仍需 UI phase hardening。
10. logging／UI singleton static lifecycle isolation 尚待處理；不屬於 gameplay authority。

這 10 項均不構成 P0/P1，也不改變本 phase 的 freeze decision；若未來任何一項演化成 ownership、integrity、determinism 或 information-boundary 破壞，必須 reopen 對應 manifest。

## 12. Verification evidence

- `mvn -q test`：PASS，570／0／0／2。
- `mvn -q -DskipTests compile`：PASS。
- `git diff --check`：PASS。
- six-run disk continuation matrix：PASS。
- fake-clock 24h downtime proof：PASS。
- RNG／FIFO／snapshot／restore／publish／codec／repository／existing actor regression：PASS。

## 13. Git diff summary

本 phase 的變更範圍僅為文件：

- 更新 `docs/architecture/core-foundation-v1-freeze-manifest.md`。
- 新增 `docs/architecture/persistence-v1-freeze-manifest.md`。
- 新增 `docs/architecture/formal-ui-foundation-readiness.md`。
- 更新 `docs/architecture/gaps.md`。
- 新增本 report。

工作樹中其他 Java、test 與 Phase2F.0～2F.2D 文件變更均屬先前 phase 的既有 dirty worktree；本 phase 沒有回復、清理或覆寫那些變更。

## 14. Final stop

Phase2F.3 完成後停止。下一步只能由新的明確 phase／rollout decision 授權；不得由本 report 自動開始 Formal UI、autosave、cloud、Career 或任何後續玩法 phase。
