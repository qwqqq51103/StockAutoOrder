# Phase 3B.10 E3B.7：Career Root Public Intelligence Owner

## Phase 狀態

**DONE_WITH_RESIDUAL_RISK**（2026-11-14，source-only review）。本 Phase 沿用已採納的 E3B ADR，不新增產品數值或 persistence capability。owner-only capture 完成不代表 Career 歷史完整或可存讀。

**後續共用編譯證據（2026-11-14）：**`CareerOwnerState` 現以私有 `EnumMap`／`EnumSet` defensive-copy helpers 建立不可修改副本；production compile 通過，`SimulationOwnedPublicIntelligenceBoundaryTest` 3/3 通過。該測試未直接涵蓋 helper 的 null value、enum 順序與來源 mutation 邊界；相關語義目前由 source review 支持。

## Goal

建立 revision 1 immutable DTO，精確複製 trusted Career root 的 bounded public L1/L2 intelligence journal、其私有 state owners，以及私有 `PublicMarketFactProvider` 的 depth predecessor/cache state。

`PRESENT` 僅代表目前 bounded owner state 可複製。Production continuity 是 `UNKNOWN_UNPROVEN`；transition/depth history 是 `INCOMPLETE` 或 `UNKNOWN`，不得宣稱完整。

## In Scope

- Root 私有 journal 的 trusted Career capture route、root/model one-use permit 與完整 capture stamp。
- Journal 的 retained transition FIFO、sequence/drop/policy/counter、seen sets、current views 與 last-current maps。
- L1 raw current map、transition FIFO、coalesced/expired counters。
- L2 raw current map、candidate windows、per-type/aggregate counters、transition FIFO 與 `lastAppliedTick`。
- Provider 的 depth predecessor FIFO、`cachedTick` 及 nullable `cachedFrame`。
- 本 Phase、owner inventory 與 gaps 文件。

## Out of Scope

- E3B.6 OrderBook `PublicMarketActivityJournal`。
- Stock、analyzer/candle continuation owner。
- NPC/actor state、`OrderAgeTracker`、G-06。
- 新增完整歷史 writer、改 `produce()` failure/overflow 行為、retention/壓縮或 public queries。
- Restore/research identity rebind、E3C、Career save/load/restore/publish、UI。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：owner-specific immutable DTO、trusted identity、coverage 與 fail-closed continuation boundary。
- [Career owner inventory](../architecture/career-continuation-owner-inventory.md)：root journal、transition retention 及 depth predecessor/cache 現況。
- [E3A.9 source inventory](PHASE_3B_10_E3A_9_CAREER_MARKET_INTELLIGENCE_ACTIVITY_OWNER_INVENTORY.md)：producer/query/capture ownership。

沿用 E3B ADR，不新增 writer 或改 retention。新增 writer、改變 producer failure/overflow contract、retention/壓縮、跨執行緒 producer 或 restore/research rebind 時，須另行重開 ADR。

## Dependencies

- E3A trusted root/model admission 與本 owner 所需的 Career quiescent/failure gate。
- E3B.1 trusted Career origin/identity。
- `GameSessionRuntime` 私有 active journal 及其單一 production `produce(model)` route。

本 Phase 不依賴 E3B.2 account owner、account mutation gate 或 exact OrderBook；model readiness gate 只驗證 Career root ownership、交易日凍結／close 狀態、in-flight admission/publication 與既有 failure state。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：active journal/root lifecycle 綁定與 permit route。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：model lifecycle/quiescent/failure gate 與 capture stamp 驗證。
- `StockMainAction/src/main/java/StockMainAction/model/CareerPublicIntelligenceCaptureIdentity.java`：root/model/journal 完整 immutable stamp。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationOwnedPublicIntelligenceJournal.java`：固定用途同步 copy；不得呼叫 produce/evaluate/view。
- `StockMainAction/src/main/java/StockMainAction/model/intelligence/BoundedMarketSignalState.java`：detached raw state copy。
- `StockMainAction/src/main/java/StockMainAction/model/intelligence/activity/BoundedParticipantActivityState.java`：detached raw state copy。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/PublicMarketFactProvider.java`：detached depth/cache copy。
- 新增 Career root public-intelligence owner DTO 與 capture permit。
- 更新 `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`。

## Owner Fields Crosswalk 與 DTO Contract

固定 manifest：owner kind `CAREER_ROOT_PUBLIC_INTELLIGENCE`、producer instance `PRIMARY`、revision `1`、capability `PRESENT`。Stamp 保存 `CareerId`、generation、day、phase、trading ticks、phase epoch、simulation tick、symbol 與 journal generation。

1. **Journal**：實際 retention policy、`lastProducedSimulationTick`、`nextSequence`、`droppedCount`、L1/L2 evaluation counts、production pass count、兩組 transition-kind maps、seen L1/L2 type sets、retained transition FIFO、current L1/L2 views、last-current maps。
2. **L1**：raw current map、256-entry transition FIFO、coalesced/expired counters。
3. **L2**：raw current map、每種 activity type 的候選 observation FIFO（含空 key）、per-type 與 aggregate candidate/activation/expiry/coalesced/conflict counters、transition FIFO、`lastAppliedTick`。候選 observation 與 evidence refs 原樣保留。
4. **Provider**：64-entry depth predecessor FIFO、`cachedTick`、明確 nullable `cachedFrame`。完整 cached frame nested fields 均保留；frame 內 `recentDepthSamples` 與 provider deque 分別保存，不互相推導。

