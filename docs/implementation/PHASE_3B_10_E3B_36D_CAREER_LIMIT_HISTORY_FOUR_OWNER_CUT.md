# Phase 3B.10 E3B.36D：玩家 LIMIT 歷史四-owner 同切面擷取

## Phase ID 與狀態

`PHASE_3B_10_E3B_36D_CAREER_LIMIT_HISTORY_FOUR_OWNER_CUT` — `DONE_WITH_RESIDUAL_RISK`（2026-11-17）

## Goal

在 E3B.36C 的同一可信 capture cut 中，納入 E3B.3 玩家 LIMIT 事件歷史及其 raw active metadata，輸出四-owner immutable revision-2 envelope；整體 continuation 仍標記 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。

## In Scope

- 新增固定用途 package-private trusted root composite route；同一次 root lifecycle admission 發行 account、committed-trade、player-LIMIT 三組 one-use capture permits。
- 維持 root lifecycle → model lifecycle → `orderBookLock` → OrderBook engine lock 連續持有；依序擷取 committed trades、完整 E3B.3 event history/raw active entries，再進既有 account-exclusive lease 擷取 37 個帳戶與 active OrderBook 並完成 reservation reconciliation。
- 新增 internal revision-2 envelope：保存既有 E3B.3 V1 snapshot 全部原值、原事件 append 順序與 high-water，並 detached-copy active mapping key `(orderId, orderBookSequence)` 及 `intentSequence, side, submittedPrice, adjustedPrice, originalQuantity` 原值。
- 依 ADR 對帳 active LIMIT entries、同切面 OrderBook、ACCEPTED events 與 LIMIT FILL 對應的 committed trades。
- 更新本 Phase、owner inventory、gaps、E1–E4 進度索引與 GDD 09。

## Out of Scope

- 其他 owners、完整 all-owner frame、Career save/load/restore/publish、E3C durability、UI。
- 修改 E3B.3 writers、既有 V1 owner-only capture/query、E4.5 player query、E3B.36C 三-owner API、撮合／帳務語義、Career gameplay、Legacy/Sandbox 或 V1/V2 persisted bytes。
- 不清理或修復既有 frozen/incomplete owner state；不改 FOK、synthetic MARKET 或 self-trade behavior。

## Architecture Decision Reference

- [Career exact-continuation ADR：E3B.36D addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36d-player-limit-history-and-four-owner-cut)
- [E3B.36C 三-owner cut Phase](PHASE_3B_10_E3B_36C_CAREER_TRADE_BOOK_ACCOUNT_CAPTURE_CUT.md)
- [E3B.3 player LIMIT history Phase](PHASE_3B_10_E3B_3_CAREER_PLAYER_LIMIT_ORDER_HISTORY.md)

## Dependencies

- E3B.3 player LIMIT history owner 與 E3B.36C three-owner common cut 已完成。
- 沿用 trusted Career root、既有 close/history/tick/receipt/publication gates、account-exclusive lease 與 permit ownership。
- 若 owner writer、permit、stamp 或 lock boundary 與 ADR 不符，停止；不得宣稱共同切面。

## Affected Modules / Files / Contracts

- `persistence/session/GameSessionRuntime.java`：root route、同次 admission 發 permit、`finally` revocation。
- `model/StockMarketModel.java`：composite route、stamp 與既有 fail-closed gates。
- `model/core/OrderBook.java`：同一 engine-lock 下依序擷取 owner cuts。
- `CareerPlayerLimitOrderHistoryOwner`、其 detached snapshot/capture permit 與新 revision-2 envelope。
- 新四-owner result DTO；既有 E3B.36C three-owner result API 保持不變。
- 本 Phase、owner inventory、`docs/architecture/gaps.md`、E1–E4 index、GDD 09。

## Acceptance Criteria

