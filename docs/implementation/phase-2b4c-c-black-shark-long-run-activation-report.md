# Phase 2B.4C-C — Black Shark Long-run Parity Validation & Activation Report

日期：2026-09-12  
結論：**Phase 2B.4C-C PASS；Black Shark V1 Decision = ACCEPT_V1**

## 1. Executive Verdict

Black Shark candidate 在正式四 seed matrix、5000 tick soak、candidate deterministic replay 與 10000 tick stability checkpoint 通過。四組正式 pair 與 soak 都沒有 first divergence；decision、cadence、RNG draw count、stale cancellation、OrderIntent、transaction、account、market 與 other institutional actor fingerprints 均一致。

`ACCEPT_V1` 只核准 Black Shark candidate profile 與行為契約；startup default 仍為 `LEGACY`，本階段沒有自動切換、沒有 tuning，也沒有開始 Phase2B.4D 或 Phase2C。

## 2. Scope

本階段只驗證：

- stable actor `actor.black_shark_capital`，legacy delegate `FOREIGN_1`／`外資 1`；
- `BlackSharkRuntime` candidate 與既有 `InstitutionalTraderAI.makeDecision()` legacy pair；
- fixed seed、fixed UTC clock、fresh model pair、相同初始化與 tick horizon；
- actor decision／cadence／撤單／OrderIntent／成交／帳戶／市場的 deterministic parity；
- rollback、resource／partial-fill／full-fill contract、information boundary 與既有 invariants。

不在 scope：調參、strategy redesign、其他 actor、new GoalType、Belief／Memory／Relationship、Phase2C、startup default migration。

## 3. Baseline

- validation branch：`codex/phase2b2-goal-aware-tactical-strategy`。
- Phase2B.4C-B implementation parity：PASS。
- Black Shark default：`LEGACY`。
- Global default：`LEGACY`。
- Kevin V1：frozen V2，未重新調參。
- 其他 institutional actors：維持 legacy。
- Phase2C：`NOT_STARTED`。
- B 階段既有 controlled slice：fixed seed／fixed clock 120 ticks PASS。

正式 validation 期間沒有清理 dirty worktree，也沒有使用 reset、revert 或重建帳戶的方式消除差異。

## 4. Formal Seed Matrix

| Seed | Horizon | Legacy／Candidate parity | First divergence | Decision / execution / cancel metrics | Result |
|---:|---:|---|---|---|---|
| 42 | 1500 | 全部 fingerprint 相等 | none | 195 / 129 / 102 | PASS |
| 1001 | 1500 | 全部 fingerprint 相等 | none | 196 / 125 / 64 | PASS |
| 20260911 | 1500 | 全部 fingerprint 相等 | none | 203 / 92 / 54 | PASS |
| 987654 | 1500 | 全部 fingerprint 相等 | none | 196 / 120 / 72 | PASS |

metrics 順序為 `source evaluations / execution attempts / actual stale cancellations`；每個 pair 的 accepted／rejected、partial／full execution 與 hash 亦相等。

### Formal pair fingerprint table

下表列出代表性的 formal pair 與 5000-tick pair；每個 `Legacy` 與 `Candidate` 欄位完全相同，其他 formal seed 亦以同一規則逐 tick 比較並通過。

