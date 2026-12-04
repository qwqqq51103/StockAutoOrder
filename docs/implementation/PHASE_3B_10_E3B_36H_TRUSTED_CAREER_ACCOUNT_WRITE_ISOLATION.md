# Phase 3B.10 E3B.36H：可信 Career 帳戶寫入隔離

**Phase ID：** `PHASE_3B_10_E3B_36H_TRUSTED_CAREER_ACCOUNT_WRITE_ISOLATION`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`；架構決策 `ADOPTED_WITH_GATES`。  
**Architecture Decision：** [E3B exact-continuation ADR — E3B.36H addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36h-trusted-career-account-writer-fencing)

## Goal

只讓可信 `GameSessionRuntime.createCareer(...)` 建立的 NEW_CAREER 帳戶經過 exact OrderBook/model authority 寫入。通用帳戶 API、錯誤清理與不完整成交批次必須在帳本修改前 fail closed；Legacy、Sandbox、untrusted Career 與 detached restore 維持原行為。

## In Scope

- 以已消耗的一次性 trusted Career bootstrap/origin capability，在帳戶首次綁定前建立不可降級 writer fence。
- Fence 完整的 37-account roster；通用 freeze/unfreeze/settlement 對 fenced account 在第一筆 ledger/audit write 前拒絕。
- 保留 LIMIT、取消與 DAY-close 的既有 authority route；將 trusted Career FOK、一般/部分/市價成交及失敗清理接入相同 authority。
- 在 settlement 前核對 exact gate、全部帳戶的 model roster 身分、OrderBook engine/lifecycle/receipt admission，以及該次撮合的完整計畫與 settlement batch。
- 維持既有 lock lifecycle，無共享 lease 升級；不讓持有 shared lease 的路徑等待 model 或 engine。
- 更新 ADR、Phase、owner inventory、`gaps.md`、E1–E4 規格索引中直接相關的進度。

## Out of Scope

- Legacy、Sandbox、untrusted `createCareerSession()`、detached restore 行為變更。
- 任何 wire/persisted schema、restore/save/load/publish、all-owner frame、public-intelligence history、E3C、Career storage、UI 或玩法數值變更。
- 變更撮合價格、有效自成交行為、帳本 outcome (`UNKNOWN`、`COMMITTED_WITH_AUDIT_FAILURE`) 或既有 fail-stop 語義。
- 新通用寫入 fallback、單一全域鎖序、或熱解除正在執行場次的 fence。

## Dependencies

- `GameSessionRuntime.createCareer(...)` 私有可信建立路徑及一次性 history/origin bootstrap。
- `CareerAccountMutationGate`、`UserAccount`、`AccountLedger` 現有 ledger 與捕捉邊界。
- `CareerOrderBookTradePublicationAuthority`、active Career receipt、participant roster、OrderBook engine-lock admission。
- E3A model/root lifecycle、close、history failure gates。

## Affected Modules／Files／Contracts

- `model/user/UserAccount.java`：trusted fence 綁定、generic write rejection、exact-authority settlement。
- `model/user/CareerAccountMutationGate.java`：只新增受 trusted capability 保護的 writer fence 狀態；保留既有 lease semantics。
- `model/StockMarketModel.java`：trusted bootstrap capability、37-account bind/roster 驗證、OrderBook authority 與 settlement plan admission。
- `model/core/OrderBook.java`：FOK/fill/cancel/close/cleanup 的 trusted-vs-generic 完整分流及 settlement plan 傳遞。
- `docs/architecture/adr-career-exact-continuation-e3b.md`、本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、`docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`。

## Source Evidence / Lock Crosswalk

- 可信 factory 是 `GameSessionRuntime.createCareer`，它建立 actual one-use origin/history bootstrap，再於回傳 runtime 前完成 model bootstrap 與 root claim；bootstrap permit 會驗證呼叫端持有私有 origin capability，且每個 capability 只能簽發一次。Package membership 或任意 non-null object 不構成 trusted boundary；public `StockMarketModel.createCareerSession()` 不持有此 capability。
- Roster 固定為 main force 1、market makers 5、retail 15、institutional 2+2+3、personal 1、noise 8，合計 37。各 actor constructor 建立 account 後，model 立即 bind，再加入 roster 或公開欄位；專案內 `new UserAccount` 只有五種 actor constructor。
- LIMIT submit/cancel 與 close-cancel 已有 OrderBook authority route；trusted order authority 核對 exact model/book、model lifecycle、engine lock、receipt、actor/account identity 與 participant roster。
- 未接線位置：FOK generic reservation/release/settlement、`commitFill` generic settlement，以及其 generic cleanup helpers；trusted Career 必須改走 authority，通用 helper 僅保留給非 trusted 路徑。Trusted FOK 以 OrderBook 私有建構的一用 `CareerSettlementPlanProof` 保留實際 immutable `ExecutionPlan`，完整逐筆核對 fills、commits、settlements、requested quantity 與 model settlement entries；普通 fill 也以同型 proof 封住當前 pair 與 execution facts。
- Tick/commands 先持 model lifecycle 再取得 shared account lease；OrderBook 在同一 lifecycle/receipt 下持 engine，authority 內只短暫取得 shared lease。Capture 在 root→model lifecycle→book/engine 後取 exclusive account lease；同一 model lifecycle 排除 tick/command。一般 `UserAccount` shared mutation 在 account monitor 外等待 gate，且不等待 model/engine；restore guard 先驗 model lifecycle 再入 gate。Retirement 禁止 shared-to-exclusive upgrade；history-failure drain 使用 post-tick `tryLock`。此 Phase 不重排該順序。

## Acceptance Criteria

1. **37 帳戶隔離**：可信 bootstrap permit 只接受 `GameSessionRuntime` 私有 origin capability，且只能一次；該 capability 在任何 account alias 可逃逸前安裝 fence。逐一核對 37 個 roster account 已綁定 exact gate/fence。通用 `freezeFunds`、`freezeStocks`、`unfreezeFunds`、`unfreezeStocks`、`settleTrade(s)` 及 restore 寫入對 fenced accounts 在帳本/audit 修改前拒絕。非 trusted accounts 保持原行為。
2. **全交易路徑授權**：trusted Career LIMIT、FOK、partial/market fill、player/NPC cancel、DAY close、拒絕與 failure cleanup 都只使用 authority-bound account writes。`releaseImmediateReservation`、`releaseReservation`、`releaseStocks` 與 generic settlement 不可由 trusted Career 到達；authority/receipt/participant 缺失時 fail closed。
3. **Settlement plan exactness**：在第一筆 ledger write 前，核對 batch 非空、所有買賣帳戶非 null、均屬 exact gate 且是 model roster identity；OrderBook 私有建構的一用 proof 必須保留實際完整 FOK `ExecutionPlan` 或目前 fill，核對所有 fills、requested quantity、settlement entries、account、reservation flags、execution cash amount、order identity/sequence。FOK proof 若在預留前失配，安全拒絕且不建立預留；進入 settlement admission 後，任何批次不符均為 `NOT_COMMITTED`，執行既有預留清理，不得部分套用。保留 valid self-trade 與 outcome semantics。
4. **鎖等待無反向邊**：production code 不新增 shared-lease holder → model/engine wait，不新增 shared-to-exclusive upgrade；capture 與交易路徑沿用既有 model lifecycle mutual exclusion。close/failure 路徑仍在既有 root/model lifecycle 下運作。
5. **相容性**：Legacy、Sandbox、untrusted Career、detached restore、有效撮合與 public API outcome semantics 不變；Career storage 仍 `UNSUPPORTED`，all-owner frame 仍未完成。
6. **Verification/Review**：production compile 通過，獨立 Terra Max reviewer 完成完整 Phase diff/source review，無未解 P0/P1。依使用者「不要過度驗證」及本切片範圍，不新增或執行 tests；動態 lock/failure cases 保留為 residual。

## Test Strategy

- 僅執行 `mvn -q -DskipTests compile`。
- 獨立窄幅 source review 對照四項硬 gate、全 generic write call-site crosswalk、settlement plan/batch 對帳、錯誤清理與既有模式相容性。
- 不新增/執行 tests、不啟動服務或 Swing UI。

## Expected Evidence

- trusted capability 建立→37 account bind→roster validation 的來源鏈。
- LIMIT/FOK/fill/cancel/close/failure cleanup 分流表，標出 generic call sites 僅屬非 trusted 分支。
- OrderBook plan→settlement plan token→all participant/gate/roster validation→ledger 的呼叫鏈，且拒絕早於首次 ledger write。
- lock acquisition/release crosswalk；production compile output；Reviewer 結果。

## Risks and Residuals

- Trusted fence 只保護 `createCareer` 的新場次；其他 Career factory 不升級為 trusted。
- Compile/source review 不會動態證明 escaped alias、錯誤注入或 lock interleaving。
- E3B.36 all-owner frame 仍受完整 public-intelligence input history 阻擋；E3C strict storage、跨日/程序續玩仍未完成。

## Rollback

不涉及 persisted schema。回退前禁止建立新 trusted Career；不可在活躍場次熱解除 fence 或導回 generic fallback。依 ADR 於場次結束後整體移除 fence capability、account authority checks、OrderBook route changes 與直接進度文件；保留既有 ledger/history，不重設或重播狀態。

## Open Questions / Stop Conditions

無待使用者玩法決策。若實作需改變 origin capability、37-account roster、OrderBook settlement contract/outcome、shared lease/lifecycle/engine lock boundary 或 detached restore 語義，停止相關部分並回 Architect；不得以 generic fallback 繼續。

## Implementer Boundary

只修改上述 UserAccount/Gate/StockMarketModel/OrderBook 的可信帳戶寫入 fence 與 exact settlement path，並更新直接進度文件。任何 generic write fallback 僅可留在非 trusted scope。此為高風險交易/併發 Phase；修改後須交獨立 Terra Max Reviewer。

## Implementation Evidence (2026-11-18)

- Trusted bootstrap permit now accepts only the private `CareerOriginCapability` owned by `GameSessionRuntime.createCareer`; that origin can issue one permit, and permit consumption rechecks the same-thread origin identity. Same-package code cannot establish trust with an arbitrary object.
- `OrderBook.CareerSettlementPlanProof` has a private constructor and one-use same-thread engine-lock consumption. FOK proof retains the immutable source `ExecutionPlan`, checks all source fills against commits and both settlement projections, and requires their total quantity to equal the requested quantity. Ordinary fill settlement uses the same proof boundary for its exact pair and execution facts.
- `StockMarketModel` consumes this proof before issuing the ledger settlement permit; any absent, reused, shortened, or mismatched proof returns `NOT_COMMITTED` before the first ledger write.
- `mvn -q -DskipTests compile` passed after the changes. No tests were added or run.
- Initial independent Terra Max review found two P1 gaps (same-package bootstrap forgery and caller-co-produced plan lists); both were corrected. Re-review confirmed AC1/AC3 `PASS_WITH_RESIDUAL` and found a result-classification issue where single-fill proof preflight failure became `UNKNOWN`; it now maps to `NOT_COMMITTED` and runs the existing reservation cleanup. A further P2 about constructing settlement argument lists inside the UNKNOWN catch was fixed by moving all pre-ledger construction into preflight. Final Terra Max re-review returned `PASS_WITH_RESIDUAL` for AC1/AC3 with no unresolved P0/P1, closing that P2.
- The latest `mvn -q -DskipTests compile` passed. No tests were added or run, per the approved scope.
- Dynamic escaped-alias, settlement-plan misuse, lock-interleaving, and injected-failure cases remain untested residuals.

## Acceptance Criteria Results

1. **PASS_WITH_RESIDUAL.** Trusted bootstrap source is private, same-thread, and one-use; all 37 account identities are bound before roster publication and the exact identity set is sealed. Generic account writes reject before ledger mutation.
2. **PASS_WITH_RESIDUAL.** Full source crosswalk found trusted LIMIT/FOK/fill/cancel/close/failure routes use the Career authority; generic reservation and cleanup helpers remain on non-trusted branches. Runtime failure injection was not run.
3. **PASS_WITH_RESIDUAL.** Terra Max re-review confirmed exact roster/gate checks and the unforgeable full-plan proof; preflight mismatch is rejected before ledger admission with the established cleanup/outcome semantics.
4. **PASS_WITH_RESIDUAL.** Source lock crosswalk found no new shared-lease-to-model/engine wait, shared-to-exclusive upgrade, or reverse edge across lifecycle-excluded capture and trading paths. Dynamic interleavings were not run.
5. **PASS_WITH_RESIDUAL.** Legacy, Sandbox, untrusted Career, detached restore, settlement outcomes, and valid self-trade behavior retain their existing routes by source review; runtime parity was not exercised.
6. **PASS.** Production compile passed; independent Terra Max full crosswalk and targeted re-review returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1. Tests were intentionally not added or run.