所有 collections defensive-copy 並保留 source iteration/FIFO order、sparse map keys 與 empty candidate-window keys。Immutable domain records 可按既有 contract 重用；不保留 journal/state/provider/engine/model/root 或可變 alias。Deterministic L1/L2 evaluators 沒有 instance state，不序列化 evaluator object/constants。不得用 `view()`、metrics 或 public projection 代替 raw state。

### Coverage 與初始狀態

- `productionContinuity = UNKNOWN_UNPROVEN`；root transition coverage 在 `droppedCount != 0` 時標 `INCOMPLETE`，等於零時仍標 `UNKNOWN`。
- L1/L2 transition coverage 與 depth coverage 均標 `UNKNOWN`；256/64 筆是 bounded state，沒有足以證明完整來源的 high-water/drop metadata。
- 初始 sentinel 合法：journal `lastProducedSimulationTick=initialTick`、`nextSequence=0`、`droppedCount=0`、evaluation/pass counters 為 0、空 current views/maps/sets/deques；L2 `lastAppliedTick=-1`；provider `cachedTick=-1` 且 `cachedFrame=null`。
- DTO 的所有 source signed `long` sequence/high-water/counters 按 bit-pattern 原值保存，包括 overflow 後的負值；capture 不得算術調整、重設、飽和、校正或轉成會拒絕該值的 metrics DTO。未來 full-frame/restore 可拒絕特定狀態，但需另有明確契約。

## Capture Boundary

鎖序固定為 `root lifecycle → model lifecycle/quiescent gate → journal monitor → provider/L1/L2 child monitors`。Root permit 綁 exact root、model、current journal、thread、trusted CareerId、generation 與完整 stamp；model 以 private-constructor nested child permit 加私有 active-permit identity slot 限制唯一發行路徑。Journal 只能消耗 child permit，完整 stamp 由 permit 提供，不接受呼叫者自建的 Object key 或自行拼接的 stamp。Child permit 只把候選 journal 當不透明物件身分交 root 做 `==` 驗證，不用它當授權 key。Root 與 model gate 保持至全部 owner copy 完成；journal monitor 期間保持，子 monitor 依固定次序逐一取得/釋放，最後在仍持鎖時 revoke。

只讀取來源欄位。不得呼叫 `produce()`、engine `evaluate()`、state `view()`、provider `capture(model)`/reset、query/callback、OrderBook/account API 或 I/O。Journal replacement、wrong stamp/thread/generation、permit reuse 或不安全 lifecycle boundary 均拒絕。

## Acceptance Criteria

1. 只有 trusted Career root route 能取得 DTO；standalone journal 不得以自建 key/stamp 產出 owner DTO。root/model/journal/thread/CareerId/generation/stamp 不符、permit 重用或 capture gate 不安全即 fail closed。
2. DTO 按 crosswalk 複製 journal、L1/L2、policy、views/maps 與 provider state；capture 不執行 producer/evaluator/view，也不重建 derived state。
3. 原樣保留 FIFO、稀疏 map、empty candidate-window key、sets、nullable cache 與合法 initial sentinels；immutable records 與巢狀 collections 全部 detached。
4. Provider depth deque 與 cached frame 的 prior-depth list 分別保存，不互相推導。
5. DTO 明確保留 `UNKNOWN_UNPROVEN`/`INCOMPLETE`/`UNKNOWN` coverage；`PRESENT` 或 `droppedCount == 0` 不代表完整。
6. Sequence/high-water/counters 的 source signed `long` bit-pattern（含負值）逐值複製，不作算術、重設、飽和、修正或 metrics 轉換；producer overflow 行為不在本 Phase 改動。
7. 不新增 history writer、不改 producer/sequence/retention/depth cache semantics，不觸及 E3B.6、actors/G-06、E3C 或 UI。
8. Career save/load/restore/publish 仍 fail closed；DTO 不接入 persistence 或一般 Career API。

## Acceptance Results

1. **PASS** — package-private root route 只從 active trusted Career root 發 permit；model private-constructor child permit 經 private active-permit identity slot 綁定；standalone Journal 無法自建 key/stamp 產生 DTO。
2. **PASS** — Journal、L1/L2、provider 都直接 copy raw owner fields；路徑未呼叫 producer、evaluator、view 或 market provider capture。
3. **PASS** — collections defensive-copy，保留 FIFO、稀疏 keys、empty candidate-window keys、sets、nullable cache 與初始 sentinel。
4. **PASS** — provider depth predecessor deque 與 cached frame 內的 prior depth 分開保存。
5. **PASS** — continuity 為 `UNKNOWN_UNPROVEN`；歷史 coverage 只標 `UNKNOWN`／`INCOMPLETE`，不將 `PRESENT` 或零 drop 解讀為完整。
6. **PASS** — source signed `long` sequence/high-water/counters 原值複製，未做算術、正規化或 metrics 轉換。
7. **PASS_WITH_RESIDUAL** — scoped source review 確認未改 producer/writer/retention、E3B.6、其他 owner 或 UI；由於多個來源檔在工作樹是 untracked，Git 無 baseline diff 可證明 producer 原行為前後一致。
8. **PASS** — DTO 未接入 persistence 或一般 Career API；Career save/load/restore/publish 仍 fail closed。

