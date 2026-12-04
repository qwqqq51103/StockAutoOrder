# Phase 3B.10 E3C.4：Source-Free Career Candidate Rehydrator

## 狀態

`DONE_WITH_RESIDUAL_RISK`。依據 E3C.4 ADR addendum `ADOPTED_WITH_GATES`。本 Phase 完成仍不代表可信來源、Career storage、發布或可玩續接完成。

## Goal

把現有 bytes owner 診斷改為可供未來 loader 重用的私有 candidate builder，從同一固定 manifest 建立並讀回完整的 37-owner 與 terminal candidate。Candidate 維持 `DECODED_UNTRUSTED`，首次且唯一 caller 為現有診斷入口，成功後立即關閉丟棄。

## In Scope

- 在 `GameSessionRuntime` 補齊 slots 0、1、10、12 與 bytes terminal restore/readback。
- 將 slots 2、3 的 private quarantine reference 納入 target 的結構完整性 ledger；不安裝至 trusted aggregate 或 model。
- 將既有 bytes coordinator 改為回傳可關閉的 private target，lifecycle 為 `BUILDING → STRUCTURALLY_COMPLETE → CLOSED`。
- 診斷入口成為 builder 首位 caller，立即 dispose 完整 candidate。
- 更新本 Phase、E3B ADR closeout、`gaps.md` 與 E1–E4 進度索引。

## Out of Scope

不發布 candidate，不啟動 scheduler、tick、transaction、callback 或 player command；不開 Career storage、repository callback、publish、正式 load、active producer continuation 或 UI。不改 envelope、37-slot manifest、owner schema、V1/V2、Legacy/Sandbox、source-bound AC4/AC6/terminal gates，也不放寬 `CareerDetachedSessionOwnerAggregate.isComplete()`。

## Architecture Decision Reference

- [E3C.4 Source-Free Career Candidate Rehydrator](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c4-source-free-career-candidate-rehydrator)，`ADOPTED_WITH_GATES`。
- 沿用 E3B.36L-R bytes restore、slot 2/3 quarantine、terminal-state restore 與 E3C.1–3 邊界。

## Dependencies

- 既有 33 個 bytes owner readbacks，包括 slot 17、slot 2/3 quarantine、slot 9 quote/depth，以及 slots 34→33→32。
- 固定 37-slot manifest、AFTER_MARKET／1,200-tick capture 與既有同 cut validators。
- 現有 slot 0/1/10/12 DTO、codec、restore seam 及 terminal latch/outcome readback 語義。

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：bytes cut、target、authority、readback ledger、builder、terminal restore 與 cleanup。
- 既有 StockMarketModel owner restore seams：重用原簽章與來源邊界，不新增 public model API。
- 既有 owner DTO/codecs/envelope：不變更 manifest、revision 或 schema。
- `docs/architecture/adr-career-exact-continuation-e3b.md`、`docs/architecture/gaps.md` 及 E1–E4 進度索引：只更新本 Phase 證據與狀態。

## Acceptance Criteria

1. Builder 只讀同一 canonical envelope；target ledger 逐一涵蓋固定 37 個 owner key 與 terminal section。Envelope decode 不可替代 restore seam 和精確 readback。
2. Slot 0 還原為 detached tick-input projection，不當成 active history producer；slot 1 完整還原 player named-actor inference。兩者綁定相同 CareerId/cut、來源 generation N 與 candidate generation N+1。
3. Slot 2 notebook/stable sequence 與 slot 3 journal 保留在 target private quarantine，計入 logical completeness；不安裝至 trusted aggregate/model，不建立 lineage 或 source stamp。`rootOwners.isComplete()` 保持 false。
4. Slot 10 在 Retail Core 之後、callback-sensitive named-agent owners 之前恢復；slot 12 僅恢復及讀回 disabled Event/News policy，不啟用 News runtime。
5. Terminal 僅在 owners 與可由 decoded cut/target 證明的 checks 完成後還原：
   - `OPEN`：不得有 outcome，target ended latches 必須為 false。
   - `COLLAPSED`：close summary、空 working orders/reservations、pacing intent 與 outcome 一致。保留 outcome 原始欄位與 portfolio value bits，只重綁 ADR 授權的 N→N+1 generation 欄位，並讀回 latches/outcome。
   - 缺值或矛盾一律拒絕，不補預設值。
