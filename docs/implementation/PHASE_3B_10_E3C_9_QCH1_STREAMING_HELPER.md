# Phase 3B.10 E3C.9：QCH1 streaming writer and cursor

## Phase ID 與狀態

`E3C.9-QCH1-STREAMING-HELPER` — `DONE_WITH_RESIDUAL_RISK`。

此 Phase 延伸 QCH1 v1 的 transport 能力，不連接任何 Career owner，也不代表 Career 存讀或 30 日容量通過。

### Implementation Progress

- Java-only streaming container, allocation budget interface, and focused tests are implemented. The latest `mvn "-Dtest=Qch1StreamingContainerTest" test` passed 10/10. The generated large-stream, partial-block, seek/read, exact re-emission, CRC/trailing, mutable-output-sink, terminal cursor cleanup, lease/close, borrowed-stream, frame-limit and reservation-failure cases passed.
- The generated stream case exceeded 128 MiB raw without allocating a raw-sized byte array; encoded output remained below 128 MiB and cursor seek/read reached its end.
- Independent Terra Max review and focused re-review returned `PASS`, with no unresolved P0/P1/P2 in the changed area. Residual P2 evidence gaps: writer interoperability with the existing byte-array codec, rollback after some table/payload reservations are already acquired, and borrowed-stream IOException cleanup are not directly tested.
- No seed `9361`, full Maven suite, native UI, or Career owner wiring was run. This helper remains disconnected from Career owners and proves neither owner continuation nor 30-day capacity.

## Goal

在 Java-only 共用套件提供 QCH1 v1 streaming writer 與 bounded cursor，讓 raw logical total 可大於 128 MiB，同時完整 encoded container 與 caller frame budget 不超過 128 MiB，且不配置完整 raw/decoded payload。

## Architecture Decision Reference

[E3B exact-continuation ADR：E3C.9 QCH1 bounded streaming transport addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-qch1-bounded-streaming-transport)，狀態 `ADOPTED_WITH_GATES`。

## Dependencies

- 已完成的 [QCH1 bounded transport Phase](PHASE_3B_10_E3C_9_QCH1_BOUNDED_TRANSPORT.md)，其 v1 framing、CRC、RAW/DEFLATE 規則與 byte-array API 維持相容。
- Java 17；不依賴 Career persistence 或 model package。

## In Scope

- 新增 `StockMainAction.util.qch1` 中立套件，提供 streaming writer、sealed encoded-container 與 raw cursor。
- 從 borrowed `InputStream` 逐塊讀至 EOF；writer 只保留 encoded block payloads、primitive directory/framing 與 bounded scratch，不保留完整 raw source。
- 非負 `int64 rawTotal` 可大於 128 MiB；writer 對每次新增 block 使用 checked arithmetic，完整 QCH1 container 與呼叫者提供的 frame remaining 均不得超過 128 MiB。
- Cursor 開啟前先驗完整 framing/directory；依 directory 找 raw offset，逐 block 解碼及驗 CRC 後才交付資料。任意連續 1..65,536-byte partial blocks 均合法。
- 保留實際 sealed encoded bytes；提供完全相同的 byte re-emission，不重壓縮。Writer 在完整 staging 成功前不回傳 container；`writeTo(OutputStream)` I/O error 原樣回報，輸出 destination 的 atomic commit 仍由 caller 負責。
- 由 caller 提供 owner-local allocation reservation；精確處理 array/reference growth、lease transfer/release、cursor close、scratch clear 與 Deflater/Inflater `end()`。

## Out of Scope

