# Phase：E3B.25B-A Career Public-Intelligence History Architecture Reopen

## 狀態

`DONE_WITH_RESIDUAL_RISK`。獨立 Reviewer `PASS_WITH_RESIDUAL`；AC1–AC9 通過，無未解 P0–P3。本 Phase 僅完成架構／文件契約，不新增 runtime owner、authority、latch 或 producer wiring。E3B.25B owner Phase 維持 `PENDING_CHILD_PHASES`。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B-A
- **Goal：**重開 E3B.25A 的後續接線決策，為 Career root public-intelligence transition history 定義分階段 owner、confirmed-prefix、容量／序號、failure authority、sticky freeze、mutation admission 與 scheduler 邊界；把尚未證明的 source/lock gate 留為後續 runtime Phase 的硬性 stop condition。

## In Scope

- 更新 E3B exact-continuation ADR，新增 E3B.25B architecture addendum。
- 保留 E3B.25A contract 的既有來源範圍與 fail-closed 原則。
- 對 fresh root/journal installation、producer source mutation、account mutation gate、post-tick failure、scheduler start/restart 與目前 journal replacement 路徑建立 source-backed crosswalk。
- 將後續工作拆為：B（authority/latch/admission/scheduler；不接 producer）、C（archive/prefix/capacity；不接 producer）、D（僅在前階段通過後接 fresh-root producer）。
- 更新本 Phase、E3B.25B parent Phase 與 roadmap/gap 的狀態連結。

## Out of Scope

- Java production 或 test source 修改。
- 測試、Maven build、UI、runtime failure injection 或併發壓測。
- Career save/load、restore/publish、E3C、E4、all-owner frame。
- Legacy／Sandbox、G-06／News、research lookup/rebind 或玩家交易行為。
- 關閉尚未由 source 證據證明的所有 alias/callback reverse route；這些保留為後續實作前 gate。

## Architecture Decision Reference

- [E3B.25A source/failure contract](PHASE_3B_10_E3B_25A_CAREER_PUBLIC_INTELLIGENCE_HISTORY_CONTRACT.md)
- [E3B.25A Career root transition history addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b25a-career-root-public-intelligence-transition-history)
- [E3B.25B owner architecture addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b25b-career-root-public-intelligence-history-owner-architecture)

## Dependencies

- E3A trusted Career root/model lifecycle admission。
- E3B.7 root Public Intelligence bounded owner。
- E3B.25A source/failure contract。
- 現行 CareerAccountMutationGate、root/model lifecycle lock 與 scheduler source paths。

## Affected Modules／Files／Contracts

- docs/architecture/adr-career-exact-continuation-e3b.md
- docs/architecture/gaps.md
- docs/gdd/09-next-phase-gameplay-plan.md
- 本 Phase 與 E3B.25B parent Phase。
- 設計契約：coverage start、source/archive append、sequence consumption/high-water、pass completion、IN_DOUBT、history latch、typed failure authority、account lease drain、scheduler stop/restart 與 replacement/rebind。

## Current-State Source Crosswalk

