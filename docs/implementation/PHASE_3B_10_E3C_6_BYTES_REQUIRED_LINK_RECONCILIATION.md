# Phase 3B.10 E3C.6：同一 bytes candidate 必要連結對帳

## Phase ID 與狀態

`E3C.6-BYTES-REQUIRED-LINK-RECONCILIATION` — `DONE_WITH_RESIDUAL_RISK`；依 E3B ADR E3C.6 addendum `ADOPTED_WITH_GATES`。

## Goal

在 E3C.5 seal 所綁的同一份 canonical bytes 與 E3C.4 candidate 上，對照目前可驗證的 AC4 owner readback 與 AC6 必要來源連結，產生私有 one-use 證據 `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE`。

## In Scope

- 讓同一受控診斷入口把 origin receipt、trusted source frame、exact bytes 與唯一 bytes candidate 綁在同一 validation cut。
- 在 candidate 結構完成及 authority revoke 前，對目前可由 bytes target 直接驗證的 AC4 readback 和 AC6 links 執行對帳；或使用受限、不可再寫入的 `VALIDATING` lifecycle。
- 對帳 PlayerResearch／public-intelligence journal quarantine、36I tick-input projection、36J.1 activity、36J.2 quote/depth 與 query owners、Player LIMIT／trade links、L1 preview/cache、Kevin／Retail delivery links；重用現有純比較邏輯。
- Slot 3 committed-source presence 仍須以 trusted source／archive 證據推導，再與 encoded assertion 及 quarantine journal 三方比對；證據不足即 unknown 並拒絕本次對帳。
- 將結果綁定 source/cut/bytes identity、candidate、CareerId、source N、target N+1、quarantine identities、既有 readback ledger、thread 與 one-use lifecycle。
- 更新本 Phase、E3B ADR、`gaps.md` 與 E1–E4 進度索引。

## Out of Scope

- 不把 37-slot／terminal structural ledger 等同 source-bound AC4 的 29 組 readback 或 `rootOwners.isComplete()`。
- 不宣稱完整 AC4、AC6、all-owner completeness、trusted checkpoint 或可玩續接；依賴 trusted lineage／complete aggregate 的項目保持 pending。
- 不提升 `UNKNOWN_UNPROVEN` coverage、`ORIGIN_BOUND_BUT_INCOMPLETE` seal 或 `DECODED_UNTRUSTED` candidate 狀態。
- 不做 I/O、repository、storage、schema、publish、producer admission、tick、RNG、News、UI 或 N→M+1 rebasing。

## Architecture Decision Reference

[E3C.6 同一 bytes candidate 對帳 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c6-same-bytes-required-link-reconciliation)，`ADOPTED_WITH_GATES`。既有 source-bound coordinator、permits、AC4／AC6 gate 順序與 publication boundary 不變。

## Dependencies

