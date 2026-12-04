# Phase：E3B.25B Career Public Intelligence Transition History Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK`。E3B.25B-A/B/C/D/E/F 均完成；parent AC1–AC12 已有結果。針對 B AC3 發現的 internal identity-mismatch P1，Architect 更新 ADR，F 已修正並由獨立 Reviewer `PASS_WITH_RESIDUAL`，無未解 P0–P3；B AC2/3/4/8/9、D AC8–12 與 parent AC1/2/3/5/10/11 均 re-review 通過。Production compile 通過，failure-gate focused class 15/15。歷史「實作前 Gate 結果」表是改動前快照，不代表目前狀態。Active scheduled archive-overflow/restart、after-reservation clean no-op/cancel、executor cancel/shutdown 雙失敗、動態 lock interleavings、JDK read-lock 內部 OOM、Legacy/Sandbox long-run parity 與完整 dirty-tree diff attribution 仍未驗證。Career storage `UNSUPPORTED`，publish 在 journal replacement 前被拒絕；E3C storage／restore／replacement／rebind 另行重審。此 owner 完成不代表 Career 已可存讀續玩或原生 UI 已驗收。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B
- **Goal：**只為 trusted fresh Career root 保存 root journal 實際產生的 L1/L2 transition，並在 producer 結果未知時於釋放 lifecycle locks 前凍結該 Career。
- **必要前提：**本 Phase 的 source/archive、capacity、authority、mutation、scheduler 與 lock gates 必須先有可審核的實作方案及 source 證據；任一 gate 未通過，整個 producer wiring 維持 Pending。

## In Scope

待 gates 通過後，才可實作：

1. 在首次 producer pass 前，於同一次 trusted root/model claim 中安裝綁定 exact root、model、journal、CareerId 與 generation 的 owner。
2. 按 producer 實際順序保存 immutable L1/L2 PlayerPublicTransitionRecord，保留原 generation、sequence、layer、type、kind、ticks、direction、strength、attribution 與 evidence；stable identity 沿用 ADR 規定。
3. 保存 coverage start、confirmed sequence high-water、最後完成 pass tick、in-flight／IN_DOUBT、coverage 與 sticky failure。只在 L1/L2、views、tick、counters 都完成後標記 pass 完成；零 transition pass 亦須記錄完成。
4. 提供僅供可信 continuation capture 使用的 detached owner snapshot，不加入一般 Career query。
5. 對可預見的 sequence exhaustion 及 archive capacity 做 source-backed preflight。無法證明結果時保留已確認前綴、標示 INCOMPLETE／IN_DOUBT、凍結 Career。
6. 建立 private-constructor、one-use root-to-model typed post-tick failure authority；只可由可信 root 在 journal monitor 外、持有既有 root/model lifecycle boundary 時套用。
7. 在所有相關 Career mutation admission 與 scheduler 啟停入口落實 sticky failure gate；scheduler 明確停止且不得被後續 start/resume 路徑重啟。

## Out of Scope

- 修改 research lookup、source expiry、stale-command 或跨 generation rebind semantics。
- Restore、all-owner frame、save/load/publish、E3C durability。
- OrderBook raw activity、quote/depth、每日摘要及其他 history owners。
- 改動 Legacy／Sandbox、V1/V2、G-06／News、UI 或原生 UI。
- 新增 transition 配額、壓縮規則或 gameplay 數值。
- 將 root journal 實際產出的 transition 誤稱為整個 model tick 成功或全 Career history 完整。

## Architecture Decision Reference

- [E3B.25A Career Root Public-Intelligence Transition History addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b25a-career-root-public-intelligence-transition-history)
- [E3B.25B owner architecture addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b25b-career-root-public-intelligence-history-owner-architecture)
- [E3B.25A source/failure contract](PHASE_3B_10_E3B_25A_CAREER_PUBLIC_INTELLIGENCE_HISTORY_CONTRACT.md)
- [E3B.25B-A architecture reopen Phase](PHASE_3B_10_E3B_25B_A_ARCHITECTURE_REOPEN.md)

## Dependencies

- E3A trusted Career root/model lifecycle admission。
- E3B.7 root Public Intelligence bounded owner。
- E3B.25A source/failure contract。
- 本 Phase 列出的 source/archive、capacity、authority、mutation、scheduler 與 lock gates 全數通過。

## Affected Modules／Files／Contracts