6. `STRUCTURALLY_COMPLETE` 只表示 bytes target 固定結構與 readbacks 齊全，不等於 trusted provenance、`CareerDetachedSessionOwnerAggregate.isComplete()`、source-bound AC4/AC6、diagnostic seal 或可執行狀態。
7. Candidate 全程為 `DECODED_UNTRUSTED` 且 model 維持 `RESTORING`；可變 model/owner reference 不離開 private target。`TRUSTED_FACTORY`、slot-3 presence bit、checksum、repository enum、scratch rename 都不得作為來源信任或耐久證明。
8. 診斷入口是 builder 首個 caller。成功時立即 close 完整 candidate；任何失敗均撤銷 authority、close candidate，並保留 primary/suppressed cleanup failure 語義。後續 source-bound restore 與 gates 順序不變。
9. Candidate generation 固定 source N→N+1；不得將其視為 live root M→M+1，也不得假設 N=M。本 Phase 不發布或映射至 M+1。
10. Slot 8/9 維持 restore-only quarantine，slot 0 維持 projection；本 Phase 不宣稱 active producer 已續接或 exact-next-step/playable continuation 已成立。

## Test Strategy / Expected Evidence

依使用者要求，不新增或執行測試，也不執行診斷入口。實作後在 `StockMainAction/` 執行一次 `mvn -q -DskipTests compile`，並完成一次獨立窄幅 review。Compile 不替代 owner lifecycle/readback 的動態證據。

- Compile 結果及 37 owners + terminal AC 對照。
- 獨立 review 核對 trust/lifecycle、缺項順序、quarantine、terminal readback、generation 邊界與 all-outcome cleanup；不得有未解 P0/P1。
- 文件保留 `CareerStorageCapability=UNSUPPORTED`，並明示 source trust、AC4/AC6、publish 與可玩續接仍未完成。

## Risks / Rollback

若把 `STRUCTURALLY_COMPLETE` 誤當可信或可發布狀態，就會跨越 bytes trust boundary。Slot readback 若只驗 permit 消耗、不驗 restore seam 結果，會形成不完整 candidate。Source N+1 與 live root M+1 不同，無 generation mapping 前不得發布。

Rollback：恢復原 private bytes diagnostic coordinator/dispose 行為，移除本 Phase 新增的 slots 0/1/10/12 restore、terminal bytes restore、logical ledger 與 builder lifecycle；保留既有 slots 2/3 quarantine、slot-3 codec 與 source-bound proof。不遷移或刪除 saves。

## Open Questions / Stop Conditions

本 Phase 架構決策已採納。未來正式 load/publish 前，另行決定 trusted persisted provenance、durable commit/recovery、source N→live M+1 generation mapping、stale command rejection 與 producer admission。若實作需要放寬 trust、改 source-bound gates 或發布 candidate，停止並重開 ADR。

## Implementer Boundary

只實作私有 candidate builder、缺少的 owner/terminal restore、結構 ledger、診斷首 caller 與本 Phase 指定文件。不改 active root、正式 persistence/service、scheduler、publish 或 UI。

## Implementation Closeout

`E3C.4-SOURCE-FREE-REHYDRATOR-1` 已完成。診斷入口現在先建立私有 `DECODED_UNTRUSTED` candidate，讀回固定 37-owner ledger 與 terminal state，成功後立即關閉；slots 2/3 保持 quarantine，slot 0 保持 detached projection。COLLAPSED restore 也拒絕 `running` 或 `resumeAfterCareerPause` pacing state。

修正 pacing guard 後，production `mvn -q -DskipTests compile` exit 0。獨立窄幅複審 `PASS_WITH_RESIDUAL`，無未解 P0–P3。未新增或執行測試，也未執行診斷入口；malformed bytes、跨執行緒 permit misuse、partial mutation 與 cleanup 例外仍未動態驗證。`CareerStorageCapability` 維持 `UNSUPPORTED`；trusted provenance、AC4/AC6、publish、active producer continuation 與可玩續接仍未完成。