1. Root permits 綁定同一 trusted root/model/thread 及相容的 CareerId、generation、day、phase、trading ticks、phaseEpoch、simulation tick、symbol；拒絕 re-entry、active history/tick/inference、`CLOSE_PENDING`、既有 failure、incomplete coverage、prepared reservation 與 active player intent。
2. 所有 owner copy 均由 ADR 指定的連續 lock cut 完成。不得巢狀呼叫舊 root wrappers、反轉鎖序、接受 generic callback／supplier、執行 I/O 或玩法決策；所有 permits／lease／locks 依既有結構於 `finally` 撤銷／釋放。
3. Revision-2 envelope 保留 E3B.3 V1 identity、coverage、high-water、events 與 append order 原值，並保存每筆 active metadata 的 key 與五個 raw scalar；不保留 live owner/order/account alias。
4. Active player LIMIT keys 與 same-cut book orders 完全相等；每筆 active mapping 的 side、adjusted price、original quantity 對應其 book order 與 ACCEPTED event。每筆 LIMIT FILL 的 `tradeProducerSequence` 指向 same-cut committed trade，fill quantity 與玩家 BUY/SELL side 相符。
5. 不要求每筆 trade 都有 LIMIT FILL，也不限制一筆 trade 只能有一筆 LIMIT FILL；不把 adjusted limit price 當 execution price。允許 prepared-then-released reservation 造成 event sequence gap；保留原 append order/high-water，不要求連號或 `events.size() == lastEventSequence`。
6. 延續既有 active-key mismatch 的 `markIncomplete`／publication-failure／sticky-freeze 行為，且不清除或修復該狀態。其他新增 cross-check 失敗只拒絕 composite，不修復、重播、回傳部分結果或新增 gameplay side effect。
7. 四-owner result 的 aggregate continuity 維持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`；保留 E3B.36C API、E3B.3 V1 route、E4.5 query、Legacy/Sandbox 與 V1/V2 行為；`CareerStorageCapability` 維持 `UNSUPPORTED`。
8. Production compile 通過，獨立 narrow source review 無未解 P0/P1；review 確認 writer／lock／permit／stamp、metadata copy、trade-fill 對帳、failure gates 及既有 API 相容性。

## Test Strategy / Expected Evidence

- 只執行 `mvn -q -DskipTests compile` 與獨立窄幅 source review；不新增或執行 tests，不跑 full suite、stress 或 UI。
- 提供四-owner DTO 欄位、root→model→book 呼叫鏈、permit lifetime、連續 lock cut、active metadata 與對帳檢查的 source-located evidence。
- FOK reservation release gap、自成交、synthetic MARKET/FOK、permit misuse、動態 lock interleaving 與 failure injection 均列為未動態驗證 residual；source review 不視為 runtime proof。

## Risks

- 任一 owner copy 前後釋放 engine/model/book/root boundary，或 permit replay／錯綁，會破壞同切面保證。
- active LIMIT metadata 或 FILL-to-trade 關係若 copy 錯誤，後續成交／撤單可能無法 exact continue。
- 四-owner cut 不代表完整 Career continuation；其他 owner、公開歷史完整度、restore、新 generation 與 Windows durable backend 均未完成。

## Rollback

移除 E3B.36D composite route、revision-2 envelope、permit seam 及本 Phase 索引；保留 E3B.36C 三-owner API、E3B.3 V1 route、live owners 與 Career fail-closed 行為。不得重設、修補或回滾已確認資料。

## Open Questions / Stop Conditions

無待使用者決策。若 writer 可繞過指定 lifecycle/book boundary、stamp 不可共同驗證、raw active metadata 無法原值安全複製，或 permits／lease／locks 無法在 `finally` 撤銷與釋放，立即停止並維持 `PENDING`。其他完整 owner/history/durability gates 不由本 Phase 關閉。

## Implementer Boundary

只實作四-owner capture、revision-2 envelope、直接對帳及本 Phase 指定的文件更新。不得增加其他 owners、public query、persisted schema、Career storage capability、玩法行為或 UI。

## Implementation and Review Results

- Production compile: `mvn -q -DskipTests compile` passed after the two targeted source-review fixes.
- Independent Reviewer: source and documentation re-review `PASS_WITH_RESIDUAL`; both initial P1 findings are closed, with no unresolved P0/P1. The documentation-only AC8/status re-review also passed.
- AC1–AC8: `PASS_WITH_RESIDUAL`. Source review confirms matching root/model/book/thread stamps, the continuous lock cut, all permit revocations, detached raw metadata, active/book/ACCEPTED and FILL/trade reconciliation, the existing sticky-freeze exception, and compatibility boundaries. AC8 includes the passing production compile and independent source/documentation reviews.
- No tests were added or executed, per the adopted minimum verification boundary. No full suite, stress, or UI run.
- Residuals: FOK reservation release gaps, self-trade, synthetic MARKET/FOK trades, permit misuse, dynamic lock interleavings, failure injection, and complete dirty-tree attribution are not dynamically verified. The four-owner cut does not prove the complete all-owner frame, exact restore, durable storage, or cross-process continuation; `CareerStorageCapability` remains `UNSUPPORTED`.
