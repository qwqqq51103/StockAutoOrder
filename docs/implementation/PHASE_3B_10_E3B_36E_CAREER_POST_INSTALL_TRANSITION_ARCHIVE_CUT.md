# Phase 3B.10 E3B.36E：Career 安裝後公開情報 Transition Archive 完整性

**Phase ID：** `PHASE_3B_10_E3B_36E_CAREER_POST_INSTALL_TRANSITION_ARCHIVE_CUT`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`（2026-11-17）；Architecture Decision 為 `ACCEPTED_WITH_GATES`。Production compile 通過，獨立窄幅 review `PASS_WITH_RESIDUAL`，無未解 P0／P1。

## Goal

在 E3B.36D 四-owner cut 上加入第五個公開情報 transition archive owner，並以可信 validator 證明：從 trusted journal 安裝 tick 到 capture tick 之間，L1／L2 producer transitions 已完整歸檔。證明範圍只限安裝後的 transition archive prefix。

## In Scope

- 新增固定用途 trusted root route 與五-owner detached envelope。
- 在同一 root lifecycle → model lifecycle admission 內，先使用既有 one-use public-intelligence permit 複製 journal／archive 並撤銷 permit；釋放 journal monitor、保留 root／model lifecycle locks，再簽發 E3B.36D permits，直接執行既有四-owner model route。
- 由可信 validator 從實際 journal／archive snapshot 推導 `POST_INSTALL_PRODUCER_TRANSITIONS_COMPLETE`；呼叫端不得自報完整。
- 對照 journal 與四-owner cut 的 CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick、symbol 等 stamp。
- 僅更新本 Phase、owner inventory、gap 與 E1–E4 進度索引。

## Out of Scope

不證明 30 日 quote／depth、每 tick 未變更的 raw frames、raw OrderBook activity、actor decision facts、all-owner continuation、restore 或 Career save／load／publish；不改 E3B.25B producer/archive、bounded query、E3B.36D 四-owner API、V1／V2、既有模式行為或 UI。

## Architecture Decision Reference

[E3B exact-continuation ADR：E3B.36E addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36e-trusted-producer-transition-archive-completeness)、E3B.36D Phase、E3B.25B-D producer wiring 與 E3B.25B-E coverage-start metadata。

## Dependencies

- E3B.25B trusted journal installation baseline、L1／L2 producer/archive wiring 與 archive capture。
- E3B.36D 四-owner capture route。
- 既有 active-pass、pending-candidate、authority、sticky-failure、close 與 owner gates。
- 任一來源邊界或 stamp 無法證明時，該 capture 必須 fail closed。

## Affected Modules／Files／Contracts

- `persistence/session/GameSessionRuntime.java`：五-owner root route；先複製／撤銷 journal permit，再於同一 root／model admission 簽發四-owner permits，不重入 E3B.36D root wrapper。
- `model/StockMarketModel.java`：固定用途 composition route，維持 root → model → journal，之後 root → model → OrderBook／engine／account 的既有鎖序。
- `application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`、`CareerPublicIntelligenceOwnerSnapshot.java`、`CareerPublicIntelligenceTransitionArchive.java`：僅作為現有 snapshot、baseline、counts、high-water 與 pass metadata 來源，不擴大一般 query/API。
- E3B.36D 四-owner result DTO，以及新增五-owner envelope／completeness evidence。
- 本 Phase、owner inventory、`docs/architecture/gaps.md` 與 E1–E4 進度索引。

## Acceptance Criteria

1. Journal/archive snapshot 與 E3B.36D cut 共用 ADR 指定的可信 Career stamps；任一 mismatch、active pass/candidate、authority、sticky failure、close failure 或 `IN_DOUBT` 都拒絕整個五-owner cut。
2. 擷取順序符合 ADR：root／model locks 下先完成 one-use journal permit capture 並撤銷；journal monitor 釋放後，再在 root／model locks 仍持有時執行四-owner cut。不得從 engine lock 取得 journal monitor，不得巢狀呼叫 root wrapper。
3. 定義 `delta = snapshotSimulationTick - coverageStartTick`，並確認 baseline 來自 trusted journal 安裝時的 `coverageStartTick`。
4. `delta == 0` 時必須無 archive records，L1／L2 evaluation count 與 production-pass count 均為 0，`lastCompletedPassTick == -1`；pass outcome 僅可為 `NONE` 或能證明 mutation-free 的 `PREVENTED`。
5. `delta > 0` 時，`lastProducedTick` 與 `lastCompletedPassTick` 必須等於 snapshot tick；journal confirmed source prefix／high-water 必須與 archive 相符；L1 evaluation、L2 evaluation、production-pass counts 各自必須等於 `delta`。最後一次 mutation-free `PREVENTED` 可接在最近完成 pass 後，不使已確認 prefix 失效。
6. 保留 archive append 順序與既有 sequence 驗證。bounded query deque 的 `droppedCount` 只表示 query retention，不能推論 archive loss；新 evidence 不升級 `CareerPublicIntelligenceOwnerSnapshot` 的通用 coverage／continuity。
7. 五-owner envelope 只增加 post-install transition completeness evidence；不得改動既有 owner、producer 或 bounded public query 行為。
8. 五-owner aggregate continuation 仍為 `UNKNOWN_UNPROVEN`／`INCOMPLETE`；Career storage 維持 `UNSUPPORTED`。

## Acceptance Criteria 結果

1. **PASS_WITH_RESIDUAL。** Journal 與四-owner capture identity 的 Career stamps 逐欄比對；既有 journal active-pass、candidate、authority、sticky-failure、close 與 `IN_DOUBT` gates fail closed。
2. **PASS_WITH_RESIDUAL。** Root/model admission 內先複製 journal，釋放 journal monitor 並 revoke one-use permit，再由 root callback 簽發四-owner permits；直接接既有 model 四-owner route，沒有重入 root wrapper。
3. **PASS_WITH_RESIDUAL。** `coverageStartTick` 取自 trusted root journal snapshot，validator 以 capture tick 減 baseline 計算 `delta`。
4. **PASS_WITH_RESIDUAL。** 零 delta 要求 archive 空、L1／L2 evaluation 與 production pass 為 0、last completed tick 為 -1；只接受 `NONE` 或帶 trusted preparation stamp 且無 pending mutation 的 `PREVENTED`。
5. **PASS_WITH_RESIDUAL。** 正 delta 要求 journal last-produced tick 與 last completed pass tick 等於 capture tick、evaluation／pass counts 各等於 delta，並比對 source-confirmed 與 archive prefix high-water；無 mutation 的末次 `PREVENTED` 可保留已完成 prefix。
6. **PASS_WITH_RESIDUAL。** Archive entries 維持既有連續 sequence／high-water 檢查；bounded query `droppedCount` 不參與 completeness 判定，通用 coverage／continuity 沒有升級。
7. **PASS_WITH_RESIDUAL。** 新 envelope 只組合既有四-owner cut 與 public-intelligence owner snapshot；不改 producer、owner 或 public query。
8. **PASS_WITH_RESIDUAL。** 新 envelope 明確回報 `UNKNOWN_UNPROVEN`／`INCOMPLETE`；未變更 `CareerStorageCapability.UNSUPPORTED`。

Production `mvn -q -DskipTests compile` 通過。獨立 Reviewer 修正前發現 evidence record 可被呼叫者自造的 P1；已改成 private constructor 的不可變 evidence class，targeted re-review 關閉該 P1，整體 source review `PASS_WITH_RESIDUAL`。沒有新增或執行 tests。

## Test Strategy

只執行 production compile 與獨立窄幅 source review；不新增或執行 tests。Review 核對 trusted baseline provenance、delta 分支、counts／high-water、permit revoke 順序、journal monitor 與 engine lock 次序、五-owner stamps 及 fail-closed gates。

## Expected Evidence

Production compile 結果；journal 安裝與 producer 呼叫鏈定位；零／非零 delta、`PREVENTED`、counts／high-water 驗證邏輯；journal snapshot 到五-owner envelope 的 stamp 對帳；獨立 Reviewer 結果。

## Risks

- `delta` 與 pass／evaluation count 不一致會錯誤標記 archive 完整。
- 把 query deque `droppedCount` 當 archive loss，或將一般 coverage 升為 complete，會越過 ADR 的證明邊界。
- 五-owner cut 不代表 raw unchanged tick frames、30 日 quote／depth、完整 Career continuation 或可存讀。
- 零 transition、mutation-free `PREVENTED`、count／high-water mismatch、動態 lock interleavings、permit misuse 與 failure injection 不在本 Phase 的動態驗證範圍。

## Rollback

只移除五-owner composition、completeness validator／evidence 與直接文件索引；保留 E3B.36D 四-owner API、E3B.25B producer/archive 及現有 owner 狀態。不修復或重播歷史。

## Open Questions／Stop Conditions

無待使用者決策。若無法從 trusted snapshot 證明安裝 baseline、delta 或 mutation-free `PREVENTED`；counts／confirmed prefix／high-water 不符；或實作必須巢狀重入 root wrapper、反轉鎖序、改變 producer/archive/query contract，停止並維持 `PENDING`。

## Implementer Boundary

只實作第五 owner 的 detached composition 與可信 completeness evidence，以及直接進度文件；不得納入其他 owners、存讀、durability、restore 或玩法。此範圍涉及交易／帳戶同切面 capture，必須以 production compile 與獨立窄幅 source review 收尾；不加測試或跑測試。
