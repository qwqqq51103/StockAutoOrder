# Phase 2B.4G Yongsheng Institutional Reuse Matrix

狀態：**ACCEPT_V1 evidence completed**

本文件記錄 `actor.yongsheng_investment`／`INVESTMENT_TRUST_1` 與已 frozen 的
`actor.black_shark_capital`／`FOREIGN_1` 在 repository truth 上的 reuse 判定。判定只
描述目前 `InstitutionalTraderAI`、`InstitutionalDecisionSource`、
`InstitutionalLegacyCadenceAdapter`、OrderBook／AccountLedger 與 candidate trace 可證明的
行為，不把相似的 class 名稱當成泛化證據。

## 1. Stable binding

| Actor | Stable ID | Legacy binding | Delegate | Startup mode |
|---|---|---|---|---|
| Black Shark Capital | `actor.black_shark_capital` | `FOREIGN_1`／`外資 1` | existing `InstitutionalTraderAI(Type.FOREIGN)` | `LEGACY` |
| 永盛投資 | `actor.yongsheng_investment` | `INVESTMENT_TRUST_1`／`投信 1` | existing `InstitutionalTraderAI(Type.INVESTMENT_TRUST)` | `LEGACY` |

兩者共用同一個既有 actor、`UserAccount`、`OrderBook`、settlement 與 transaction journal；
candidate switch 只改 composition route，不複製 Trader、Account 或 Portfolio。

## 2. Repository-evidence matrix

標記定義：

- **SAME**：演算法／ownership boundary 相同，沒有 actor-specific branch。
- **PARAMETERIZED**：同一個 boundary 或演算法，但由 `Type` profile、event role、帳戶初始值或 actor input 改變結果。
- **DIFFERENT**：目前已證明需要不同的 domain semantics。
- **UNKNOWN**：現有 source、trace 或測試不足，不能安全宣稱相同。

| Dimension | FOREIGN_1 vs INVESTMENT_TRUST_1 | Evidence / consequence |
|---|---|---|
| Decision source | PARAMETERIZED | 同一個 `InstitutionalDecisionSource`；`InstitutionalProfile.from(Type)` 提供不同權重與上限。 |
| Cooldown | PARAMETERIZED | `FOREIGN.baseCooldown=11`、`INVESTMENT_TRUST.baseCooldown=8`；decrement／commit 順序相同。 |
| Event interpretation | PARAMETERIZED | event role 分別為 `FOREIGN` 與 `INVESTMENT_TRUST`；event impact 仍由同一 source 組合。 |
| Sizing | PARAMETERIZED | cash ratio、max position、max quantity 分別由 profile 提供；trust max quantity 為 4,000。 |
| Exposure limit | PARAMETERIZED | profile 的 `maxPosition` 與 cash ratio 不同；feasibility boundary 相同。 |
| Stale cancellation | SAME | 同一 `InstitutionalLegacyCadenceAdapter`：cooldown、`.30` cancellation gate、`.012` price distance、owner identity filter 與 OrderBook cancellation。 |
| Order type selection | PARAMETERIZED | 同一 market／limit draw 與 threshold；event aggression、score 與 profile 會改變實際 outcome。 |
| Price offset | SAME | 同一 score threshold 與 ±1 tick offset；price normalization 回到既有 tick-size provider。 |
| Risk feasibility | PARAMETERIZED | 同一 institutional risk adapter boundary 檢查 invalid market、available cash、available stocks；數值取自各 actor account／decision。 |
| Account constraints | PARAMETERIZED | 同一 `UserAccount`／ledger truth；初始 cash／holdings 依 Institutional type 設定。 |
| Holdings / inventory | PARAMETERIZED | FOREIGN 為 40,000 shares、trust 為 25,000 shares；總市場 inventory 維持既有 invariant。 |
| RNG ownership | SAME | 每個 actor 使用既有 creation order 的 child `Random`；source、cadence 共用 actor-owned stream，diagnostics 不 draw。 |
| Source cadence | PARAMETERIZED | 同一 cadence state machine，base cooldown 依 type profile 不同；source 每 model tick 至多一次。 |
| Goal bridge | SAME | BUY→`BUILD_POSITION`、SELL→`REDUCE_POSITION`；只使用 settled total stocks，沒有新增 GoalType。 |
| Goal-aware execution | SAME | 共用 `InstitutionalRuntime` + `InstitutionalExecutionStrategy`；沒有把 `GoalDirectionCompatibility` 當 normal engine。 |
| Information boundary | SAME | context 只含 owner-scoped market/account/event/own orders；不帶 OrderBook、Random 或其他 actor private truth。 |
| Settlement / matching | SAME | `OrderIntent → existing Trader gateway → OrderBook → AccountLedger → settlement`。 |
| Institutional pause recovery | DIFFERENT from Kevin, SAME between actors | Yongsheng／Black Shark 不採 Kevin `PAUSED`／hysteresis／max-pause recovery；resource blocked 只產生 bounded HOLD，不自動 reverse／resume。 |
| Unproven future semantics | UNKNOWN | Belief、Memory、Relationship、dealer quote semantics、跨日 persistence 不在本 phase，沒有寫入共用契約。 |

## 3. Reuse decision

接受的 reuse boundary：

- `InstitutionalTacticalPolicyAdapter`、`InstitutionalGoalPolicyAdapter`、
  `InstitutionalRiskPolicyAdapter`；
- `InstitutionalRuntime` 與 `InstitutionalRuntimeSupport`；
- `InstitutionalExecutionStrategy`、`InstitutionalRuntimeInput`、
  `InstitutionalExecutionContext`、`InstitutionalOpenOrderSnapshot`；
- 既有 `InstitutionalTraderAI` 的 source／cadence／execution gateway。

保留的 actor-specific boundary：

- stable identity、legacy event role、type profile、account initial state；
- Black Shark／Yongsheng 的 mode switch 與 diagnostics label；
- future institutional risk／quote semantics。

本次不接受的做法：複製 Black Shark 的固定常數、把 trust 寫成大型 type switch、建立第二
個 matching／settlement path、把 Kevin recovery 數值套進 Institutional actor，或以單一
signal 建立新 Goal。

## 4. Gate result

- 4 seeds（42、1001、20260911、987654）各 1,500 ticks：legacy/candidate full parity PASS。
- seed 987654／5,000 ticks：full parity PASS。
- seed 42 candidate replay：PASS。
- seed 987654 candidate／10,000 ticks：stability PASS。
- startup 與 rollback：`LEGACY`／`CANDIDATE` actor-scoped PASS。
- 正式 UI 沒有新增 private Goal／Tactical／Risk projection。

詳細 runtime evidence 見：
`docs/implementation/phase-2b4g-yongsheng-institutional-reuse-report.md`。