## Test Strategy

依使用者「不要過度驗證」要求，可採 scoped source review 與 `git diff --check`，不跑完整 Maven 或 UI。若需要動態證據，只限初始 sentinel、一次 completed produce、bounded retention/drop、detached copy、coverage labels 與 stale/reused permit/quiescent rejection；本 Phase 不要求擴大測試。

## Expected Evidence

- 每個 authoritative field 對照 DTO 欄位的 source crosswalk。
- root→model→journal→child monitor 與 permit binding/revoke 證據。
- source review 確認 Journal 無 public arbitrary Object-key constructor/capture overload；模型 child permit constructor 私有且由 active-permit identity slot 綁定。
- source review 確認無 evaluate/view/callback/book/account/`PublicMarketFactProvider.capture()`。
- coverage 明確保留 unknown/incomplete，不宣稱 full frame。
- Reviewer 結果、scoped diff 與未執行動態測試的 residual。

## Risks

- `produce()` 多步更新且沒有 sticky failure marker；scheduler 可忽略 `IllegalStateException` 後繼續。即使 `lastProducedSimulationTick` 追上 model tick，也不能證明之前無中途失敗。
- 本 Phase 原始結案時未執行 compile、tests、Maven、UI 或動態鎖／permit 驗證；後續 shared recovery 已通過 compile，且 boundary test 3/3。root/model 鎖競態、permit 重用／撤銷、initial sentinel 執行期結果及 Legacy/Sandbox parity 仍未驗證。
- DTO/permit 是同 JVM trusted-code boundary，不是抵抗 reflection 或惡意 bytecode 的安全沙箱；後續 all-owner frame 不可只憑 DTO 外形宣稱 provenance。
- `nextSequence`/counter overflow contract 未定義；本 DTO 原樣保存狀態，不能修復或宣稱可續存。
- L1/L2/depth histories 有界且缺共同 coverage marker；root transitions 即使無 drop 仍無法證明 producer continuity。
- Current views/last-current maps 可能在部分 producer failure 下呈現不同狀態；必須分別精確保存，不互相對帳修復。
- Research references 的 stable rebind/generation semantics 不在本 Phase。

## Rollback

移除本 Phase 新增 DTO、permit、capture routes、child copy seams 與文件/測試；保留既有 journal producer、writer、retention/query 行為及 E3A/E3B slices。Career save/load/restore/publish 繼續拒絕，不重建或清除 journal state。

## Open Questions

沒有阻擋 bounded-copy DTO 的產品決策。完整歷史 writer/coverage、producer partial-failure/overflow/freeze contract、history 壓縮容量，以及 E3C restore/research rebind 留待後續 Phase；變更上述 boundary 時重開 ADR。

## Implementer Boundary

只實作 root public-intelligence bounded owner DTO、one-use permit、root/model/journal/child snapshot seams 與本 Phase 文件。不得改 producer、writer、retention、public query、research、其他市場 owners、actors/G-06、E3C 或 UI。未解 P0/P1 不得宣告 Phase Done。

## Implementation Evidence (2026-11-14)

- Added the trusted root → model → journal → child-owner capture route. The root permit binds the active trusted Career identity, exact current journal, issuing thread and complete day/phase/tick/symbol/generation stamp. The model issues a private-constructor child permit through its private identity slot; Journal capture consumes it and root/model permits revoke in `finally`.
- The model gate checks only Career root ownership and current quiescent/failure state; it does not depend on the E3B.2 account owner, account mutation gate or exact OrderBook. Permit revalidation under Journal synchronization performs no root/model lock acquisition.
- Removed the public arbitrary-Object capture-key path while keeping the existing three- and four-argument journal constructors. Raw DTO sections and coverage semantics match the owner crosswalk above.
- Independent Reviewer source-only review: **No findings; no P0–P3**. AC1–AC6 and AC8 PASS; AC7 PASS_WITH_RESIDUAL as documented. `git diff --check` on scoped tracked changes reported no whitespace errors (one original-line-ending notice for `gaps.md`); targeted trailing-whitespace scan of the new E3B.7 files found no matches.
- At this Phase's original closeout, no compile, tests, Maven, UI or dynamic checks were run. The later shared compile recovery passed production compile and its focused boundary test passed 3/3; that test does not directly exercise enum helper null/order/mutation edges. Root/model lock races, runtime permit rejection/reuse/revoke, initial sentinel runtime behavior and Legacy/Sandbox parity remain unverified. Career persistence remains unsupported; this is not an all-owner frame or a playable multi-day Career loop.
