# Phase：E3B.18 Career Institutional Trader Core Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK` — InstitutionalTraderAI 核心決策／cadence owner-only capture 已實作；production compile 與定向測試 2/2 通過，獨立 source review 無未解 P0/P1。不代表 Black Shark、Yongsheng 的具名 runtime continuation 或 E3B all-owner frame 完成。

## Implementation Evidence

- `mvn -q -DskipTests compile`：通過。
- `mvn -q '-Dtest=GameSessionRuntimeCareerInstitutionalCoreOwnerTest' test`：2 項通過。
- 獨立 Reviewer：AC1–AC10 通過，無未解 P0/P1；P2 residual 為錯誤 roster/permit、非空 stale cadence map、負 raw cooldown、RNG 不變與 Legacy/Sandbox parity 未動態注入。
- 驗證範圍：未執行完整測試、UI、Legacy/Sandbox parity、runtime permit replay/lock stress 或 all-owner/E3C restore。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_18_CAREER_INSTITUTIONAL_CORE_OWNER`
- **Goal：**為新 trusted Career 的 7 個 InstitutionalTraderAI actor 建立 revision 1 immutable owner snapshot，精確保存會跨 tick 影響其決策與 stale-order cadence 的核心狀態。

## Source Crosswalk

- `StockMarketModel.initializeInstitutionalInvestors()` 固定建立 FOREIGN 2 個、INVESTMENT_TRUST 2 個、DEALER 3 個；E3B.4 `CareerParticipantAccountOwnerSnapshot.ParticipantRole` 使用相同 2/2/3 穩定 participant slots。
- `InstitutionalTraderAI` 的核心續存值為 raw `cooldown`、`status`、`careerLegacyCadenceTransferred`。`getCooldownTicksForSnapshot()` 會 clamp，不得用來保存 raw value。`lastDecision`、`lastIntent`、`lastExecutionResult`、`runtimeTraceTick`、`lastCadenceGate`、`sourceEvaluated` 是每次 tick 先重設、只供當前週期協調／診斷的 trace cache。
- `InstitutionalLegacyCadenceAdapter.firstSeenTicks` 由 `beforeSourceEvaluation()` 與 adapter 的 `snapshot()` 呼叫 `snapshotAt()` 寫入／清理，並供 stale-order age 使用。`snapshot()` 本身不是純讀；目前 source call-site scan 未發現 production caller，adapter 由 Institutional actor 私有持有，named runtime 只在 bootstrap 接線。Career actor tick 與 named institutional runtime support 都經 `StockMarketModel.runSimulationTickWithLifecycle()`；root capture 取得同一 model lifecycle boundary 後，已知 production writer 無法並行修改此 map。
- Capture 對每個 actor 的實際 `UserAccount` 呼叫既有 `CareerAccountMutationGate.assertOwns()`，透過 `UserAccount.isBoundTo()` 短暫同步 account identity monitor，並以 identity set 拒絕重複 account。這不取得 exclusive account capture lease，也不持有 OrderBook engine lock；沿用 E3B.4 已採用的 model → account identity check 順序。
- DAY 撤單可能在 cadence 下一次 `snapshotAt()` 前留下 stale sequence entry；因此本 owner 按原狀保存 map，不以當下 OrderBook active orders 過濾，也不在本 Phase 加 engine-lock 新鎖序。E3B.5 active-book owner 與本 owner 在未來 all-owner frame 再做共切面／跨 owner 驗證。
- Black Shark (`FOREIGN:1`) 與 Yongsheng (`INVESTMENT_TRUST:1`) 重用 InstitutionalTraderAI，但其 `NamedAgentRuntime`、Goal／Belief／support、mode 與 pending state 是不同 owner；不在本 Phase 捕捉。此為明確後續缺口，不宣稱具名 NPC 完整續存。

## In Scope

1. 新增 revision 1 `CareerInstitutionalCoreOwnerSnapshot`，以穩定 participant/account identity 綁定 7 個 actor slots。
2. 每個 slot 保存 type、raw cooldown、status、cadence-transfer marker 與其 `firstSeenTicks` order-sequence/tick entries。
3. 建立 trusted root → model → actor/adapter one-use permit capture；只在現有 Career lifecycle/quiescent boundary 捕捉，不執行 tick、decision、order maintenance、callback 或 RNG。
4. DTO 對 roster type/order、identity、raw values、duplicate sequence、無效 sequence/tick 與 immutable-copy 邊界做 fail-closed validation。
5. 更新本 Phase、owner inventory、gaps、E3 master 與 GDD 的實際完成／殘餘狀態。

## Out of Scope

- Black Shark、Yongsheng、Lao Wang、Kevin、RetailInvestorAI 或其他 NPC runtime/decision owners。
- `NamedAgentRuntime`、`InstitutionalRuntimeSupport`、Belief、Goal、Risk、Memory、policy mode、last-decision trace 與 diagnostics state。
- Account、RNG、OrderBook active state、OrderAgeTracker、事件／新聞與市場資料；沿用其各自 E3B owners。
- Restore、all-owner frame、Career save/load/publish、E3C、E4、public Career query、任何 UI 或 Legacy/Sandbox 行為變更。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [Career owner/mutation inventory](../architecture/career-continuation-owner-inventory.md)

沿用既有 revisioned owner-only DTO、trusted root/model capture 與 fail-closed 契約；不新增 public query、persistence contract、lock order 或 actor data owner。此 Phase 只使用既有短 account identity monitor check，不取得 account capture lease 或新增 engine lock。若 capture 必須取得新的 engine lock／exclusive account lease，或需要改變既有 actor ownership，停止並返回 Architect。

## Dependencies

- E3B.1 trusted Career identity/origin、E3B.4 37 participant/account manifest、E3B.5 active OrderBook、E3B.11 trading-day state 與 E3B.R1 actor RNG owner。
- E3A Career actor mutation admission；InstitutionalTraderAI、cadence adapter 與 named runtime state 的 E3A.10 source/mutation inventory。
- E3B shared compile recovery 1 已通過 compile、22/22 focused tests，AC9 review PASS。

## Affected Modules／Files／Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerInstitutionalCoreOwnerSnapshot.java`
- 新增 model-private / one-use capture permit
- 修改 `InstitutionalTraderAI.java` 與 `InstitutionalLegacyCadenceAdapter.java`：只增加受限 raw owner copy seam
- 修改 `StockMarketModel.java`：trusted Career fixed-roster validation 與 lifecycle-locked capture
- 修改 `GameSessionRuntime.java`：root-owned one-use capture permit route
- 新增 `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerInstitutionalCoreOwnerTest.java`
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E3 master 與 GDD 進度