| Evidence | Legacy 42／1500 | Candidate 42／1500 | Legacy 987654／5000 | Candidate 987654／5000 | Match |
|---|---|---|---|---|---|
| Decision | `d2bae27e31983bbf4827f4e984ae5f3badca0e6ac44d4aea375c0ab61e33842c` | same | `67a38638bbd2a4b993600eb2f45dc04bca9a090eb96dc4b136a86f7d91beab80` | same | PASS |
| Cadence | `fc780e995d217625cad20aa123b33a2353dd1f055128d59e5d46784ae9e07188` | same | `cf1d8450cfd93aa686dcf91960d7180949b43a881f9a83cd4765a6f6552e91e7` | same | PASS |
| OrderIntent | `b9cd37aaa108166c77bc75a3583adb97516a56b93141036609489f2ff4feed91` | same | `dd206b3c92a9bf591408fa004705b910b652fe0b4ef9ee8c3e85a718223fa3b0` | same | PASS |
| Cancellation | `d722d6cbf09c303edd730f9e606e9bf94f6e92cba661b51ed807eb0975879536` | same | `480e94f664950ff5bbc305e98391aed8dccf69960d914a531dfc74c56709e860` | same | PASS |
| Transaction | `563f4fdf1b82c100144d381188630964f88747873b39e43ef6c9d4b9ba4070d8` | same | `c54b7aadc74c369894a6d531626b41436178645573e5975697eb0a5b096fb889` | same | PASS |
| Account | `fa5904dc6310d08c8e0d56ada9a63558c9ced7d2b93e265bd1c16b541f5775ff` | same | `03db201152227a461ee20d6bf6d070292a459046dce4c1a776ce5e40e06ed22e` | same | PASS |
| Market | `70f2c0f5e0d55dbfa17aaeff85f6238388f6de84445a8b75ee73e798370aed6f` | same | `fec3a6c183a026e9002ddb995215fbef5ab4ed6e3e9b6406c09bf03ec5384db7` | same | PASS |

## 5. Long-run Soak

| Seed | Horizon | Pair parity | Source evaluations | Executions | Cancel attempts / actual cancels | Partial / full immediate executions | Final price | Result |
|---:|---:|---|---:|---:|---:|---:|---:|---|
| 987654 | 5000 | exact | 646 | 406 | 253 / 253 | 24 / 5 | 18.30 | PASS |
| 987654 | 10000 candidate checkpoint | stability only | 1307 | 781 | checkpoint PASS | checkpoint PASS | 57.30 | PASS |

10000 tick 是 stability checkpoint，不取代正式 5000 pair gate；沒有宣稱 10000 tick legacy／candidate pair parity。

### Long-run descriptive metrics

以下數字來自 validation harness 的 actor-scoped observation；formal／soak 的數值代表 `Legacy = Candidate`，10000 則只代表 candidate stability checkpoint。`actions` 是 source decision 的 `BUY／SELL／HOLD`，`no-op` 是不可產生 intent 的 decision；`fills` 是 immediate execution result 的 partial + full。

| Run | Source／decisions | Actions BUY／SELL／HOLD | No-op | Intent BUY／SELL | MARKET／LIMIT | Accepted／rejected | Partial／full／fills | Cancel attempts／actual |
|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 42／1500 pair | 195／195 | 67／62／66 | 66 | 67／62 | 6／123 | 129／0 | 5／1／6 | 102／102 |
| 1001／1500 pair | 196／196 | 59／66／71 | 71 | 59／66 | 13／112 | 125／0 | 5／8／13 | 64／64 |
| 20260911／1500 pair | 203／203 | 57／35／111 | 111 | 57／35 | 4／88 | 92／0 | 3／1／4 | 54／54 |
| 987654／1500 pair | 196／196 | 59／61／76 | 76 | 59／61 | 14／106 | 120／0 | 10／4／14 | 72／72 |
| 987654／5000 pair | 646／646 | 197／209／240 | 240 | 197／209 | 29／377 | 406／0 | 24／5／29 | 253／253 |
| 987654／10000 candidate | 1307／1307 | 415／366／526 | 526 | 415／366 | 54／727 | 781／0 | 46／8／54 | 479／479 |

