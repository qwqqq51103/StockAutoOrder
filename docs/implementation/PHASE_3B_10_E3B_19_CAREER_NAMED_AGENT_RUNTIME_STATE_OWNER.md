# Phase：E3B.19 Career NamedAgentRuntime State Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK` — 只擷取 Black Shark 與 Yongsheng 兩個 `NamedAgentRuntime.ContinuationState`；production compile 與定向測試 2/2 通過，Terra Max 獨立 source review PASS，無未解 P0/P1。不代表兩個具名角色完整續存，也不開啟 Career save/load/restore。

## Implementation Evidence

- `mvn -q -DskipTests compile`：通過。
- `mvn -q '-Dtest=GameSessionRuntimeCareerNamedAgentRuntimeOwnerTest' test`：2 項通過。
- 獨立 Reviewer：Terra Max source review PASS，AC1–AC10 通過，無未解 P0/P1；未修改檔案、未重跑驗證，採用既有 production compile 與定向測試證據。
- 動態測試涵蓋兩個固定 slot 的初始化值、不可變清單、重複 capture、stale generation 拒絕與 Career persistence fail-closed；非空 Goal/history、permit replay/錯綁、併發、Legacy/Sandbox parity 與 all-owner consistency 未動態驗證，列為 P2 residual。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_19_CAREER_NAMED_AGENT_RUNTIME_STATE_OWNER`
- **Goal：**為新 trusted Career 的 Black Shark 與 Yongsheng 建立 revision 1 immutable owner snapshot，精確保存各自既有版本化 `NamedAgentRuntime.ContinuationState`，供後續 all-owner frame 使用。

## Source Crosswalk

- 固定 actor IDs 為 `actor.black_shark_capital` 與 `actor.yongsheng_investment`；bootstrap 將前者綁到 `INSTITUTIONAL:FOREIGN:1`，後者綁到 `INSTITUTIONAL:INVESTMENT_TRUST:1`。
- `NamedAgentRuntime.captureContinuationState()` synchronized-copy 版本、actor ID、symbol、current Goal、Progress、Goal history、next sequence、last terminal tick、decision cycle count 與 `goalAwarePath`。`ContinuationState` 以 `List.copyOf` 複製 history；`AgentGoal` 是只含 immutable scalar/enum/String 的 record，`GoalProgress` 是 primitive-only record。
- Black Shark/Yongsheng wrapper、delegate runtime 與 underlying actor 於 model bootstrap 固定建立；Career tick 由 `StockMarketModel` lifecycle lock 序列化。Career public runtime getters 會拒絕 alias，因此 capture 必須只使用 model 私有 references。
- 本 DTO 只捕捉 compatibility `NamedAgentRuntime` owner。Black Shark Belief、GoalShadow、GoalAware、belief mode/support 與 Yongsheng/Institutional support、mode、pending state 是分離 owner，仍需後續切片。

## In Scope

1. 新增 revision 1 `CareerNamedAgentRuntimeOwnerSnapshot`，固定兩個 actor slots，保留 E3B.18 的 participant identity reference。
2. 每個 slot 原樣保存 `NamedAgentRuntime.ContinuationState` 全部欄位與既有版本。
3. 建立 trusted root → model lifecycle/quiescent → named runtime synchronized capture 的一次性 permit 路徑。
4. 驗證 root/model/generation/thread/day/phase/tick/epoch/symbol、actor ID、runtime identity、participant binding、slot order 及 DTO immutable boundary。
5. 更新本 Phase、owner inventory、gaps、E3 master 與 GDD 實際狀態。

## Out of Scope

- Black Shark Belief、Goal Shadow、Goal Aware、Belief mode、support 或其 pending transitions。
- Yongsheng／Institutional support、runtime mode、policy adapter 與 pending transitions。
- E3B.18 actor core/cadence、account、RNG、OrderBook、OrderAge、其他 NPC owners。
- Restore、all-owner frame、Career save/load/publish、E3C、E4、Career public query、Legacy/Sandbox 行為或任何 UI。
- 宣稱 Black Shark 或 Yongsheng 任一角色的完整續存已完成。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [Career owner/mutation inventory](../architecture/career-continuation-owner-inventory.md)
- [E3B.18 Institutional core owner](PHASE_3B_10_E3B_18_CAREER_INSTITUTIONAL_CORE_OWNER.md)

沿用已核准的 revisioned owner-only DTO 與 root/model capture boundary；不新增 lock order、public runtime alias、restore 或 persistence contract。若必須擷取 Belief/support/mode，或改變既有 owner/lock boundary，停止並交回 Architect。

## Dependencies

- E3B.1 trusted Career identity/origin、E3B.11 Career day capture stamp、E3A mutation admission。
- E3B.18 Institutional core/cadence owner，提供兩個固定 participant identity reference。
- Existing `NamedAgentRuntime.ContinuationState` revision 1、BlackSharkRuntime/YongshengRuntime bootstrap binding。

Career storage 仍為 `UNSUPPORTED`，不是本 Phase 的前置完成項，也不會由本 Phase 開啟。

## Affected Modules／Files／Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerNamedAgentRuntimeOwnerSnapshot.java`
- 修改 `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- 修改 `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
- 新增 `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerNamedAgentRuntimeOwnerTest.java`
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E3 master 與 GDD