## Acceptance Criteria

1. 只允許 fresh trusted Career root capture；stale generation、wrong root/model、錯誤 stamp、重用 permit、非 quiescent／close／frozen／in-doubt state 一律拒絕。
2. 固定捕捉 7 個 participant slots：participant ID `INSTITUTIONAL:FOREIGN:1..2`（role `INSTITUTIONAL_FOREIGN`）、`INSTITUTIONAL:INVESTMENT_TRUST:1..2`（role `INSTITUTIONAL_INVESTMENT_TRUST`）、`INSTITUTIONAL:DEALER:1..3`（role `INSTITUTIONAL_DEALER`）；slot order、actor class/type、account gate ownership 或帳戶 identity duplicate 任一不符即拒絕。
3. 每個 slot 精確保存 raw cooldown（不呼叫 clamp getter）、status、`careerLegacyCadenceTransferred` 與 `firstSeenTicks` map；不得補預設、推導或從其他 actor 複製。
4. Cadence map 原樣複製 source 中目前存在的 entries，包含 stale sequence；不得要求 key 此刻仍是 active OrderBook sequence，也不得因 capture 引入額外 OrderBook engine lock。null／無效 sequence（工作單序號須 >= 1）／無效 tick entry 或重複 sequence fail closed。此 owner 無法證明 source map 先前未遺失 entry；source completeness 與 active-book 跨 owner consistency 留給 all-owner frame。
5. DTO 僅含 detached scalar/value records，順序穩定且不可變；不保留 actor、adapter、account、OrderBook、Random、Goal、Belief、NamedAgentRuntime 或 support object alias。
6. Capture 僅讀取固定 roster/raw state，不推進 tick、不呼叫 cadence、source、decision、order maintenance、settlement、listener/callback 或 RNG。
7. Black Shark/Yongsheng 的 named runtime state 與其它 actor owner 明確保持 out of scope；不宣稱本 DTO 完成任何具名角色的全 continuation。
8. 不新增 restore/all-owner/persistence/public Career API；`CareerStorageCapability` 維持 `UNSUPPORTED`。
9. General、Legacy 與 Sandbox 的決策、cadence、撮合及 accessor 行為不變。
10. 本 Phase、inventory、gaps、E3 master、GDD 同步實際完成狀態；獨立 Reviewer 無未解 P0/P1。

