# Phase 3B.10 E3B.16 — Career Market Maker Decision Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_16_CAREER_MARKET_MAKER_DECISION_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

為 trusted active Career 的固定五個 Market Maker participant 增加 revision 1 immutable owner copy，保存每個 actor 會影響後續決策的內部狀態與策略參數。只新增 owner DTO/capture seam；不恢復 Career、不改交易行為、不接 all-owner frame 或 persistence。

## Architecture Decision References

- 沿用 `docs/architecture/adr-career-exact-continuation-e3b.md` 的 stable participant identity、immutable owner DTO、trusted root capture 與 fail-closed 規則；不新增或重開 ADR。
- 沿用 E3B.1 trusted Career identity/origin、E3B.4 fixed participant/account manifest、E3B.11 Career identity/day stamp 與既有 root → model lifecycle/quiescent capture gate。
- 沿用 E3B.R1 RNG、E3B.4 account/ledger、E3B.5 active orders、E3B.10 Stock quote、E3B.13 OrderAgeTracker 與 E3B.15 Main Force decision owners；本 Phase 不重複保存其狀態。
- E3B.3 玩家限價委託歷史是獨立 owner；本 Phase 無資料依賴。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.4 revision 1 participant/account slots：`MARKET_MAKER:1..5` 對應 `ACCOUNT:MARKET_MAKER:1..5`。
- E3B.11 root/model identity/day capture stamp 與 lifecycle/quiescent gate。
- E3B.R1 RNG、E3B.5 OrderBook、E3B.10 Stock quote、E3B.13 OrderAge owners 保持獨立。

## Source Crosswalk / In Scope

`StockMarketModel.marketMakers` 是 Career Market Maker 的 model-owned roster；Career participant manifest 已要求 `marketMakerCount == 5` 且 roster 大小為 5。Career bootstrap 將不可變 slot ordinal 綁到每個 actor；capture 必須拒絕重複 actor、順序／ordinal 不符、非精確 `MarketBehavior` class 或不同 model/logical clock。

`MarketBehavior` 的下一步決策狀態與參數如下，需保留原始值，不從 presentation `SnapshotState` 還原或將 timestamp 改寫成相對 age：

- Decision carry：`timeStep`、`marketTrend`、`longTermMeanPrice`、`hasPlacedOrder`、raw `lastOrderTime`。
- Strategy parameters：`buyPriceOffsetRatio`、`sellPriceOffsetRatio`、`smaWeight`、`imbalanceWeight`、`momentumWeight`、`volumeWeight`、`bullishThreshold`、`bearishThreshold`。
- Cooldown policy：`ORDER_COOLDOWN_MS` 的當前值，作為決策 policy metadata 保存。

`marketFluctuation()` 在 Career order/tick admission 內推進時間、更新 mean/trend 並可能更新 order cooldown；offset setters 使用相同 Career decision admission。Capture 沿用 root → `simulationLifecycleLock` 靜止切面，不取得 OrderBook/account/RNG lock，不觸發 observer、callback、decision、random draw 或 state mutation。

## Explicit Exclusions

- `Random`／actor stream state 由 E3B.R1 擁有；`UserAccount`／ledger 由 E3B.4 擁有；active orders/reservations 由 E3B.5 擁有；Stock/市場輸入由 E3B.10 及其他 market owners 擁有；order-age map/clock binding 由 E3B.13 擁有。
- `displayName`／`displayNameBound` 是呈現與綁定資料，固定 participant slot 提供 stable identity；不影響決策，不納入本 owner。
- 既有 `MarketBehavior.SnapshotState` 是部分 presentation/restore projection，只含 timeStep、trend、mean 與相對 cooldown age；不得當成此 exact owner DTO。此 Phase 直接保存 raw `lastOrderTime` 及 `hasPlacedOrder`。
- DTO 不代表完整 Market Maker continuation，不整合 account、RNG、OrderBook、Stock、OrderAge、all-owner frame，也不提供 restore、save/load/publish、Career query、E3C、E4 或 UI。