- E3C.4 private 37-owner＋terminal bytes candidate；E3C.5 one-use origin-to-exact-bytes seal。
- Existing source-derived AC4／AC6 comparison logic and 36I／36J source evidence.
- Source generation N、checked target N+1、AFTER_MARKET／1,200-tick capture cut.

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：bytes candidate lifecycle, same-candidate validator, private preview child/receipt and controlled diagnostic caller.
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java` only if a narrow bytes-only preview seam is required; preserve the existing source-bound preview API and permit.
- `docs/architecture/adr-career-exact-continuation-e3b.md`, `docs/architecture/gaps.md`, E1–E4 progress index and this Phase.

## Acceptance Criteria

1. 只驗證 E3C.5 同一 sealed bytes 所建立的同一 candidate；不得另建 candidate、重新 encode source 或借另一個 target 的結果背書。
2. Validation child 私有且 one-use，綁定原始 source frame/cut、exact bytes receipt、candidate、source N／target N+1、quarantined notebook/journal、既有 readbacks 與 issuing thread；錯誤執行緒、target、cut 或重放一律 fail closed。
3. 逐項核對此 candidate 實際可驗證的 bytes-side owner readback markers 與 AC6 required links。29 個 marker 只代表 bytes candidate 的 raw owner readback；source-bound `IDENTITY_DAY` root pacing 與 `PLAYER_RESEARCH_FULL` lineage／aggregate 證明仍 pending，不得稱為完整 AC4。Lineage／完整 aggregate 相依項目明確保留 pending；不安裝 quarantine、不合成 lineage。
4. 重用 source-bound shared-cut reconciliation 的可比較邏輯；不得削弱其既有驗證。Slot 3 committed-source presence 必須由可信 source／archive 推導後，與 bytes assertion 和 quarantine journal 相同；缺證據即停止。
5. 對帳完成前 candidate 保持不可發布；只有對帳成功才可在 private scope 內標記 structural completion並發出 `SAME_BYTES_REQUIRED_LINKS_RECONCILED_BUT_INCOMPLETE` 證據。失敗必須 revoke child、清 quarantine 並 close candidate。
6. 結果不改變 `DECODED_UNTRUSTED`、`UNKNOWN_UNPROVEN`、`ORIGIN_BOUND_BUT_INCOMPLETE`；`CareerStorageCapability=UNSUPPORTED`，不開 save/load、repository、publish、producer 或 Career News。

## Test Strategy / Expected Evidence

依目前方向不新增或執行測試，也不執行 diagnostic。於 `StockMainAction/` 完成 production compile，並完成一次獨立窄幅 review。提供 AC 對照、same-candidate identity、authority/revoke/cleanup、source-bound preservation 證據；不得以 compile 宣稱動態對帳成功。

## Implementation Closeout（2026-12-02）

- **AC1–AC2：** 唯一診斷入口把 E3C.5 receipt、trusted source、解碼 cut、N→N+1 candidate 與 issuing thread 綁定；來源 envelope 只在入口編碼一次。bytes candidate 先進 `VALIDATING`，其 36I／36J 核對只接受與 candidate cut 同一參照、且 receipt 綁定的資料。
- **AC3–AC4：** 完成 29 個 bytes-side owner readback markers 和目前可比的研究、LIMIT／trade、journal preview、36I／36J.1／36J.2、L1、Kevin／Retail 連結核對。Slot 3 bit 由 trusted source 推導，與 encoded bit 及 quarantined journal preview 一致；原 source-bound wrapper 保留原參照檢查。root pacing、trusted lineage 與完整 aggregate 仍 pending。
- **AC5–AC6：** required-link 證據只在核對通過後發出，candidate 仍是 `DECODED_UNTRUSTED`；失敗路徑 revoke authority 並關閉 candidate、清除 quarantine。Coverage、seal 與 `CareerStorageCapability=UNSUPPORTED` 未改變。
- **驗證：** 最後 `mvn -q -DskipTests compile` exit 0；獨立窄幅複審 `PASS_WITH_RESIDUAL`，無未解 P0／P1。依 Phase 不執行測試或 diagnostic。複審曾抓到兩個必然失敗的 P1（跨型別 stamp 比較、decoded cut 參照錯配）並已修正；slot 14／15 mapping 也已修正。
- **Git／Residual：** `GameSessionRuntime.java` 在目前工作樹是未追蹤檔，沒有可用的 pre-change Git diff；窄幅複審以 Phase／ADR 和既有 source-bound 呼叫鏈對照。動態正向路徑、競態交錯、失敗清理與成本尚未執行驗證；這個診斷仍不代表可存檔、跨程序續玩或完整 AC4／AC6。

## Risks

- 將可驗證子集誤標為完整 AC4／AC6 是主要風險。
- 把 decoded committed-source bit 當來源真相會破壞 E3B.34-S 信任邊界。
- preview 若離開 journal／notebook quarantine，會錯誤升格 candidate 權限。

## Rollback

移除 E3C.6 private validation child／receipt、same-candidate reconciliation 及受控診斷接線；保留 E3C.5 seal、E3C.4 bytes builder 與既有 source-bound AC4／AC6 路徑。不得改動存檔或資料。

## Open Questions / Stop Conditions

無待決產品參數。任何必需比較為 unknown/mismatch、slot-3 trusted derivation 缺失、必須重播 tick/RNG、釋出 quarantine、改 generation 語義或增加公開 model alias 時，停止並保留 pending gate；不得猜測補值。

## Implementer Boundary

僅實作上述 private runtime validation 與必要 journal read-only preview seam及文件。不得改 public API、source-bound permits、wire/schema、storage/repository、publish、producer admission、News 或 UI。