## Test Strategy

- 新增的定向 test class 驗證 trusted root capture 的固定 7-slot identity、公開清單不可變、重複 capture 穩定、Career persistence 仍關閉，以及 unallocated sequence 0 拒絕。DTO source review 確認只複製值型欄位；測試未透過後續 source mutation 動態證明 detached。錯誤 roster／過期 permit 目前只有 source-level guard review，未做動態注入。
- 執行 `mvn -q -DskipTests compile` 及該單一 test class；不跑完整 suite、UI、long-run 或 fault-injection。
- 獨立 source review 對照 InstitutionalTraderAI/cadence map writers、root/model lock boundary、trace exclusion rationale 與 E3B.5 owner relation，AC1–AC10 無未解 P0/P1。非空／stale cadence map、負 cooldown/raw value、RNG 不變、permit replay/race、錯誤 roster 注入、Legacy/Sandbox parity、runtime restore 與 all-owner cross-validation 未動態驗證，保留為 residual。

## Expected Evidence

- 固定 7-slot roster 的 source/account manifest crosswalk；本片只檢查七個 institutional accounts gate-owned 且互異，跨所有 37 participants 的帳戶唯一性仍由 E3B.4/all-owner frame 負責。
- raw cooldown/status/cadence-map 欄位 writer、`snapshot()` 的寫入副作用與目前無 production caller 的 source scan、model lifecycle admission 路徑。
- production compile、定向 test class（2 項）、scoped whitespace/diff inspection。
- AC 對照、Reviewer 結論、dirty/untracked scope attribution 與所有 out-of-scope residual。

## Risks

- 使用 clamp cooldown getter 會改變 raw state；漏存 stale cadence sequence 會改變後續 age semantics。
- 若存在未經 model lifecycle 的 production cadence writer，capture 會產生競態；須先證明完整 writer list並在發現 bypass 時停工。
- named runtime state與base actor state分屬多 owner；本 DTO不能單獨視為可恢復的 Institutional NPC。
- cadence entries 與 OrderBook 活動單的跨 owner 一致性留給 all-owner frame/E3C，owner-only capture 不提供共切面保證。

## Rollback

只移除此 Phase 的 owner DTO、permit、raw copy seams、定向測試與進度文件；保留既有 decision、cadence、orderbook/account 行為及其他未提交變更。Career persistence 持續關閉。

## Open Questions

無待使用者決策。若 source crosswalk 發現非 lifecycle writer、capture 需要新鎖序、固定 participant mapping 有歧義，或 trace cache 會跨 tick 影響決策，停止相關實作並回 Planner/Architect。

## Implementer Boundary

只實作 InstitutionalTraderAI/core cadence owner-only copy、trusted capture route、定向測試與本 Phase 指定進度文件。不得擴及 Black Shark/Yongsheng runtime、其他 actors、all-owner frame、restore、persistence、E3C/E4 或 UI。
