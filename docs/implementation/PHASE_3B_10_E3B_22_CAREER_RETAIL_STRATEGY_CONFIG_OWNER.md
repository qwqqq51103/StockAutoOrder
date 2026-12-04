# Phase：E3B.22 Career Retail Strategy Config Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK` — E3B.22 owner-only config snapshot 已接線；production compile 通過，獨立 Reviewer `PASS_WITH_RESIDUAL`，無未解 P0/P1。Focused tests、runtime permit replay/lock 行為與 Legacy/Sandbox parity 未執行；Career persistence 仍為 `UNSUPPORTED`。

## Implementation Evidence and Review

- 實作 `CAREER_RETAIL_CONFIG/PRIMARY` revision 1 detached DTO，保存穩定 enum name、所有 config scalar（包括 `randomTradeProb` 原值）及 `RetailActivityConfig` 七欄。
- `GameSessionRuntime` 透過 trusted root one-use permit 授權；`StockMarketModel` 在 lifecycle lock 下單次讀取 volatile config reference、拒絕 null state、複製 scalar，並於完成後重驗 capture stamp；root `finally` revoke。
- `mvn -q -DskipTests compile`：通過。
- 獨立 Reviewer：實作複審 `PASS_WITH_RESIDUAL`；AC1–AC6 通過，沒有 P0/P1。首次 AC7 文件複審發現的 P2 已修正；E3 master progress、Phase evidence、ADR、owner inventory 與 gaps 的 AC7 文件複審通過，無未解 P0–P2。
- 未執行 focused tests、runtime permit replay/lock、dynamic fault injection 或 Legacy/Sandbox parity；workspace 累積 dirty/untracked files，完整 per-Phase Git diff attribution 仍有限。paired bot config、actor cache、all-owner atomicity、restore/persistence 均不在本 Phase 範圍。

## Phase ID 與 Goal

- **Phase ID：**E3B.22。
- **Goal：**以內部、不可變、revisioned owner snapshot 保存 trusted Career 中散戶共用的 `StockMarketModel.RetailStrategyConfig` 現值，供後續 exact continuation 使用。

## In Scope

- 新增 `CAREER_RETAIL_CONFIG/PRIMARY` revision 1 DTO 與 root-authorized model capture route。
- 保存 `RetailStrategyConfig` 全部 scalar 決策輸入與巢狀 `RetailActivityConfig` 七欄原值。
- 沿用 E3B root → model lifecycle/quiescent capture boundary；保存捕捉身份 stamp，使用 root 私有建構、one-use permit。
- 更新 E3B ADR addendum、owner inventory、gaps、E3 master progress 與本 Phase evidence。

## Out of Scope

- E3B.21 的 15 個 NPC 個別狀態、NPC `retailCfgCache`、paired `RetailBotConfig`、玩家 `PersonalAI` base state。
- all-owner frame、restore、Career save/load/publish、durable checkpoint、E3C、E4、一般 Career query 與 UI。
- 改變 `RetailStrategyConfig` 欄位、正規化、writer、決策行為、RNG、帳務或 OrderBook。

## Architecture Decision Reference

- [Career E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)；本 Phase 採其 owner manifest、immutable DTO 與 trusted root → model quiescent capture contract。
- Architect source review 判定此為既有 model-owned config 的續存 owner，不改 runtime ownership／鎖序；以本 ADR 的 E3B.22 addendum 記錄新增 owner contract，不重開整體架構。

## Dependencies

- E1/E2/E3A Career lifecycle admission 與 capture boundary。
- E3B exact-continuation owner contract。
- E3B.21 已建立的 trusted Career model readiness 與 root capture seam；本 Phase 使用獨立 permit，不擴大 E3B.21 權限。

## Affected Modules／Files／Contracts

- 新增 `model/CareerRetailStrategyConfigOwnerSnapshot.java`。
- `model/StockMarketModel.java`：model-private `volatile retailStrategyConfig` 單次讀取與 lifecycle-locked capture。
- `persistence/session/GameSessionRuntime.java`：Career-only root method、私有建構 one-use permit、finally revoke。
- 更新 E3B ADR、Career continuation owner inventory、`gaps.md`、E3 master progress 與本 Phase。

