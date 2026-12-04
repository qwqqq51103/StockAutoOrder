# Phase 3B.10 E3B.36L-R.SEAL-DIAGNOSTIC — 私人診斷封存

## Status

`DONE_WITH_RESIDUAL_RISK`. 私有 detached Career 候選的診斷封存 gate 已要求固定 29-slot owner readback evidence、完整 shared-cut gate 與 root scope closure；任何缺漏仍丟棄 candidate。本 Phase 不代表正式存檔、發布、執行或可遊玩續接。

## Goal

在完整 restore owner manifest、target owner readback 與必要 same-cut links 通過後，關閉所有 restore authority，並在候選仍未逸出的狀態下記錄不可逆的私人診斷封存。

## In Scope

- 封存前要求既有 root owner aggregate 完整、全部 root restore scopes 已簽發並消耗，且 `journalSharedCutGatePassed()` 為 true。
- 以現有固定 36K snapshot manifest、one-use restore scopes、owner-specific target readback 與 shared-cut reconciliation 作為固定 owner／AC 對照；在 `CareerRestoreTarget` 維護固定 enum/EnumSet readback evidence，不把 consume permit 本身當成 readback。
- 在 owning module 的既有 restore lock 內逐欄比對實際 target；只有 readback 正常返回且對應 root scope 已 consume 後，root wrapper 才記錄 owner evidence。
- 已補 readback：RNG、IdentityDay、Stock quote、Market analytics、37 participant account ledgers、Main Force、固定五個 Market Maker actor、固定八個 NoiseTrader actor與 model config、七個 Institutional actor 與 cadence state、四個 NamedAgentRuntime continuation state、Black Shark Belief runtime、Lao Wang Belief runtime、Lao Wang support continuation、兩個 named Institutional tactical adapter caches、Kevin strategy mode、misread accumulator/runtime、cadence/support/tactical caches、RiskRecovery、retail strategy config、PersonalAI、15-slot retail core、15-slot retail bot strategy、17-slot actor order-age maps、玩家具名角色推論 accumulator、完整 Career daily close summary、OrderBook active queues/indexes/allocator、PlayerResearch notebook/identity sequence、完整 public-intelligence journal 與 subowners，以及 committed-player-trade history。Order-age restore 只有在來源時間可無損轉回同一 timestamp 時才繼續，否則拒絕 candidate。各 owner 都在既有 restore 方法內比對實際 target，不增加 public readback API；玩家推論只允許 generation N→N+1，其餘欄位逐一相等。每組證據只在該組狀態精確讀回後登記；後續 Lao Wang Belief restore也會先核對 compatibility goal-aware handoff與 NamedAgent `goalAwarePath`一致，不一致便拒絕 candidate，避免 readback過期。IdentityDay另把 source `running`／`resumeAfterCareerPause`保留為 generation-bound detached pacing intent，不啟動 scheduler。
- 先撤銷 root restore permit 與 bootstrap origin，再標記 diagnostic sealed。
- 保持 detached aggregate 私有；sealed target 僅能關閉與釋放。
- 失敗沿用 factory catch/close 路徑丟棄整個 candidate。

## Out of Scope

Career filesystem/repository/slot、E3C durability、storage、load publication、解除 36J/G-06 quarantine、scheduler、tick、order、transaction、callback、外部 query、精確下一步等價、可遊玩續接、UI、測試。

## Architecture Decision Reference

- [E3B exact-continuation ADR — E3B.36L-R diagnostic seal addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-private-diagnostic-seal).
- [E3B.36L-R base Phase](PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md).
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md).

## Dependencies

- Parent E3B.36L-R fixed source manifest and detached restore owner sequence.
- E3B.36L-R AC6 cross-owner child gates, including 36I projection, 36J activity/depth links, Kevin/Retail delivery links, PlayerResearch OrderEvidence/TradeEvidence, and terminal L1 cache readback.
- `CareerDetachedSessionOwnerAggregate.isComplete()` and root permit `allRestoreScopesConsumed()`.
- Existing `CareerRestoreTarget` remains same-thread private and target remains `RESTORING`/quarantined.

## Fixed Owner / AC Closure Matrix

