# Phase 3B.10 E3B.36L-R — Bytes Slot 3 Public-Intelligence Restore

**Phase ID:** `E3B.36L-R.BYTES-PUBLIC-INTELLIGENCE-RESTORE-1`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`

## Goal

在既有 private bytes diagnostic 中，從同一份 canonical envelope 解碼 slot 3 public-intelligence owner，完成 owner revision 8／codec schema 2 的隔離重建與完整讀回。新增 committed-source presence 只代表編碼輸入 assertion，不提供來源信任或可執行續接。

## In Scope

- 將 `careerCommittedSourceState != null` 在現有 journal synchronized capture cut 中記入 slot 3 snapshot revision 8／binary codec schema 2。
- Source-bound restore 保留 E3B.34-S 原 trusted proof，並核對推導 presence 與 revision-8 欄位一致。
- Bytes diagnostic 從 slot 3 取得 `DecodedValues`，使用獨立 one-use bytes authority、slot-9 quote/depth source bridge 與完整 readback，將 journal 只放進 bytes target private quarantine。
- 更新本 Phase、E3B ADR closeout、`docs/architecture/gaps.md` 與 E1–E4 進度索引。

## Out of Scope

- 將 journal 安裝至 shared aggregate／model、建立 lineage、取得 `TRUSTED_FACTORY` 信任，或讓 bytes assertion 影響 `isComplete()`。
- Slot 0／1／10／12、AC6/all-owner、terminal restore、Career storage、save/load、seal、publish、tick、commit、scheduler、可玩續接、Legacy／Sandbox 或 UI。
- 以 archive high-water、transition count 或其他 owner 推導 committed-source presence；自動遷移 revision 7；新增或執行測試。

## Architecture Decision Reference

- [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3b34-s-slot-3-presence-assertion-for-private-bytes-restore) 的 `ADOPTED_WITH_GATES` reopen addendum。
- 沿用 [E3B.34-S](../architecture/adr-career-exact-continuation-e3b.md) 的 source-bound trusted proof。bytes assertion 不取代或減少該證明。

## Dependencies

- 同一 canonical revision-3 envelope 與 isolated `RESTORING` candidate。
- 已完成 identity/day、slot 17 daily-close summary、slot 2 PlayerResearch quarantine、slot 5/6 accounts/order book、slots 8/9 activity/depth projection/query、slots 4/7/36 transaction-history prerequisites。
- AFTER_MARKET、1,200 trading ticks、同一 CareerId／capture stamp 與 checked source generation N → target generation N+1。
- Slots 0／1 不需安裝；slot 2 只確認 quarantine readback 已完成，不授予 notebook 存取。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/application/intelligence/CareerPublicIntelligenceOwnerSnapshot.java`：revision 8、raw presence 欄位與 `DecodedValues` DTO component。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`：capture 原值、source-bound proof 比對、detached restore 完整 presence readback。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/CareerPublicIntelligenceOwnerSnapshotBinaryCodec.java`：schema 2 canonical 編解碼；schema 1／revision 7 不提供 presence，exact restore fail closed。
- `StockMainAction/src/main/java/StockMainAction/model/core/CareerPublicIntelligenceQuoteDepthSourceRestoreBridge.java`：若 permit binding 需要，加入與 source-bound branch 分離的 bytes-only resolve branch。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：slot 3 cut decoding／identity gate、bytes-only issuer／permit branch、target quarantine、readback、cleanup 與 restore order。
- 本 Phase、`docs/architecture/adr-career-exact-continuation-e3b.md`、`docs/architecture/gaps.md`、`docs/implementation/PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md`。

Outer envelope revision、owner key／manifest 與其他 slot schema 維持不變。Public `DecodedValues` record 會有版本化 component 變更；不得新增公開 gameplay/model accessor 或暴露 quarantine journal。

## Acceptance Criteria

