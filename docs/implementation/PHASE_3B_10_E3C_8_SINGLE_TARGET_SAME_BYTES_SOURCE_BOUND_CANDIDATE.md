# Phase 3B.10 E3C.8：單一 same-bytes source-bound candidate

## Phase ID 與狀態

`E3C.8-SINGLE-TARGET-SAME-BYTES-SOURCE-BOUND-CANDIDATE` — `DONE_WITH_RESIDUAL_RISK`；依 Architect 最終裁定 `ADOPTED_WITH_GATES`。

## Goal

讓受控診斷只建立一個 `CareerRestoreTarget`：同一 candidate 使用 E3C.5 封存 bytes，並通過既有 source-bound owner restore scopes、readbacks、AC6、terminal 與 diagnostic seal。只有全部同 cut 檢查實際通過，才可稱為此 candidate 的 local in-process AC4／AC6 證據。

## In Scope

- `runCareerContinuationDiagnostic()` 對 source capture 一次、encode 一次，使用同一 sealed bytes。
- 增加 receipt 私有、互斥、one-use 的 `CareerRestoreTarget` binding。Detached model 建立後、發出 restore permit 或修改 owner 前，綁定 root/model/original lineage、source frame/stamp、exact bytes digest/length、candidate、CareerId、N→N+1、nonce 與 issuing thread。
- 在 decoded owners 覆寫 source projections 前保留 E3C.4–E3C.7 需要的 raw evidence：slot 2、slot 16、slot 3 derived presence 與 AC6 source links。
- 同一 target 使用既有 `CareerDetachedRestorePermit`、restore 順序與 readbacks，通過所有 scopes、29 個 owner readbacks、`rootOwners.isComplete()`、AC6 shared cut、terminal/latch 與 diagnostic seal。
- receipt 在 restore 開始前及既有 pre-seal gate 檢查仍指向同一 root、model、lineage、source cut、candidate、bytes 與 thread。
- 成功／失敗均 revoke、清 byte material／staging、close 同一 candidate；私有 cleanup chain 保留 primary failure 與 suppressed cleanup failures，越過公開 diagnostic 邊界前統一安全映射，不暴露原 message、cause 或 suppressed details。`Error` 以新建、無 cause/suppressed 的固定訊息 fatal wrapper 表示，保留 `VirtualMachineError`／`ThreadDeath` 類別。

## E3C.4–E3C.7 Gate Crosswalk

| 既有 gate | 同一 target 的等價證據 |
|---|---|
| E3C.4：37-slot、terminal、lifecycle | 同一 decoded envelope 使用既有 source-bound scopes、實際 readbacks、aggregate completeness 與 terminal readback。Structural ledger 不代替這些證據。 |
| E3C.4：slot 0／1／10／12 與執行邊界 | 保留 projection、player inference、Retail config、disabled Event/News policy 的 restore/readback；slot 0／8／9 不成為 active producer，News 不啟用。 |
| E3C.4：slot 2／3 與 terminal | decoded install 前保存 raw slot 2／3 evidence；保留 PlayerResearch identity/staging 與 slot 3 source-derived presence。Terminal 在其他 gates 通過後於同一 target readback。 |
| E3C.5：origin-byte seal | 同一 receipt one-use 綁定唯一 `CareerRestoreTarget`；exact bytes、digest、source cut、thread 不變，source 不重編碼。 |
| E3C.6：same-bytes required links | AC6 shared-cut/required-link 比對作用於已綁 receipt 的 target；slot 3 由 raw source 推導，未知／不一致即拒絕。 |
| E3C.7：slot 16／slot 2 staging | 使用保留的 raw pacing 與 immutable PlayerResearch snapshot 對照同一 decoded target；不讀取 receipt 後 mutable active sequence。 |

若任一列無法映射到同一 target 的實際檢查，或 raw source evidence 在覆寫時沒有先保留，停止實作；不得先移除 bytes path，也不得用 slot count、enum 或 hash 代替證據。

## Out of Scope

- 不開 Career save/load、repository/storage I/O、publication、producer admission、scheduler、tick/RNG、News、UI 或 gameplay execution。
- 不完成 global source all-owner completeness、`EXACT_CHECKPOINT`、durable save、`COMMIT_UNKNOWN` recovery、N→M+1 rebase 或 atomic publication。
- Global coverage 維持 `UNKNOWN_UNPROVEN`；`CareerStorageCapability` 維持 `UNSUPPORTED`。Detached aggregate 完整只表示該 target 組裝完成，不證明 source history 完整。

## Architecture Decision Reference

[E3B ADR E3C.8 Single-Target Same-Bytes Source-Bound Candidate](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c8-single-target-same-bytes-source-bound-candidate)，`ADOPTED_WITH_GATES`。

## Dependencies

- E3C.4、E3C.5、E3C.6、E3C.7。
- 固定 manifest/schema、128 MiB encoded／256 MiB decoded 限制、AFTER_MARKET／1,200-tick cut、checked N→N+1 與既有 permit／lock order。
- 同一 `CareerRawContinuationCandidateFrame`、typed envelope、exact bytes receipt、`CareerRestoreTarget` 與 `CareerDetachedRestorePermit`。

## Affected Modules／Files／Contracts