| Parent AC | 固定證據與檢查 | 封存要求 |
|---|---|---|
| AC1 | 既有 36K fixed owner keys/revisions/stamps、unique snapshot extraction、same Career/source cut 與 target N+1 binding | 保留正式 typed persistence manifest 尚未完成；診斷封存不宣稱 AC1 完成 |
| AC4 | 來源固定 owners 對應 root/owner one-use scopes；各 restore bridge 的 target readback；`allRestoreScopesConsumed()` 加固定 29-slot readback evidence set | 缺 owner、未 consume、stamp/roster/readback 不合即拒絕 |
| AC6 | 36I source/projection；36J.1/36J.2 target readback；Kevin/Retail、PlayerResearch Order/Trade、交易與 L1 terminal cache 的既有 shared-cut checks | `journalSharedCutGatePassed()` 必須為 true；必要 link UNKNOWN 或矛盾時拒絕，非必要 UNKNOWN/INCOMPLETE 保持原分類 |
| AC8 | 私有 factory 的 catch/finally 與 `CareerRestoreTarget.close()` | 任一 restore/reconcile/seal 失敗即丟棄整個 target，不改 active root |
| AC9 | target 仍是 private restore candidate，mutable 36J/G-06 owners 維持 restore-only quarantine | 封存後不得新增 I/O、publication、scheduler、tick、transaction、callback 或 external query 路徑 |
| AC11 | target-generation Kevin frame、source watermark/pass 與 36I history 的既有 shared-cut reconciliation | 只接受同一 source cut 的既有核對；不以執行 tick 推論 |

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`: private target lifecycle gate、fixed readback evidence set、shared-cut gate、root scope closure。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`, `model/agent/BlackSharkBeliefRuntime.java`, `model/user/UserAccount.java`, `model/MainForceStrategyWithOrderBook.java`: target owner readbacks under existing owning-module lock/permit boundaries.
- `StockMainAction/src/main/java/StockMainAction/model/agent/LaoWangRuntime.java`, `agent/CareerKevinNamedActorMisreadRuntime.java`, `agent/KevinGoalCoordinator.java`, `agent/KevinRuntimeSupport.java`, `agent/policy/KevinTacticalPolicyAdapter.java`, `model/intelligence/CareerNamedActorInferenceAccumulator.java`: owner-local target readbacks inside their existing restore methods.
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java`, `model/PersonalAI.java`, `model/bot/RegimeAwareBotStrategy.java`: retail actor, player PersonalAI, and bot-strategy target readbacks inside existing restore methods.
- 本 Phase、E3B exact-continuation ADR、E1–E4 index、`gaps.md`、Career owner inventory。
- 不改 public API、snapshot revision、writer、storage schema、一般 Career runtime 或 UI。

## Acceptance Criteria

1. Candidate 僅能在 issuing thread、Career `AFTER_MARKET` source generation N、target generation N+1、active-root lifecycle lock 已釋放時封存。
2. 固定 root owner aggregate 完整、每個 root restore scope 已 issue/consume，且現有 owner-specific restore 已完成其 target readback。
3. `journalSharedCutGatePassed()` 為 true；缺失、UNKNOWN 或不一致的必要 cross-owner link 會拒絕封存。
4. 成功順序為：驗證全部 gate → 撤銷 root restore permit → 撤銷 bootstrap origin → 設定 `SEALED_DIAGNOSTIC`。sealed 狀態不得再取得 restore permit 或呼叫 restore bridge。
5. Fixed owner readback evidence set covers every required owner and is bound to the same target, source cut, generation and issuing thread; later restore mutations cannot invalidate evidence. Root pacing `running`/resume values are retained as a detached future-publish intent, never applied to a scheduler in this Phase.
6. sealed target 仍私有、未發布、未執行且保留 restore-only quarantine；只可由既有 close/discard 路徑釋放。
7. 任一失敗都沿用 all-or-discard，active source root 不受候選 restore 影響。
8. 一次 production compile 與獨立窄幅 source review；不新增或執行測試。

## Test Strategy / Residual Risk

依使用者要求未新增或執行測試。固定 29-slot evidence ledger 已全數接上 target readback；`mvn -q -DskipTests compile` 通過，獨立 Terra Max 複審 `PASS_WITH_RESIDUAL`，無未解 P0–P3。複審修正了 restore origin/roster validator 邊界、PlayerResearch 深層 readback、order-age 不可逆轉換與 public-intelligence transition list 比較。前次記錄的速度 residual 已由 [E3B.36L-R.SPEED-1](PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md#e3b36l-rspeed-1--detached-career-scheduler-period-restoration) 關閉：未暫停速度依既有 enum 還原精確週期，PAUSED 無可推進的 tick，下一次選定速度會在排程前重設週期。[診斷入口 Phase](PHASE_3B_10_E3B_36L_R_AC4_AC6_DIAGNOSTIC_ROUNDTRIP.md) 已提供明確工程入口，但未動態呼叫；非空 candidate 封存、故障注入、foreign-thread/permit misuse、鎖交錯與多代續接仍未驗證，且不提供 Career 存讀或可玩續接。

## Rollback

移除 diagnostic-seal 狀態與呼叫 gate；保留 active root、來源 snapshots、既有 owner restore seam 與 quarantine。丟棄任何未發布 detached candidate，不回復或清理其他工作樹修改。

## Open Questions

- formal Career persistence、E3C strict durability、restore publication 及 exact-next-step 可玩續接仍須另行完成。
- 若要擴大 sealed target 權限、解除 quarantine 或增加第二個 caller，必須重開 Architecture Decision；目前唯一工程入口已由 [診斷入口 ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36l-r-in-process-detached-continuation-diagnostic-entry) 授權，且尚未動態呼叫。

## Implementer Boundary

只修改 private `CareerRestoreTarget` / `CareerDetachedRestorePermit` 的 seal precondition、所列 owner restore seams 的 typed target readback，以及本 Phase 文件和列明的進度文件。不得開啟任何 storage、publish、scheduler、tick、交易、callback、query、UI 或測試路徑。