- `GameSessionRuntime` root tick、journal lifecycle、mutation wrappers、scheduler start/stop/restart。
- `StockMarketModel` Career mutation admission、post-tick failure authority 與 freeze state。
- `SimulationOwnedPublicIntelligenceJournal` source sequence、per-record append、capacity、pass completion。
- 新增 transition history owner、immutable archive、coverage/failure metadata 與 detached capture DTO/permits。
- Owner inventory、architecture gaps、GDD progress 與 E1–E4 Phase index。

## 實作前 Gate 結果

| Gate | 結果 | Source evidence／未解限制 |
|---|---|---|
| 首次安裝與 coverage | `PASS_FOR_POST_INSTALL_ONLY` | fresh trusted root 在 root/model claim 內安裝初始 journal，scheduler 在 claim 後才啟動；coverage 起點是安裝後實際產生的 transitions。model bootstrap 早於 root/journal，明確排除於本 owner coverage，不回填。 |
| Journal alias／owner binding | `UNKNOWN` | 除 fresh root 初始 journal 外，尚未完成全部 alias/replacement ownership crosswalk；需證明同一 live Career 不會以不同 journal 漏記或分叉 coverage。 |
| Current publish replacement gate | `PASS_CURRENT_UNSUPPORTED_STORAGE_ONLY` | Career persistence gate 在目前 UNSUPPORTED capability 下於 journal replacement 前拒絕 publish；這不證明 E3C restore/publish/rebind 或未來 owner transfer 安全。 |
| 逐筆 confirmed prefix／IN_DOUBT | `FAIL` | `produce()` 先改 L1、逐筆 append、再改 L2，最後更新 views/tick/counters。seen set 可早於 append 變更；sequence 在 record 建構時遞增，之後才 append；目前沒有 archive reservation、confirmed high-water、pass completion 或 IN_DOUBT 狀態。 |
| Capacity／sequence preflight | `FAIL／UNKNOWN（component-only primitive 已完成）` | C 元件以 checked arithmetic 驗證 `archiveSize + 14`、`nextSequence + 14` 與 `timeStep + 1`，並依現有 8+6 vocabulary 預檢。正式 `produce()` 尚未呼叫 reservation，source sequence／payload 也未移入 preflight，因此 live tick 的耗盡與 allocation failure matrix 仍未證明。 |
| Root/model/journal lock order | `UNKNOWN_WITH_ALLOWED_REENTRY` | 外層是 root lifecycle → model lifecycle；producer 持 journal monitor 時呼叫 synchronized fact provider，provider 在同一執行緒 re-enter 已持有的 model lifecycle monitor，再進 OrderBook engine lock。此 re-entry 是允許的 Java monitor re-entry；child monitor 內首次取得 root/model、跨 thread callback 或反向等待路徑仍未完整 crosswalk。 |
| Sticky failure／所有 mutation admission | `FAIL` | 現有 committed-trade freeze 需要 active trade receipt；通用 model mutation admission 不檢查該 freeze。Career research create/update/delete/attach、開市、跨日及速度變更等入口尚未被一個 post-tick history latch 完整封鎖。Account alias 可持有 CareerAccountMutationGate lease；該 gate 沒有供此 failure 使用的 sticky close，且 checkpoint/retirement 語義不能直接挪用。 |
| Scheduler stop／restart | `FAIL` | scheduler 會吞一般 IllegalStateException；root start 可再次啟動 scheduler，速度變更失敗路徑可能恢復舊 scheduler。僅停止當下 future 不構成 sticky stop。 |
| Model tick 成功語義 | `KNOWN_LIMITATION` | model tick 內部會捕捉並記錄部分例外後繼續，也可能在外層 catch 後返回；root 無法觀察所有內部錯誤。history owner 只聲稱保存 journal 實際產出的 records，不宣稱整個 model tick 成功或全有全無。傳出 tick call 的例外與 producer/source/archive 結果未知仍須 fail closed。 |

## Acceptance Criteria

Producer wiring 開始前：

