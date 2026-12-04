# Phase 3B.10E3B.1：Career 穩定身份與可信起點

## 狀態

`DONE_WITH_RESIDUAL_RISK`。E3B.1 的 stable identity 與 trusted-origin boundary 已實作並完成獨立 source review，沒有未解 P0/P1/P2。未執行 compile、tests 或 build，因此編譯與動態相容仍待驗證。Career owner history 仍為 `INCOMPLETE`，正式 persistence capability 維持 `UNSUPPORTED`。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_1_CAREER_IDENTITY_ORIGIN`
- **Goal：**由 `GameSessionRuntime` 私有持有新 Career 的穩定 `CareerId`、origin owner 與 lineage coverage。只有可信 root factory 建立的場次可標示 trusted origin；這不代表 owner history 完整。

## In Scope

- 新增 `GameSessionRuntime.createCareer(long randomSeed, Clock clock)`。Factory 產生 CareerId，私有建立 Career model 與 origin owner，完成 root claim 後才回傳 runtime；claim 前不外露 model/root。
- 新增私有、一次性 origin capability，綁定 exact model、CareerId、建立 thread 與該次 root claim。進入既有 `model.withRootClaimLifecycle(...)` callback、持有 root/model lifecycle locks 後，核對並消耗 capability，再呼叫既有 root-claim 路徑。不得以 public boolean、caller callback 或一般 `CareerRootClaimPermit` 冒充可信 origin。
- 由 root 持有 CareerId 和跨 generation 共用的單調 research identity sequence；Career `PlayerResearchNotebook` 內保存不依賴 session generation 的 hypothesis stable identity（CareerId + sequence）。既有 generation-bound public ID 只當作當前操作 handle。
- 舊 Career model factory 與接收外部 model 的 runtime constructors 繼續可用，但 Career entry 均標記 `UNKNOWN/INCOMPLETE`；不得由 `timeStep == 0` 推定 trusted origin。
- 將 trusted origin 與 owner-history completeness 分開表示。E3B.1 的 history coverage 保持 `INCOMPLETE`；不因完成 root claim 或 baseline bootstrap 而升級。
- Factory 建場失敗時撤銷 capability 並清理由 factory 私有建立的 model/OrderBook；保留原始例外，cleanup failure 附為 suppressed。完成 root claim 後的失敗沿既有 retirement 與 `cleanupFailedCareerRootClaim` 清理。

## Out of Scope

- 玩家成交、公開事實、研究來源、每日摘要或其他 producer 的完整歷史 writer 與 stable producer instance keys。
- exact owner DTO、owner manifest、all-owner frame、完整 continuation、容量摘要或 full-history completeness。
- Career save/load/restore/publish、正式 repository/service、E3C durability 與 close checkpoint。
- 改動 V1/V2 wire/fingerprint、`StockMarketModel.createCareerSession(...)` public signature、`PlayerHypothesisId(generation, value)`、generation-bound public query/command contract、Legacy/Sandbox 行為。
- E4 玩法、原生 UI 與 UI acceptance。

## Architecture Decision Reference

- [ADR：Career E3B Exact Continuation Owners 與一致擷取](../architecture/adr-career-exact-continuation-e3b.md)
- [ADR：Career E3A 一致擷取邊界與嚴格儲存閘門 §Phase closure boundary](../architecture/adr-career-persistence-e3a.md#phase-closure-boundary)
- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)
- [Career E3 採納容量與歷史初值](../design/CAREER_E3_PERSISTENCE_DECISIONS_ADOPTED.md)

## Dependencies

- E1、E2 已完成。
- E3A.12 已 `DONE_WITH_RESIDUAL_RISK`；Career persistence 仍 `UNSUPPORTED`。
- E3B ADR 已採納。後續 stable producer instance key 由各 owner Phase 定義，不是 E3B.1 blocker。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：新 trusted factory、runtime-owned CareerId/origin/coverage、private one-use capability、舊 Career constructor 的 `UNKNOWN/INCOMPLETE` 分類與失敗清理。
- `StockMainAction/src/main/java/StockMainAction/application/research/PlayerResearchNotebook.java`：內部 generation-independent stable hypothesis ID allocation；原 public IDs 與 workspace DTO 不變。
- 新增 `CareerId`、`CareerResearchHypothesisId`、root-owned `CareerResearchIdentitySequence` 與 origin/coverage 狀態；不得將 mutable owner 或 NPC truth 暴露為 public query。
- **不得修改：**`StockMarketModel.java`、V1/V2 save contracts、`PlayerHypothesisId` record shape、UI。

## Acceptance Criteria

1. `createCareer(...)` 先配置不消耗 gameplay RNG 的 CareerId，私有建模並持有 origin state；model 不外露直至 root claim 成功，排程只能在 claim 後啟動。
2. Origin capability 一次性，且 exact model、CareerId、建立 thread、root claim 任一不符或重用時，在授權變更前拒絕；消耗發生於 `withRootClaimLifecycle(...)` callback 的既有 root→model lifecycle lock 範圍內。
3. 新 Career trusted-origin 狀態與 history completeness 分離；本 Phase 的 owner/history coverage 永遠是 `INCOMPLETE`，不能宣稱 full continuation eligibility。
4. 透過舊 public Career model factory 或外部 model runtime constructor 建立的 Career 標示 `UNKNOWN/INCOMPLETE`；不得用 tick、generation 或空 history 升級。
5. Notebook 內部 stable hypothesis ID 與 session generation 分離；root 共用 sequence 跨 notebook generation 單調且不重用；既有 `PlayerHypothesisId(generation, value)`、workspace view、stale-generation command 行為保持不變。
6. claim 前失敗會撤銷 capability、關閉 factory-owned model/OrderBook，保存 primary exception 並附加 cleanup exception；claim 後失敗走既有 cleanup，不 double-close、不發布半初始化 runtime。
7. Legacy、Sandbox、現有 public Career entry routes、V1/V2 wire/fingerprint、G-06/News latch 均維持既有行為。
8. Career storage capability 保持 `UNSUPPORTED`；不連接正式 repository/service，不開啟 save/load/restore/publish。

## Test Strategy 與 Expected Evidence

- 預期採用窄幅測試覆蓋新 factory、舊入口 coverage 分類、錯誤／重用 capability、stable-ID allocation、gameplay RNG 不變，以及 claim 前/後失敗 cleanup。這是 Phase 驗收建議；本次執行若未授權測試，需逐項標示未驗證，不得以 source inspection 冒稱測試通過。
- Source review 確認 model 建立至 root claim 的呼叫鏈、所有 model alias 只在 trusted factory 私有範圍、scheduler 只在 claim 後啟動。
- 確認舊 constructor signatures、`PlayerHypothesisId` record shape、generation-bound command/query 與 Career `UNSUPPORTED` gate 未變。
- 不執行 UI acceptance 或全套 Maven regression。

## Implementation Result 與 Acceptance Evidence

1. **AC1 — Source PASS。** `createCareer(...)` 在建立 model 前配置 UUID CareerId，不使用 gameplay RNG；私有 runtime root claim 成功後才回傳，scheduler 只在 claim 後啟動。
2. **AC2 — Source PASS。** 一次性 capability 綁定 model、CareerId、建立 thread、root 與 claim permit，並在 root→model lifecycle callback 內消耗。
3. **AC3 — PASS。** trusted origin 與 history coverage 分開保存；本 Phase coverage 固定為 `INCOMPLETE`。
4. **AC4 — Source PASS。** 舊 Career factory 與接收外部 model 的 public constructors 維持可用，分類為 `UNKNOWN/INCOMPLETE`，不依 tick 推定。
5. **AC5 — Source PASS。** research identity sequence 由 runtime root 跨 notebook generation 共用；既有 generation-bound public ID 與 stale-generation 路徑未改。generation rollover 的動態行為未測。
6. **AC6 — Source PASS；Reviewer 複審通過。** 首輪 review 找到 capability 建構失敗時的 P2 清理缺口；修正後把 capability 建構納入 factory 的 `try/catch/finally`，建構失敗仍關閉 factory-owned model，claim 後沿既有 cleanup，且不重複關閉。窄幅複審確認該 P2 已消除，無新 P0/P1/P2。
7. **AC7 — Source PASS，動態未驗。** 舊 constructor、`PlayerHypothesisId(generation, value)`、V1/V2 與 Legacy/Sandbox 相關 contract 未由本 Phase 改動；未執行相容性測試。
8. **AC8 — Source PASS。** 未新增 repository/service 或 save/load/restore/publish 路徑；Career storage 仍 fail closed 並為 `UNSUPPORTED`。

**驗證範圍：** source/call-chain inspection 與獨立 Reviewer 複審。依本次工作限制，未執行 compile、tests 或 build；這是殘餘風險，不代表動態驗收通過。

## Risks

- Claim 前若 model alias 逸出，會產生無法證明的歷史覆蓋空窗。
- 將 CareerId 混入 public generation-bound ID 會放寬 stale-command 防護；以 gameplay RNG 配置 ID 會改 seed 行為。
- Claim 前 cleanup 不完整可能遺留 OrderBook/thread owner；原始錯誤不可被 cleanup failure 遮蔽。
- `bootstrapOnce()` 建立 baseline stock/account/actors；這不等於其後玩家成交、研究或情報 histories 已完整，故本 Phase coverage 必須維持 `INCOMPLETE`。

## Rollback

停用新 trusted factory 與 origin capability；舊入口保持可用但標示 `UNKNOWN/INCOMPLETE`，Career storage 持續 `UNSUPPORTED`。不改 V1/V2 bytes、舊場次行為或 UI。

## Open Questions

- 無 E3B.1 阻擋項。各 producer stable instance key 由後續 owner Phase 定義；在本 Phase 不猜角色 identity 或 producer mapping。
- owner bootstrap 完整欄位清冊與 history writers 仍待後續 E3B phases；在完成前 lineage history coverage 保持 `INCOMPLETE`。

## Implementer Boundary

僅修改上述 runtime factory/identity/lifecycle、研究冊內部 identity 與新增 value types；不得擴為 producer histories、full DTO/frame、storage、restore/publish、close checkpoint、玩法或 UI。若發現要改 `StockMarketModel`、public ID shape、V1/V2 contract 或 model bootstrap behavior，停止並重開 ADR/Phase。