| Run | Cash total (available／frozen) | Total shares (available／frozen) | Ending assets | Ending price | Market transactions |
|---|---:|---:|---:|---:|---:|
| 42／1500 pair | 20,150,539.10 (20,150,539.10／0.00) | 34,775 (34,775／0) | 21,289,420.35 | 32.75 | 1,000 |
| 1001／1500 pair | 20,458,577.12 (20,177,777.12／280,800.00) | 22,011 (22,011／0) | 20,855,875.67 | 18.05 | 1,000 |
| 20260911／1500 pair | 19,912,882.02 (19,378,482.02／534,400.00) | 46,754 (46,754／0) | 21,502,518.02 | 34.00 | 1,000 |
| 987654／1500 pair | 20,763,939.35 (20,763,939.35／0.00) | 13,052 (11,199／1,853) | 21,214,233.35 | 34.50 | 1,000 |
| 987654／5000 pair | 20,584,077.21 (20,584,077.21／0.00) | 30,169 (30,169／0) | 21,136,169.91 | 18.30 | 1,000 |
| 987654／10000 candidate | 17,070,394.91 (17,070,394.91／0.00) | 87,327 (71,327／16,000) | 22,074,232.01 | 57.30 | 1,000 |

## 6. Decision Parity

新增 actor-scoped package-local `InstitutionalTraderAI.RuntimeTrace`，在不改變 decision flow 的情況下記錄實際 cadence gate、source decision、intent、gateway result 與 source-evaluated flag。fingerprint 包含 tick、scored direction、action、actionable、quantity、order type、normalized price、cooldown、event suppression、random draw count 與 reason。

四個 seed 的每一 tick 都相等；沒有需要建立 N-5…N+5 divergence trace 的 tick。

## 7. RNG Parity

- `InstitutionalDecisionSource` 仍使用同一 actor-owned `Random`。
- decision source random draw count 與 cadence gate random draw count 納入 fingerprint。
- instrumentation、hash、account observation、open-order observation 沒有呼叫 random。
- actor creation order、child seed order、action／quantity／market-limit draw order 沒有變更。

結果：PASS。

## 8. Cadence Parity

`InstitutionalLegacyCadenceAdapter` 保留 FOREIGN base cooldown 11、half-cooldown、event-adjusted cooldown、cooldown-blocked source evaluation 與 stale-cancel gate。正式 pair 中 gate reason、cooldown before／after、source evaluation count 完全一致。

Generic `AgentCadencePolicy` 本階段仍為 `NOT_YET`；沒有把 institutional cadence 提前抽成 global contract。

結果：PASS。

## 9. Cancellation Parity

每一個 actor-owned stale cancellation attempt 的 validation evidence 包含：tick、stable run-local order key、side、order type、age ticks、price distance、eligibility、gate result、cancel result 與 remaining volume。production order UUID 沒有被拿來當 deterministic identity，也沒有修改 production ID。

正式 seed 的 actual cancellations 分別為 102、64、54、72；5000 tick 為 253，且 legacy／candidate 相等。結果：PASS。

## 10. Resource Rejection Matrix

已執行並保留以下 contract coverage：invalid／non-positive quote、insufficient available funds、insufficient available stocks、position／zero quantity、invalid order price、empty quote，以及 existing OrderBook gateway rejection。`BlackSharkRiskPolicyAdapterTest`、`InstitutionalExecutionStrategyTest` 與 `OrderBookAccountingTest` 覆蓋 defensive HOLD、no account mutation、FOK rejection、market rejection／partial result 與 frozen-resource release。

正式 long-run 中 source 產生的 intent 均可通過 resource feasibility，故 pair metrics 的 execution rejected 為 0；這不是放寬 rejection assertion，而是實際 observation。rejection branch 由 shared gateway／unit contract 驗證。

結果：PASS。

## 11. Partial Fill Matrix

既有 OrderBook accounting tests 驗證 limit partial、market partial、remaining open、next processing、slippage boundary、frozen resource 與 cancellation release。正式 long-run Black Shark immediate execution partial counts：seed 42／1001／20260911／987654 分別為 5／5／3／10；5000 tick 為 24，且 pair 相等。

結果：PASS。

## 12. OrderIntent Parity

Order fingerprint 比較 side、order type、quantity、normalized price、accepted／rejected、submission result、fill result 與 failure reason；UUID 與 wall-clock 欄位排除。legacy 與 candidate 的 order intent hash 在所有正式 pair 相等。

結果：PASS。

## 13. Transaction Attribution

