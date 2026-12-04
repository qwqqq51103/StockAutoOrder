# Phase：E3B.25A Career Root Public Intelligence Transition History Contract

## 狀態

`DONE_WITH_RESIDUAL_RISK`。此 Phase 只完成 trusted Career root Public Intelligence transition history 的 source/failure crosswalk 與 E3B.25A ADR contract；沒有接線或修改 runtime producer。獨立文件 Reviewer `PASS`，無 P0–P3。E3B.25B writer wiring 保持 `PENDING`，需先逐項通過 ADR gate。

## Phase ID 與 Goal

- **Phase ID：**E3B.25A
- **Goal：**釐清 trusted Career root 的 Public Intelligence transition history 如何在 model tick 後產生、提交與失敗，並明確設定後續 runtime 接線前必須通過的 gate。

## In Scope

- 追蹤 model tick 完成至 trusted Career root transition history 的完整多步 producer 呼叫鏈。
- 逐步記錄 authoritative source、轉換順序、append/publish 邊界、時間與識別欄位、既有容量／coverage 資訊。
- 盤點各步驟可能的失敗、可確認的 prefix、owner failure/freeze 狀態，以及 scheduler 對 `IllegalStateException` 的處理。
- 整理後續接線必須具備的條件：逐筆 confirmed prefix、sticky failure/freeze、typed post-tick authority、failure 時停止 scheduler，以及 source/stable identity/capacity gates。
- 確認現有 research lookup semantics 並記錄為本 Phase 不變契約。

## Out of Scope

- 修改或接線 runtime producer、scheduler、transition journal 或 Public Intelligence query。
- 實作 typed post-tick authority、sticky failure/freeze、stable source identity 或 capacity gate。
- 改變 research lookup semantics、Career gameplay、save/load/restore/publish 或 UI。
- 新增事件來源、生成頻率或其他 gameplay 數值。

## Architecture Decision Reference

- [E3B exact-continuation ADR：Career Root Public-Intelligence Transition History addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b25a-career-root-public-intelligence-transition-history)
- 遵守 trusted root/model boundary；runtime producer wiring 留待 E3B.25B。

## Dependencies

- E3A trusted Career root/model lifecycle 與 quiescent boundary。
- E3B.7 root Public Intelligence owner。
- 現有 model post-tick transition producer、root transition history 與 scheduler failure handling。
- 現有 research lookup API 與其查詢語義。

## Affected Modules／Files／Contracts

- **Source crosswalk：**`StockMarketModel`、`GameSessionRuntime`、`SimulationOwnedPublicIntelligenceJournal`、相關 transition/fact producer 與 scheduler failure handling。
- **文件：**本 Phase specification、E3B.25A ADR、owner inventory、architecture gaps、GDD progress 與 E1–E4 progress summary。
- 本 Phase 不修改上述 production runtime contract。

## Acceptance Criteria

1. **Producer source crosswalk：**從 model tick 完成追到 root transition history 的每一步均列出實際 class/method、資料來源、順序及 append/publish 點；不能以推論代替未確認的呼叫路徑。
2. **Failure crosswalk：**列出每一步可觀察的失敗出口，以及失敗前可確認的 transition prefix；明確指出 scheduler 捕捉並吞掉 `IllegalStateException` 的路徑與其對 root history failure 可見性的影響。
3. **Owner 與 authority：**記錄現有 root/model capture 或 admission authority 可證明的範圍，以及 producer tick 後寫入所需但目前缺少或未證明的 typed authority。
4. **25B 前置 gate：**文件明確要求後續 runtime 接線先具備逐筆 confirmed-prefix 語義、sticky owner failure/freeze、typed post-tick authority、失敗時 scheduler stop，以及 source/stable identity/capacity 證據；本 Phase 不部分接線。
5. **Research compatibility：**研究 lookup 的現有查詢與 identity semantics 維持原樣；crosswalk 若發現必須改動查詢語義才能接線，該改動不得納入本 Phase，須另開決策。
6. **結果狀態：**每項 crosswalk 結果均標示為已證實、未證實或未知。若無法確認 authoritative source、commit 順序、failure prefix 或 scheduler 停止條件，Phase 結果標 `PENDING`，並阻止後續 runtime producer wiring。
7. **範圍：**不修改 production runtime、測試、research lookup、Career persistence 或 UI。

## Test Strategy

依使用者避免過度驗證的要求，不新增或執行測試、建置或 runtime 驗證；本 Phase 不改 production code。以 bounded source/call-chain review、failure-path crosswalk 與文件一致性複審作為驗收依據。

