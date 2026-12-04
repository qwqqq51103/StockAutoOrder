# Phase 3B.10 E3B.13 — Career Actor OrderAge Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_13_CAREER_ACTOR_ORDER_AGE_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

**後續共用編譯證據（2026-11-14）：**修正 `StockMarketModel` 的 `Map` 型別引用後，shared production compile 通過。本 Phase 的 actor-age capture、raw timestamp 與 Legacy/Sandbox parity 未另行執行 runtime 測試。

## Goal

為 active trusted Career 建立 revision 1 的不可變 actor-local `OrderAgeTracker` owner copy，精確保留目前 tracker 內的委託 ID 與原始建立時間，供後續 continuation 組裝使用。此 owner-only capture 不代表完整 NPC continuation、restore 或 Career 存檔已完成。

## Architecture Decision References

- 沿用 `docs/architecture/adr-career-exact-continuation-e3b.md`：固定 owner manifest、可信 root/model 擷取、immutable owner DTO、Career ID 與現行 `OrderAgeTracker` ID 對應語義。
- 沿用 `docs/implementation/PHASE_3B_10_E3B_5_CAREER_ORDERBOOK_ACTIVE_STATE_OWNER.md`：actor-local `OrderAgeTracker` 留給後續獨立 owner Phase。
- Architect source review 確認此為既有 tracker 的唯讀 owner copy，不新增 mutable owner、不改鎖序，無需新增 ADR。
- Career storage capability 持續 `UNSUPPORTED`。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.4 fixed participant roster。
- E3B.5 active OrderBook owner（只依賴其固定 Career roster 與 capture boundary，不以 Book 狀態重建 tracker）。
- E3B.11 trusted Career identity/day stamp 與 root→model lifecycle capture pattern。
- E3B.12 one-use root owner-copy pattern。
- 不依賴尚未採納的 E3B.3 玩家限價委託歷史提案。

## In Scope

- 新增 `CAREER_ACTOR_ORDER_AGE`／`PRIMARY`／revision 1 owner DTO，metadata 為 `PRESENT`、production continuity `UNKNOWN_UNPROVEN`、history coverage `INCOMPLETE`。
- 固定 17 個 `PRESENT` slot：`MAIN_FORCE:1`、`PLAYER:1`、`RETAIL_INVESTOR:1..15`；slot 身分沿用 `CareerParticipantAccountOwnerSnapshot.ParticipantRole` 與 ordinal，不用 display name 或物件 identity。
- 每個 slot 保存 immutable detached `Map<String, Long>`，原樣複製 `orderId → creationTimeMillis`。保留空 map、原始 timestamp、舊 ID 覆寫與尚未清理的殘留 entry；不可用 active OrderBook、capture clock 或 `captureAgesAt()` 推導、過濾或轉換。
- 每個 slot 記錄時間來源 binding：Main Force 與 15 個 Retail tracker 為 Career model logical clock；`PersonalAI` 繼承的 PLAYER tracker 為 `SYSTEM_UTC`。不得換時鐘、重算時間或把全部 tracker 宣稱為 logical-clock。
- 使用私有建構、one-use、可撤銷的 root permit；跨 `model.strategy` 的 raw copy seam 另要求 `StockMarketModel` 私有建構的 one-use permit，綁定 active root/model、actor、exact tracker、thread、CareerId、generation 與完整 capture stamp。
- Capture 在 root → model lifecycle lock 的既有 quiescent cut 執行。所有 tracker writer 由 Career model lifecycle/receipt gate 序列化；tracker 更新可能在 OrderBook engine lock 釋放後發生，因此本 Phase 不額外取得 engine lock、account lease 或其他鎖。
- 玩家 `PersonalAI` tracker 也列為 `PRESENT` 並原樣擷取，不因目前手動交易路徑未寫入它而假稱 `DISABLED`。

## Out of Scope

- 改變 `track`、`remove`、`retain`、`captureAgesAt`、`restoreAgesAt` 或任何委託建立／取消／成交行為。
- E3B.3 玩家限價單 lifecycle history、Retail bot order ticks、其他 NPC decision state、完整 NPC continuation、all-owner frame、歷史 writer、save/load/restore/publish、E3C、Career public API 與 UI。
- 新增或執行 tests/build/compile/Maven/UI；依使用者要求不過度驗證。

