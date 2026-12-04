# Phase：E3B.21 Career RetailInvestorAI Decision-Core Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK` — Architecture Decision、source crosswalk、固定 15-slot owner-only capture 與 production compile 已完成；獨立 source review 建議 `PASS_WITH_RESIDUAL`，無未解 P0/P1。未執行 focused tests、完整 Maven suite、runtime 或 UI。不得據此宣稱散戶完整續存、Career 可存檔或玩法循環已完成。

## Implementation Evidence and Review

- 新增 revision 1 `CareerRetailCoreOwnerSnapshot`，保存 15 個固定 slot 及 ADR 列出的原始 actor-owned state；map 以 defensive copy 保存所有 entry，包含 stale/null entry，不從 OrderBook 推導。
- 新增 root one-use permit、model-private per-slot child permit 與 actor copy seam；model readiness gate、精確 actor/model/book/stock/clock binding、Career account-gate membership 及 15 account identity 唯一性皆在 model lifecycle lock 下驗證。
- `mvn -q -DskipTests compile`：通過。
- 獨立 Reviewer：`PASS_WITH_RESIDUAL`，AC1–AC8 無 P0/P1 或阻擋項目；Reviewer 只檢查本 Phase 區塊。
- focused tests 未執行；runtime permit replay/concurrency、Legacy/Sandbox parity 與 capture 後 source-map mutation 未驗。model-level `RetailStrategyConfig` 仍須由後續 owner capture 或明確 versioning 保存；累積 dirty/untracked workspace 也限制完整 Phase diff attribution。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_21_CAREER_RETAIL_DECISION_CORE_OWNER`
- **Goal：** 在 trusted Career 的既有 root→model 靜止切面，精確複製 15 位 `RetailInvestorAI` 的決策核心狀態，供後續 all-owner continuation 組裝使用。

## In Scope

1. 新增 `CAREER_RETAIL_CORE/PRIMARY` revision 1 immutable snapshot，固定保存 `RETAIL_INVESTOR:1..15` slots 及 participant/account identity。
2. 保存 ADR 指定的原始決策、風控、交易追蹤、委託管理、策略輸入與 cooldown cache state；exact copy，不 clamp、正規化、推導、過濾 stale map entries 或再次消耗 RNG。
3. 使用新 trusted Career 專屬 root permit 與 model-private per-slot child permit，於 model lifecycle lock 下完成 roster/identity/account gate 驗證及 detached copy。
4. 更新 Career continuation owner inventory、architecture gaps、E3 master progress 與本 Phase 狀態。

## Out of Scope

- Account/ledger、OrderBook、交易歷史、RNG、OrderAgeTracker、G-06、NamedAgentRuntime、Belief/Memory、`RegimeAwareBotStrategy`／`BotStrategyContinuationState`。
- Career player `PersonalAI` 及其繼承自 `RetailInvestorAI` 的 base state；玩家不是 15-slot retail actor。
- NPC 其他 owner、all-owner frame、restore、save/load/publish、E3C、E4、Career public query、任何 UI。
- 修改 RetailInvestorAI writer、決策順序、策略參數或 Legacy/Sandbox 行為。

## Architecture Decision Reference

- [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)
- [E0 Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [E3B.20 NamedAgentRuntime owner](PHASE_3B_10_E3B_20_CAREER_NAMED_AGENT_RUNTIME_OWNER_EXPANSION.md)
- [E3B.21 Retail core owner ADR](../architecture/adr-career-retail-core-owner-e3b21.md)

## Dependencies

- E3A trusted Career lifecycle/mutation admission 與 root/model capture boundary。
- E3B.4 固定 participant/account gate、E3B.13 actor OrderAge owner、E3B.R1 69-stream RNG owner、E3B.18 institutional roster、E3B.20 named runtime owner。
- `StockMarketModel.initializeRetailInvestors()` 建立的固定 15 actor roster 與 existing Career logical clock。

## Affected Modules／Files／Contracts

- `model/CareerRetailCoreOwnerSnapshot.java`：新版本化 immutable DTO、15-slot manifest、raw actor state、immutable `botOrderTicks` copy。
- `model/RetailInvestorAI.java`：新增 package-private one-use-permit guarded detached state-copy seam；不改 writer。
- `model/StockMarketModel.java`：新 model-private per-slot permit、trusted roster validation、model-lock capture seam。
- `persistence/session/GameSessionRuntime.java`：新 root-owned capture API、root permit issuance/revocation。
- E3B.21 ADR/Phase、owner inventory、gaps、GDD master progress。

## Exact State Contract

每個固定槽需保存：`careerProfileRandomTransferred`；`buyThreshold`／`sellThreshold`／`ignoreThreshold`；profile stable name；`riskFactor`／`marketOrderBias`／`fokBias`；stop/take prices nullable raw values；average cost、realized PnL、loss count、last trade step、cooldown 與 peak；`orderCancelCounter`；完整 raw `botOrderTicks`；`riskPerTrade`；`retailCfgCache` presence 及其 `lossCooldownPerLoss`、`minTradeWaitTicks` 原值；`smaWeight`、`rsiWeight`、`volatilityWeight`、`maxOffsetRatio`。

`initialCash` 目前唯讀且只供展示，`botExecutionStatus` 為診斷狀態；兩者不進 decision-core DTO。帳戶/RNG/OrderAge/paired bot/named Goal state 不重複保存。若新增欄位或 writer 未列入清冊，先停止並更新 ADR/Phase。

## Acceptance Criteria

- **AC1 — Manifest：**snapshot metadata 明確標記 owner kind、instance、revision、capability、continuity 與 incomplete coverage；actor slots 固定為 15 個，順序與 `RetailInvestor1..15`、`RETAIL_INVESTOR:1..15`、`ACCOUNT:RETAIL_INVESTOR:1..15` 一致。
- **AC2 — Binding：**僅 trusted NEW_CAREER、active、bootstrapped、非 detached/closing/closed session 可 capture；每個 actor exact class/model/orderBook/stock binding 正確；15 accounts 都屬於 Career gate 且以 identity 唯一。
- **AC3 — Raw state：**所有 ADR 列出的 mutable 與 constructor decision inputs 原樣複製，nullable stop/take 與 cache presence 明確保留；不經過舊 snapshot getter、不 clamp、不正規化時間、不重算 profile/RNG。
- **AC4 — Map detachment：**`botOrderTicks` 含完整 entry set 與 stale entries，快照不可透過 map/actor alias 修改；capture 不從 OrderBook active orders 推導或修復。
- **AC5 — Permit/cut：**root permit 綁定 root/model/thread/CareerId/generation/day/phase/phaseEpoch/trading tick/model tick/symbol，單次消耗並於 finally revoke；每個 actor 使用精確綁定 slot 的 one-use child permit，capture 後重新驗證 root permit。
- **AC6 — No side effects：**capture 不執行決策、RNG draw、callback、observer、I/O、OrderBook/account mutation 或新鎖序；不擴大舊 owner permit 權限。
- **AC7 — Ownership separation：**不納入 E3B.4 account、E3B.13 order age、E3B.R1 RNG、E3B.20 named Goal、G-06、paired BotStrategy 或玩家 PersonalAI；Career save/load/restore/publish 仍拒絕且 storage 為 `UNSUPPORTED`。
- **AC8 — Compatibility：**Legacy、Sandbox、舊 Career entry path、V1/V2、撮合與 actor writers 均未改變。
- **AC9 — Documentation/review：PASS_WITH_RESIDUAL。**Phase、ADR、owner inventory、gaps、E3 master progress 已同步；獨立 Reviewer 無未解 P0/P1。未執行的 focused tests、模型層 `RetailStrategyConfig` owner 缺口及 Phase diff 歸屬限制均已記錄。

## Test Strategy／Expected Evidence

- 依專案 owner phase 的比例，預期使用 focused capture 測試涵蓋 15-slot identity、raw copy/immutability、stale map preservation、permit replay/stale binding、no side effects，並執行 production compile；不跑完整 Maven suite 或 UI。
- 本次不執行 Maven tests；compile 與 source review 用於此 owner-only capture slice。未動態涵蓋項目保留為 residual，不能宣稱 runtime/fault/concurrency proof。
- 獨立 Reviewer 檢查 AC、權限/鎖序、字段清冊、diff scope、Legacy/Sandbox compatibility 與 failure paths。

## Risks

- 遺漏一個 field writer/reader 會讓未來 owner frame 不是 exact continuation；所有未登錄 writer 都是停止條件。
- 舊 accessor 會正規化 cooldown、last tick、order counter、peak 或 filter map，不得被誤用。
- Retail config cache 是決策後 callback 的跨 tick input；只捕捉模型當前 config 或保留 object alias 都會失真。
- 此 DTO 仍不保存 paired adaptive bot、account、RNG、order age 或 player base state，無法單獨恢復 Career。
- `StockMarketModel.RetailStrategyConfig` 是 actor decision inputs 的另一個 model owner；其完整 config/current revision 不在本 actor owner 中，後續 all-owner continuation 必須另行保存或明確 versioning。

## Rollback

移除本 Phase 的 snapshot、permit/capture seam 與其文件更新；不回退其他 dirty/untracked work，也不改現有 actor writers/行為。若未來 frame 依賴 revision 1，回退後 coverage 必須標 incomplete 並拒絕 capture。

## Open Questions／Stop Conditions

- 無待使用者決定的數值或產品問題。
- 若發現 Career writer 不受 model lifecycle lock 序列化、actor/account alias、15-slot manifest 變更、必須新增鎖序或狀態 owner 與其他 DTO 重複，停止並重開 Architect decision。

## Implementer Boundary

只新增此 owner revision 1 DTO/capture seam/per-slot permits，及列出的進度文件；不得更改 actor 決策/writer、其他 owner、all-owner frame、restore/persistence、E3C/E4 或 UI。保留所有既有使用者修改。
