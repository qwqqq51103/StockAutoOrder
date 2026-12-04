# Phase 3B.10 E3C.9：slot-9 quote/depth 無損緊湊表示

## Phase ID 與狀態

`E3C.9-SLOT9-QUOTE-DEPTH-COMPACT` — `DONE_WITH_RESIDUAL_RISK`；依 [slot-9 quote/depth compact ADR addendum](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-quote-depth-lossless-compact-representation)，`ADOPTED_WITH_GATES`。核心實作、指定窄驗證與獨立 re-review 已完成；無未解 P0/P1。

## Goal

將 Career quote/depth raw rows、facts、retail depth 與 activity kinds 改為不可變 primitive columns 與完整值共享表；codec、quarantined restore 與 source projection 全程保持 compact。

保留每筆來源 sequence、值、順序、summary、引用與精確來源位置。此 Phase 不宣稱 30 日容量或 Career 存讀已完成。

## Architecture Decision Reference

- [E3B ADR：E3C.9 slot-9 quote/depth lossless compact representation](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3c9-slot-9-quote-depth-lossless-compact-representation)。
- [E3B.36J.2R：quote/depth 摘要資格與 raw pinning](../architecture/adr-career-exact-continuation-e3b.md#reopen-addendum-e3b36j2r-career-slot-9-rawsummary-retention)。

## Dependencies

- 已完成 slot-9 query SoA 與 bounded nested decode；延續現有 query bytes slice decode 和計費邊界。
- E3C.8 同 bytes source-bound candidate 與 quarantined restore lifecycle。
- 已採納的 30 trading-day 詳細資料、60 logical tick 合資格摘要、128 MiB encoded／256 MiB decoded 上限。
- seed `9361` 兩日切面目前 slot-9 logical decode budget 為 81,776,590 bytes，其中 query SoA 為 68,998,866 bytes、緊湊 quote/depth 與 outer state 為 12,777,724 bytes；這不是 30 日容量或 JVM peak heap 證明。

## Implementation Progress

- Snapshot 以明確 `sequence: long` row 欄位、固定 enum codes、activity-kind offsets/vector，以及按首次使用順序建立的 lifecycle stamp／display 欄位表保存資料。Fact-level 與 retail-depth levels 分成獨立 primitive vectors；Double 欄位以 raw bits 比較；舊讀取 API 改為 lazy immutable views。
- Slot-9 schema revision 5 直接寫入共享表與 compact columns；decoder 依 `align8(32 + width × count)` 在配置前計入每組 primitive arrays、wrapper、table references 與 canonical lookup scratch；完成序號、索引、offset、固定 enum code 與 canonical first-use 驗證後才開始 nested query decode。舊 schema 4 fail closed。
- Quarantined owner 保留解碼後的 compact snapshot 並逐欄比較兩份 compact storage；projection 已移除全量 records 清單及 sequence Map。slot-9 owner revision 為 6、typed codec revision 為 5、projection mapping revision 為 5。
- `mvn -q -DskipTests compile` 通過。`CareerOrderBookQuoteDepthHistoryCompactCodecTest` 通過 1/1，涵蓋 raw/summary round-trip、same encoding、舊 schema、count/index/offset/enum/canonical/sequence 錯誤、truncated/trailing 與低預算拒絕。
- 新增 scratch-only budget boundary focused test 通過 1/1：20,000 筆唯一 display 使 validation scratch 高於 nested-query cost；測試用 binary search 找到 minimum accepted budget，確認少 1 byte fail closed、足額可逐列 round-trip。
- 固定 seed `9361` 兩日 continuation diagnostic 通過 1/1（92.325 秒）；nested query encoded copy 為 0，logical decoded-budget 為 81,776,590 bytes（nested query 68,998,866；quote/depth 與 outer state 12,777,724）。此前物件 identity 比對缺陷已修正並通過同一 continuation gate。
- 未跑 full Maven suite；此結果不證明 30 日容量、JVM peak heap、其他 owner 完整度、durability 或 Career storage。
- 獨立 re-review 確認 per-array/table/wrapper 計費、validation scratch reserve/release、nested query 剩餘預算順序與新 boundary test；無未解 P0/P1/P2。兩日 diagnostic 與 full Maven suite 未為此 test-only change 重跑。

## Acceptance Criteria 結果

1. **PASS** — compact raw/summary sequence、activity links、query-pinned rows 以固定 seed continuation 與 compact round-trip 對帳；舊 schema 與 malformed coverage fail closed。
2. **PASS** — source、decoded payload、quarantined owner 與 projection 保持 compact，並保留既有 source identity／receipt 綁定；獨立 re-review 未發現 P0/P1。
3. **PASS** — count/index/offset/enum/canonical/truncation/trailing/低預算 rejection 與 scratch-only minimum-budget boundary 均有 focused coverage。
4. **PASS** — seed `9361` 兩日切面最新已量測 logical decoded budget 為 81,776,590 bytes；最後的保守 scratch allowance 調整另由 focused codec test 覆蓋。數字只代表該兩日切面。
5. **PASS（範圍界線）** — 本 Phase 未宣稱 30 日或全 envelope 容量通過；完整 37-owner frame 仍是 parent Phase 的開放 gate。

## In Scope

1. 在 detached snapshot 建立 raw-row、stamp、display、facts vector、retail-depth vector、activity-kind offset 等 immutable columns/table。
2. 只按首次使用順序建立 canonical entries；hash 僅定位候選，所有欄位（含 double raw bits）仍須完整比較。
3. 保留 summary 欄位、現行摘要資格與每筆 activity link；不擴大摘要範圍。
4. 保留 snapshot 現有不可變讀取 API；codec、validator、source readback 使用 compact cursor，不建立全量 row/list object graph。
5. 讓 quarantined owner 持有 compact snapshot；不得把 snapshot rows `addAll` 回完整物件清單。
6. 改造 `CareerQuoteDepthHistoryRestoreProjection`，移除完整 `records()` list 與 `Map<Long, QuoteDepthRecord>` 複本；依原 source position 與欄位值逐筆核對。
7. 保留 source root、snapshot、capture cut、receipt、sealed bytes、target、generation、thread 身分綁定；值相等或 hash 不能取代權威身分。
8. 依新 schema 進行 checked budget accounting；超限保持 fail closed。

## Out of Scope

- 改 live writer、撮合、查詢行為、鎖序或 Legacy/Sandbox 行為。
- 改保留天數、summary cadence／資格、raw pinning 或 byte limits。
- 改 query-history SoA、外層 envelope 或 37-slot manifest。
- Windows durability、repository I/O、`COMMIT_UNKNOWN`、atomic publication、producer release/rebase、Career 存讀啟用或 UI。
- 宣稱全 37-owner frame 的 30 日容量通過。

## Affected Modules／Files／Contracts

- `CareerOrderBookQuoteDepthHistorySnapshot.java`：compact columns、canonical tables、欄位驗證、lazy read API、sequence lookup。
- `CareerOrderBookQuoteDepthHistoryOwner.java`：snapshot capture、quarantined restore、exact readback 和 mutation rejection；live writer 不變。
- `CareerOrderBookQuoteDepthHistoryBinaryCodec.java`：新 schema、直接欄位編解碼、budget 與 fail-closed 驗證。
- `GameSessionRuntime.java`：projection 改用 compact cursor／sequence lookup，不複製完整清單或 Map；保留 source binding。
- `CareerTypedEnvelope.java`、`CareerTypedOwnerCodecRegistry.java`：slot-9 typed revision routing。
- slot-9 budget report、`model/core` 與 `persistence/session` focused tests。
- 對應 ADR、Phase 與 `docs/architecture/gaps.md`。

## Acceptance Criteria

1. Raw rows、summary segments 與 activity links 共同覆蓋 source prefix，無 gap／overlap；sequence/high-water、activity range 與 stamp 順序完全一致。
2. Raw sequence、lifecycle stamp、operation、activity kinds、quote raw bits、tick-size availability/value、兩側 facts/visible depth、retail depth 的值、順序與重複項均可 exact round-trip。
3. Shared tables 只合併完整值相同的項目；canonical first-use、offset、index、enum、count 與 checked arithmetic 在配置前驗證。
4. Query references 只可解析到 raw quote/depth row；被引用來源不得變成 summary。
5. Quarantined restore 保持 compact immutable data；不做全量 `addAll`／`List.copyOf` 展開。Source position readback 逐欄精確比較，且保留 root/cut/receipt/target/generation/thread 綁定。
6. Projection 不建立全量 row List 或 sequence Map；source join 透過 compact lookup/cursor 完成。
7. 舊 slot-9 schema fail closed；新 slot-9 schema 保持 outer envelope 和 manifest 不變。
8. seed `9361` 第二日 AFTER_MARKET capture、encode/decode、quarantined restore/readback 與既有 continuation diagnostic 通過；輸出元件與 slot-9 總額且不超過既有上限。
9. 代表性 malformed count/offset/index/enum/canonical/sequence、truncated/trailing 與 over-budget payload 均 fail closed，不發布 target、不核發 checkpoint。
10. 若兩日 fixture 超出任一既有上限，保持 fail closed；不得改 retention／limits，也不得宣稱 30 日容量通過。

## Test Strategy／Expected Evidence

- 小型 snapshot/codec checks：重複與空 vectors、raw double bits、activity ordering、canonical tables，以及一組結構錯誤與 over-budget 負向案例。
- Owner/projection focused check：compact retention、source position readback、mutation rejection 與身分綁定。
- 固定 seed `9361` 兩日同 bytes continuation diagnostic 僅在實作穩定後跑一次；不跑 full Maven suite。
- Production compile、`git diff --check` 與獨立窄幅 review。
- 30 日容量只在完整 37-owner frame 的指定 30 日 workload 下另行驗收；slot-9 結果不代表其他 owner 或 JVM peak heap。

## Risks

- Canonical table/index 錯置會讓值掛到錯誤 source sequence。
- Snapshot 內部流程若仍由 `records()`／`activityLinks()` 全量展開，會抵銷 compact 效益。
- Summary links 必須保留每個來源 identity，不能因 display row compact 而省略。
- 兩日 slot-9 通過不代表 30 日、全體 owners 或 JVM peak heap 可接受。

## Rollback

停用新 slot-9 compact capture／codec／quarantined restore 路徑並保持 fail closed；舊 schema 不由新 decoder 解讀。不得截斷、重寫或搬移 live history；Career storage 維持 `UNSUPPORTED`。

## Open Questions／Stop Conditions

- Summary activity links 沿用既有欄位與語義，不擴大摘要規則。
- 30 日 full-frame 容量仍未證明；本 Phase 不得把 slot-9 局部結果升格為全域容量結論。
- 若 source position identity、current lock/receipt binding 或 query pin 無法在 compact cursor 上維持，停止該部分，不可退化成僅以值相等或 hash 信任來源。

## Implementer Boundary

只修改上述 detached slot-9 compact representation、codec、quarantined owner、source projection、focused tests 與對應文件。不改 live writer、產品數值、其他 owner、durability、storage、publication 或 UI。