1. Trusted synchronized capture 將當下 `careerCommittedSourceState != null` 原值寫入 revision 8／schema 2；不得以其他欄位推導。Canonical boolean 與 owner stamp 不符、缺失或格式錯誤皆拒絕。Revision 7／schema 1 在 bytes exact restore 中為 UNKNOWN，必須於 target 建立／突變前拒絕，不補 false。
2. Source-bound issuer 仍完整執行 E3B.34-S trusted tick-zero bootstrap、36I、完整 archive、同 cut identity、lifecycle、thread 與 one-use authority 證明，並要求 proof 結果等於新增 presence 欄位；不符即拒絕。
3. Bytes slot 3 僅在既定前置 readback 後恢復，並核對同 envelope 的 CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick、symbol、owner kind／instance／revision／capability 與 target N+1。
4. Quote/depth bridge 綁定同一 cut、slot 9、candidate、journal、DTO、thread 與 generation；UNKNOWN reference 保持 UNKNOWN。EXACT reference 僅在完整 POST_INSTALL prefix、無 pending、Career／generation／sequence／facts／完整 retail depth 全相符時解析；缺少或衝突即拒絕。相同 reference ID 保持 alias，不同 ID 維持獨立。
5. 既有 journal restore seam 完整讀回 generation-rebased journal、L1、L2、fact-provider/cache/receipts、transition archive、presence assertion 與 source-handle aliases；來源 generation／receipt 規則依既有 seam 原樣保留。只在 one-use permit 已消耗且完整 readback 成功後記錄 bytes slot 3 完成。
6. Journal 只留在 `CareerBytesDecodedRestoreTarget` private quarantine，close 時清空；不得進 aggregate／model，bytes target 仍不完整。Source-bound 與 bytes permit 分支不可互借或偽裝。
7. 任一 decode、identity、bridge、restore、permit、readback 或 cleanup 錯誤均撤銷 authority 並丟棄 candidate；不重試局部突變，不宣稱 rollback atomicity。Source-bound 過往 gates、Legacy／Sandbox 行為不變。

## Test Strategy／Expected Evidence

依使用者方向，不新增或執行測試。只在 `StockMainAction/` 執行一次 `mvn -q -DskipTests compile`，並做一次獨立窄幅 review，確認 revision 相容邊界、source-bound proof 未減少、slot 9 reference 綁定、完整讀回、quarantine 與 cleanup。編譯不證明動態 restore 正確。

## Risks

- Raw presence 是 bytes 中可被偽造的 assertion；若流出 quarantine 會誤當來源事實。
- DTO／owner codec revision 升級會使 revision-7/schema-1 bytes 無法走本 Phase exact restore；沒有自動遷移。
- Owner seam 可能在失敗前局部突變；只保證丟棄隔離 candidate，不保證原子回滾。
- Malformed payload、錯執行緒、permit misuse、partial restore 與 cleanup failure 依 compile-only 範圍未動態驗證。

## Rollback

移除 revision-8 presence 欄位／schema-2 codec、bytes slot-3 cut／authority／bridge／quarantine／readback 與本 Phase 進度記錄，恢復 bytes diagnostic 原順序並丟棄候選。不得以舊 codec 宣稱可讀 revision-8 bytes。保留或回退 source-bound proof 時必須成組處理，不可留下只接受新 bit 的 source-bound gate。

## Open Questions／Stop Conditions

無待決玩法數值。若不能在不減少 E3B.34-S proof 的前提下實作 bytes bridge、slot 9 alias／source readback，或無法保證 journal 留在 quarantine，停止並回報，不放寬 trust／completeness gate。Compile 失敗或窄 review 發現未解 P0／P1 時不得標記 Done。

## Implementer Boundary

只完成本 Phase 列出的 slot 3 DTO／capture／codec 與 private bytes restore。不得擴大其他 owner、source-bound trusted 規則、公開 gameplay API、storage、publish、scheduler、AC6 或 UI。

## Outcome／Evidence

- Slot 3 owner revision 8／codec schema 2 在同步 capture 中保留 raw committed-source presence。Source-bound restore 仍先完成 E3B.34-S trusted proof，再與 raw 欄位比較；revision 7／schema 1 在 candidate 建立前拒絕。
- Bytes restore 接在 slot 17 與 slot 2 quarantine readback 後，使用同 cut slot 9 quote/depth source bridge。Journal、subowners、presence 與 source-reference alias 經既有 seam 完整讀回後，只留在 private quarantine，close 時先清除引用。
- `mvn -q -DskipTests compile` exit 0。獨立窄幅 review 為 `PASS_WITH_RESIDUAL`，無未解 P0/P1 或可行動 P2/P3。最後 revision 常數與 quarantine 清理次序微調在該次 compile 後完成，review 已檢查最終源碼。
- 未新增或執行測試，也未呼叫診斷入口。Malformed bytes、foreign-thread、permit misuse、partial mutation、cleanup exception 與動態 round-trip 未驗；runtime 檔案未追蹤，因此沒有 baseline diff attribution。
- 本 Phase 只完成 bytes slot-3 隔離讀回；不證明 encoded source 真實性、AC6/all-owner、storage、publication 或 playable continuation。`CareerStorageCapability` 仍 `UNSUPPORTED`。