## Affected Files / Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerActorOrderAgeOwnerSnapshot.java`。
- `StockMainAction/src/main/java/StockMainAction/model/strategy/OrderAgeTracker.java`：新增只接受 typed one-use permit 的 detached raw-map copy seam；不公開裸 map 或 mutable tracker alias。
- `MainForceStrategyWithOrderBook.java`、`RetailInvestorAI.java`：新增 model-package-scoped actor copy seam；不修改 tracker writer 或 Legacy relative-age helper。
- `StockMarketModel.java`：驗證固定 17-slot roster，沿既有 model lifecycle/quiescent boundary 提供受限 owner capture，逐一簽發並撤銷 tracker permit。
- `GameSessionRuntime.java`：新增 package-private Career capture route 與私有建構、one-use、root/model/thread/stamp 綁定 permit。
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md` 新增 §2.115。

## Capture Boundary

- 只接受 active trusted Career root；legacy Career entry、Legacy、Sandbox、detached `RESTORING`、錯誤 model/generation/actor/tracker/thread/stamp、重複或已撤銷 permit 均 fail closed。
- Source stamp 保存 CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick 與 symbol，並在 root→model lifecycle critical section 內核對。
- model 在 lifecycle lock 下驗證 shared Career readiness/quiescent gate，且確認 Main Force exact role、PersonalAI exact player role 與固定 15 個 Retail actor。slot 缺漏、重複、錯型或時鐘 binding 不符時拒絕整份 owner capture。
- 每個 actor 的 raw map 只可透過其 package-private actor seam 和 exact actor/tracker-bound permit 複製；permit 單次消耗後即撤銷。任何 callback、I/O、OrderBook mutation、帳務讀寫或 tracker 清理都不在 capture 內。
- `OrderAgeTracker` 不同步；安全依賴 Career tick、actor order mutation 與 capture 共用 model lifecycle/receipt gate。不得為此新增鎖或改變鎖序。
- `PersonalAI` 的 superclass tracker 建立時使用 `Clock.systemUTC()`；Main Force/Retail 使用 Career model clock。這是現行來源差異，DTO 只記錄來源 binding 與 raw 值，不將其正規化。

## Acceptance Criteria

1. 只有 active trusted Career root 透過 package-private route 可 capture；root/model/generation/thread/stamp/readiness 不符、close/frozen/in-doubt 或 permit 重用皆拒絕。
2. DTO 精確包含 17 個固定 `PRESENT` slot：Main Force 1、Player 1、Retail 15；身份用 stable role/ordinal，不用 display name 或 object identity。
3. 各 slot 保存原始 order ID 與 signed `long` creation time；保留 entry、空 map、殘留資料、同 ID 覆寫結果，不轉相對 age、不按 active orders 過濾、不重新配發或推導 timestamp。
4. DTO 與巢狀 map immutable/detached；raw tracker-copy API 必須使用不可偽造、exact actor/tracker、thread/stamp 綁定、one-use、可撤銷 permit；不得輸出 live tracker/map alias。
5. 所有 tracker writers（含 restore writer）依 source crosswalk 有明確 lifecycle/receipt 或 RESTORING gate；Career active capture 只在同一 model lifecycle cut 擷取，不取得 OrderBook engine lock。
6. slot clock binding 清楚區分 Main Force/Retail Career logical clock 與 PersonalAI `SYSTEM_UTC`；不改 clock 或時間語義。
7. Legacy/Sandbox 原有 tracker、relative-age helper、virtual dispatch、restore 行為不變；不改撮合、帳務、OrderBook、E3A frame 或 Career public query。
8. 無 all-owner frame/save/load/restore/publish/UI 接線；Career storage 仍 `UNSUPPORTED`，此 DTO 不宣稱全委託歷史或完整 NPC continuation。

## Verification Strategy / Expected Evidence

依使用者「不要過度驗證」要求，不新增或執行測試、建置、編譯、Maven 或 UI。以 source crosswalk 核對全部 tracker writers、固定 17-slot construction/typing、root/model/child permit lifecycle、鎖序、clock binding、DTO immutability，再做 scoped diff/whitespace scan 與獨立 Reviewer source review。動態 permit/thread/lock、Legacy/Sandbox parity、clock 行為及 E3C restore 不宣稱已驗證。

## Implementation and Review Outcome

- AC1–AC4：PASS（source-only）。Root route、active generation/stamp、one-use permits、exact actor/tracker binding、固定 17 slots、raw timestamp preservation、detached immutable DTO 由 source review 確認。
- AC5–AC7：PASS（source-only）。tracker writer lifecycle/receipt 與 restore guard crosswalk 完成；capture 沿 root→model lifecycle cut，不取得 `engineLock`；Main Force/Retail 與 Player clock binding 分別記錄；本 Phase 未改 tracker writer 或舊模式相對 age helper。
- AC8：PASS。未接 all-owner frame 或 persistence；Career storage 仍為 `UNSUPPORTED`。
- 獨立 Reviewer 對 AC1–AC8 無 P0–P3 findings。DTO、Phase、inventory 文件與 E3B.13 實作插入範圍的 trailing-whitespace scan 通過。一般 `git diff --check` 在 `StockMarketModel.java:2160` 指出一行超出本 Phase 修改範圍的尾端空白；保留該行，避免改動無關工作樹內容。
- 本 Phase 原始結案時依使用者要求未執行測試、build、compile、Maven、UI 或動態 permit/lock 驗證；後續 shared compile recovery 的 production compile 已通過。Legacy/Sandbox parity、clock 執行期行為與 E3C restore 語義保留為 residual risk。

## Risks / Residuals

- `OrderAgeTracker` 使用未同步 HashMap；若未來有 writer 脫離 model lifecycle/receipt gate，capture 必須拒絕或重開架構，不能加一把局部鎖猜解。
- `PLAYER:1` tracker 使用 wall clock，和 Career logical clock 不同；E3C 必須另定 restore/downtime 語義，否則 restore fail closed。
- 原始 Order ID 重用保留目前覆寫語義；本 Phase 不補造或保留同 ID 的多世代歷史。
- 許多工作目錄來源已有 dirty/untracked 狀態；review 只涵蓋此 Phase 明列的符號與 diff，不替無關 hunks 背書。

## Rollback

只移除此 DTO、permit/capture seams 與本 Phase/inventory/gap 記錄；保留既有 tracker writers、相對-age query 與 Legacy/Sandbox 行為。Career persistence 繼續 fail closed。

## Open Questions / Implementer Boundary

- 沒有待決產品值。
- 只修改本 Phase 明列的 actor-age owner capture 與文件；不得接其他 actor state、all-owner frame、persistence 或 UI。
- 若發現任一 tracker writer 不受 lifecycle/receipt gate 約束、Roster/clock 無法驗明、permit 可跨 owner/thread 重用，或需要新鎖序，停止相關部分並回 Architect。
