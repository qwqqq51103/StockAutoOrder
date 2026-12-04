# Phase 3B.10 E3B.36J.1：Career OrderBook Public Activity History Owner

**Phase ID：** `PHASE_3B_10_E3B_36J_1_CAREER_ORDERBOOK_PUBLIC_ACTIVITY_HISTORY_OWNER`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`（2026-11-23）。  
**Architecture Decision：** [E3B exact-continuation ADR — E3B.36J.1 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j1-career-orderbook-public-activity-history-owner)

## Goal

只為 trusted fresh Career 保存 install-after baseline 以後的真實匿名 OrderBook activity events，並在 root/model/OrderBook admission 下輸出 detached owner snapshot。提交結果不明時，先凍結後續 Career 狀態變更。不得宣稱 bootstrap 前完整、quote/depth event history、G-06 link、all-owner continuation 或 storage。

## In Scope

- 在 trusted fresh Career 的 OrderBook 內安裝 private append-only activity history owner；保存 source journal 的 exact immutable events 與 real source sequence。
- 為 accepted LIMIT、cancel、ordinary fill、FOK batch 與 DAY-close cancellation 所有 source prepare/commit/failure/cleanup 分支建立 crosswalk。
- 在不可逆 book/account mutation 前準備 owner append 容量及 checked sequence evidence；同 source commit 順序確認 exact event。
- 取得實際 day/phase/epoch stamp 的 route，並維持 root → model lifecycle → OrderBook → engine lock 順序。
- 建立 source owner 的 detached capture，並使 root state-changing command、36I aggregate capture 在 owner `IN_DOUBT`／frozen 時 fail closed。
- 僅為可信新 Career 安裝；其他模式及 bounded `PublicMarketActivityFrame` 語義保持不變。

## Out of Scope

- E3B.36J.2：book mutation 完成後的 quote/depth event history。
- E3B.36J.3：G-06 實際 consumed-frame links、研究引用 join 與 eligible 60-logical-tick summary。
- E3B.36K bootstrap no-gap、跨 owner source/reference reconciliation 與 full all-owner frame。
- Career save/load/restore/publish、E3C storage/durability、native UI 或玩法調整。
- 新增 participant identity、改變 Legacy/Sandbox 或既有 bounded journal frame 的 visible behavior。

## Dependencies

- E3B.36I trusted Career root 與 model lifecycle admission。
- `OrderBook`、`PublicMarketActivityJournal`、`PublicMarketActivityEvent` 目前的 event sequence、prepare/commit 與 FOK/close 分支。
- 已採納的 30 trading days 詳細保留與全檔 128 MiB/256 MiB 限制；本 Phase 不執行 summary/eviction。

## Affected Modules／Files／Contracts

- `model/core/OrderBook.java`：owner install、source event commit branches、failure latch、OrderBook same-admission capture。
- `model/core/PublicMarketActivityJournal.java` 與 `PublicMarketActivityEvent.java`：real source sequence、commit evidence、bounded source behavior。
- `model/StockMarketModel.java`：trusted root install、lifecycle stamp transfer、activity failure status／mutation gate。
- `persistence/session/GameSessionRuntime.java`：trusted root install/capture、root command fail-closed checks、36I aggregate capture rejection.
- 新增 private event owner 與 immutable detached snapshot；不新增 arbitrary writer API。
- 本 Phase、E3B ADR、owner inventory、`gaps.md`、GDD 09 與 E1–E4 index。

## Acceptance Criteria

1. **Trusted install-after baseline**
   - Owner 只能由 trusted fresh Career 安裝，baseline 必須在正確 root/model/OrderBook admission 下取自 source journal high-water。
   - Positive coverage 僅從 baseline 後開始；不回填 bootstrap 或 install 前資料。Baseline、source prefix 或 install 時點不明即拒絕 capture。

2. **Exact anonymous event history**
   - 保存 source 真正提交的 `LIMIT_ORDER_ACCEPTED`、`LIMIT_ORDER_CANCELLED`、`TRADE_SETTLED` 等 activity event 原值：source sequence、tick、kind、side、price、quantity。
   - Identity 使用 CareerId + producer kind/instance + real producer sequence。保留原始順序及同 tick 複數 event；不依 tick 去重、不推導 participant identity。
   - Owner install 後 append-only；本 Phase 不 summary、不 eviction，至少滿足最近 30 個 trading days 詳細保留要求。

3. **Source prepare/commit/failure crosswalk**
   - 對一般 LIMIT、取消、成交、FOK batch、DAY close 的每個 event prepare/commit/cleanup 路徑列出來源與 owner reservation 對應。
   - 在不可逆 account/book mutation 前完成 owner 容量與 checked sequence preparation。只在可證明 source 尚未 commit 時釋放 pending reservation；source commit 後保存同一 event 與 source sequence。
   - 不得以 `commitPrepared()` 的 void return 或 bounded deque 事後掃描當成 commit proof。

4. **Unknown commit fail closed**
   - 若 source event 已提交或 outcome 未知，而 owner append/publication 結果未知，須在相關 model lifecycle 與 engine lock 仍受保護時先將 owner 設為 sticky `IN_DOUBT`，並以確切 OrderBook authority 在 `finally` 設定 `careerOrderAdmissionFrozen` 與固定安全 failure reason。
   - 保留 close 的既有 close-in-doubt outcome、已結算交易 publication 順序及既有 fail-stop semantics；不得使用 E3B.36I tick-pass permit。
   - 後續 tick/book mutation 必須拒絕；不宣稱 root history failure cell 已 reject 或 scheduler 已 drain。
   - GameSessionRuntime 所有 Career 狀態變更入口須在第一個 side effect 前檢查 activity-history failure gate，至少涵蓋 open/close/advance-day、start/speed、研究 mutation、交易/委託 mutation；generic Career `withCurrentSession` 不得成為繞過入口。拒絕不得清除輸入或造成部分變更。

5. **Detached capture fail closed**
   - 在同一 trusted root/model/OrderBook admission 下輸出 immutable detached event snapshot，保存 install baseline、event prefix/high-water、day/phase/epoch stamps、pending 與 failure state。
   - Capture 前後都拒絕 pending、source-prefix mismatch、`IN_DOUBT` 或 frozen。
   - 既有 E3B.36I eight-owner capture 必須檢查此 failure gate；不得在 gate 未接入時宣稱該 cut 包含 36J.1 owner。
   - 只宣稱 post-install activity prefix；不得宣稱完整 market history 或 all-owner continuation。

6. **Lifecycle stamps and lock order**
   - day/phase/epoch 只能由已持有 model lifecycle 的 boundary 取得，再傳入 engine path；engine lock 內不得回取 model/root lock。
   - Install、event commit、failure latch 與 capture 維持 root → model lifecycle → OrderBook → engine → owner 次序；不等待外部 callback。
   - 任一 source branch 無法取得可信 lifecycle stamp 或維持鎖序時，該 branch blocked，不補預設值。

7. **Compatibility and validation**
   - Existing bounded activity frame、Legacy/Sandbox/untrusted Career 行為及 E3B.36I standalone semantics 不變；`CareerStorageCapability` 維持 `UNSUPPORTED`。
   - Production compile 與獨立窄幅 Terra Max source review 完成；不新增或執行 tests、full suite、soak 或 UI checks。AC 結果、source crosswalk 與未動態驗證 residual 記錄在 Phase。

## Test Strategy

Production compile 加獨立窄幅 Terra Max source review；不新增或執行 tests。Reviewer 核對全部 OrderBook source branches、owner reservation/failure ordering、root API 首副作用 gates、capture fail-closed、鎖序及舊模式相容性。

## Expected Evidence

- event kind → prepare/commit/outcome → owner append/reservation/failure crosswalk，包括 FOK 與 close 專用分支。
- trusted install-after baseline 與 source sequence/high-water 對帳。
- lifecycle stamp 傳入及完整 lock-order evidence。
- 交易／研究／日界／scheduler root mutation routes 在副作用前檢查 failure gate 的 source crosswalk。
- detached snapshot、36I aggregate rejection、compile 及 independent review evidence。

## Risks

- bounded 256-event journal 淘汰事件後無法事後回補；必須在真實提交路徑同步保存。
- source event commit 可能早於實際 book fill；該 event 不代表 post-fill quote/depth state。
- append-only history 增加記憶體及 capture 成本；30 日容量、allocation/commit failure 與 runtime lock interleavings 不由 compile/source review 證明。
- 若任何 root mutation route 漏過 failure gate，owner `IN_DOUBT` 後仍可改變 Career 狀態。

## Rollback

停止建立新的 trusted Career；活躍 root 結束後整體移除 owner、failure gate 與 event wiring。不在 live root 熱卸載、不重播或回滾已提交事件。Rollback 後不宣稱完整 activity history。

## Open Questions／Stop Conditions

無待使用者產品數值決策。若無法確認 source sequence/commit outcome、install baseline、lifecycle stamp、root API gate、FOK/close branch authority 或 fail-closed capture，停止受影響路徑並回報；不得用 bounded frame、tick-pass permit、事後掃描或合成 participant identity 補缺口。若需要 root reject/drain bridge，回到 Architect reopen gate。

## Implementer Boundary

只實作可信 fresh Career 的匿名 activity owner、source crosswalk、failure admission gate 與 detached capture。不得納入 36J.2、36J.3、36K、storage 或 UI。交易／併發範圍須由 worker 與獨立 reviewer 以 `gpt-6.1-terra/max` 執行。

## Implementation Result（2026-11-23）

- **AC1–2：PASS。** Trusted fresh Career 在 root claim 後，以 bounded source journal 的 `latestSequence` 安裝 post-install baseline。Owner 保存原始 immutable event、producer sequence 與逐事件 day/phase/ticks/epoch stamp；識別為 CareerId + `CAREER_PUBLIC_MARKET_ACTIVITY` + `ORDER_BOOK:PRIMARY`。不回填、不去重、不做 summary／eviction。
- **AC3：PASS。** LIMIT 接受、一般取消、普通成交、FOK batch 與 DAY close 先準備 owner 容量／checked sequence，再進不可逆 source mutation。Journal 的 `CommitEvidence` 由 source mutation 路徑直接回報；已確認未提交才釋放 reservation，未知結果保留 pending 並設 `IN_DOUBT`。未以 bounded deque 事後掃描推定 commit。
- **AC4：PASS。** Lifecycle stamp 在 model admission、engine lock 之前建立並以一次性 model-issued permit 傳入。Activity owner failure 會以 exact OrderBook authority 在鎖內設 sticky failure 與 frozen 狀態；成交／FOK 的既有 source journal→book 順序及已提交交易 publication 會先完成，接著才 latch failure。Close `NOT_COMMITTED` 保留原 evidence semantics；fatal `Error` 在必要 publication/freeze 後原樣重拋。GameSessionRuntime 的 active mutation gate 覆蓋交易日、scheduler/speed、研究、交易、matching/news、subscription 與 publish；stop、detach、close 等 teardown 清理仍可執行。
- **AC5–6：PASS。** Detached capture 在 root/model/OrderBook 同一 admission 下拒絕 pending、`IN_DOUBT`、frozen 或 source/owner high-water 不一致；36I aggregate capture 經同一 root failure gate。OrderBook 不在 engine lock 下回讀 model/root lifecycle stamp。
- **AC7：PASS。** 非 trusted Career、Legacy、Sandbox 的既有 bounded activity frame 與 source→book commit 順序保持原行為；不新增 storage、save/load、UI 或 36J.2/36J.3/36K 能力。
- **驗證：** `mvn -q -DskipTests compile` 通過。獨立 Terra Max source review `PASS_WITH_RESIDUAL`，無未解 P0/P1/P2。依 Phase 不新增或執行 tests、soak 或 UI checks。
- **Residual：** append-only owner 的 30 日容量／全存檔預算、allocation／commit failure injection 與 runtime lock interleavings 未動態驗證。Career storage 仍 `UNSUPPORTED`；此 owner 不證明完整 bootstrap history 或 all-owner continuation。
