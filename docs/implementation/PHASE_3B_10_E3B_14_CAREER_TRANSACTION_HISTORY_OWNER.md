# Phase 3B.10 E3B.14 — Career Transaction Journal／Attribution Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_14_CAREER_TRANSACTION_HISTORY_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

**後續共用編譯證據（2026-11-14）：**OrderBook 不再跨 package 呼叫 permit 的 `revoke()`；由 `StockMarketModel` 既有 owner `finally` 負責 revoke/unlock。shared production compile 通過；permit failure/replay、執行期鎖序與 Legacy/Sandbox parity 未由動態測試驗證。

## Goal

為 active trusted Career 提供 revision 1 的 immutable owner copy，保存現有 bounded `TransactionJournal` 與 `TransactionAttributionIndex` 的精確 retained state，供後續 E3B all-owner frame 組裝。此 Phase 不把 bounded cache 宣稱為完整成交歷史，不啟用 persistence。

## Architecture Decision References

- 沿用 `docs/architecture/adr-career-exact-continuation-e3b.md` 的 exact owner DTO、trusted Career identity、bounded history completeness 與 all-owner frame 邊界；不新增 ADR。
- 沿用 E3B.2 玩家 committed-trade history owner。E3B.2 與本 owner 是兩個不同資料來源：一份是玩家參與成交的完整 Career history，另一份是目前一般交易 journal／named attribution 的 bounded retained cache。
- 沿用 E3B.4 stable 37 participant role／ordinal manifest；交易買賣方不能對應該 manifest 時拒絕 capture。
- Career storage capability 持續 `UNSUPPORTED`。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.2 committed player-trade history owner；本 DTO 不讀取、取代或重建該 owner。
- E3B.4 固定 37 participant manifest。
- E3B.11 trusted Career capture stamp 與 root→model lifecycle boundary。
- E3B.5/E3B.6 既有 root→model→`orderBookLock`→`OrderBook.engineLock` capture 順序。
- 不依賴尚未採納的 E3B.3 accepted/cancelled/rejected order lifecycle history。

## In Scope

- 新增 `CAREER_TRANSACTION_HISTORY`／`PRIMARY`／revision 1 immutable owner DTO，metadata 為 capability `PRESENT`、production continuity `UNKNOWN_UNPROVEN`、history coverage `INCOMPLETE`。
- 保存 `TransactionJournal` 的原始 capacity 與 FIFO retained entry 順序。保留重複 transaction ID 與空 history，不排序、去重、重算或延長 capacity。
- 保存 `TransactionAttributionIndex` 的原始 capacity、有序 retained entries、transaction ID 與 buyer/seller optional agent ID。保留既有同 ID 更新後移至尾端的狀態；不推導其與 journal 的一對一對應。
- 每筆 Transaction 保存全部目前 scalar：ID、participant display strings/restored identifiers、price/volume/timestamp/matching mode/buyer initiation、transaction/order type、market flag、initiator type、estimate/average/slippage/requested/actual/full/failure、execution start/end、pre/post price、depth 與 simulation tick。
- 保存原始有序 `FillRecord` 的 price、volume、counterparty type、timestamp 與 depth。
- 不保留 live `Order`／`Trader`／`UserAccount`／`Clock` alias；改存 embedded buy/sell order 的 immutable scalar projection 及 stable 37-slot participant/account identity。order projection 僅供本 Transaction cache entry，不取代 E3B.3 order lifecycle history 或 E3B.5 active-order owner。
- Capture 在 trusted root route 下遵循 root→model lifecycle→model `orderBookLock`→`OrderBook.engineLock`。Career committed-trade publication 在撮合的 `engineLock` 釋放後執行；journal／attribution writer 由同一 admitted model lifecycle operation 序列化。Capture 持有 root/model lifecycle 與 model `orderBookLock`，再取得 engine lock 作為同切面讀取邊界；engine lock 不是 writer 的共同鎖。
- 所有跨 package copy 使用私有建構、one-use、可撤銷、綁定 exact root/model/book/transaction、thread 與 capture stamp 的 permit；copy 完成前只建立 detached immutable values。

## Out of Scope

- 修改成交／attribution writer、journal capacity／retention／ordering、E3B.2 owner、交易撮合或帳務。
- 用 bounded journal 補造 full Career history，或將兩個 bounded collection 合併／對齊成同一筆對一筆 schema。
- accepted/cancelled/rejected order lifecycle history（E3B.3）、其他 NPC decision state、all-owner frame、history writer、save/load/restore/publish、E3C、Career public query 與 UI。
- 新增或執行 tests/build/compile/Maven/UI；依使用者要求不過度驗證。

## Affected Files / Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerTransactionHistoryOwnerSnapshot.java`。
- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerTransactionHistoryCapturePermit.java`。
- `Transaction.java`：新增只接受 exact transaction copy permit 的 detached value copy；保留全部 scalar、embedded order projection 與有序 fills，不輸出 live references。
- `OrderBook.java`：新增只接受 model 私有建構 permit 的 engine-lock capture seam；不執行外部 observer callback。
- `TransactionAttributionIndex.java`：只新增唯讀 capacity accessor，供 revision 1 capacity cross-check。
- `StockMarketModel.java`：在既有 lifecycle/quiescent gate 驗證 trusted Career、固定 roster、history capacities 與 participant slot，沿既有 lock order 逐筆轉換 immutable values。
- `GameSessionRuntime.java`：新增 package-private root capture route 與 private-constructor one-use root permit。
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md`。