transaction fingerprint 使用既有 journal transaction truth：buyer／seller attribution、order type、price、volume、buyer-initiated flag 與 Black Shark participation；不比較 UUID。`NamedActorBindingIntegrationTest` 仍驗證 named actor attribution 與既有 transaction object identity。

結果：PASS；沒有新增 transaction journal 或第二套 attribution truth。

## 14. Account／Settlement Parity

每一 tick 比較 Black Shark `AccountSnapshot` 的 available／frozen cash 與 available／frozen stocks，並檢查 account values 非負。結算仍由 `OrderBook` → `UserAccount`／`AccountLedger` 完成；Goal progress 只在 settlement 後觀察 settled holdings。

結果：PASS；沒有 account reset、synthetic fill 或 pending order completion。

## 15. Market Parity

每一 tick 比較 stock price、transaction history size／tail、market inventory 與其他 institutional actor account/status fingerprint。正式 pair 的 market hash 與 ending price／transaction state 相等；candidate 沒有直接寫 `Stock.setPrice`。

結果：PASS。

## 16. Goal Transparency

candidate 仍只使用 temporary `BUILD_POSITION`／`REDUCE_POSITION` mapping；Goal 不改變 legacy execution semantics。Goal state／tactical／risk／unsubmitted intent 不進正式 UI；validation trace 只存在 package-local test/runtime support boundary。

settled-only progress、沒有 pending completion、沒有 duplicate Goal/account truth 的既有 contract tests 維持通過。

結果：PASS。

## 17. Risk Semantics

Black Shark risk adapter 只處理 invalid market、invalid order price 與可用現金／持股 feasibility，遇到 defensive condition 產生 HOLD。Black Shark 不使用 Kevin 的 `RiskRecoveryPolicy`、PAUSED recovery、stable-tick resume、240-tick max pause 或 defensive maintenance lifecycle。

結果：PASS；本階段沒有宣稱 institutional risk recovery 已泛化。

## 18. Information Boundary

Career／public projection 仍只看 named public actor projection、account／market public state 與既有交易資料；private Goal、TacticalAssessment、RiskAssessment、未送出 intent、random diagnostics 與 future decision 沒有接入正式 UI。既有 named actor／UI boundary tests 維持通過。

結果：PASS。

## 19. Kevin Regression

完整 Maven regression 保留 Kevin V6 historical hash、V2 fixed-seed profile、WAIT／HOLD 分離、RiskRecovery、bounded defensive maintenance、三模式 rollback 與既有 long-run tests。Black Shark actor-scoped trace 沒有修改 Kevin cadence 或 Goal coordinator。

結果：PASS。

## 20. Other Actor Isolation

`FOREIGN_2`、`TRUST_1`、`TRUST_2`、`DEALER_1..3` 沒有 candidate route；正式 pair 逐 tick 比較其他 institutional actor account/status，結果完全一致。沒有開始林國雄、老王、永盛投資、Alpha Trading 或其他新 actor implementation。

結果：PASS。

## 21. Determinism

seed 42 candidate A／B fresh model replay 的 decision、cadence、cancellation、order、transaction、account、market hash 完全相等：

`d2bae27e31983bbf4827f4e984ae5f3badca0e6ac44d4aea375c0ab61e33842c`

結果：PASS。

## 22. Hard Invariants

- `OrderBook` 是唯一 matching engine：PASS。
- `UserAccount`／`AccountLedger` 是唯一 writable accounting truth：PASS。
- price 只由 committed fill 改變：PASS。
- `actor.kevin` 與 `actor.black_shark_capital` stable identity 不變：PASS。
- 沒有第二個 Trader／Account／Portfolio：PASS。
- Goal progress 只使用 settled holdings：PASS。
- diagnostics 沒有新增 random draw：PASS。
- 其他 Retail 與 institutional actors 維持 legacy：PASS。
- private Goal／Tactical／Risk 不進正式 UI：PASS。

## 23. Rollback

`BlackSharkRollbackTest` 驗證 default LEGACY、切換 CANDIDATE、再切回 LEGACY 時仍是同一個 named actor delegate；沒有重建 account、portfolio、OrderBook、transaction 或 holdings。rollback 結果：PASS。