- Runtime：`StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`；僅 private receipt binding、`createCareerRestoreTarget()` 與受控 diagnostic orchestration。
- 文件：本 Phase、E3B ADR、`docs/architecture/gaps.md`、E1–E4 進度索引。
- 不改 public method signature、owner DTO/schema、permit 語義或 lock order；公開診斷錯誤投影依本 ADR 的後續 Career diagnostic failure boundary addendum。

## Acceptance Criteria

1. Diagnostic 只建一個 `CareerRestoreTarget`；不建 `CareerBytesDecodedRestoreTarget` 再由第二 target 背書。Source envelope 只 encode 一次。
2. Receipt 對 `CareerRestoreTarget` 的 binding 互斥、one-use，且在任何 restore permit／owner mutation 前完成；不回退 bytes target branch。
3. Raw slot 2、slot 16、slot 3 derived presence 與 AC6 source links 在 decoded install 前保留，並與同一 bytes target 的 decoded values/readbacks 對照；來源缺失即 fail closed。
4. E3C.4–E3C.7 crosswalk 每項均對到同一 target 的實際 restore scope、readback 或 shared helper；不以 marker count 推論 gate 完成。
5. Same target 通過 all restore scopes、29 個 readbacks、aggregate completeness、AC6 shared-cut、terminal/latch 與 diagnostic seal。Unknown、mismatch、stale receipt、wrong thread 或 replay 均拒絕。
6. Success/failure 均 revoke、清理並 close 同一 candidate；model 與 mutable owner reference 不得逸出。
7. 只有 source-bound checks 全部實際通過時，文件才可稱該 cut 的 local in-process AC4／AC6 evidence；不得宣稱 parent AC4／AC6、global source coverage、checkpoint、存讀、發布或可玩續接完成。
8. Public diagnostic 對 RuntimeException 只回固定安全訊息的新 `IllegalStateException`；若 primary/cause/suppressed graph 含 Error，改回固定安全訊息、無 cause/suppressed 的 fatal wrapper，保留 `VirtualMachineError`／`ThreadDeath` 類別，不外洩原 throwable。

## Test Strategy／Expected Evidence

- 不新增或執行測試，不執行 diagnostic。
- 一次 `mvn -q -DskipTests compile` 與一次獨立窄幅 review。
- 提供 same-target gate crosswalk、receipt/target identity binding、cleanup、scope、compile 與 review 結果。Compile／source review 不證明 diagnostic 動態成功。

## Implementation Result（2026-12-02）

- Diagnostic 已改為單一 `CareerRestoreTarget`，同一份 sealed bytes 由 receipt one-use 綁定；source capture 只 encode 一次。原始 slot 2、slot 16、slot 3 decoded source values、archive/link、activity 與 quote-depth/query inputs 在 decoded install 前保存並作純值對照。
- 同一 target 沿用 source-bound restore scopes、29 項 readbacks、aggregate、AC6 shared-cut、terminal/latch 與 diagnostic seal；任何未知／不符仍 fail closed。沒有宣稱完整 global source coverage 或已成功執行 diagnostic。
- 公開錯誤依後續 ADR addendum 安全映射：一般 failure 回固定訊息、無 cause／suppressed 的新 `IllegalStateException`；含 `Error` 的 failure graph 轉成無原始 throwable 的 fatal 表示，保留 VM fatal／ThreadDeath 類別。私有 cleanup chain 仍保留 primary 與 suppressed failures。
- 最後一次 `mvn -q -DskipTests compile` exit 0；獨立窄幅複審 `PASS_WITH_RESIDUAL`，無未解 P0/P1。沒有執行 tests 或 diagnostic。
- 殘餘：diagnostic 正向動態路徑、malformed bytes、permit misuse/replay、partial failure cleanup、鎖交錯與安全 wrapper 資源耗盡情境未驗證；`GameSessionRuntime.java` 在此工作樹未追蹤，沒有可歸屬的 pre-change Git diff。
- 邊界：candidate 即使完成 detached aggregate 也不代表 global source history complete；coverage 維持 `UNKNOWN_UNPROVEN`、seal `ORIGIN_BOUND_BUT_INCOMPLETE`、`CareerStorageCapability=UNSUPPORTED`。Career save/load、publish、producer admission 與可玩重啟仍關閉。

## Risks

- 未保存 raw source，就會讓 candidate 用 decoded values 自證。
- 保留兩個 target 互相背書，會重現不同 candidate 的 identity gap。
- 將 `rootOwners.isComplete()` 誤作 global source completeness，或把局部證據升格為 checkpoint。
- 未跑 diagnostic，正向動態路徑、失敗清理與競態仍未驗證。

## Rollback

移除 E3C.8 receipt branch 與 single-target diagnostic wiring，恢復 E3C.7 bytes-first sequence。保留 E3C.4–E3C.7 程式與 gates、E3C.5 seal、source-bound restore、schema 與資料；不改寫 active Career。

## Open Questions／Stop Conditions

沒有待決產品參數。若任何 E3C.4–E3C.7 gate 無法映射到同一 target、raw slot 2／16／3 或 links 無法於覆寫前保存，或 receipt binding 需要改 public permit／lock order／owner contract，停止並交 Architect 裁定。Global coverage、external bytes、storage durability／COMMIT_UNKNOWN、N→M+1、producer release 與 publication 另需決策。

## Implementer Boundary

僅修改 private runtime receipt／單一 candidate orchestration 與指定文件。先完成 gate crosswalk，再移除舊 diagnostic 接線；未映射 gate 保留並停止。不得變更 schema、public API、資料與其他玩法系統。