## Expected Evidence

- 逐步 source-to-transition producer map，附 class、method 與行號。
- 各步驟 mutation/append 順序與 confirmed-prefix failure matrix。
- Scheduler exception handling 與 owner failure/freeze 的 source evidence。
- 明確列出的 post-tick authority、source/stable identity 與 capacity 缺口。
- Research lookup semantics 不變的範圍聲明。
- Reviewer 對 Phase scope、ADR compliance、crosswalk evidence 與 25B stop gate 的結果。

## Source／Failure Crosswalk Result

- **已證實 — tick 到 root producer：**`GameSessionRuntime.runSimulationTick()` 先執行 model tick／撮合／結算，再呼叫 root journal `produce()`（`GameSessionRuntime.java:2822–2838`）。此處是 post-tick 邊界；前一個 model tick 及已提交成交不會由 public-intelligence append 回滾。
- **已證實 — 多步 producer 順序：**`SimulationOwnedPublicIntelligenceJournal.produce()` 先更新 L1 並逐筆 append transitions，再更新 L2 並逐筆 append，最後更新 views/tick/counters（`SimulationOwnedPublicIntelligenceJournal.java:146–175`）。任一步失敗可能留下已變更的 state 與 transition prefix；不能宣稱整個 pass 原子。
- **已證實 — sequence／retention 邊界：**L1/L2 record 建立先遞增 `nextSequence`，之後 append 將記錄加入 retained history 並可能依容量或時間淘汰較舊資料（`SimulationOwnedPublicIntelligenceJournal.java:338–390`）。因此 bounded retained deque 不能回補完整 producer history，也不能用最大目前 sequence 推定所有舊 entries 都已 archive。
- **已證實 — scheduler error path：**現有 scheduler 捕捉一般 `IllegalStateException` 後繼續（`GameSessionRuntime.java:4919–4931`），可能使 post-tick history failure 未傳播成停止 Career 的 sticky failure。
- **已證實 — freeze authority 不相容：**現有 `freezeCareerAfterCommittedPublicationFailure` 是 private 且要求有效成交 receipt（`StockMarketModel.java:3785` 起）；不能直接重用來授權 root post-tick history failure。
- **已證實 — research 相容邊界：**目前 research lookup 仍以 source generation／sequence 驗證；此 Phase 不變更 lookup、source expiry 或 stale-command 規則。Stable producer identity 的跨 generation rebind 留給後續 E3C adapter。
- **未證實／25B gate：**source-level map 已確認多步順序及非原子風險，但尚未證明每種 allocation/overflow/partial failure 的逐筆 confirmed-prefix；亦未有 root→model typed post-tick authority、釋鎖前 sticky freeze、所有 mutation route closure、scheduler stop 或 producer capacity pre-reservation 的實作證據。E3B.25B 必須維持 `PENDING`，直到 ADR 所列五項 gate 均有來源證據與獨立 review。
- **文件複審：**獨立 Reviewer `PASS`，無 P0–P3；確認 ADR、Phase、Gap、owner inventory、GDD 與 E1–E4 progress 同步，且 E3B.25B gates 清楚保持待驗。

## Risks

- Scheduler 吞掉 `IllegalStateException` 可能使 root transition producer 的部分失敗不易被上層察覺。
- 多步 producer 的部分提交可能使 history prefix 與 owner completeness 不一致。
- source、stable identity 或容量證據不足時，不能依 transition 數量、tick 或現有 bounded view 推測完整性。
- 本 Phase 不修復既有 runtime failure handling，也不構成 exact continuation 完成證明。

## Rollback

僅回退本 Phase 新增的 crosswalk 與 gate 文件；不涉及 runtime、資料或既有 research query。若文件結論被後續 source evidence 推翻，將相關 gate 標為 `PENDING` 並重開架構決策，不得以舊結論授權接線。

## Open Questions／Stop Conditions

目前沒有待決 gameplay 值。遇到以下任一情況，將 Phase 標記 `PENDING`，不得進入 producer wiring：

- 無法定位 authoritative transition source 或確認多步提交順序。
- 無法證明失敗時已提交 prefix 與 owner coverage/freeze 狀態。
- 無法界定 typed post-tick authority 或 scheduler 在 failure 後停止的必要條件。
- source/stable identity/capacity gate 無法由現有證據支持。
- 要求改變 research lookup semantics 才能完成 crosswalk。

## Implementer Boundary

只執行 bounded source/failure crosswalk 與文件 gate。不得修改 runtime producer、scheduler、journal、query semantics、tests、build 設定、Career persistence 或 UI。
