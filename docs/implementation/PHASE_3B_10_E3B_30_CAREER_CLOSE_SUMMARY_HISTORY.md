# PHASE_3B_10_E3B_30_CAREER_CLOSE_SUMMARY_HISTORY

## 狀態

`DONE_WITH_RESIDUAL_RISK`。E0、E3A 與 E3B ADR 已採納本階段的資料及 close 契約；G3 bounded lock/authority source gate 與 runtime post-implementation review 均為獨立 Reviewer `PASS_WITH_RESIDUAL`，無未解 P0/P1。指定兩個測試類別 19/19 通過。動態鎖交錯與 latch 對其他 read-only root routes 的影響列為 residual。

## Goal

在可信 `GameSessionRuntime.createCareer()` 安裝 root-owned、記憶體內的全 Career 日結摘要 owner。每個完成日以既有 `CareerCloseSummary(day, referencePrice, hadTrade)` 記錄一筆，並由 E3B.30A typed close、order/account reconciliation 及精確 before/after source stamp 共同證明。結果不明時 sticky fail closed，不補漏、不回滾已確認前綴、不走 history-blind close。

此 owner 不提供完整盤後回顧、durable continuation、Career save/load、E4 研究交易循環或 UI。

## In Scope

- 可信 root bootstrap 與 owner：`CAREER_DAILY_CLOSE_SUMMARY/PRIMARY` revision 1、capability `PRESENT`；producer `DAILY_CLOSE_SUMMARY/PRIMARY`。
- Origin coverage-start stamp：`(CareerId, generation, day=1, phase=PRE_MARKET, tradingTicksCompleted=0, phaseEpoch, simulationTick)`，必須在可信 root/model claim cut 實際讀取；不得只憑 `simulationTick == 0` 推導可信來源。
- Owner-local coverage 僅 `COMPLETE`／`INCOMPLETE`。可信 owner 在對外暴露前安裝才可為 `COMPLETE`；不確定發布、來源不一致或未知來源 sticky 降為 `INCOMPLETE`，不能升回。此 owner 不升格全域 `CareerLineage.historyCoverage`；raw `createCareerSession()` 不裝 owner、不回補歷史。
- Header 保存 owner/producer identity、CareerId、coverage-start stamp、owner coverage、`lastAssignedSequence`、`confirmedHighWater`、不可變 entries。初值皆為 0；reservation 使用 `Math.incrementExact(lastAssignedSequence)`，安全釋放不回用序號。Entries 的 producer sequence 嚴格遞增，交易日從 Day 1 連續且恰好一筆；安全 retry 可有 sequence gap。空歷史 high-water 為 0，否則是最後已確認 entry 的序號，可小於 last-assigned。
- 第 1,200 個 logical tick 保持現行自動進入 `CLOSE_PENDING`，tick 不 reserve、不 append。root 驗證本次 close command 的 generation/day/phase/sticky failure 後，在同一 root→model lifecycle cut 取得綁定 root permit／expected day 的 read-only preflight。只接受 `CLOSE_PENDING` 且 `tradingTicksCompleted == 1,200`，然後在 model close admission/sweep 與第一筆撤單前 reserve slot 和 sequence。
- Before/after stamp 同為 `(CareerId, generation, day, phase, tradingTicksCompleted, phaseEpoch, simulationTick)`。成功時要求身分、交易日、tick count 與 simulation tick 不變，phase 為 `CLOSE_PENDING → AFTER_MARKET`、after epoch 等於 `Math.incrementExact(before.phaseEpoch)`，model 原始 summary day 等於 expected day；E3B.30A 為 `COMPLETED` 且 order/account/reservation reconciliation 通過後才 append 並更新 high-water。
- Reservation/preflight 失敗只有在本次 model close/sweep、book/account/activity mutation 及 finalization 均未開始，且 reservation 已證明不存在或已安全釋放，才可由綁定同一 preflight/day/epoch/authority 的 model-only seam 記 `RETRY_REQUIRED`。先前安全 retry 留下的已確認撤單前綴保留；新的 reservation 取新序號。無法證明 reservation cleanup 或資產狀態時轉 `IN_DOUBT`。root 不自行建立另一份 close result。
- `AFTER_MARKET` 先檢查 sticky latch，再核對既有 model close result 與唯一 owner entry；一致時直接回既有結果，不 reserve/append。缺摘要、stamp mismatch、append 未知或 model 已完成但 entry 未確認時 sticky `IN_DOUBT`，不補錄、不 rollback、不 retry、不 advance。
- 獨立 close-finalization authority/latch 綁定 root、model、CareerId、generation、day、attempt、thread；不重用 `CareerHistoryFailureCell`，不 drain unrelated account aliases。Root/model 以固定內部狀態設 sticky latch；root 鎖內只 logical stop/detach exact scheduler handles，close stack/account lease/root/model locks 釋放後 best-effort cancel/shutdown、不等待。依 E3A addendum 只保留既有固定 close authority re-entry；兩處持鎖 Career failure diagnostics 改用固定文案，不呼叫 `Throwable.getMessage()`。保留原始 `Error` identity。
- close 與 next-day advance 在任何相關欄位發布前 checked 計算 next phase epoch/day 並準備 candidate values，避免 overflow 留下部分狀態。
- 新 owner snapshot 與 `CareerIdentityDayOwnerSnapshot` 在同一 root→model cut 雙向對帳 summary、day continuity 與 high-water。`PREPARED`／`IN_DOUBT` 不可 capture；單次 capture 失敗但 confirmed prefix 未變，不單獨污染 owner coverage。既有 DTO 不擴充成它實際未保存的歷史，分離 DTO 也不代表 all-owner frame。

