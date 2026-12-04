# Phase 3B.10 E3B.15 — Career Main Force Decision Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_15_CAREER_MAIN_FORCE_DECISION_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

為 trusted active Career 的固定 `MAIN_FORCE:1` actor 增加 revision 1 immutable owner copy，保存會影響 Main Force 下一次決策的內部狀態及可調策略參數。此 Phase 僅新增 owner DTO/capture seam；不恢復 Career、不改策略或交易行為、不接 all-owner frame／persistence。

## Architecture Decision References

- 沿用 `docs/architecture/adr-career-exact-continuation-e3b.md` 的 stable participant identity、immutable owner DTO、trusted root capture 與 fail-closed 規則；目前來源邊界未要求新增或重開 ADR。
- 沿用 E3B.11 root-issued Career identity/day capture stamp 與 E3B.13 actor-order-age root→model lifecycle capture cut。
- 沿用 E3B.4 `MAIN_FORCE:1` stable role/ordinal/account slot。Account、RNG、OrderBook、Stock/market analytics、OrderAgeTracker 各自維持其 owner，不重複保存。
- E3B.3 玩家限價委託歷史是獨立 owner；本 Phase 無資料依賴。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.4 fixed participant/account manifest。
- E3B.R1 RNG owner、E3B.5 OrderBook owner、E3B.10 Stock/quote owner、E3B.13 actor OrderAge owner 保持獨立。
- E3B.11 trusted root/model capture identity and lifecycle gate。
- E3B.14 沒有資料依賴；在本切片開始前已完成。

## Source Crosswalk / In Scope

Career 的 `StockMarketModel.mainForce` 是唯一 Main Force owner；Career `getMainForce()` 拒絕直接取用。既有 E3A source slice 已確認 Career `makeDecision`、`updateAfterTransaction`、`updateAverageCostPrice`、manual-phase/config mutation 皆由 model decision/trade admission 控制。沿用 root → `simulationLifecycleLock` 靜止切面即可，無需 OrderBook/account lock。

Revision 1 capture 固定綁定 E3B.4 `MAIN_FORCE:1`／ordinal 1／`ACCOUNT:MAIN_FORCE:1` slot，並包含以下會影響下一次策略決策的 actor-owned state：

- State machine：raw `phase`、`phaseTicks`、`cooldownTicks`、`manualLock`、`manualPhase`。
- Decision carry values：raw `targetPrice`、`averageCostPrice`、`peakTotalAssets`、`orderManagementCounter`、`nextMarketEventTick`。
- Phase/order-management config：各 phase min/max ticks、`replaceIntervalTicks`、`orderManagementIntervalTicks`。
- Order maintenance config：五種 phase 的 `maxDeviation*`、`maxAge*Ms`，以及 markup/distribute/wash cancel-price ratios。
- Risk config：五項 risk weights、四個 full-risk thresholds、`riskProfitReliefMax`、`riskProfitReliefSlope`。
- Limit-price config：`smaWeight`、`rsiWeight`、`volatilityWeight`、`maxOffsetRatio`。

上述 raw values 原樣複製，不以既有 presentation/snapshot getter 正規化，也不重新計算派生值。immutable DTO 僅包含 scalar、enum-name 字串與固定 slot metadata；不含 actor、model、OrderBook、Stock、UserAccount、Random、Clock、logger 或 mutable config alias。

## Explicit Exclusions

- `Random`／RNG stream state 由 E3B.R1 擁有；`UserAccount`／ledger 由 E3B.4 擁有；active orders/reservations 由 E3B.5 擁有；Main Force `OrderAgeTracker` map/clock binding 由 E3B.13 擁有；市場輸入與 last-known analytics 由 E3B.7/E3B.9/E3B.10 擁有。
- `initStock` 僅作為 actor account 建置輸入；帳戶 owner 保存相應帳務狀態。`totalCanceledOrders`／`tickCanceledOrders` 只有監控 getter 與計數用途，沒有決策讀取路徑，不屬於 decision owner。
- `buyThreshold`／`sellThreshold` 目前只有欄位初始化，source scan 未發現決策讀取或寫入點；不納入 revision 1。若未來接入決策公式，需提高 owner revision。
- `EXPECTED_PROFIT_MARGIN`／`VOLATILITY_FACTOR` 是編譯期演算法常數，不是 actor mutable state；跨程式版本的算法相容性由後續 E3C/continuation compatibility gate 處理。
- Decision diagnostics、logger/audit buffers、UI callback state、公開 Career actor query、完整 Main Force restore、all-owner frame、save/load/restore/publish、E3B.3、E3C、E4 與 UI。