## Exact Field Contract

保存捕捉時當前生效的 raw value，不呼叫會再次正規化的 constructor、不重算衍生值、不保存 live config reference：

- `model`：enum `name()` 穩定名稱，不用 ordinal。
- `riskPerTrade`、`opportunityEventsPerMinute`、`randomTradeProb`、`spreadLimitRatio`、`rsiBuy`、`rsiSell`、`trendEntry`、`macdHistEntry`、`minTradeWaitTicks`、`lossCooldownPerLoss`。
- `activity` 七欄：`signalScale`、`maxCooldownTicks`、`recoveryTicks`、`orderLifetimeTicks`、`largeOrderProbability`、`largeBuyMin`、`largeBuyMax`。
- `randomTradeProb` 雖在建構時由事件頻率計算，`RetailInvestorAI` 會直接讀取；須保存實際欄位值，不能假設公式永遠不變。

## Acceptance Criteria

1. DTO metadata 明確標示 `CAREER_RETAIL_CONFIG/PRIMARY`、revision 1、`PRESENT`、`UNKNOWN_UNPROVEN`、`INCOMPLETE` 及 Career capture identity；所有欄位皆為 detached scalar/value state。
2. 只有 active trusted Career 可由 root → model capture；root permit 綁定 root/model/thread/CareerId/generation/day/phase/phase epoch/logical tick/symbol，單次消耗並於 `finally` revoke。
3. model lifecycle lock 下先驗證 permit/stamp，volatile config reference 只讀一次至 local；捕捉完成後再次驗證 permit/stamp。
4. null config、null model enum 或 null activity fail closed；不補預設值、不用 config constructor 重建、不重新計算 `randomTradeProb`。
5. capture 不持有 live config/reference，不執行 actor、RNG、callback、I/O、帳務／委託操作或新增鎖序。
6. 不修改 Legacy/Sandbox、V1/V2、Career actor writer、Career persistence capability 或一般 Career query；`CareerStorageCapability` 仍 `UNSUPPORTED`。
7. ADR、Phase、owner inventory、gaps 與 E3 master progress 對應此 Phase，獨立 Reviewer 無未解 P0/P1；未執行項目逐項列為 residual。

## Test Strategy／Expected Evidence

- 風險相稱的 production compile。
- Phase 原定 focused capture 測試項目為欄位值、enum name、null fail-closed、immutable/detached DTO；本次不新增或執行測試，未驗項目留 residual。
- source evidence 核對 setter、config readers、activity record、root permit 與 lifecycle lock；獨立 Reviewer 核對 AC、資料分界、鎖序與 diff scope。

## Risks

- 漏掉 `randomTradeProb` 或 activity 欄位會造成恢復後散戶節奏不同。
- E3B.21 actor `retailCfgCache` 與 adaptive bot 的 `RetailBotConfig` 是獨立 owner，不能以此模型現值覆蓋。
- 個別 owner 分開擷取，即使 stamp 相同也不代表已形成 atomic all-owner frame；all-owner barrier 尚待後續 Phase。
- 累積 dirty/untracked workspace 限制完整 per-Phase Git diff attribution。

## Rollback

移除此 DTO、root permit/capture seam 與 E3B.22 文件補充；不回退其他 dirty/untracked 工作或 gameplay。未來完整 frame 缺少此 owner 時必須拒絕 capture，不得補目前 defaults。

## Open Questions／Stop Conditions

- 無待使用者決定的產品數值。
- 若發現新 config writer、root claim 後仍可改設定、reader 依賴未列欄位、需要新增鎖序，或 restore 必須改變 `randomTradeProb` 語義，停止並更新 ADR/Phase。

## Implementer Boundary

只新增此 config owner revision 1 DTO、root permit/capture seam 與列出的文件；不得納入 actor/NPC cache、paired bot、玩家 base state、all-owner frame、restore/persistence、E3C/E4 或 UI。
