# Phase 3B.10 E3A.10：Career NPC owner／mutation 對帳

## Phase ID 與狀態

`PHASE_3B_10_E3A_10_CAREER_NPC_OWNER_RECONCILIATION` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

對照 Career 目前會啟用的 NPC owner source slices，列明 authoritative mutable state、決策與成交寫入、設定入口、外部 alias、Career admission 及 detached restore authority，收斂 E3A AC5 中 NPC actor 子項。此 Phase 不增加玩法或修改 runtime。

## In Scope

- Main Force、MarketBehavior、NoiseTraderAI、RetailInvestorAI／BotStrategy、InstitutionalTraderAI、Black Shark／Yongsheng、Kevin／Lao Wang。
- 各 owner 的 TICK 決策、OrderBook 成交 callback、設定／mode mutation、actor identity/context binding、snapshot/continuation 與 detached restore 路徑。
- 模型、roster、named actor、runtime、account、strategy、RNG、OrderBook 等 alias 的 Career 可達性；區分 owner 本身無 local guard 與實際可由 Career 呼叫路徑取得。
- 把 exact Career DTO／revision 缺口留在 E3B inventory。

## Out of Scope

- Java runtime 修改、新 gameplay 行為、新 Career NPC 即時設定命令。
- E3B envelope／exact DTO／history、E3C persistence、Career startup、E4、News／event 啟用與 UI。
- 反射、任意同 JVM 程式碼或工作樹外 caller 的安全保證。

## Architecture Decision Reference

- [Career persistence E3A ADR](../architecture/adr-career-persistence-e3a.md)
- [Career information boundary E3A.7 ADR](../architecture/adr-career-information-boundary-e3a7.md)
- [Career root-owned NPC configuration ADR](../architecture/adr-career-root-owned-npc-configuration.md)

本 Phase 只盤點既有邊界，不重開上述決策。

## Dependencies

- E3A.1–E3A.9 既有 mutation admission、capture probe、committed-trade source admission、market-intelligence/activity owner inventory。
- `career-continuation-owner-inventory.md` 中既有 Main Force、MarketBehavior、Noise、Retail、Institutional、Black Shark／Yongsheng、Kevin／Lao Wang source slices。

## Affected Modules／Files／Contracts

- 文件：本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、`docs/implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md`。
- 唯讀程式檢視：`StockMarketModel`、NPC／runtime／strategy owners、`GameSessionRuntime` 及其 production callsites。
- Career capture/save/load/restore/publish 持續 fail closed；V1/V2 snapshot 不視為 Career continuation DTO。

## Acceptance Criteria

1. 所有目前列入 Career roster 的 NPC owner 與其 model-owned runtime／strategy state 都出現在對帳表，並把各自 production mutator 對應到 admitted TICK（含成功 `processOrders()` 後的 tick-level settlement callback）、逐筆 committed-fill、該 setter 實際使用的 Career configuration/decision admission 或 detached RESTORING admission。
2. 每個 raw alias 均記錄其 Career 可達性與 guard 所在處。若 owner 方法本身沒有 Career guard，但 model/runtime 不會對外提供 owner，明確記為 alias-hardening residual，不誤報為目前可達 bypass。
3. Retail／BotStrategy 及角色 runtime 的 async callbacks 已以 source scan 分類；Career 禁止的 Elite async provider 不列為 active Career decision owner。
4. 所有 snapshot／restore entrypoint 均標明一般 Career capture/query 拒絕點或 detached `RESTORING` authority；不得把 Legacy/V1/V2 assembler、test snapshot 或 validation-only seam 當成 Career persistence DTO。
5. 沒有發現可由目前 Career model/runtime production 路徑抵達、且未受 admission 保護的 NPC mutator/callback。若後續找到，維持 E3A AC5 Pending 並另立 code Phase。
6. Exact owner DTO／revision 缺口、Institutional profile API 的 `PENDING_ACCEPTANCE` 狀態，以及外部／反射／runtime 未驗證邊界均如實保留；本 Phase 不宣告 E3A AC5 全項或 E3B 可開始。

## Test Strategy

Source-only reconciliation；不改 runtime、不跑測試或建置。以 production source、caller 與既有 child Phase evidence 核對每個 owner。獨立 Reviewer 檢查表格與程式入口一致性。

## Expected Evidence

- 更新後的 owner inventory crosswalk：state、mutator/caller、Career admission、alias 可達性、restore authority、DTO 狀態。
- 本 Phase 記錄的 bounded async/callback source scan 與 explicit residuals。
- Gap 與 E3A parent Phase 對此 NPC 子項及整體未完成 gates 的一致狀態。

## Risks

- bounded repository scan 不涵蓋工作樹外 caller、反射或所有 runtime interleaving。
- 把 local guard 缺失誤當成可達漏洞，或只看 model getter 而漏掉其他 root callback，會導致錯誤的 Gate 狀態。
- exact Career DTO 與 actor continuation revision 仍未完成，不能用本 inventory 開啟 persistence。

## Rollback

僅文件變更；回退本 Phase 的 reconciliation 記錄後，恢復 NPC owner row 為 `PENDING`。Career `CareerStorageCapability` 仍保持 `UNSUPPORTED`，不觸及 runtime 行為。

## Open Questions

- Institutional profile API child 仍為 `PENDING_ACCEPTANCE`；本 Phase 保留此 evidence gap，不推定動態相容性。
- NPC continuation DTO／revision 與 Kevin cadence/runtime support exact state 由 E3B 定義。

## Implementer Boundary