- 不接 37-owner writer/reader、slot-9 query/history、live source、snapshot、typed envelope、restore projection 或任何 source receipt。
- 不改 Career gameplay、storage capability、repository、durability、publish、其他 owner、交易/帳務或 UI。
- 不重跑 seed `9361`，不執行完整 Maven suite，也不宣稱 owner continuation 或 30 日 capacity 通過。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/util/qch1/`（新 Java-only streaming utility）
- `StockMainAction/src/test/java/StockMainAction/util/qch1/`（focused tests）
- 本 Phase 文件。
- 不修改既有 `CareerQch1BoundedContainerCodec` 的 package、簽章或 128 MiB raw byte-array 限制。

## Acceptance Criteria

1. Writer 輸出符合 QCH1 v1 header、directory、block header、CRC、mode 與 checked offset 規則；empty、滿 block、末 partial 與多個 partial blocks 均可處理。
2. Raw total 可超過 128 MiB；完整 encoded container 與 caller frame remaining 均將 header、directory、block headers 和 body 一併計算，超限或 arithmetic overflow 時 fail closed。
3. Writer 不配置完整 raw array；最多同時使用一個 65,536-byte raw scratch 與一個 65,537-byte compression scratch。完成前只保留私有 encoded blocks/primitive metadata，失敗不回傳可視為完整的 container。
4. Decoder 保留最多一份私有、<=128 MiB encoded input copy；不以 rawTotal 配置 array。Cursor 每次最多配置一個 65,536-byte raw scratch，透過 directory 找 block，且每個 block 通過 DEFLATE 結束、無 dictionary/trailing、精確 raw length 與 CRC 後才供 caller 讀取。
5. 對 decoder 的 sealed bytes 及 writer 成品執行 re-emission 時，輸出 bytes 與原本完全相同，不重壓縮；不得暴露任何可變內部 alias。
6. Owner-local reservation 在每項配置前取得；成品、cursor lease、擴容 old/new arrays、scratch 與 reference storage 都計費。失敗、abort、close 皆恰好釋放各自 reservation；同一共享 immutable bytes 只計一次。
7. Input/Output streams 均為 borrowed，不隱式 close/flush。Cursor close 清 scratch 並釋放 lease；有 open cursor 時 container close 拒絕且保留 bytes；所有 lease 關閉後 container close 清 bytes。重複 close 安全，close 後操作拒絕。
8. 限制/CRC/DEFLATE/trailing/截斷/I/O/reservation 負向路徑 fail closed；I/O 失敗不回報成功成品，且 caller 可辨識目的串流可能只收到部分輸出的情況。
9. 新套件僅依賴 Java/JDK；新增程式不得 import `StockMainAction.persistence` 或 `StockMainAction.model`。

## Test Strategy／Expected Evidence

- 新增小型 JUnit tests：empty、任意 partial blocks、cursor seek/read、exact re-emission、CRC/trailing、cursor lease/close、reservation failure/rollback。
- 以生成式 `InputStream` 重複提供 block 內容，製造 raw total >128 MiB；不得先建完整 raw payload。驗證 framed container <=128 MiB，並用 cursor seek 至末端讀回代表性 bytes。
- 驗證 container/frame 小上限拒絕後 staging/reservation 已清理。
- 執行 `mvn -q -DskipTests test-compile` 與指定 streaming helper focused test class；不跑 seed `9361`、完整 Maven suite 或 native UI。
- 獨立窄幅 reviewer 檢查 QCH1 framing、directory seek、bytes ownership、reservation 與 owner 隔離。

## Risks／Rollback

- QCH1 header/directory 位於 body 前；writer 必須先完整 staging，再建立 sealed container；不可為了支援 non-seekable stream 退回完整 raw byte-array staging。
- Writer-produced segmented bytes 與 decoder-owned contiguous byte copy 可能有不同 reservation shape；每一邊均須遵守同一 encoded limit 及 owner-local allocation accounting。
- Cursor 若未關閉會阻止 container 清除資料；所有錯誤路徑均須關閉 Inflater、清 scratch 並釋放 lease。
- Rollback 可移除新 utility/tests/Phase；既有 byte-array codec、已採納 QCH1 v1 ADR 與所有 Career owner 狀態保持不變。

## Open Questions／Stop Conditions

- 若實作發現不可能在不配置完整 raw payload 的前提下滿足 sealed bytes/re-emission、reservation 或 128 MiB encoded limit，停止該部分並回 Architect；不得改 wire format 或 storage/product limits。
- 若 reservation callback 的 commit/transfer semantics 需要超出 ADR 的 owner authority，保持 utility disconnected 並回報，不自行引入全域 budget。
- 不允許以 codec test 結果宣稱 live source capture、source receipt、owner schema、Career save/load 或 30 日 capacity 已完成。

## Implementer Boundary

只新增共用 streaming transport utility、focused tests 與本 Phase 証據。不得修改 owner、Career runtime writer、Persistence repository、storage capability、其他 Phase 或 UI。