1. 上表所有 gate 均有具體 source/contract 證據及獨立 review；`FAIL` 與 `UNKNOWN` 不得用空 owner、零 drop 或目前一次成功 pass 推定通過。
2. 完整列出 root/model 所有 Career mutation、account alias/mutation lease、scheduler start/stop/restart、速度變更與 publish/replace 路徑，並證明 sticky failure 在 lifecycle locks 釋放前關閉相關寫入。
3. typed pass failure authority 綁 exact root/model/journal/CareerId/generation/thread/pass stamp，private construction、one-use；只在 tick 已開始後用於 root→model failure 路徑。authority issue/arming 於 tick 前失敗且所有 transient reservation/permit cleanup 已確認，才可回 PREVENTED 並不可呼叫 model tick；cleanup 結果未知則需 root-private emergency reject/latch。tick started 後的 authority validation/consume failure也必須先走該 identity-bound、preallocated reject-bit/latch 寫入的 non-allocating emergency reject/latch，再進行 account drain 與 scheduler stop；不得將後續 drain/lease allocation 說成 non-allocating。錯誤外部 authority 只拒絕，不凍結其他 root。正常完成、no-op 與 PREVENTED 路徑均須在 finally revoke 未消耗 authority。
4. 清楚定義 no-op、preflight PREVENTED、每筆 source mutation、archive reservation/append、sequence high-water、capacity exhaustion、partial failure 與 IN_DOUBT。已證明無 mutation 的 no-op 可在 candidate sequence 未消耗前取消 logical reservation；任何 PREVENTED 必須清除本次 logical reservation、revoke permit、保留未消耗 sequence 與 confirmed prefix；清理結果未知則標 preparation IN_DOUBT 並 freeze，不得 retry。未知結果不得回收或重播已消耗 sequence。
5. 鎖序涵蓋 journal、fact provider、model lifecycle、OrderBook engine lock 及 owner child monitor；允許同執行緒在已持有 root/model monitor 時 re-enter model monitor。必須證明 child monitor 內沒有首次取得 root/model、跨 thread callback 或反向等待循環。
6. producer pass 完成只有在 L1/L2、views、tick、counters 均更新後成立；history coverage 僅涵蓋實際 producer outputs，不推論 model tick 或全 Career history 完整。
7. Career storage 保持 `UNSUPPORTED`；不改 research lookup、Legacy/Sandbox、V1/V2、G-06／News 或 UI。

Gate 通過後的實作結果：

8. owner 只用於 trusted fresh Career，綁定 exact root/model/journal/CareerId/generation；bootstrap 前或來源未知的歷史不回填升格。
9. transition archive 按 producer order 保存 immutable values；confirmed high-water 僅在 source 與 archive 都確認後推進。
10. tick 已開始後的未知 source/archive outcome 或中途 pass failure 會保留 confirmed prefix、標示 INCOMPLETE／IN_DOUBT，並於釋鎖前 sticky freeze；已知 pre-tick refusal 只有在清除未消耗 reservation/permit 獲確認後才標 PREVENTED，保留前一 confirmed prefix、不消耗 sequence、不使用 post-tick authority；若 cleanup 結果未知則標 preparation IN_DOUBT 並 freeze；不回滾 tick／成交、不重播 producer。
11. IN_DOUBT/History failure 後 scheduler sticky stop 且不可由 root start、速度變更或其他 resume path 重啟；PREVENTED 是無 mutation 的拒絕，只停止當前重複排程，明確 start 可在重新 preflight 後重試。
12. detached owner capture 在 quiescent boundary 驗證 coverage、pass stamp、failure 與 permit；不完整或失敗 owner 拒絕 full-frame eligibility。

## Parent Acceptance Evidence Crosswalk（目前待獨立複審）

下表是 parent Phase 的現況 AC 對照；上方「實作前 Gate 結果」是歷史快照，記錄 producer wiring 前的 source state。歷史表中的 `FAIL`／`UNKNOWN` 已由 A/B/C/D 子 Phase 分階段處理，不能單獨當成目前結果，也不能被解讀為已無 residual。