只更新 NPC owner reconciliation evidence 與其 cross-reference。不得修改 Java source、加入產品決策、改變任何角色或 Legacy/Sandbox 行為、啟用 persistence、E4 或 UI。

## Source Reconciliation Results

- **Main Force：**model-owned decisions 使用 admitted TICK；成交更新走 committed fill publication；`setReplaceIntervalTicks`、`setManualPhase` 與 `MainForceLimitConfig.applyTo()` 使用 `assertCareerDecisionMutationAdmitted()`，需要當前 TICK／`PROCESS_ORDERS` admission，並非 root-owned configuration command。Career model getter 拒絕 `getMainForce()`；restore 使用 detached model restore guard。`getLimitConfig()` 回傳 copy，不是 actor alias。
- **MarketBehavior：**`marketFluctuation()` 與 offset setters 使用 Career order/TICK admission；成交 hook 由 validated OrderBook fill path 呼叫；model 拒絕 Career market-maker roster。`getAccount()`／`captureSnapshotState()` 本身沒有 local Career guard，但目前 model 不提供此 actor 的 Career alias。
- **NoiseTraderAI：**決策與設定 mutation 使用已列 admission；model 拒絕 Career noise roster。`getCooldownTicksForSnapshot()` 是 raw actor getter，但 Career capture 在 Legacy assembler 前拒絕，且目前無 production Career actor alias。
- **RetailInvestorAI／BotStrategy：**Retail decision/order-management 路徑由 admitted model TICK 進入；fill/PnL callbacks 由 validated committed-fill 路徑進入；settings 由 root-owned configuration admission 管理；restore 使用 detached restore guard。Retail account/performance/status/snapshot getters 未全部在 actor 本身加 Career guard，但 model roster、raw strategy/runtime routes 拒絕 Career。`RetailInvestorAI`／`BotStrategy` 本身沒有 Executor、Thread、Timer 或 future callback owner；repository 中的 `AiDecisionProvider`／`EliteBotCoordinator` async request 屬 Elite path，Career positive Elite activation 在 topology 變更前拒絕。`BotStrategy.bindRestoreMutationGuard(Runnable)` 是 restore authority binding，不是 async gameplay callback。完整 actor/strategy exact state 留 E3B。
- **InstitutionalTraderAI：**decisions、assessment、cadence/outcome mutation 使用 `PROCESS_ORDERS` admission；mode/config 使用 root-owned admission；Career roster/runtime aliases 被 model guard 拒絕；restore 使用 detached model guard。Actor `getAccount()`／status／profile 類 getter沒有 local Career guard，但目前無 model production route 暴露 actor。No-session canonical strategy profile boundary 的 child Phase 仍為 `PENDING_ACCEPTANCE`，不在此文件宣告 runtime acceptance。
- **Black Shark／Yongsheng：**model 私有 runtime 與 actor；Career runtime verification/roster getters 拒絕；tick decision、mode/config 與 detached restore 使用既有模型 admission。成功的 `OrderBook.processOrders()` 返回後，model 在同一 admitted TICK 以 `settlementCommitted` 觸發 `onAfterSettlement`／Belief observation；這是 tick-level settlement callback，不是逐筆 committed-fill publisher。Public runtime adapter methods未提供一條由 Career model/root 可達的 owner alias。
- **Kevin／Lao Wang：**Career runtime/roster getters 拒絕；root claim 後 direct mode/config setters拒絕一般呼叫；decisions於 admitted model TICK；每次成功 `processOrders()` 後的 open-order/progress 與 Belief callbacks 由同一 TICK 觸發，和逐筆 committed-fill publication 分開；restore受 detached guard。Kevin cadence policy／runtime support 缺完整 exact continuation capture，屬 E3B DTO 缺口。
- **Cross-cut root routes：**Career `GameSessionRuntime.currentModel()` 與 `withCurrentSession(Function)` callback routes 在交付 live model 前拒絕；root-owned callbacks 為 private，Career root permit 私有建構。其他 model-owned mode/config setters 依各自既有 shared/root-owned actor configuration admission；不將 Main Force 的 TICK-gated setters 歸為 root commands。沒有從這些入口發現新的 NPC mutable alias 或未 admission 的寫入路徑。

**Settlement callback source anchor：**`StockMarketModel.runSimulationTickWithLifecycle()` 先持有本 tick 的 lifecycle/admission，於 `OrderBook.processOrders()` 成功後設定 `settlementCommitted`，再於 `StockMarketModel.java:3924–3995` 呼叫上述 named runtime 結算回呼；該段不是 `OrderBook.recordTransactionActive()` 的逐筆 fill publication 路徑。逐筆 Black Shark/Kevin/Lao Wang committed-fill publication 另見 `StockMarketModel.java:5480–5492`。

### Result and Residuals

Acceptance Criteria 1–5：source evidence **PASS**。AC6 與本 Phase boundary 保留以下事項：Institutional profile API 動態 acceptance、actor/strategy exact DTO revisions、外部 caller／reflection 與 runtime/concurrency parity 未證明。此 Phase 只收斂 NPC source inventory；E3A AC5 全 owner reconciliation、E3A.7 Gate A/B、Career persistence、E3B/E3C、E4 與完整可玩 loop 仍未完成。

## Independent Review

- 初審發現兩項 P2：Main Force config admission 誤寫為 root-owned，以及漏列 `processOrders()` 後的 per-tick settlement callbacks。已更正文案並把逐筆 committed-fill 與 tick-level after-settlement callback 分開。
- 獨立 re-review 對修正段落與 AC1 判定 PASS，無未解 P0/P1/P2/P3。Review 為 source/document review；未跑測試或建置。
