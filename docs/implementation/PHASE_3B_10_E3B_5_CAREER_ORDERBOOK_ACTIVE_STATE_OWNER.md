# Phase 3B.10 E3B.5：Career OrderBook Active State Owner

## Phase 狀態

**DONE_WITH_RESIDUAL_RISK**。AC1–AC9 均由 source review 對照通過；獨立 Reviewer 無 P0–P3 findings。Career capture/save/load/restore/publish 繼續 fail closed。

**後續共用編譯證據（2026-11-14）：**shared compile recovery 將 snapshot 的 `MatchingMode` 引用改為既有 `model.core.MatchingMode`；`mvn -q -DskipTests compile` 通過。此證據不包含 E3B.5 runtime capture/concurrency 或 Legacy/Sandbox parity 測試。

## Goal

為 trusted Career 建立 revision 1 immutable active OrderBook owner snapshot，保存現存工作委託、原始 price-level/FIFO 結構、OrderBook sequence allocator 真實 high-water 與 matching config，並在同一 capture cut 核對 E3B.4 participant account reservation。

## In Scope

- 只讀捕捉 active working orders、price-level queue 與原始 FIFO 次序、OrderBook indexes、allocator state、`matchingMode` 與 `maxMarketSlippageRatio`。
- 每張單保存原始 `Order.getTimestamp()`、`logicalPlacementTick` 及現行工作狀態欄位。
- 以固定 Career roster 將 exact `Trader` 與其 `traderAccount` 一起映射到同一 role/ordinal account slot。
- 新增受限的同切面 capture seam：在 `engineLock` 持有期間取得 account exclusive lease，複製 E3B.4 accounts/ledger 與 OrderBook 狀態，逐帳戶核對凍結資產，再釋放 lease/locks。
- 新增 immutable/detached revision 1 DTO 與固定用途 capability；同 cut 產生的 account 與 OrderBook DTO 使用相同 capture stamp。
- 更新 owner inventory、gap 與 E3 progress 文件。

## Out of Scope

- `PublicMarketActivityJournal`／market intelligence activity owner；雖實體欄位位於 OrderBook，邏輯 owner 是 Market intelligence/activity，留後續獨立切片。
- Actor-local `OrderAgeTracker`、Retail bot order ticks 與 NPC decision continuation。
- E3B.3 玩家限價委託意圖、接受／拒絕／取消歷史。撰寫本 Phase 時該提案尚未採納；後續 E3B.3 已另行採納並完成，本 Phase 仍不負責該 owner。
- 交易、撮合、reservation 寫入語義，Legacy/Sandbox 行為、full frame、save/load/restore/publish、E3C、E4 與 UI。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：stable identity、revisioned owner DTO、capture lock order、fail-closed 與 E3C 邊界。
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)：OrderBook、account、market activity、NPC owner 現況。
- [E3B.4 participant account/ledger owner](PHASE_3B_10_E3B_4_CAREER_PARTICIPANT_ACCOUNT_OWNER.md)：37 個固定 role/ordinal account slots 與 DTO。
- [E3B.2 committed player trade history](PHASE_3B_10_E3B_2_CAREER_COMMITTED_PLAYER_TRADE_HISTORY.md)：settlement unknown/freeze 邊界。
- 已採納 ADR 允許 OrderBook 與 E3B.4 account 在同一 engine-lock/account-exclusive cut 核對 reservation；不需重開 ADR。

## Dependencies