| Boundary | 已證實 source evidence | 尚未證明／後續 gate |
|---|---|---|
| Fresh root install | GameSessionRuntime 在 root/model claim 中建立初始 journal，完成 claim 後才啟動 scheduler；coverage 可從安裝後第一筆 producer output 開始。GameSessionRuntime.java:2537-2619 | 動態 scheduler interleaving 未跑；coverage 不含 root/journal 安裝前 bootstrap 活動。 |
| No-op tick | StockMarketModel 在非交易階段或 paused 時於 mutation 前返回；root 比較 tick 前後的 timeStep，相同時略過 producer。StockMarketModel.java:5091-5093、GameSessionRuntime.java:2924-2931 | preflight 必須先用同一 admission 條件判斷 no-op；若 prepared pass 遇到可證明無 mutation 的 no-op，清除 logical reservation，不消耗 sequence。 |
| Producer order | runSimulationTick() 先 model tick 再 journal produce；producer 依 L1、L2、views/tick/counters 順序更新。GameSessionRuntime.java:2922-2938、SimulationOwnedPublicIntelligenceJournal.java:146-177 | model tick 不是原子提交；model 內部捕捉例外並記錄後繼續，root 無法觀察所有內部錯誤。不得用 producer success 推論整個 tick 成功。 |
| Sequence/append | builders 以 pre-increment sequence 建 record，再由 append 修改 retained deque/counter；L1/L2 seen state 可早於 append 更新。SimulationOwnedPublicIntelligenceJournal.java:275-390 | 現有 source 無 confirmed high-water、archive reservation 或 IN_DOUBT。 |
| Model/account admission | committed-trade freeze 要求 active receipt；通用 admission 使用 model lifecycle 與 account gate lease。StockMarketModel.java:3855-3877,3978-4002 | 要盤點全部 direct aliases、callback 與寫入入口；history latch 不得覆蓋既有 committed-trade 語義。 |
| Account lease | gate 有獨佔 barrier，可等待既有 read leases；目前無 history failure sticky flag。CareerAccountMutationGate.java:14-53 | 需核對所有 lease holder 的 callback/reverse wait；需動態 interleaving review。 |
| Scheduler | root/model 有 scheduler start、stop、速度變更與 restart 路徑。GameSessionRuntime.java:2616-2619,5039-5075、StockMarketModel.java:4975-4984,5827-5836 | 必須完成所有 start/resume path crosswalk，確認 sticky stop 不會被速度恢復或手動 start 繞過。 |
| Journal replacement | 初始 root claim 建立 journal；目前 Career persistence gate 在 publish replace 前拒絕。GameSessionRuntime.java:2590-2598,4682-4904、StockMarketModel.java:8019-8030 | 只適用 storage UNSUPPORTED 現況；E3C 開啟 publish/restore/rebind 前須重審。 |
| Time/sequence exhaustion | logical timeStep 是 int 並使用遞增；每 pass enum 上界為 L1 8＋L2 6。StockMarketModel.java:5097、SimulationOwnedPublicIntelligenceJournal.java:275-321 | 14 筆只是 source 上界，不代表所有 payload allocation 可預留；需保守 checked sequence preflight。 |

## Architecture Decision／Acceptance Criteria

1. ADR 完整記錄 Context、Current State Evidence、Constraints、Decision、Alternatives、Trade-offs、Migration、Compatibility、Rollback、Reopen Trigger 與後續 Phase 限制。
2. Coverage 明確從 fresh root 初始 journal 安裝後的實際 transitions 開始；bootstrap、bounded records 與其他 owners 不回填。
3. 每個候選 transition 的序號預留、source append、archive append、confirmed high-water、pass completion 與 unknown failure 都有結果定義；已知 no-op 可以取消尚未消耗 sequence 的 pass reservation；清理已確認的 `PREVENTED` 可在明確重啟時重新 preflight；已開始或結果未知的 pass 不重試、不重播、不回滾 tick/成交，也不回收已消耗序號。
4. eligible tick 才做 14 個 archive reference slots／sequence 上界與 timeStep exhaustion preflight；拒絕原因已知且所有適用 transient reservation／authority cleanup 均確認完成時，才是 `PREVENTED`：不開始 model tick、不消耗 sequence、confirmed prefix 不變；cleanup 結果未知則是 preparation `IN_DOUBT`，即使拒絕原因本身已知也不得回報可重試的 PREVENTED。區分 model 內部已捕捉的錯誤與傳出 tick call 的錯誤；前者不可由 root 全面觀察，owner 不宣稱完整 model-tick 成功。不能保證的 payload allocations 若在 tick 開始後結果未知，進 `IN_DOUBT`。
5. history failure 使用獨立 latch/authority；以 model reject flag 先關 admission，再由 account gate sticky latch + write barrier 排空既有 aliases；任何 tick 前拒絕或 authority issue/arming 失敗，只有 transient preparation/pass reservation、未消耗 sequence／permit cleanup 與 confirmed-prefix 不變均已確認，才可回報可重試的 `PREVENTED`；cleanup 結果未知時必須以 preparation identity 走 emergency latch 並標 `IN_DOUBT`。tick started 後的 validation/consume 失敗須由 exact active root 的 private non-allocating emergency path fail closed。正常完成、no-op、清理完成的 PREVENTED 路徑要 revoke 未消耗 authority。不得重用 committed-trade freeze、checkpoint 或 retirement 語義。
6. 文件明列 root/model mutations、account alias lease、scheduler start/resume、速度恢復與 journal replacement 的 gate 責任；未知路徑保持 Pending，不推定通過。PREVENTED 只停止當前 scheduled repetition、不凍結 session，明確 retry 必須重新 preflight；IN_DOUBT 則 sticky stop。
7. lock crosswalk 明列 root → model → journal → child monitor → model re-entry → engine；允許同執行緒在已持 root/model monitor 時重入 model，禁止 child monitor 內首次取得 root/model、跨 thread callback 或反向等待。failure freeze 在 child monitors unwind 後、root/model lock 仍持有時執行，且不在 engine lock 下取得 account gate writer。
8. 目前 Career storage UNSUPPORTED 與 publish replacement rejection 只限現況；E3C 開啟 storage/replacement 前重新審查。
9. ADR、Phase、gap 與 roadmap 相互連結；所有 runtime Phase 仍未被本文件自動授權。