## Out of Scope

E3C persistence/schema/strict durability/save/load/restore/publish；E4 研究與交易循環；Career 玩家查詢；原生 UI；raw Career 回補；Legacy/Sandbox/manual/cancel-all/public boolean cancellation 行為；改寫 E3B.30A 四態或宣稱解決其既有 P2 residual。

## Architecture Decision References

- [E0 Career day lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)，E3B.30 addendum。
- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)，E3B.30 addendum。
- E0-6 已採納全生涯每日摘要保留，不引入新的截斷值。
- E3B.30A baseline：[typed close cancellation proof](PHASE_3B_10_E3B_30A_CAREER_CLOSE_TYPED_CANCELLATION_PROOF.md)。基線為 `PASS_WITH_RESIDUAL`；所有既有 P2 保持原狀。

## Dependencies

- E3B.30A typed close result、四種狀態與 per-scope commit evidence。
- Trusted Career root/model、generation、model close result 與 root-owned scheduler lifecycle。
- E0-6 已採納的 full-career daily-summary retention。
- G2、G3 source gate 關閉及 Architecture Decision 更新。

## Affected Modules / Contracts

- `GameSessionRuntime.java`：trusted owner install、origin stamp、root close orchestration、reservation/append/reconcile、root latch、scheduler gate/detach、owner snapshot。
- `StockMarketModel.java`：model-only preflight/close result seam、model latch、close/advance overflow-safe publication、identity/day snapshot cross-check、固定 Career close failure reason。
- `OrderBook.java`：Career observer-dispatch failure 固定警告；一般 callback、Legacy/Sandbox 文案維持原樣。
- 新增 root-owned immutable daily-summary owner/snapshot type。
- 最小 focused tests：trusted install/sequence、close retry and append、latch/capture boundary。

## Current Source Gates

| Gate | 狀態 | 證據／未完成事項 |
|---|---|---|
| G1 trusted writer/origin crosswalk | **PASS** | Architect 核對 `GameSessionRuntime.java` trusted factory/claim/close/advance，及 `StockMarketModel.java` tick/close/advance/transaction writers；實際 owner install 順序仍是 AC。 |
| G2 mutation/config/capture/scheduler entrypoints | **PASS — source crosswalk** | Architect 已盤點 tick、orders/cancel、day/research/speed, owner capture、root scheduler 與原本拒絕 Career 的 configuration routes。新 sticky latch 各 route 的 fail-closed 接線仍是 AC，且 direct `UserAccount` aliases 未被此 latch 排空或宣稱已封鎖。 |
| G3 lock/authority/callback/cleanup | **PASS_WITH_RESIDUAL** | 獨立 Reviewer 依 current source、E3A/E0 ADR 與 Phase crosswalk 簽核，無未解 P0/P1。Architect 採納僅限既有 E3B.30A exact `CAREER_CLOSE_CANCEL`、same-thread、root/model 已持有的固定 authority re-entry；適用 root-owned `NEW_CAREER`（含 raw/UNKNOWN），不升格 lineage。Capture 仍為 engine→account exclusive。動態 interleavings 未驗證，留 residual；兩處固定 Career failure diagnostics 列 AC8 runtime 實作。 |
| G4 E3B.30A typed baseline | **PASS_WITH_RESIDUAL** | production compile、`StockMarketModelCareerCloseTest` 16/16、獨立 review 無未解 P0/P1。原 authority matrix、owner-present publication、compatibility 與極端 OOME 等 P2 residual 不在本 Phase 假設已解。 |
| G5 identity/day capture source crosswalk | **PASS** | 現有 identity/day snapshot 僅表示當前/前一日單筆 result；capture phases 與 DTO 欄位已核對。新 owner 同 cut reconciliation 是本 Phase AC。 |