除非 source review 發現缺少 owner copy seam，本 Phase 不修改 `NamedAgentRuntime`、`AgentGoal` 或 `GoalProgress`。

## Acceptance Criteria

1. 僅 active trusted Career root 可 capture；permit 綁 exact root/model、CareerId、generation、thread、day/phase/tick/phase epoch/symbol，錯綁、stale 或重用即拒絕。
2. 僅捕捉固定兩個 slot：`actor.black_shark_capital` → `INSTITUTIONAL:FOREIGN:1`、`actor.yongsheng_investment` → `INSTITUTIONAL:INVESTMENT_TRUST:1`。缺 runtime、actor/delegate/runtime instance 不符、錯誤 account participant binding、slot 順序錯誤或重複時 fail closed。
3. 每槽保存 `ContinuationState` 的 version、actor ID、symbol、current Goal、Progress、goal history、next sequence、last terminal tick、decision cycle count 與 `goalAwarePath`，不省略、不重算、不從另一 actor 或預設值推導。
4. `AgentGoal`、`GoalProgress` 與 history 均為 detached immutable values；DTO 不保留 runtime、wrapper、support、model、account 或 mutable collection alias，history 順序保持原值。
5. Capture 在 root/model lifecycle quiescent cut 呼叫既有 synchronized snapshot method，不推進 tick、不執行 policy、decision、support callback、restore 或 RNG。
6. 不透過 Career 對外 runtime getter；現有 Career alias denial 行為保持不變。
7. Black Shark Belief/GoalShadow/GoalAware/support/mode 與 Yongsheng/Institutional support/mode/pending state 均明確留在其他 owners；DTO coverage 明示不完整。
8. 不新增 restore、all-owner frame、save/load/publish；`CareerStorageCapability` 維持 `UNSUPPORTED`。
9. General、Legacy、Sandbox 的 runtime/query/決策行為不變。
10. Phase、owner inventory、gaps、E3 master、GDD 同步；獨立 Reviewer 無未解 P0/P1。

## Test Strategy

- 一個定向 JUnit class 驗證 trusted capture 的兩個固定 slot、bootstrap ContinuationState 所有欄位、immutable lists、重複 capture、stale generation 拒絕及 persistence latch 未解除。History/non-default goal 欄位與 permit identity 以 source crosswalk 核對，不宣稱非空 history 動態覆蓋。
- 執行 `mvn -q -DskipTests compile` 與單一定向 test class；不跑完整 suite、UI、long-run 或 fault injection。
- 非空 Goal/history order、錯誤 permit injection、非同步 writer race、Legacy/Sandbox parity、restore 及 all-owner consistency 如未由定向測試直接涵蓋，保留 residual。

## Expected Evidence

- root → model lifecycle → two fixed named runtime instance crosswalk。
- ContinuationState 欄位與 nested immutable-value source evidence；動態 history-order 測試未執行。
- production compile、單一定向 test class、scoped diff/whitespace inspection。
- AC 對照、獨立 Reviewer 結論及 dirty/untracked scope attribution。

## Risks

- 此 compatibility runtime state 不包含同名 NPC 的 Belief、Goal Shadow、Goal Aware、support 或 mode；不能當作完整角色 continuation。
- 漏存 history、Progress、next sequence 或 `goalAwarePath` 會改變後續 Goal transition/handoff。
- 若 Career bootstrap 將 wrapper 綁到其他 participant，slot 可能錯配；不得靠 display name 猜測。
- 若寫入路徑可在 model lifecycle 外執行，capture 會競態；發現 writer bypass 即停止。

## Rollback

移除本 Phase DTO、permit/capture seam、定向測試及本 Phase 進度更新；保留既有 runtime、E3B.18、其他使用者 dirty work 與 Career persistence fail-closed 行為。

## Open Questions

無待使用者決策。若 capture 發現 mutable nested alias、非 model-lifecycle writer、bootstrap slot 不固定或需要改變現有鎖序，停止並回 Planner／Architect。

## Implementer Boundary

只實作兩個 NamedAgentRuntime owner slots、trusted capture bridge、定向測試與本 Phase 指定文件。不得擴成 Black Shark/Yongsheng composite、其他 NPC、all-owner frame、restore/storage、E3C/E4 或 UI。