| Parent AC | 目前結果 | 子 Phase evidence／限制 |
|---|---|---|
| AC1 前置 gates 與獨立 review | `PASS_WITH_RESIDUAL` | A–E 原證據保留；F 修正 internal identity-mismatch containment，F/B/D 與 parent 受影響 AC 的獨立 re-review 均 `PASS_WITH_RESIDUAL`，無未解 P0–P3。 |
| AC2 mutation、alias、scheduler、publish/replace 路徑 | `PASS_WITH_RESIDUAL` | F own-cell rejection、exact original-model drain 與 scheduler stop 複審通過；repo 外 alias、動態交錯與 storage replacement 未驗證，storage 仍 `UNSUPPORTED`。 |
| AC3 typed post-tick authority 與 fail-closed fallback | `PASS_WITH_RESIDUAL` | 健康 normal one-use bridge 保留；identity mismatch／consume failure 由 trusted root-private route 立即進 own-cell fallback；progress 不依 damaged pass/stamp，drain 用原 binding。 |
| AC4 no-op、preflight、逐筆 prefix 與 IN_DOUBT | `PASS_WITH_RESIDUAL` | C archive/preflight AC 與 D AC1–5、8；checked overflow、source/archive copy-on-write faults、confirmed-prefix preservation 已有測試。active scheduled archive overflow/restart 與 live after-reservation no-op/cancel 未直接注入。 |
| AC5 lock order／child monitor | `PASS_WITH_RESIDUAL` | D 與 F re-review 確認 own-cell latch、original binding、account gate drain 與 scheduler stop 順序；任意動態 lock interleaving、JDK read-lock 內部 OOM 與 repo 外 callback 仍未驗證。 |
| AC6 pass completion 與 coverage 語義 | `PASS_WITH_RESIDUAL` | D AC4–7 證明 pass completion 僅在 L1/L2、views、tick、counters 完成後成立，且不回填 bootstrap。E 獨立 review 通過 revision 3 trusted initial-tick baseline；compile 與 10/10 focused tests 通過。Owner-level zero-entry eligible pass、VM/process failure 與任意動態鎖交錯未直接驗證。 |
| AC7 storage、research、legacy/modes 與 UI 邊界 | `PASS_WITH_RESIDUAL` | A/B/C/D 均保留 Career storage `UNSUPPORTED`，不納入 E3C restore/publish、research rebind、Legacy/Sandbox、G-06/News 或 UI；Legacy/Sandbox long-run parity 未驗證。 |
| AC8 trusted fresh Career owner 安裝與 binding | `PASS_WITH_RESIDUAL` | D AC1–4、9–11 證明 trusted root/model/journal/CareerId/generation binding；E 獨立 review 確認同一 journal constructor initial tick 保存至 detached owner snapshot。repo 外 alias 與動態 interleavings 未涵蓋。 |
| AC9 immutable producer-order archive 與 high-water | `PASS_WITH_RESIDUAL` | C archive revision 2 與 D AC4–5；正常 owner snapshot 檢查 source/archive high-water 對齊，live source-copy/archive-append fault 測試保留 confirmed prefix。全 VM/process failure 不在保證內。 |
| AC10 failure classification、freeze 與不重播 | `PASS_WITH_RESIDUAL` | F mismatch focused case 確認 own-cell reject、原 model drain 與 logical stop；不回滾／重播 tick。reader interleaving、VM/process failure 與 executor physical shutdown 仍未驗證。 |
| AC11 sticky scheduler stop／PREVENTED restart 行為 | `PASS_WITH_RESIDUAL` | mismatch failure 後 sticky logical stop 已通過 targeted review；clean PREVENTED 保留 method-local classification。Active archive overflow/restart 與 executor failure permutation 仍未驗證。 |
| AC12 detached owner capture 與 full-frame eligibility | `PASS_WITH_RESIDUAL` | D AC6–7、9–11 的 root finalization fault 測試確認 owner capture fail closed；generic Career `captureSnapshot()` 目前由 `StockMarketModel.ensureSnapshotCaptureSupported()` 無條件拒絕，history failure 另由 root latch 先拒絕。E revision 3 snapshot 加入可信 coverage-start 欄位並通過 focused tests，且 E reviewer `PASS_WITH_RESIDUAL`。目前封閉邊界會拒絕 generic full-frame capture；依 owner completeness 條件判斷的 all-owner eligibility、完整 frame、restore/save/load 尚未建立，E3C 啟用前須重審。 |

## Test Strategy／Expected Evidence

本 parent Phase 的 runtime evidence 由子 Phase 分別記錄；E3B.25B-E coverage-start metadata 為獨立 `PASS_WITH_RESIDUAL`。E3B.25B-F production compile 通過、failure-gate focused class 15/15 通過；獨立 affected-AC re-review `PASS_WITH_RESIDUAL`，無未解 P0–P3，AC1、2、3、5、10、11 已更新。未跑 full Maven suite、UI 或 stress。active-scheduler archive overflow/restart、after-reservation clean no-op/cancel、executor cancel/shutdown 雙失敗、JDK read-lock 內部 OOM、任意動態鎖交錯與 Legacy/Sandbox long-run parity 未驗證，不得寫成動態已證明。

## 最終獨立複審（2026-11-16）