- E3A trusted capture admission、root/model route 與鎖序。
- E3B.1 trusted Career identity/origin。
- E3B.2 settlement unknown/freeze handling。
- E3B.4 participant account/ledger DTO 與固定 37-slot manifest。
- 不依賴 E3B.3、E3C 或 E4 產品決策。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/core/OrderBook.java`：僅於 `engineLock` 下複製原始 book 結構、indexes、allocator 與 matching config。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：trusted Career route、固定 participant manifest 與 capture stamp。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：root capability、generation/stamp 驗證。
- `StockMainAction/src/main/java/StockMainAction/model/CareerParticipantAccountCapturePermit.java` 及相關 account owner capture seam：維持 account exclusive lease 到 OrderBook 複製及對帳完成。
- 新增 `CareerOrderBookOwnerSnapshot` 與內部 `CareerOrderBookAccountCaptureCut`；後者僅攜帶同一 capture cut 的兩個 owner DTO，不是 all-owner frame。
- 更新本 Phase、[E3 progress specification](PHASE_3B_10_CAREER_E1_E4_SPECIFICATIONS.md)、owner inventory 與 `docs/architecture/gaps.md`。

## Capture Cut 與 DTO 契約

Owner manifest 固定為 kind `CAREER_ORDER_BOOK`、singleton producer instance、revision `1`、capability `PRESENT`。Capture stamp 與 E3B.4 一致，包含 CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick。

鎖序：

`root lifecycle → model lifecycle → model orderBookLock → OrderBook.engineLock → account exclusive → ledger monitor`

同一受限 route 必須在 engine lock 內取得 account exclusive lease，在該 lease 中擷取 E3B.4 participant accounts/ledger，並在 lease 與 engine lock 都仍持有時複製 OrderBook 原始結構、索引與 allocator 真實 state，完成 reservation 對帳後才釋放。不得使用會先釋放 lease 的獨立 E3B.4 capture，再另取 book DTO 拼接；不得重用 E3A `CareerCoreCaptureFrame`。

DTO 至少保存：matching mode、max slippage ratio、allocator 的實際 last allocated sequence、BUY/SELL 原始 price-level iteration 順序與每層原始 queue order；每張工作單的 order ID、stable participant slot、side/type/price、original/remaining quantity、status、sequence、原始 timestamp、logical placement tick、simulation flag。DTO 不保存 live `Order`、`Trader`、`UserAccount`、lock、gate、callback 或 mutable alias。

## Acceptance Criteria

1. 只有 trusted Career 內部 route 能取得 capture cut；錯誤 generation/thread/model/book、重用 capability、close/frozen/in-doubt 或 active mutation 狀態均 fail closed。
2. 每張單的 exact `Trader` 與 `traderAccount` 必須共同對應一個有效 role/ordinal slot；未知、缺漏或不一致即拒絕。
3. 原始 price-level/FIFO 次序保留；檢查價位、方向與 FIFO sequence，不排序修復、不重排後宣稱有效。
4. Queue 擷取結果須與 `ordersById`、`activeOrderIdsBySequence` 完全一致；active ID/sequence 唯一；active 單限有效 LIMIT 與 OPEN/PARTIALLY_FILLED。
5. Sequence high-water 直接取自 allocator 的實際 state；驗證 active sequence 不超過 high-water，但不可重建、推升、回退或從最大 active sequence 推導 allocator 值。
6. 每帳戶 BUY 工作單的凍結現金、SELL 工作單的凍結持股分別精確加總；使用 checked arithmetic。孤立凍結額、溢位或差異均 fail closed；不得補凍結、改 ledger 或修復帳務。
7. 每張單保存來源 `order.getTimestamp()` 原始 long，並獨立保存 `logicalPlacementTick`；不得推導或以 capture time 替代。E3C 未來須提供受限原值 restore，否則 fail closed；本 Phase 不宣稱 restore 已完成。
8. DTO immutable/detached，不重用 E3A core frame，不對一般 Career query/UI 開放。
9. 不修改撮合、交易、reservation 寫入、Legacy/Sandbox 或 V1/V2 語義；Career storage capability 仍 `UNSUPPORTED`，不提供 save/load/restore/publish。

## Test Strategy

依使用者「不要過度驗證」要求，實作時只規劃與本 Phase 直接相關的定向檢查，不跑完整 Maven 或 UI：DTO/validator malformed cases（slot、重複 ID/sequence、queue/index、active state、high-water、checked arithmetic）、同 cut 資產對帳與 lease 生命週期、timestamp/tick 分離、stale capability/close/frozen/in-doubt 拒絕，以及一項 Legacy/Sandbox accounting 回歸。若未執行動態測試，需明確記錄原因與殘餘風險。

## Expected Evidence

- DTO revision、原始 queue/index、高水位與 stable slot mapping 的 source crosswalk。
- 同一 engine-lock/account-exclusive capture cut 的鎖序證據；account 與 book 未分開取樣。
- reservation 逐帳戶對帳、原始 timestamp 保存、scoped diff 與獨立 source review 證據。
- 明確標記 PublicMarketActivityJournal、OrderAgeTracker、E3B.3 尚未覆蓋；不宣稱 all-owner frame 或 Career persistence 完成。

## Completion Evidence

- AC1–AC9 source review：PASS；獨立 Reviewer 結論 No findings（P0–P3）。BUY reservation helper 另經窄幅 re-review，確認 checked multiplication 與既有 `AccountLedger` cents 換算一致。
- scoped `git diff --check` 通過；兩個追蹤檔案只有 Git 換行轉換提示，無 whitespace error。
- 本 Phase 原始結案時依使用者「不要過度驗證」要求，未新增或執行測試、編譯、Maven build 或 UI；後續 shared compile recovery 的 production compile 已通過。動態鎖序／競態、permit 拒絕路徑及 Legacy/Sandbox parity 未驗證。
- 此 slice review 僅涵蓋 E3B.5 新增路徑，不替工作樹中其他既有 dirty changes 背書。

## Risks

- 分開取樣 account/book 會得到不一致資產狀態。
- `Trader` 與 account 分開映射會把委託歸到錯誤 participant。
- 以排序修復 queue 或從 active orders 推算 high-water 會掩蓋來源狀態損壞。
- 漏存原 timestamp 會改變目前已可觀察的工作委託事實；E3C restore 若無法保留原值必須拒絕。
- NPC working orders 是私有狀態；DTO 流向一般 query/UI 會違反 Career 資訊邊界。

殘餘風險：source-only review 不能證明執行期鎖序、不同 account mutation 交錯、permit 重用拒絕或舊模式 runtime parity；未完成這些動態驗證前，本 Phase 維持 `DONE_WITH_RESIDUAL_RISK`。

## Rollback

僅移除本 Phase 新增的 OrderBook DTO、同切面 capture seam、capability/route 與本 Phase 文件；保留 E3B.1/.2/.4 及其他 dirty work。不得回退交易或帳務狀態。Career capture/save/load/restore/publish 維持 fail closed。

## Open Questions

本 Phase 無產品值待決。後續工作必須分開處理：

- Market intelligence/activity owner 除 retained events、sequence/drop/completeness 外，必須保存 `lastRecordedTick`；現有 `PublicMarketActivityFrame` 不含該欄，bounded tail 不可推導。
- NPC actor owner 保存 Retail/Main Force 的 actor-local `OrderAgeTracker` 與相關決策狀態。
- E3C 以受限 authority 還原原始 order timestamp，否則拒絕 restore。

## Implementer Boundary

只實作 active OrderBook DTO、同 engine-lock/account-exclusive capture cut、固定 participant mapping、reservation 核對與本 Phase 文件。不得納入 activity journal、OrderAgeTracker、E3B.3、其他 owner、all-owner frame、persistence 或 UI。若另建 Worker 或 Reviewer，使用 `gpt-6.1-terra`、`max`；未解 P0/P1 不得宣告 Phase Done。