## Affected Files / Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerMainForceDecisionOwnerSnapshot.java`。
- `MainForceStrategyWithOrderBook.java`：新增 package-private、只接受 model-private one-use permit 的 scalar-state copy seam；不得回傳 actor、mutable config、RNG、account、OrderBook 或 OrderAgeTracker。
- `StockMarketModel.java`：新增 trusted-root capture bridge、固定 owner validation 與 model-private permit；使用現有 lifecycle/quiescent gate，不取得其他 owner locks。
- `GameSessionRuntime.java`：新增 package-private owner capture entry 及 private-constructor root permit，綁定 root/model/CareerId/generation/day/phase/tick/epoch/symbol/thread，one-use 並可撤銷。
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md`。

## Acceptance Criteria

1. 只允許 active trusted Career root-issued capture；錯誤 root/model/generation/thread/stamp、已失效或重複使用 permit 均 fail closed。
2. 固定 owner manifest 為 `MAIN_FORCE:1`，actor class/model/clock binding 符合 Career factory。不是該唯一 actor 時拒絕 capture。
3. DTO revision 1 精確保存 In Scope 列出的 mutable decision values/config，保留 raw sentinel 與 enum identity；不使用會正規化資料的 getter 或重算值。
4. DTO 不包含 live object、Random、account/ledger、active order、OrderAge map/Clock 或 mutable collection/config alias；所有 nested members 為 immutable scalar/enum/record/list。
5. Capture 在 root→model lifecycle/quiescent boundary 讀取，與 Career TICK、manual/config mutation、成交 callback 由既有 model lifecycle admission 序列化；不取得 OrderBook、account 或 RNG lock，不回呼外部 observer。
6. 不更動 Main Force 決策、風險公式、參數、回呼、RNG draw topology、Legacy/Sandbox dispatch、Career public query 或 UI 行為。
7. E3B.R1、E3B.4、E3B.5、E3B.10、E3B.13 owners 不被重複擷取；E3B.13 order-age state remains a separate owner.
8. 不接 all-owner frame 或 persistence；Career storage remains `UNSUPPORTED`，snapshot metadata 明示 continuation/history completeness 未被此 owner 證明。

## Verification Strategy / Expected Evidence

依使用者要求不新增或執行 tests、build、compile、Maven 或 UI。Source-only crosswalk 對每個 owner field 建立來源/讀寫/排除對照，檢視 root/model/actor permit、Career readiness 與生命週期鎖序；targeted whitespace scan 無命中。獨立 Reviewer AC1–AC8 全數 PASS，P0/P1/P2/P3 均為 0。未執行的動態 permit/lock、深度 immutable、Legacy/Sandbox parity 與跨版本算法相容性列為 residual。

## Risks / Rollback

- 即使 DTO 保存 actor 當前值，完整 Main Force 下一決策仍需要已分拆的 RNG/account/OrderBook/market/OrderAge owners；本 DTO 不等於 actor continuation 或可恢復 Career。
- 目前 excluded dead fields 如被接入決策，需要更新 revision 與 field manifest；不允許悄悄忽略新 mutation/read path。
- 新 DTO、`GameSessionRuntime.java` 與多份進度文件在目前工作樹為 untracked，部分 tracked source 亦有先前變更；Git HEAD 無法重建完整 Phase-only diff。複審逐段核對了本 Phase 的 capture seam，但 scope attribution 仍列為 residual。
- Rollback 只移除 DTO、MainForce/Model/Runtime capture seam 與本 Phase/inventory/gap 記錄；保留既有 Main Force gameplay、E3B owners 與所有其他工作區改動。Career persistence 繼續 fail closed。

## Open Questions / Implementer Boundary

- 無待決產品值或新 ADR。
- 只實作固定 Main Force decision owner copy 與必要進度文件；不得擴到其他 NPC、all-owner frame、save/load/restore/publish、E3B.3 或 UI。
- 若 source review 發現任一列入字段由 lifecycle 外路徑可變、capture 必須改鎖序，或策略新狀態未涵蓋，停止該部分並回 Planner/Architect，不自行改寫玩法。
