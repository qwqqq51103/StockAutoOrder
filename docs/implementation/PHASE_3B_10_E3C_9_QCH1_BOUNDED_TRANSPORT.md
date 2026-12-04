# Phase 3B.10 E3C.9：QCH1 bounded transport codec

## Phase ID 與狀態

`E3C.9-QCH1-BOUNDED-TRANSPORT` — `DONE_WITH_RESIDUAL_RISK`。

這是已採納 QCH1 framing 的獨立 codec 基礎切片。它不代表任何 owner 已遷移，也不代表 30 日容量通過。

### Implementation Progress

- Standalone codec 與 focused tests 已完成；加入多個連續短 RAW blocks 與結構有效 DEFLATE slice trailing-byte 的負向 coverage，並讓一般 continuation diagnostic 跳過僅供容量報告使用的壓縮掃描。複審要求的聚焦重跑 `mvn "-Dtest=CareerQch1BoundedContainerCodecTest" test` 通過 6/6；production sources 已編譯，test sources 本次重新編譯。
- 獨立 Reviewer 首輪指出的 P2（缺少結構有效 DEFLATE slice trailing-byte 負向測試）已修補；窄幅 re-review `PASS`，無未解 P0/P1/P2/P3。
- 未跑 seed 9361 或完整 Maven suite；沒有 owner schema、production writer 或 Career gameplay behavior 變更。

## Goal

實作可重用的 QCH1 bounded block encode/decode，嚴格驗證索引、長度、壓縮資料、CRC 與尾端，並在 decoded candidate 生命週期內保留原始 immutable container bytes。

## Architecture Decision Reference

[E3B exact-continuation ADR：E3C.9 slot-9 query/live compression and continuation](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c9-slot-9-query-live-compression-and-continuation)，Decision 6–9，`ADOPTED_WITH_GATES`。

## Dependencies

- Stage 1 same-cut six-component sizing screen completed in [E3C.9 live-compression Phase](PHASE_3B_10_E3C_9_SLOT9_QUERY_LIVE_COMPACT_CONTINUATION.md)。
- Java 17 raw DEFLATE、64 KiB 最大 block、CRC-32 與 QCH1 header/directory/block framing 已由 ADR 採納。

## In Scope

- 建立 standalone `CareerQch1BoundedContainerCodec`，提供 whole-byte-array encode 與 strict decode，container 上限使用 Career 現行 128 MiB encoded limit。
- 64 KiB raw block；RAW／raw-DEFLATE (`nowrap`, level 9, `DEFAULT_STRATEGY`, 無 preset dictionary)；只在 compressed output 嚴格較短時使用 DEFLATE，同長用 RAW。
- 20-byte big-endian header、16-byte/block directory、17-byte block header、IEEE CRC-32、checked size/offset arithmetic。
- Decode 回傳私有擁有的原始 container copy 與 raw bytes；提供 exact original-byte re-emit；close 時清除兩份內部陣列。
- 只新增 focused round-trip 與 malformed-container 測試。
- 保留既有 capacity-report seam 作為明確 opt-in；一般公開 continuation diagnostic 不執行容量壓縮掃描。

## Out of Scope

- 不接任何 37-owner writer/reader、live query source、snapshot、typed-envelope schema 或 projection。
- 不修改 Career retention、query pinning、交易、帳務、restore authority、storage capability、repository、durability、publish 或 UI。
- 不宣稱 whole-payload byte-array helper 可用於 owner live capture；未來 owner 串流／cursor/尾端寫入須另有 schema 與生命週期決策。
- 不新增全域 decoded-object/JVM heap 上限，也不猜測 Deflater/Inflater native memory 精確 bytes。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/career/CareerQch1BoundedContainerCodec.java`
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`（一般診斷略過 opt-in 容量掃描）
- `StockMainAction/src/test/java/StockMainAction/persistence/career/CareerQch1BoundedContainerCodecTest.java`
- 本 Phase 文件。

## Acceptance Criteria

1. Header、directory、block body 完整遵守 ADR QCH1 v1 欄位與 big-endian 規則；block raw ranges 與 body offsets 連續、無 gap/overlap。
2. Empty payload 只接受零 raw length、零 block、空 body；非空 block raw 長度為 1..65,536，解碼可接受多個連續短 block。Block count、raw length、encoded length、offset 與 final container size 在任何依賴大小的配置前先做 checked validation。
3. RAW 長度須等於 raw length；DEFLATE 長度須嚴格較短且大於 0。Inflater 必須完整結束、無 dictionary、輸出長度精確、該 block 壓縮 slice 無 trailing bytes；最後拒絕整體 trailing data。
4. 每個 block 的 CRC-32 驗證 raw bytes；CRC mismatch、未知 version/mode、截斷、索引錯誤與超限皆 fail closed。
5. Decode 不保留呼叫者 mutable array alias；open decoded object 可重送原始 container 的完全相同 bytes，close 後 raw/container 內部陣列清零且操作拒絕。
6. focused tests 覆蓋空、multi-block RAW/DEFLATE、任意連續短 RAW blocks、結構有效但 DEFLATE slice 帶尾端 byte、exact re-emit、CRC、directory、version、截斷與 trailing-data 路徑；Career continuation 行為保持不變。

## Test Strategy／Expected Evidence

- `mvn -q -DskipTests test-compile`
- `mvn -q "-Dtest=CareerQch1BoundedContainerCodecTest" test`
- 不跑 seed 9361、整套 Maven tests 或 native UI。

## Risks／Rollback

- Whole-byte-array helper 同時保留輸入、輸出與 decoder 私有 copy；這些是明示的 byte-array API 成本，不是 256 MiB aggregate lifecycle gate。
- JDK raw-DEFLATE output 不承諾跨 JDK byte-canonical；exact re-emit 依賴 decoder 保留的原 container bytes。
- Rollback 可移除 standalone codec/test/Phase 文件，並還原一般 diagnostic 對 capacity scan 的分流；它沒有接到任何 Career runtime owner，沒有已發布的新格式資料。

## Review Gate／Residual Risk

- 2026-12-04 獨立窄幅 review `PASS`；結構有效 DEFLATE trailing-byte 測試補上後，AC3 相關 P2 已關閉。未解 P0/P1/P2/P3：0。
- `GameSessionRuntime.java` 為既存 untracked 工作檔，Git 沒有 base-to-worktree diff。Review 以明確 dispatch hunk 檢查本次變更；此差異歸屬限制記為 residual，不阻擋 codec AC。

## Open Questions／Stop Conditions

- 若 future owner integration 需要免複製 ownership transfer、streaming writer、cursor decode 或 owner-local reservation/accounting，須在對應 owner ADR/Phase 明訂後再實作。
- 不因這個 codec 的 round-trip 結果宣稱 owner lifecycle、30 日容量或 Career save/load 已通過。

## Implementer Boundary

只實作 standalone QCH1 codec、既有容量報告入口的診斷分流與本 Phase focused tests。不要修改 owner schema、source ownership、Career gameplay behavior 或 UI。