- 結果：`PASS_WITH_RESIDUAL`；未解 P0／P1／P2／P3：無。
- Reviewer 複審 E3B.25B-F AC1–AC9、B AC2/3/4/8/9、D AC8–12 與 parent AC1/2/3/5/10/11；所有指定項目通過並保留 residual。
- Reviewer 核對最新 Surefire XML 為 15/15、無 failures/errors/skips；未重跑測試。Production compile 由實作者提供的本回合結果通過。
- Damaged-stamp case 直接呼叫 private dispatcher 與 local revoke helper；outer `finally` 由 source review 確認，未在同一案例動態觸發。任意動態鎖交錯、reader 長時間不釋放、executor 實體停止、VM failure 與完整 dirty-worktree diff attribution 未驗證。

## Risks

- model tick 與 public-intelligence producer 是不同提交邊界；producer history 不代表 tick 全有全無。
- append 發生於 model tick 後；失敗不能回滾已完成成交或 tick。
- 若 sticky failure 沒覆蓋 root-only research 寫入、model admission、account alias leases 與 scheduler restart，Career 仍可能在 history 缺口後繼續改變。
- 本 Phase 即使完成，仍不代表所有 history owners、research rebind、all-owner frame、E3C 或 E4 可遊玩循環完成。

## Rollback

本 Phase 的 runtime rollback 必須離線執行：先停止應用並退役 live roots，才可回退本 Phase 新增的 writer、owner、authority 與 sticky-failure wiring；禁止 hot-remove live root 的 latch 或 scheduler stop。不回滾已完成 tick／成交、不重建缺失歷史、不重播 producer。已有 prefix gap、IN_DOUBT 或 sticky failure 的 live Career 在退役或 process exit 前維持凍結；Career storage 維持 UNSUPPORTED，不會跨版本 restore。

## Open Questions／Stop Conditions

沒有待決 gameplay 數值。E3B.25B parent 已為 `DONE_WITH_RESIDUAL_RISK`；以下記錄 P1 發現與修正脈絡，現況以 AC 表及最終獨立複審為準：

- D 已完成目前 production reader/writer/replacement 與 child callback 路徑的靜態 crosswalk；受檢查的 repo source 未發現 journal mutable alias 旁路、反向 callback 或跨 thread callback。這不證明 repo 外持有者或動態鎖交錯不存在。Career storage `UNSUPPORTED` 時 publish replacement 在 journal swap 前遭拒；E3C 開啟 replacement、owner transfer 或 generation rebind 時須重審。coverage 只涵蓋 fresh journal 安裝後 producer 實際輸出，bootstrap 明確不回填。
- Parent reviewer 曾發現 internal pass identity mismatch 時 fallback 可能先失敗於 cell reject；此 finding 已由 F 按更新後 ADR 修正並以 `PASS_WITH_RESIDUAL` re-review 關閉。
- E snapshot revision 3 coverage-start 欄位已獲獨立 `PASS_WITH_RESIDUAL`；AC6/8/12 維持原結果，parent AC1 另經 F affected-AC review 通過。
- D 首輪實作複審要求的 closed+paused probe admission-order、舊 bridge permit 跨 pass reuse/stamp rejection 測試與 overflow tick-not-advanced assertion 已補，舊 focused suite 為 41/41；finally 修正後 failure-gate class 為 12/12；E 的兩個 focused test classes 為 10/10。
- D 的 source/archive confirmed-prefix 與 producer failure gate 已有 live tick fault tests；仍保留 JDK read-lock 內部 OOM、任意鎖交錯、repo 外 alias/callback、VM/process failure 與完整 Legacy/Sandbox parity residual。
- Career storage 保持 `UNSUPPORTED`；未來 E3C 開啟 replacement、owner transfer 或 generation rebind 時重審，不阻擋目前 fresh-root producer wiring。coverage 從 fresh journal 安裝後開始，bootstrap 不回填。
- 若實作方案需改變 authority、coverage、producer、重試或 lock semantics，依 ADR reopen trigger 重開架構決策。

## Implementer Boundary

E3B.25B-D 已在其核准 scope 接通 trusted Career root transition-history owner、逐筆 prefix/failure semantics、typed post-tick authority、sticky mutation gate 與 scheduler stop/restart gate。後續只可依 D 複審結果修正該 Phase；不得擴及 research lookup/rebind、restore、all-owner frame、save/load、其他 history owners 或 UI。
