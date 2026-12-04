# Phase：E3B.23 Career Paired Retail BotStrategy Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Owner-only capture 已接線，`mvn -q -DskipTests compile` 通過；獨立 Reviewer `PASS_WITH_RESIDUAL`，無未解 P0/P1。此 Phase 不整合 all-owner frame 或啟用 Career 存檔。

## Implementation Evidence

- `AdaptiveBotStrategy.captureOwnerState()` 在既有 strategy monitor 下複製 raw immutable value state；Career DTO 不使用可能正規化欄位的 `BotStrategyContinuationState`。
- `StockMarketModel` 驗證固定 15 個 wrapper/delegate、personality、learning flag、Kevin／Lao Wang 共用槽、空 Career elite roster 及逐槽 none event effect，再由 root permit capture detached state。
- Root permit 綁定 trusted Career identity/stamp，model capture 前後驗證並於 root `finally` revoke。
- `mvn -q -DskipTests compile` 通過。獨立 Reviewer：`PASS_WITH_RESIDUAL`，無未解 P0–P3。
- 未新增或執行測試；permit replay、動態併發、detached mutation、Legacy/Sandbox parity 及 RNG object-to-stream 動態綁定未驗證，保留為 residual。
- 累積 dirty/untracked workspace 限制完整 Phase-only Git diff attribution；Career storage `UNSUPPORTED`，owner 尚未接 all-owner frame。

## Phase ID 與 Goal

- **Phase ID：**E3B.23。
- **Goal：**為 trusted Career 固定 15 個散戶策略槽建立 revisioned、detached 的 paired `BotStrategy` owner snapshot，保存跨 tick exact continuation 所需原值。

## In Scope

- 固定有序的 15 個 `RegimeAwareBotStrategy` slots，逐槽綁定 retail actor identity。
- 驗證 exact wrapper/delegate type、策略與 actor slot 唯一性、personality 與 `learningEnabled == false`。
- Kevin coordinator 共用第 4 槽、Lao Wang runtime 共用第 3 槽；從策略 roster 各捕捉一次，不重複加入 actor composite。
- 保存 `RetailBotConfig`、signal memory、完整 regime/arm bandit 與 AdaptiveBotStrategy prior/cooldown state。
- 沿用 trusted root → model lifecycle → strategy monitor capture；新增 root one-use permit。
- 更新 E3B ADR、owner inventory、gaps、E3 master progress、本 Phase evidence。

## Out of Scope

- RNG（由 E3B.R1 管理）、帳戶、OrderBook、NPC Goal／Belief／G-06、策略決策／交易行為修改。
- restore、all-owner frame、Career save/load/publish、E3C、E4、多日玩法循環與 UI。
- Legacy／Sandbox／V1／V2 行為變更。

## Architecture Decision Reference

- 沿用 [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md) 與 E3B.21 Retail core owner 邊界；paired strategy 是獨立 state owner。
- Architect source review 確認 active root-owned `NEW_CAREER` 的策略 writer 都受 model lifecycle/TICK 或 restore guard 限制，Career getter 不暴露 mutable strategy/runtime alias；不新增鎖序。RNG object-to-stream 的完整跨 owner 驗證留待 all-owner frame。

## Dependencies

- E1/E2/E3A trusted Career root/model lifecycle admission。
- E3B.R1 RNG owner、E3B.20 named runtime、E3B.21 RetailInvestorAI core owner、E3B.22 model RetailStrategyConfig owner。

## Affected Modules／Files／Contracts

- 新增 `model/CareerRetailBotStrategyOwnerSnapshot.java` 與 `model/bot/AdaptiveBotStrategyOwnerState.java`。
- `AdaptiveBotStrategy.java`、`RegimeAwareBotStrategy.java`：在既有策略 monitor 內複製 raw state，不提供 delegate/RNG alias。
- `StockMarketModel.java`：驗證固定 roster、paired Kevin／Lao Wang 引用、Career event none 與 lifecycle capture。
- `GameSessionRuntime.java`：root-only owner capture、私有建構 one-use permit、finally revoke。
- 更新 E3B ADR、owner inventory、`gaps.md`、E3 master progress 與本 Phase。