**Phase gate：**G3 Architecture Decision 與 bounded lock/authority source crosswalk 已獨立簽核 (`PASS_WITH_RESIDUAL`)；post-implementation review 也已簽核 `PASS_WITH_RESIDUAL`。Runtime 實作、focused regression 與 required review 已完成，無未解 P0/P1。G1/G2/G4/G5 不代替新 owner 的 implementation evidence。

## Acceptance Criteria

1. Trusted owner 僅在 `createCareer()` claim cut 內、root 對外可用與 scheduler startup 前安裝；origin stamp 實際讀取且逐欄符合 Day 1 / PRE_MARKET / 0 ticks。Raw Career 不安裝、不回補、不升格 lineage。
2. Owner/producer identity、revision、capability、coverage、sequence 與 header 符合 ADR；entries immutable，producer sequence 遞增、交易日連續；安全 released reservation 不回用 sequence。
3. 最後 tick 的 `CLOSE_PENDING` transition 不變；有效 close command 先作 exact preflight，再 reserve，兩者均早於 model sweep/第一筆撤單。Tick 本身不 reserve/append。
4. Safe `RETRY_REQUIRED` 僅能在本次 close 尚未開始 mutation 且 reservation absent/released 已證明時由 model seam 記錄；保留先前 confirmed cancellation prefix 與 sequence gaps。狀態不明即 `IN_DOUBT`。
5. 只有 typed close `COMPLETED`、資產/委託/予約 reconciliation 與 exact before/after stamp 全通過，才 append 恰好一筆原始 model summary並推進 confirmed high-water。
6. Completed model close 無 owner entry、append unknown、stamp mismatch 或歷史缺漏時 sticky `INCOMPLETE/IN_DOUBT`；不可補錄、rollback、retry 或 advance。
7. Duplicate `AFTER_MARKET` close 先檢查 latch；model result、stamp、entry 一致時回原結果，不新增 reservation/entry。任何 mismatch fail closed。
8. Close-finalization latch 覆蓋 G2 所列 mutation/capture/close/advance/scheduler routes；scheduler 在鎖內僅 logical stop/detach，在鎖外 cleanup，不等待、不 drain account aliases。`StockMarketModel.recordCareerCloseFailure()` 與 `OrderBook` Career observer-dispatch failure 不呼叫 `Throwable.getMessage()`，改用固定內部文案；原 Throwable reference、primary/suppressed 與 `Error` identity 保留。
9. Close/advance 的 checked epoch/day 與 candidate values 在 state publication 前完成；overflow 不留下部分 phase/day/result/reset。
10. Owner snapshot 與 identity/day snapshot 同 cut 對帳 origin、coverage、entries、high-water 與 day/phase close summary；active PREPARED/IN_DOUBT 拒絕 capture，單次 capture failure 不污染原 confirmed prefix。
11. 全 Career 摘要保留；raw/Legacy/Sandbox/manual/cancel-all/public boolean dispatch 不變；E3B.30A 的既有 P2 residual 明確保留，Career storage 為 `UNSUPPORTED`。

## Acceptance Results

