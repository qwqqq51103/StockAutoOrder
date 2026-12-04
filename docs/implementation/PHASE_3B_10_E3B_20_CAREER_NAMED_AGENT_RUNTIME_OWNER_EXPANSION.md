# Phase：E3B.20 Career NamedAgentRuntime Owner Expansion

## 狀態

`DONE_WITH_RESIDUAL_RISK` — revision 2 四槽 owner 已完成 production compile、定向測試及獨立複審；無未解 P0/P1。Career persistence 維持 `UNSUPPORTED`。

## Implementation Evidence

- `mvn -q -DskipTests compile`：通過。
- `mvn -q '-Dtest=GameSessionRuntimeCareerNamedAgentRuntimeOwnerTest,StockMarketModelKevinGoalModeTest' test`：5 項通過（owner capture 2/2；Kevin mode test class 3/3，含 Career diagnostics denial 1 項）。
- Terra Max 首輪 review：提出 P2，`getKevinGoalDiagnostics()` 可在 lifecycle lock 外寫 support state；已加 Career alias rejection，並以定向測試證明在 owner read 前拒絕。Terra Max remediation re-review：PASS，P2-1 已關閉，無未解 P0/P1。工作樹無法分離本 Phase 對累積 modified/untracked 檔案的完整 diff，Reviewer 未發現具體 scope creep；此差異歸屬限制保留為非阻擋 residual。
- 動態測試涵蓋四固定 slots／participant IDs、bootstrap ContinuationState 初值、不可變清單、重複 capture、stale generation 拒絕、Career diagnostics 在讀取前拒絕與 persistence fail-closed。非空 Goal/history、permit replay/錯綁、併發、Legacy/Sandbox parity 及跨 37 account uniqueness 未動態驗證。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_20_CAREER_NAMED_AGENT_RUNTIME_OWNER_EXPANSION`
- **Goal：** 將 `CAREER_NAMED_AGENT_RUNTIME/PRIMARY` owner DTO 從 E3B.19 revision 1 升為 revision 2，以一份固定四槽快照保存 Black Shark、Yongsheng、Kevin 與老王實際 `NamedAgentRuntime.ContinuationState`。

## Architecture Decision E3B.20

- **Context／現況證據：** E3B.19 的 `CareerNamedAgentRuntimeOwnerSnapshot` revision 1 明定 Black Shark 與 Yongsheng 兩個固定槽，未接正式 persistence。Career bootstrap 已將 Kevin 綁到 retail index 3、老王綁到 index 2，兩者各自持有既有 `NamedAgentRuntime`。其同步 continuation capture 可複製版本、actor/symbol、Goal/progress/history、sequence、terminal tick、decision-cycle count 與 `goalAwarePath`。
- **決策：** 同一 owner kind/instance 升為 revision 2；固定順序為 Black Shark → `INSTITUTIONAL:FOREIGN:1`、Yongsheng → `INSTITUTIONAL:INVESTMENT_TRUST:1`、Kevin → `RETAIL_INVESTOR:4`、老王 → `RETAIL_INVESTOR:3`。舊 v1 雙槽快照不得補零、推導或冒充 v2；如遇舊快照只可標 incomplete／拒絕。
- **邊界：** 沿用 E3B immutable owner DTO、trusted root → model lifecycle/quiescent capture、一次性 permit 與既有 runtime monitor。不得新增 writer、改鎖序、取得 OrderBook/account-exclusive lock、執行決策、observer 或 RNG，也不透出 live runtime/account/wrapper alias。
- **角色／帳戶綁定：** 保留 E3B.19 對兩個 Institutional participant 的驗證；另驗證固定 15-slot retail roster、Kevin／老王的 stable actor 與既有 Trader ID、RetailInvestorAI 類別、E3B.4 account gate 身分、Lao Wang wrapper owner 對應 retail[2]，以及四個 runtime 為不同 instance。Kevin 的 owner 只可依 bootstrap 時注入之 retail[3]、private roster 與 lifecycle/source evidence 驗證；不得呼叫 Career guard 禁止的 delegate/roster getters，也不得依 display name 推測。
- **並行／owner 去重：** root/model 一次 lifecycle 靜止切面連續呼叫四個同步 runtime snapshot，之後重驗 permit 並撤銷。若存在可達的 lifecycle 外 writer，停止本 Phase。老王 Goal Aware runtime、Belief、G-06、support、mode/handoff 仍是獨立 owner；本 Phase 只保存 compatibility runtime 的真值。未來 Career composite 不得再將相同 compatibility state 保存為第二個權威 restore owner。
- **相容性／替代方案：** 無已發布 Career bytes 或 reader，故不需 storage migration；保留 E3B.19 revision 1 作為歷史 slice 記錄，現行 producer/test 明確升至 v2。另建 Kevin/老王專用 DTO 會分裂同一 owner family 並提高重複／漏組風險，因此不採用。Legacy、Sandbox、V1/V2 與禁存行為不變。
- **回退／重開條件：** 回退 v2 capture 至 v1 時，Kevin/老王 coverage 必須標缺；不得更動其 runtime 或清理其他 dirty work。發現 runtime/actor alias、lifecycle 外 writer、需新增鎖序／權威 owner、需承諾 v1→v2 restore 或正式 persistence 時，重開架構決策。

## In Scope

1. 將 `CareerNamedAgentRuntimeOwnerSnapshot` 提升至 revision 2，固定四槽、既有順序及 participant mapping。
2. 以實際 actor/runtime references 驗證四個 runtime identity 與所屬 participant；複製四個 `ContinuationState` 全欄位且保持 immutable/detached。
3. 沿用 E3B.19 root permit 與 model lifecycle capture boundary，更新定向測試與指定進度文件。

## Out of Scope

- Kevin/Lao Wang coordinator、Belief、G-06、support、mode 或 pending state；Black Shark/Yongsheng Belief、GoalShadow、GoalAware、support/mode。
- `RetailInvestorAI` 本體決策狀態及任何其他 NPC owner。
- all-owner frame、restore、save/load/publish、E3C、E4、玩家玩法流程或任何 UI。
- 將 `StateCoverage.INCOMPLETE` 改為 complete，或宣稱任一角色完整續存。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [E3B.19 owner slice](PHASE_3B_10_E3B_19_CAREER_NAMED_AGENT_RUNTIME_STATE_OWNER.md)
- 本 Phase 的 **Architecture Decision E3B.20** 是對 revisioned owner data contract 的正式決定；不重開 E3B 核心 ADR。

## Dependencies

- E3A lifecycle/mutation admission 與 trusted root/model capture boundary。
- E3B.1 trusted Career identity/origin、E3B.4 participant/account manifest、E3B.11 identity/day stamp。
- E3B.19 revision 1 owner implementation 與其 compile/test/review closeout。
- Bootstrap 固定綁定：Kevin retail index 3、老王 retail index 2、Black Shark/Yongsheng 兩個 Institutional runtime。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/CareerNamedAgentRuntimeOwnerSnapshot.java`
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerNamedAgentRuntimeOwnerTest.java`
- 本 Phase、Career owner inventory、`gaps.md`、E3 master spec 與 GDD 進度文件。
- 不修改 `NamedAgentRuntime`、既有 gameplay policy、Legacy/Sandbox runtime 行為或 persistence contract。

## Acceptance Criteria

1. **Revision／固定清冊：** revision 為 2；槽位恰為四個且順序及 participant identity 與 E3B.20 決策一致。缺漏、重複、錯序、錯綁、舊 revision 冒充 v2 均 fail closed。
2. **Trusted capture：** 只有 active trusted Career root 可 capture；stale generation、錯 model/thread/stamp、permit 重用或 revoked permit 均拒絕。
3. **Runtime 身分：** 驗證 Black Shark/Yongsheng 固定 Institutional 綁定；Kevin/Lao Wang 固定 actor ID、retail participant/account binding、wrapper/owner identity 與 exact runtime class。四個 runtime instance 必須互不相同。
4. **完整欄位：** 每槽逐欄複製來源 `ContinuationState` 的 revision、actor ID、symbol、current Goal、progress、history 順序、next sequence、last terminal tick、decision-cycle count 與 `goalAwarePath`。
5. **Detached immutable：** DTO/history 不保留 mutable aliases；不包含 runtime、coordinator、wrapper、support、account 或 model reference。
6. **靜止切面：** capture 在 root/model lifecycle lock 下重用同步 runtime snapshot；不執行 tick、policy、observer、callback、RNG 或 mutation。package-local Kevin diagnostics side-effect seam 在 Career 讀取前拒絕，Legacy/Sandbox 原行為不變。若無法證明 writer 都受 lifecycle admission 序列化，停止實作並交 Architect。
7. **Coverage 與相容性：** coverage 保持 `INCOMPLETE`；明列四名角色其餘 owners 未捕捉；不得將 LEGACY mode 的真實 runtime 值改成 DISABLED/預設值；Legacy/Sandbox gameplay 不變。
8. **禁存：** 不接 all-owner frame、restore 或 persistence；`CareerStorageCapability` 維持 `UNSUPPORTED`。
9. **文件／Review：** 本 Phase、owner inventory、gaps、E3 master 與 GDD 一致；獨立 Reviewer 無未解 P0/P1。

## Test Strategy

- 更新現有 focused JUnit class，驗證 revision 2、四個 slot/binding、欄位值、不可變清單、重複 capture、stale generation 及 persistence fail-closed；另在既有 Kevin mode test class 加一個 Career diagnostics fail-closed regression，確保 package-local side-effect accessor 在讀取 runtime 前拒絕 Career。
- 只執行 production compile 與上述兩個定向測試類；不執行完整 Maven suite、UI 或長時間模擬。錯誤 permit/replay、非空 Goal/history、runtime 競態與 Legacy/Sandbox parity 若未納入定向測試，明列為 residual，不另擴大驗證。

## Expected Evidence

- Constructor/bootstrap/participant crosswalk 與 exact runtime identity 檢查。
- 四個 runtime writers 均處於既有 lifecycle admission 的 source evidence。
- revision 2 snapshot immutability、permit binding 與 focused test 結果。
- AC 對照、production compile、獨立 Review，以及 Career persistence 仍 unsupported 的來源證據。

## Risks

- 將 GoalAware/Belief/support state 誤併入 compatibility runtime owner，或漏掉某一個實際 `NamedAgentRuntime` instance。
- participant slot 誤綁造成角色狀態在未來恢復時套到錯誤帳戶。
- 四個 synchronized snapshots 依賴 model lifecycle 序列化所有 writers；無法證明時不可 capture。
- E3B.7 untracked source baseline attribution 與其他 owner/history 缺口仍限制完整 all-owner frame。

## Rollback

回退本 Phase 新增／修改的 revision 2 roster、capture binding、定向測試與文件；恢復 E3B.19 revision 1 的兩槽 capture 並將 Kevin/老王 coverage 標為 `PENDING`。保留所有其他使用者 dirty/untracked work、現行 actor 行為及 `UNSUPPORTED` persistence latch。

## Open Questions／Stop Conditions

- 沒有待使用者決定的玩法值。
- 若證據無法確立四個 actor/runtime 在整個 Career generation 中固定，或發現 lifecycle 外 writer、第三方 runtime subclass、identity alias、必須新增鎖序／persistence migration，停止相關部分並交 Architect；不得以名稱或預設值猜測補足。

## Implementer Boundary

只升版同一 `CAREER_NAMED_AGENT_RUNTIME/PRIMARY` owner DTO 與四個固定 slots、capture/validation、focused test 和指定進度文件。不得實作任何 composite actor state、all-owner frame、restore/storage、E3C/E4 或 UI。此為 concurrent state owner；重要審查須使用獨立 Terra Max Reviewer。