## Acceptance Criteria

1. 只接受 active trusted Career 的 root-issued route；root/model/generation/thread/stamp/readiness/permit 不符或重用時 fail closed。
2. Journal capacity 及 FIFO entries 原樣保留；重複 ID、空列表及實際容量值不得正規化。Attribution capacity 與 iteration order 原樣保留；同 ID 的 map replacement 行為已體現在當前 entries；不要求其筆數或 ID 與 journal 相等。
3. Transaction scalar、原始 fill 順序與 embedded order scalar 均 detached；買賣方以 E3B.4 `ParticipantRole`＋ordinal＋stable account ID 表示，不能用 display name、legacy trader type 或物件 identity 作 stable identity。任一買賣方不在固定 Career roster 時整份 capture 拒絕。
4. Attribution transaction ID 及兩側 optional agent ID 原樣保存，不重解析 ActorIdentityResolver、不補建 missing identity。
5. Capture 沿 root→model lifecycle→model `orderBookLock`→engine lock 取得同一 cut；Career writers 由 model lifecycle admission 序列化，engine lock 只界定 capture 的 book 同切面。使用 bounded collection 既有同步讀取；不取得 account lease、不回呼 observer、不變更 journal、attribution、Transaction 或 OrderBook。
6. DTO 深度 immutable 且無 `Transaction`、`Order`、`Trader`、`UserAccount`、`Clock` 或 mutable collection alias。
7. Legacy/Sandbox writer、query、journal capacity 與 attribution retention 無行為變更；E3B.2 player-trade history 保持獨立。
8. 不接 all-owner frame 或 persistence；Career storage 仍 `UNSUPPORTED`，DTO 明確標示 retained history `INCOMPLETE`。

## Verification Strategy / Expected Evidence

本 Phase 原始結案時依使用者要求不新增或執行 tests、build、compile、Maven 或 UI；後續 shared recovery 的 production compile 已通過。獨立 source-only Reviewer 對 AC1–AC8 全數判定 PASS，P0/P1/P2/P3 未解數量皆為 0；Reviewer 初次指出的 writer/engine-lock 文案差異已修正並完成窄複審。Source crosswalk 確認 journal/attribution writers 由 Career model lifecycle admission 序列化、Transaction field/fill/order value coverage、37-slot mapping、root/model/book permit 生命週期與 capture 鎖序。E3B.14 DTO、permit、Phase、inventory/gap 及實作範圍的 targeted trailing-whitespace scan 無命中。動態競態、深度 immutability 與舊模式 parity 不宣稱已驗證。

## Risks / Residuals

- Journal 僅保留目前 capacity，無法證明完整交易歷史；E3B.2 玩家成交 history 仍是獨立 owner。
- AttributionIndex 是有序去重 sidecar，與 TransactionJournal 可能筆數及 retained ID 不同；capture 保留差異而不推斷其含義。
- `Transaction` 目前含 live order references；本 DTO 保存引用所需的 scalar order projection 與 stable participant slot，不保留 Java object graph。未來 restore 要由 E3C 以同一 actor roster 重建 references。
- Capture 安全依賴所有 Career journal/attribution mutations 經 admitted model lifecycle operation 的 OrderBook committed-trade publication 路徑；engine lock 是 capture cut 的鎖，不是 writer admission lock。若發現繞過 model lifecycle admission 的其他 active writer，停止並重開 ADR。
- 本 Phase 原始結案時未執行動態 permit/thread/lock、深度 immutability、Legacy/Sandbox parity、compile/build/tests/Maven/UI 驗證；後續 shared compile recovery 的 production compile 已通過。動態殘餘仍未驗證；Career storage 仍 `UNSUPPORTED`，owner 尚未接 all-owner frame。
- E3B.3 player limit-order lifecycle owner 已完成（`DONE_WITH_RESIDUAL_RISK`，見 Gap 2.119）；NPC decision state、all-owner frame、E3C strict durability/restore 與 E4 multi-day gameplay 仍未完成。

## Rollback

只移除此 owner DTO、root/model/book/transaction copy seams 與本 Phase/inventory/gap 記錄；保留既有 journal/attribution writers、capacity、player-trade owner 及其他 dirty work。Career persistence 繼續 fail closed。

## Open Questions / Implementer Boundary

- 沒有待決產品值或 ADR 決策。
- 只實作 bounded TransactionJournal／TransactionAttributionIndex exact owner copy 與對應文件；不得接 all-owner frame、save/load/restore、Career public API 或 UI。
- 若某筆 Transaction 沒有可驗證的兩側 embedded order、stable participant slot 或可信 copy cut，拒絕整份 capture，不得使用名稱猜測或略過 entry。