| AC | 結果 | Evidence / residual |
|---|---|---|
| 1 | **PASS_WITH_RESIDUAL** | Trusted Career owner 安裝與初始 sequence/header 由 root snapshot 測試；factory claim cut 與 origin stamp 依 source 核對。未另建 raw-Career parity test。 |
| 2 | **PASS_WITH_RESIDUAL** | Immutable snapshot、sequence 增長及安全 retry 不回收 sequence 有 focused owner test；完整 header 欄位錯配矩陣未跑。 |
| 3 | **PASS_WITH_RESIDUAL** | Root close 成功測試驗證 `CLOSE_PENDING` preflight→close→append 順序；使用受控 phase fixture，未跑完整 1,200 tick 日程。 |
| 4 | **PASS_WITH_RESIDUAL** | Owner safe-retry/sequence-gap focused test 通過；root close `RETRY_REQUIRED` 全組合未另跑。 |
| 5 | **PASS** | Trusted close 產生且只保留一筆摘要，summary/high-water 經 owner snapshot 對帳；close 後 advance 成功。 |
| 6 | **PASS_WITH_RESIDUAL** | IN_DOUBT latch 阻擋 owner capture；既有 close regression 驗證原始 Error 與重複 close 狀態。各 mutation alias 未逐條動態測試。 |
| 7 | **PASS** | AFTER_MARKET duplicate 回傳既有結果且 entry 數維持 1；trusted owner mismatch 會 latch IN_DOUBT，重呼回傳同一 model result，公開 activity frame 不變。 |
| 8 | **PASS_WITH_RESIDUAL** | 固定 Career close/observer 診斷已接線；一般 cleanup failure 附加至原始 close failure，fatal cleanup Error 保持可見並將 close failure 附為 suppressed。Career trading-day status 仍可讀；其他 read-only root routes 與 scheduler/alias lock interleavings 未逐一驗證。 |
| 9 | **PASS_WITH_RESIDUAL** | Close/advance 使用 checked candidate values 後才發布；未注入 epoch/day overflow。 |
| 10 | **PASS_WITH_RESIDUAL** | Root owner snapshot 及 close 後 identity/day 對帳於同一 capture route 通過；錯配矩陣未跑。 |
| 11 | **PASS_WITH_RESIDUAL** | 變更維持於 trusted Career close 路由，E3B.30A 16/16 與 owner 2/2 通過；Legacy/Sandbox 完整 parity 未跑。 |

## Test Strategy / Expected Evidence

通過 G3 signoff 後執行 production/test compile 與 focused tests：`mvn -q '-Dtest=GameSessionRuntimeCareerDailyCloseSummaryHistoryTest,StockMarketModelCareerCloseTest' test`，19/19 通過。post-implementation Reviewer `PASS_WITH_RESIDUAL`，無未解 P0/P1。未跑 full Maven、UI、storage durability 或 unrelated stress suites；動態 lock interleaving 與上述未單獨注入的矩陣保留為 residual，不以靜態 PASS 代替。

## Risks

- 在最後 tick 前 reserve 會改變已採納時序；只准於 `CLOSE_PENDING` 後的有效 root close command reserve。
- 安全 retry 會保留 cancellation prefix 並消耗新 producer sequence；不可混淆 sequence gap 與交易日 gap。
- `AFTER_MARKET` 若 latch-first/reconcile 順序錯誤，會掩蓋缺漏；禁止事後補錄。
- lock exception、外部 callback 或 scheduler cleanup 若擴大，可能死鎖或吞掉 `Error`；遵守 G3 ADR。
- 這是記憶體內 summary owner，不證明 durable continuation、all-owner frame 或 E4 playable loop。

## Rollback

依 ADR 停用新 owner/finalization route。已完成 close 但摘要未確認、source/sequence 不明或 history 缺漏的場次保持 frozen/incomplete 或退役，不降回 history-blind close；已確認的 order/account/activity/summary prefix 不回滾、不補錄。Raw/Legacy/Sandbox 原路由保留，不涉及 schema migration。

## Open Questions

- G3 source gate 與 runtime post-implementation review：均由獨立 Reviewer `PASS_WITH_RESIDUAL` 簽核，無未解 P0/P1。動態鎖交錯與其他 read-only root routes 受 latch 影響列 P2 residual。
- E3B.30A P2 residual 仍按其 Phase 文件記錄；若新實作觸及其未驗證區，先回報影響，不將其算作已解。

## Implementer Boundary

Main Agent 依已簽核 G3 source gate，只實作 root owner、preflight/reservation/append/reconcile、close-only latch、overflow-safe state publication、兩處固定 failure diagnostics、snapshot cross-check 及 focused tests/docs。不得重寫 E3B.30A、開啟 E3C/E4/UI，或擴張至已採納 ADR 以外的交易／account contract。