## Affected Files / Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerMarketMakerDecisionOwnerSnapshot.java`：固定五個穩定 slot 與 immutable scalar decision state。
- `MarketBehavior.java`：新增 Career bootstrap 固定 slot ordinal、model-private-permit 限制的 raw scalar copy seam 與 exact model/clock binding check；不得回傳 actor 或其他 owner alias。
- `StockMarketModel.java`：新增 trusted-root capture bridge、五個固定 slot validation 與 one-use model-private actor permit；只使用既有 lifecycle/quiescent lock。
- `GameSessionRuntime.java`：新增 package-private owner capture route 與 private-constructor root permit，綁定 root/model/CareerId/generation/day/phase/tick/epoch/symbol/thread，one-use 並可撤銷。
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md`。

## Acceptance Criteria

1. 只允許 active trusted Career root-issued capture；錯誤 root/model/generation/thread/stamp、已失效或重複使用 permit 均 fail closed。
2. 精確固定五個 `MARKET_MAKER:1..5` actor/account slots；缺漏、重複、順序錯置、actor class/model/clock/ordinal binding 不符時拒絕 capture。
3. DTO revision 1 逐 slot 保存 In Scope 的 raw carry values、decision parameters 與 cooldown policy；不使用相對-age presentation snapshot、不正規化或重新計算值。
4. DTO 只有 immutable scalar、enum、Career identity、slot metadata 與固定長度 copied list；不得含 actor/model/account/RNG/OrderBook/Stock/Clock/logger 或 mutable alias。
5. Capture 在 root → model lifecycle/quiescent boundary 序列化 Career tick/order/config writers；不新增共享的 gameplay/domain synchronization lock，也不取得 account/OrderBook/RNG lock。permit-local monitor 只保護 one-use/revoke 欄位，離開該 monitor 後才驗證 model/root boundary，不能跨域持有；capture 不呼叫 callback，也不改變 owner state。
6. 不更動 Market Maker 決策公式、下單、風險、RNG draw topology、Legacy/Sandbox virtual dispatch、Career query 或 UI 行為。
7. E3B.R1、E3B.4、E3B.5、E3B.10、E3B.13 owners 不重複擷取；Market Maker slot 只引用 E3B.4 account identity，不複製帳務。
8. 不接 all-owner frame 或 persistence；Career storage 保持 `UNSUPPORTED`，DTO metadata 不宣稱完整 actor/world continuation。

## Verification Strategy / Expected Evidence

依使用者要求不新增或執行 tests、build、compile、Maven 或 UI。Field reader/writer crosswalk、五個 roster/slot source check、permit/readiness/lock-order source review 與 targeted whitespace scan 完成；獨立 Reviewer AC1–AC8 全數 PASS，P0/P1/P2/P3 均為 0。Permit-local monitor 不跨域持有。動態 permit/thread/lock、deep immutability、raw logical-clock timestamp restore semantics、Legacy/Sandbox parity 與完整 Git baseline diff 不在本 Phase 驗證；列為 residual。

## Risks / Rollback

- Relative cooldown-age projection 不能取代 raw timestamp；E3C 後續 restore 才能定義如何在同一 Career logical clock 下重建並驗證 timestamp continuation。
- 若新的決策讀取／寫入路徑出現，或有 writer 不受既有 model lifecycle admission 序列化，停止並回 Planner/Architect，不自行省略欄位或加鎖。
- 新 DTO、`GameSessionRuntime.java` 與部分進度文件在目前工作樹可能沒有 Git HEAD baseline；即使 source seam 通過複審，也不得宣稱已證明整個 Phase-only diff。
- Rollback 僅移除本 DTO、MarketBehavior/Model/Runtime capture seam 與本 Phase/inventory/gap 記錄；保留所有既有玩法與使用者工作區變更。Career persistence 繼續 fail closed。

## Open Questions / Implementer Boundary

- 無待決產品值或新 ADR。
- 只實作固定五個 Market Maker decision owner copy 與必要進度文件；不得擴到其他 NPC、all-owner frame、save/load/restore/publish、E3B.3、E3C、E4 或 UI。
- 若 source review 發現 raw timestamp 的 clock domain 不能由 trusted Career stamp 說明，或字段/鎖序與本 Phase 衝突，停止相關部分並回報，不自行改成相對 age 或新增鎖。
