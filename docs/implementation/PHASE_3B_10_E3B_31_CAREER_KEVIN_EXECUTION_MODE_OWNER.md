# Phase 3B.10 E3B.31：Career Kevin execution-mode owner

## 狀態

`DONE_WITH_RESIDUAL_RISK`。新增 revision-1 immutable owner snapshot 與 trusted Career capture 路徑；production compile 通過，獨立 source review `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2/P3。其後 E3B.36L-R 授權將此 owner 接入 detached AFTER_MARKET candidate restore；該 restore 不改變本 Phase 的 capture-only 完成判定，也不啟用 save/load 或 publish。Career storage 仍為 `UNSUPPORTED`。

## Phase ID

`PHASE_3B_10_E3B_31_CAREER_KEVIN_EXECUTION_MODE_OWNER`

## Goal

為 trusted Career 的 Kevin 保存既有策略執行模式 owner 原值，供後續 continuation 工作使用；不改變任何交易或策略行為，也不宣稱 Kevin 或 Career continuation 完整。

## In Scope

- 固定 `CAREER_KEVIN_STRATEGY_MODE/PRIMARY`，綁定 `actor.kevin`／`RETAIL_INVESTOR:4`，revision 1；metadata 為 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。
- 同一 capture cut 保存 `StockMarketModel.kevinGoalStrategyMode`、`kevinGoalStrategyMigrationEnabled` 與 `KevinGoalCoordinator.strategyMode` 三個原值。
- 同切面核對 E3B.20 已保存的 `NamedAgentRuntime.goalAwarePath`；不一致時拒絕，不呼叫 setter 修正。
- 使用 trusted root → model lifecycle → Kevin coordinator/runtime monitor 順序、owner-specific 一次性 root permit、stamp 確認及 revoke。
- 更新 owner inventory、`gaps.md`、E1–E4 parent spec 與本 Phase。

## Out of Scope

Restore、公開 mutator／actor alias、策略行為或預設值調整、all-owner frame、E3C persistence、E4 integration、UI、其他 Kevin owners。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`：既有 E3B owner-only capture 與 fail-closed 邊界；Architect 確認本切片沿用決策，不需重開 ADR。
- `PHASE_3B_10_E3B_27_CAREER_KEVIN_CADENCE_SUPPORT_OWNER.md`：Career Kevin trusted root/model/coordinator capture stamp 與鎖序先例。
- E3B.20 已保存 `NamedAgentRuntime.goalAwarePath`；本 Phase 只作同切面一致性檢查。

## Dependencies

E3A trusted Career root/capture boundary、`GameSessionRuntime.createCareer()`、Kevin named-agent binding、E3B.20 named runtime owner，以及 E3B.27 root capture permit。**不依賴 E3C.2。**

## Source Gates

以下 gate 已由本次 source crosswalk 關閉：

1. **Bootstrap 與 identity：PASS。**`GameSessionRuntime.createCareer()` 在回傳 root 前建立完成 `StockMarketModel`；model 的 `initializeImportantActors()` 呼叫 `initializeKevinGoalCoordinator()`，後者以 `actor.kevin` adapter 綁定固定第 4 位 `RetailInvestorAI` 與同槽策略，並建立 private coordinator。capture 再核對 resolver、runtime、participant type/id 與 paired strategy identity。
2. **Career alias：PASS。**coordinator 欄位為 private；`getKevinGoalCoordinator()` 先執行 Career owner alias 拒絕。capture 不新增任何 public raw getter 或 actor alias。
3. **Writer／lock boundary：PASS for the original capture-only scope; subsequent E0-8 writer crosswalk recorded in E3C.9.**新 Career root 對外後，`setKevinGoalStrategyMode()` 經 `withCareerActorConfigurationAdmission()` 因 `sessionRootOwned` 拒絕直接變更。其 detached/setup 路徑以 `simulationLifecycleLock` 序列化。E0-8 後續在 admitted tick 內暫時呼叫 coordinator `setStrategyMode()`；成功時於 root tick `finally` 還原。若 setter 例外造成 partial mutation，缺少預期 OrderBook query consumers 會使 root pass 失敗並停止 scheduler。coordinator setter 依序持 coordinator monitor、更新 `NamedAgentRuntime.goalAwarePath`；capture 使用相同 root→model→coordinator→runtime 鎖序。

Source locators：`GameSessionRuntime.java` `createCareer()`／Kevin capture permit issuance；`StockMarketModel.java` 欄位、constructor sandbox-only initialization、`initializeImportantActors()`、`initializeKevinGoalCoordinator()`、configuration admission 與 setter；`KevinGoalCoordinator.java` `setStrategyMode()`／`strategyMode()`；`NamedAgentRuntime.java` `setGoalAwarePath()`／`isGoalAwarePath()`。若後續 writer 或 alias 改變，須先重新盤點此 gate。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/CareerKevinStrategyModeOwnerSnapshot.java`（新增 detached DTO）
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`（同 cut 驗證與 capture）
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`（受限 root capture route）
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`
- 本 Phase 文件

## Acceptance Criteria

1. 只允許 trusted root、`NEW_CAREER`、固定 Kevin identity 和 exact private coordinator 綁定；錯誤或 stale root permit fail closed。
2. detached immutable snapshot 分別保留上述三個原始值，revision 1 固定為 `CAREER_KEVIN_STRATEGY_MODE/PRIMARY`、`actor.kevin`／`RETAIL_INVESTOR:4`；不互相推導或正規化。
3. model mode、migration flag、coordinator mode 與 `goalAwarePath` 不一致時拒絕 capture，不呼叫 setter、不改變玩法狀態。
4. capture 在 root→model lifecycle→coordinator→runtime 同一切面執行；一次性 authority 於 `finally` revoke；不觸發 callback、RNG、I/O 或 gameplay mutation。
5. 不新增 public mutator、raw alias、restore、all-owner frame、Career persistence 或 UI；Career storage 維持 `UNSUPPORTED`。
6. production compile 通過；獨立 reviewer 確認本 Phase 範圍、alias、writer、lock order 與 fail-closed 行為，無未解 P0/P1。

## Test Strategy／Expected Evidence

依使用者要求避免過度驗證：不新增或執行測試，只執行 `mvn -q -DskipTests compile` 與窄幅獨立 source review。結果：production compile `PASS`；獨立 reviewer `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2/P3。review 確認 trusted root/stamp、固定 Kevin 綁定、Career alias、owner 一致性、鎖序、immutable snapshot 及未觸發玩法行為。

## Residual Risk

Permit replay／錯執行緒、動態鎖交錯、非預設 mode／刻意不一致值、Legacy/Sandbox parity 與完整 dirty-tree attribution 未動態驗證；本 owner DTO 仍未加入 all-owner frame。

## Risks／Rollback

主要風險為未盤點的模式 writer 或 coordinator identity 漂移；capture 對 identity、stamp 與四值一致性 fail closed。Rollback 為移除新增 DTO、capture route 與本 Phase 文件登錄；不影響既有策略行為。

## Open Questions

無待決產品規則。後續若新增 Career mode writer 或可達 coordinator alias，先重開 source gate。

## Implementer Boundary

只允許新增此 revision-1 owner-only snapshot/capture 與對應進度文件。不得接入 all-owner frame、restore/persistence 或玩法循環。實作由 Main Agent 執行；完成後交獨立 Reviewer，未解 P0/P1 不得標記 Done。