## Exact Field Contract

- Slot identity：15 個固定順序槽位，participant ID 綁 `RETAIL_INVESTOR:1..15`，strategy ID 綁 `RETAIL_BOT_STRATEGY:1..15`。
- Identity/config：`BotPersonality.name()`、`learningEnabled`（Career 必須為 `false`）、完整 `RetailBotConfig` 及巢狀 `RetailActivityConfig` 七欄原值；不重建設定物件。
- Signal：價格 deque 順序、previous imbalance/close、fast/slow EMA、average true range。
- Bandit：每個 `MarketRegime × StrategyArm` 的 value/count，固定 enum 順序且不得缺項。
- Cross-tick state：previous arm/regime/action、previous equity/stocks、peak equity、cooldown deadline/mode、last suggested cooldown、risk-pause tick、inventory-change tick/flag、reference price。
- Career `eventEffect` 每槽必須完整等於 `Effect.none()`；不保存 status、restore guard 或 Adaptive RNG。
- 既有 `BotStrategyContinuationState` 可能正規化 previous action 或容許缺項，不作為本 Phase raw capture source。

## Acceptance Criteria

1. 恰有 15 個固定有序、互不重複的 exact `RegimeAwareBotStrategy` slots 與 exact `AdaptiveBotStrategy` delegates，personality 對應 roster，learning 關閉。
2. Kevin／Lao Wang wrapper 確認共用第 4／3 槽，不造成重複捕捉；Career elite-bot roster 為空。
3. 只有 active trusted root-owned `NEW_CAREER` 可啟動 capture；依 root lock → model lifecycle lock → strategy monitor 執行。
4. root permit 綁定 root/model/thread/CareerId/generation/day/phase/phase epoch/logical tick/symbol，僅消耗一次，捕捉前後驗證 stamp，並在 `finally` revoke。
5. DTO 只保存 detached value state；不執行決策、RNG、I/O、callback、交易或 mutable alias。
6. 缺槽、重複槽、錯誤類型、錯誤 personality、learning 開啟、event 非 none、非空 elite roster、null/不完整 state 或 permit/stamp 失效時 fail closed。
7. Legacy／Sandbox／V1／V2 與 `CareerStorageCapability.UNSUPPORTED` 保持原狀；不接 all-owner frame/save/load/restore。
8. Production compile 通過；Phase/ADR/owner inventory/gaps/E3 master progress 狀態一致；獨立 Reviewer 無未解 P0/P1。

## Test Strategy／Expected Evidence

- 依使用者要求不新增或執行測試；以 bounded writer/alias source crosswalk、production compile、文件對照與獨立 Review 驗收。
- Permit replay、動態併發、detached mutation、RNG object-to-stream dynamic binding 及 Legacy/Sandbox parity 未驗證者列為 residual。

## Risks

- 本 owner 與 E3B.1–E3B.22 分開 capture，不構成 atomic all-owner frame。
- RNG state 由 E3B.R1 獨立保存；此 owner-only slice 不宣稱策略 delegate 與 RNG stream 已做跨 owner dynamic binding proof。
- 未執行 runtime permit／併發驗證，source-level lock path 不等於動態證明。
- 累積 dirty/untracked workspace 限制完整 per-Phase Git diff attribution。

## Rollback

移除此 Phase 新增 raw-state DTO、Career owner snapshot、capture seam、root permit 與文件補充；不回退其他 dirty/untracked 工作或既有 gameplay。後續完整 frame 缺少此 owner 時必須拒絕 capture，不得補 defaults 或用其他 owner state 代替。

## Open Questions／Stop Conditions

- 無待使用者決定的玩法數值。
- 若實作發現 writer crosswalk 不成立、Roster/delegate/event state 不符、需要新增鎖序或須修改 runtime decision 語義，停止並退回 Architect／Planner。

## Implementer Boundary

只實作 paired Retail `BotStrategy` owner-only snapshot 與列出的文件；不得修改 AI／交易行為、RNG、restore、persistence、all-owner frame 或 UI。