## Test Strategy／Expected Evidence

- 文件/source 行號交叉核對及差異檢查。
- Architect 架構方案與獨立 Reviewer 已審查 ADR、Phase、source crosswalk、open gates 及 rollback；結果 `PASS_WITH_RESIDUAL`，AC1–AC9 通過，沒有未解 P0/P1/P2/P3。
- 不執行 Maven、測試、runtime、UI 或 failure injection；production code 未修改。
- Expected evidence 已提供：ADR addendum、此 Phase、更新後 E3B.25B parent 狀態與 roadmap/gap；此結果只證明文件/source-contract review，不代表 runtime 行為。

## Risks

- source crosswalk 仍不能證明 repo 外 alias、所有反向 callback 或動態鎖交錯安全；實作前必須補齊。
- 取得 account gate write barrier 前必須證明本執行緒已釋放 read lease；目前 gate 禁止 lease upgrade。scheduler restart、payload allocation failure、repo 外 alias 與 callback reverse route 仍須 runtime 子 Phase 查證。
- authority fallback 只涵蓋 JVM 仍能執行 root-private non-allocating path 與排空 account leases；VM/process termination 不受 in-memory latch 保護。
- ensureCapacity 只預留 reference array；allocation failure、VM crash 或 process termination 仍無法由記憶體內 latch 保證處理。
- 巨量既有 dirty worktree 使完整 Phase diff attribution 仍未證明；本 Phase 的指定文件範圍已完成審查。
- 此 Phase 是設計文件，不代表 failure latch、archive、owner、E3C 存讀或 playable multi-day loop 已實作。

## Rollback

回退本 Phase 新增的 E3B.25B-A ADR addendum、Phase 與狀態索引更新；保留 E3B.25A 原決策及現有 runtime。因本 Phase 不改 runtime，無交易、tick 或存檔 rollback。

## Open Questions／Stop Conditions

- Runtime 子 Phase 前若不能完成全 Career model/root mutation、account lease holder、scheduler start/resume/recovery、publish/replacement 與 callback reverse route crosswalk，相關實作維持 Pending。
- 若 source ordering、allocation failure、sequence consumption 或 account gate drain 不能按 ADR 分類，停止 producer wiring 並重開 Architect decision。
- 現有 journal alias／owner closure 是目前 producer wiring 前的 gate；publish replacement 在 storage `UNSUPPORTED` 下已於替換前被拒絕。若未來 E3C 開啟 Career storage/replacement、owner transfer 或 generation rebind，或跨 thread producer、transition 上界、gameplay mutation contract 改變，重開 ADR。

## Implementer Boundary

本 Phase 只核准文件更新。不得新增 owner、typed authority、latch、archive、test source 或 producer wiring。後續各 runtime 子 Phase 須各自有已審查 Phase spec；producer 只能在 authority/latch 與 archive/prefix 子 Phase 均通過後進入獨立接線 Phase。