## 24. Maven

最終執行：

```text
mvn -q test
```

結果：`PASS`；Tests run: 378，Failures: 0，Errors: 0，Skipped: 2，exit code 0。

Black Shark direct gate rerun：`mvn -q -Dtest=BlackSharkLongRunParityTest test`，Tests run: 4，Failures: 0，Errors: 0，Skipped: 0。

## 25. Compile

最終執行：

```text
mvn -q -DskipTests compile
```

結果：`PASS`；exit code 0。

## 26. git diff --check

最終執行：

```text
git diff --check
```

結果：`PASS`；exit code 0。Git 僅輸出既有 LF→CRLF line-ending warnings，沒有 whitespace error。

## 27. Remaining Risks

1. startup default 仍為 LEGACY；ACCEPT_V1 不等於 production default migration。
2. generic `AgentCadencePolicy` 與 generic diagnostics observer 尚未抽取；這是下一個 architecture review 的議題，不在本階段實作。
3. temporary Goal bridge 尚未表達正式 institutional mandate、exposure budget 或 participation policy。
4. formal 10000 tick 只做 candidate stability checkpoint，沒有作為 pair activation gate。
5. long-run source feasibility 使 rejection count 為 0；rejection semantics 依 shared OrderBook／risk unit contract 覆蓋，而不是以人為調參製造拒單。
6. validation 排除 UUID、wall clock 與 process-global order id，改用 deterministic canonical fingerprint；這是測試識別策略，不改 production identity。
7. worktree 仍有本階段前的使用者／既有 migration changes，diff summary 不把它們誤標為本階段新行為。

## 28. Activation Decision

**ACCEPT_V1**。

接受理由：多 seed parity、5000 tick parity、deterministic replay、RNG、cadence、cancellation、resource／partial／full-fill contracts、transaction／account／market truth、information boundary、rollback、Kevin regression 與 Maven gates 均通過，且沒有 unexplained divergence 或 second truth。

接受範圍：Black Shark V1 candidate architecture profile 與 behavior contract。  
不接受範圍：自動切換 startup default、global cadence extraction、其他 actor、Phase2C。

## 29. V1 Contract

已建立：`docs/architecture/black-shark-v1-behavior-contract.md`。

契約記錄 stable identity、`FOREIGN_1` event identity、同一 delegate／account、temporary Goal mapping、decision／tactical／risk、cadence／stale cancellation、execution／settlement、RNG、rollback、information boundary 與 explicit non-goals。

## 30. Recommended Next

推薦下一階段：**Phase2B.4D — Multi-Agent Runtime Architecture Review**。先 review 哪些 institutional／retail runtime responsibility 真的可泛化；不直接建立 generic cadence implementation，也不進行 actor tuning。

Generic `AgentCadencePolicy` decision：`NOT_YET`。  
Phase2C：`NOT_STARTED`。

## 31. Git Diff Summary

本階段新增／修改的 validation 與 contract artifact：

- 新增 `StockMainAction/src/test/java/StockMainAction/model/BlackSharkLongRunParityTest.java`：formal 4×1500、5000 soak、42 replay、10000 stability；digest 不保存完整交易歷史。
- 修改 `InstitutionalTraderAI`：增加 package-local、read-only、無 RNG 的 actor runtime trace，並保留 legacy execution gateway。
- 修改 `InstitutionalLegacyCadenceAdapter`：增加 bounded actor-owned cancellation evidence 與 deterministic gate draw count；不改 cooldown／random gate semantics。
- 修改 `BlackSharkRuntime`：candidate intent execution 回寫同一 actor trace，沒有新增 execution path。
- 新增本報告與 `black-shark-v1-behavior-contract.md`。
- architecture integration plan 與 migration plan 追加 C activation result；A／B 歷史段落保留。

完整 worktree diff 同時包含前置 phases 的既有 changes；本報告不將其重新歸因為 C。
