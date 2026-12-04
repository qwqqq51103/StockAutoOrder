# Phase 3B.10E3A.7：Career raw-information boundary closure

## 狀態

`PENDING`。使用者已採納 [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md) 的七項公開資訊規則（2026-11-12），產品語義不再待決；各 consumer 遷移、Career raw-access denial 與驗收證據仍未完成。相依欄位在實作及證據完成前不得標 PASS。此 Phase 不開啟 Career 存讀或正式 Career 啟動。

## Goal

封閉 Career 一般呼叫端取得 live NPC／model 資料的路徑，同時保留核准的公開行情、玩家本人交易／研究查詢與正常 tick。可信 consumers 必須先遷移至用途固定、immutable、沒有 live core reference 的路徑，再拒絕 Career raw access。

## In Scope

### Gate A：Consumer migration

- 分開 Career public market、player-private 與 trusted-internal 資料路徑。
- 遷移 `PublicMarketFactProvider`、simulation-owned public intelligence journal、玩家成交研究證據、玩家曝險與正式查詢中已核准的本人資料。
- 保留 Career 現有撮合、帳務、tick、RNG、研究與交易 command 路徑。
- Retail AI 維持建構期 model-owned book 接線；不改成依賴 Career 公開 getter。
- Career 公開蠟燭與正式交易快照只消費固定 OHLC／量能 DTO；raw candle continuation getter 在 Career 拒絕。
- 未核准或資料語義未決的欄位維持未提供；不使用假值、靜默截斷或未知即空簿。

### Gate B：Career raw-access denial

Gate A 需要的可信 consumers 遷移後，拒絕 Career 一般呼叫端取得：

- `getOrderBook()`、`getTraderSnapshots()`、raw transaction history／listeners／attribution 與其他可取得 live actor／account 的 owner routes。四個 `StockMarketModel` identity getters 的 Career denial 由 [named actor identity alias slice](PHASE_3B_10_E3A_7_NAMED_ACTOR_IDENTITY_ALIAS_BOUNDARY.md) 追蹤；`getUserInvestor()` denial 由 player-strategy alias slice 追蹤。
- Public static `ImportantActorRegistry.defaults()` 的無 session 資訊路徑由 [registry factory boundary child Phase](PHASE_3B_10_E3A_7_IMPORTANT_ACTOR_REGISTRY_FACTORY_BOUNDARY.md) 另行處理；本 parent Phase 仍須完成其他 raw aliases、listeners、diagnostics 與 consumer migration。
- `GameSessionRuntime.currentModel()`、公開 `withCurrentSession(Function)` 和含 old/new live model 的 Career publication callbacks。
- Career 的敏感 `ModelListener`／`TransactionListener` payload；對 `ModelListener` 必須在派送端隔離，因 `StockMarketModel.listeners` 是公開可變清單。
- 玩家可見輸出中的 Main Force 等角色私有帳務／成本／部位日誌。
- Lao Wang exact continuation、全體 RNG continuation、散戶帳務平均值等一般 query／diagnostic 出口。

Legacy／Sandbox 行為及 V1/V2 wire 不變。`OrderBookSnapshot`、NPC actor-local depth 與玩家 exposure DTO 不得互換成公開 Career market-data contract。

## Out of Scope

- E3A 完整 owner/mutation inventory 的其他尚未遷移切片；不得以本 Phase 代替 E3A Done。
- Career exact continuation／history owners（E3B）、strict storage、trusted restore/publish、durable close checkpoint（E3C）。
- Career `GameMode`／正式應用啟動路徑、跨日新聞與事件產品規則、多日玩法循環（E4）。
- Legacy／Sandbox 行為重寫、V1/V2 wire 變更、原生 UI 或視覺驗收。

## Architecture Decision Reference

- [ADR：E3A.7 Career raw-information boundary closure](../architecture/adr-career-information-boundary-e3a7.md)
- [ADR：Career E3A capture/durability](../architecture/adr-career-persistence-e3a.md)
- [Career owner/mutation inventory](../architecture/career-continuation-owner-inventory.md)
- GDD §6.2–6.3、§7；既有玩家曝險、NPC 匿名深度、玩家成交研究 ADR。

## Dependencies

- E3A.1–E3A.6 的帳務 mutation gate、tick/order admission、capture mechanism probe 與 Career persistence fail-closed 已有局部證據。
- 2026-11-11 原九類回歸矩陣 56/56；依複審修正後，`GameSessionPersistenceCareerGateTest` 4/4、`StockMarketModelCareerAliasGuardTest` 3/3 分別重跑通過。前者驗證六種 persistence service 操作的拒絕堆疊來自 `GameSessionPersistenceService.assertCareerStorageCapability`，後者驗證九個 Career getter guards、News Sandbox／Legacy 相容及 Legacy Kevin Optional 有值。此切片獨立複審 PASS，無未解 P0/P1/P2/P3。測試未證明所有 filesystem probe 或既有 slot bytes 不變。
- Career save/read/load/restore/publish 必須繼續 fail closed；不得把 E3A.6 probe 當 query 或 persistence input。
- Career 尚無正式 `GameMode`／應用啟動路徑；本 Phase 驗證限 runtime/model/application boundary。

## Affected Modules／Files／Contracts

- `StockMarketModel.java`、`Order.java`、`OrderBook.java`、`Transaction.java`、`TransactionAttributionIndex.java`、`FormalTradingSnapshotProjector.java`
- `PublicMarketFactProvider.java`、`SimulationOwnedPublicIntelligenceJournal.java`
- `FormalTradingQueryFacade.java`、`PlayerOrderBookExposure*`、玩家成交研究投影
- `GameSessionRuntime.java`、session publication listener contract
- `StockMarketController.java`、MarketLogger 輸出路徑
- Career owner inventory、query/boundary/listener/runtime tests

## Acceptance Criteria

1. 每個已遷移可信 consumer 讀取用途固定的 immutable projection；Career public、player-private、trusted-internal 資料不可混用。
2. Career 公開市場資料不包含 NPC owner、per-order ID、trader type、account、真實交易 attribution 或玩家私人曝險。
3. Career player-private query 只描述目前玩家本人；撤單 ID 僅出現在本人 working-order 路徑，caller 不得指定任意 Trader。
4. 本 Phase 列出的 Career raw getter、callback、listener、logger 與 continuation/diagnostic 出口均拒絕或隔離；Legacy／Sandbox 路徑與 V1/V2 wire 保持相容。
5. Career tick、已核准的玩家研究與交易 command 不因資訊邊界 guard 中斷；Career persistence 仍 fail closed。
6. 本人成交研究的 counterparty label 遵從現行 `UNVERIFIED`／`UNKNOWN` contract，不形成全市場 participant attribution。
7. 對每個 raw 出口有 denial 或派送隔離證據，並對應測試與 source-use inventory；未決欄位不可標 PASS。
8. E3A.7 PASS 不代表整體 E3A、E3B、E3C 或 E4 完成；其他 owner admission、完整 continuation 和 durable storage 繼續獨立驗收。

## Test Strategy

- 對 Career 每個 raw getter／session callback／listener／log／continuation path 做拒絕或隔離測試，並涵蓋 Legacy／Sandbox 相容路徑。
- 定向驗證 public fact provider／journal tick、玩家研究成交、玩家 exposure、正式 query、session generation 與交易 command。
- 用 NPC 帳務、身份與策略真值作 sentinel，確認未出現在 Career DTO、listener payload 或玩家可見日誌。
- 對公開可變 listener 清單驗證派送端隔離。
- 執行相關編譯與定向測試；不跑完整 Maven suite 或 UI 驗收。

## Expected Evidence

- raw accessor／consumer source inventory 逐項定位。
- Career denial 與 Legacy/Sandbox 相容測試結果。
- tick、玩家 query、研究與交易遷移後仍通過的定向證據。
- 隱私 sentinel、stale-generation、listener dispatch 與 Career persistence fail-closed 結果。
- 獨立 Reviewer 對 Phase spec、diff、AC、scope 與資訊洩漏路徑的審查。

## Risks

- 先封 `getOrderBook()`／history 會切斷 public intelligence tick、研究證據或 formal query。
- 只封 root callback 不足以保護已由呼叫端持有的 model；只封 listener 註冊不足以保護公開可變 listener list。
- 混用公開行情、NPC 深度、玩家 exposure contract 會讓私有資料升格成公開資訊。
- 過早隱藏 MarketLogger 可能削弱可信除錯；需保留受限診斷而非把敏感真值送進 Career 玩家輸出。
- 買賣兩側分開取得時不承諾跨側原子一致性，除非另有核准決策。

## Rollback

若 Gate A/B 任一失敗，停用未完成 Career query 或資訊入口，維持 Career persistence fail closed。移除不完整 bridge 時不得重新公開 raw model／NPC owner 作為修復；不動 Legacy／Sandbox 或 V1/V2 wire。

## Product decisions — adopted 2026-11-12

使用者已採納 [E3A.7 ADR](../architecture/adr-career-information-boundary-e3a7.md) Architect 提案全文：tick 來源／不可用、分側 depth 與 64 筆 tape、溢位 fail closed、非原子買賣側、`UNKNOWN` 對手與可反駁的具名活動推測、價位彙總最佳量、中性三名名冊且無描述、以及 Career 玩家日誌與可信診斷隔離。這七項已無待決產品選擇；其相依欄位須等 Gate A 實作及測試後才能標 PASS。

仍需遵守 GDD 不變量：Career 不得顯示尚未公開的 WorldEvent truth。`PublicMarketFactProvider` 對 live event-engine 的讀取必須遷移為已公開／已送達的 typed facts，或在來源無法證明公開時回報不可用；不得把內部事件真值當成公開事件。

## Implementer Boundary

- 只實作本 Phase Gate A/B；不得開 Career mode、存讀、News、跨日或 UI。
- Gate A 必須先完成，再封 Gate B；不得只加 getter guard。
- 不得把 `OrderBookSnapshot`、actor-local NPC depth 或 player exposure DTO 當新的 public market-data contract。
- 遇到需猜測 Open Question、變更鎖序／owner／public contract 或啟用 Career publish 時停止並回到 Architect／Planner。
- 每個剩餘 raw alias 要記錄為封閉、遷移、或 Pending 的具體項目；不得以未搜尋到呼叫點作為無洩漏證明。

## Gate A Progress — player order-book exposure (2026-11-11)

- `FormalTradingQueryFacade.playerOrderBookExposure()` no longer reads `getUserInvestor()`／`getOrderBook()` through a general callback. It uses the generation-checked `GameSessionRuntime.readPlayerOrderBookExposure()` path.
- `StockMarketModel.capturePlayerOrderBookExposureFacts()` selects the current player internally, rejects closed／retired／detached／restoring models, and exposes no `Order`／`Trader`／`Account` reference. It copies each side under that side's `engineLock`; scalar aggregation occurs after the side copy while the model lifecycle and OrderBook locks remain held. The application snapshot preserves the accepted 3B.7B contract, including exact player object identity, five levels per side, checked `long` aggregation and separate per-side snapshots without a cross-side atomicity claim.
- Initial projection/query run: 7/7 passed. After adding closed／retired seam checks and recursive record/generic DTO reference validation, `PlayerOrderBookExposureProjectorTest` plus `PlayerOrderBookExposureQueryTest`: 9/9 passed. Coverage includes a Career player order, stale-generation rejection, wrong-side rejection and detached immutable snapshots. Checked `long` aggregation remains the accepted 3B.7B contract; this slice did not add a dedicated overflow fixture.
- Latest targeted regression run also included the existing `FormalTradingQueryFacadeTest` (Legacy projection): 12/12 passed across three classes. This adds compatibility evidence only; it does not approve or expose the unresolved Career public market-depth fields.
- Independent exposure-only re-review: PASS with no unresolved P0／P1／P2. Reviewer checked the existing 12/12 Surefire reports and did not rerun them; no dedicated overflow fixture is included.
- At that point this closed one Gate A consumer only. `getOrderBook()`, `getUserInvestor()`, public market facts, transaction history/listeners, other player query fields and session callbacks were still open; subsequent updates below migrate the approved facts and deny the Career history and generic callback routes. Remaining raw aliases keep E3A.7 `PENDING`.

## Gate A Progress — player working orders

- `FormalTradingQueryFacade.playerWorkingOrders(expectedGeneration)` now has its own private-data path through `GameSessionRuntime.readPlayerWorkingOrders(expectedGeneration)`; it does not combine the player order list with public depth.
- The model selects only orders whose `Trader` is the model-owned current player, whose status is `NEW`, `OPEN`, or `PARTIALLY_FILLED`, and whose remaining volume is positive. Results are sorted by sequence and copied into the existing formal `WorkingOrder` value contract; no live `Order` or `Trader` is returned.
- `PlayerWorkingOrderProjectorTest`, `PlayerWorkingOrdersQueryTest`, and `FormalTradingQueryFacadeTest`: **6/6 passed**. Evidence covers mixed player/NPC owners, `NEW`／`OPEN`／`PARTIALLY_FILLED`, canceled-order exclusion, sequence ordering across buy/sell sides, Career stale-generation rejection, and immutable values. The Legacy query test checks ID, side, original quantity, and remaining quantity only; it does not compare the entire old aggregate.
- The generation-bound query remains a standalone seam. The existing formal aggregate still derives its working-order field from the same detached `OrderBook` side copies used for visible depth; a second read could race with direct Legacy cancellation and mix order states. Formal aggregate migration therefore remains pending, as do the other raw `OrderBook` consumers; `getOrderBook()` remains open and E3A.7 stays `PENDING`.

## Gate A Progress — player trade history (2026-11-12)

- `StockMarketModel.capturePlayerTradeHistoryFacts()` now owns the bounded recent-player-trade projection. It compares the model-owned player identity, copies only scalar facts, and returns no `Transaction`／`Order`／`Trader` reference. The existing 100 visible-player-fill window, newest-first order, restored `PERSONAL` fallback, and actual market-fill quantity rule are preserved.
- `GameSessionRuntime.readPlayerTradeHistory(expectedGeneration)` supplies a generation-bound detached query; `FormalTradingQueryFacade.playerTradeHistory()` exposes it and the formal snapshot now uses it for `playerTrades`.
- Research workspace reads and attach-time revalidation use the same model-owned facts. Existing rules remain in `GameSessionRuntime`: exactly-one live player side, unique transaction ID in the window, non-restored source, valid price／quantity／tick, and bounded unverified counterparty label.
- Career strips buyer/seller display names from these facts and uses typed `UNKNOWN` for the player's actual counterparty, matching the user's adopted E3A.7 rule 4. Named activity may be inferred only from public traces and remains rebuttable; Legacy／Sandbox keep their existing unverified display-label behavior.
- The application-layer `PlayerTradeHistoryWindow` raw-transaction helper was removed after its formal-query and research callers moved to the model-owned projection.
- `FormalTradingQueryFacadeTest`, `FormalTradingCommandGatewayTest`, `PlayerWorkingOrdersQueryTest`, and `PlayerWorkingOrderProjectorTest`: **18/18 passed**. This covers generation rejection, detached formal trade output, research evidence window／deduplication behavior, and the existing player working-order seam. Full-suite and Career closed-day behavior were not tested in this slice.
- This closes the formal player-trade projection and research-source consumers only. Public `getTransactionHistory()`, `getRecentTransactions()`, and other raw history consumers remain in the owner inventory. The controller's raw transaction callback was migrated in the later typed-listener slice below. E3A.7 remains `PENDING`.

## Gate A Progress — public trade facts (2026-11-12)

- `StockMarketModel.capturePublicMarketTradeFacts()` now copies the latest bounded committed-trade window into immutable scalar facts. The facts contain only price, volume, actual volume, and buyer-initiated direction; no transaction, order, trader, or account reference leaves the model.
- `PublicMarketFactProvider` now consumes that model-owned facts path instead of `getTransactionHistory()`. Its existing frame behavior remains: up to 64 samples, valid-price filtering, positive `actualVolume` with nonpositive fallback to volume, and existing direction values. Public frame shape and tick evaluation are unchanged.
- `PublicMarketTradeProjectorTest`, `PublicMarketFactProviderTradeFactsTest`, `SimulationOwnedPublicIntelligenceBoundaryTest`, and `PublicMarketIntelligenceRuntimeTest`: **11/11 passed**. Evidence covers bounded immutable facts, actual-volume fallback, direction mapping, absence of raw transaction access in the provider, deterministic replay, and the authoritative journal producer route.
- At this point the provider still read raw `OrderBook` orders and `MarketEventEngine` state. Those inputs were migrated in the later typed public-market projection slice below; the historical statement is retained to show the earlier boundary. E3A.7 remains `PENDING` until all Gate A consumers and Gate B denials are complete.

## Gate A Progress — player account query (2026-11-12)

- `StockMarketModel.capturePlayerAccountFacts()` now copies the current player's `AccountSnapshot` and average cost under the model lifecycle boundary. `GameSessionRuntime.readPlayerAccount(expectedGeneration)` binds the detached result to the active generation.
- The formal aggregate now uses this player-private projection for its account panel; the snapshot carries no live actor, account, order, or model reference. Later migration moved working-order identity projection inside the model, so the formal facade no longer needs `getUserInvestor()`; other raw player aliases remain open.
- `FormalTradingQueryFacadeTest`: **5/5 passed**, including aggregate-value parity, detached DTO type/toString checks, and stale-generation rejection. This does not close `getUserInvestor()` or complete Gate A; E3A.7 remains `PENDING`.

## Gate A Progress — Career trade-label fail-closed path (2026-11-12)

- At the time this fail-closed slice was introduced, Career buyer/seller names were stripped pending a product choice. The user later adopted rule 4: player trades use typed `UNKNOWN`; named activity may be inferred only from public traces. Legacy／Sandbox retain their unverified labels.
- `StockMarketModelCareerTradeHistoryPrivacyTest`, `FormalTradingQueryFacadeTest`, and `GameSessionRuntimePlayerResearchTest`: **15/15 passed**. Coverage confirms Career labels are hidden while side／price／volume／timestamp／tick remain, and Legacy plus Sandbox retain display labels with `UNVERIFIED` status. The new test injects a synthetic journal fixture to exercise the projection boundary; it does not assert matching or settlement behavior.
- The fail-closed behavior now implements the adopted counterparty rule; it does not itself implement the separate public-trace inference system. E3A.7 remains `PENDING`.

## Gate A Progress — immutable quote snapshot seam (2026-11-12)

- `StockMarketModel.captureStockSnapshot()` now captures the existing immutable `StockSnapshot` under the model lifecycle boundary, without returning the live `Stock` owner.
- `PublicMarketFactProvider` and `FormalTradingQueryFacade` now read name／price／previous price／volume from that single snapshot. Their existing quote fallbacks and output fields are unchanged; runtime journal production and formal query already execute inside the session lifecycle route.
- Subsequent Gate A work added model-owned typed depth/tick, event, indicator, and participant facts using the adopted rules. Career persistence remains fail closed, and remaining raw aliases remain open; Gate B stays closed and the Phase remains `PENDING`.

## Gate A Progress — typed public trade listener (2026-11-12)

- `StockMarketModel.PublicMarketTradeListener` now publishes only a detached scalar `TradeSample` (price, volume, actual volume, buyer-initiated direction). The controller uses that listener and model-owned public order-book facts; its Tape/in-out path no longer receives a raw `Transaction` or reads `OrderBook` directly.
- Career `notifyTransactionAdded` dispatches the typed public trade event and does not dispatch the raw `TransactionListener` callback. Legacy／Sandbox raw listener behavior remains. The informational model message contains only trade direction, volume, and price.
- The view in/out accumulator now accepts direction and volume primitives for this route. No visual layout or native UI acceptance was performed.
- For Career Tape rendering, the trade row is retained even when the direction-relevant best quote is unavailable or empty. Its slippage is shown as unavailable and excluded from average-slippage metrics; the trade price is never substituted as a quote. Legacy／Sandbox retain the old trade-price fallback.
- `mvn -q -DskipTests compile` passed after the change. Tests and runtime/UI checks were not run in this slice.
- Independent Terra Max review accepted this as Gate A partial progress with no P0/P1, and recorded one P2: the new Career raw-listener suppression/Legacy-Sandbox compatibility and unavailable-slippage metric path lack targeted test evidence. Tests remain unrun per the current work instruction; this residual blocks Phase completion and requires follow-up evidence.
- `MainView.refreshMarketStats()` now reads the bounded typed public trade facts and explicitly shows unavailable source state; it no longer reads raw transaction history directly. Its TPS/VPS/imbalance fields still use model-owned scalar aggregators over the journal, which return no `Transaction` objects. At that point, `TransactionHistoryViewer`, `ModelListener`, session callbacks, attribution, actor/account, and other raw aliases remained in the inventory. Subsequent endpoint migrations deny Career transaction history and attribution APIs; the lifecycle callback slice below denies public model callback routes, while `currentModel()` and live session listeners remain open. E3A.7 remains `PENDING`; Gate B is not authorized yet.

## Gate A / endpoint denial progress — recent trade strategy consumer (2026-11-12)

- `MainForceStrategyWithOrderBook` no longer receives raw `Transaction` objects for its in/out, tape-speed, and tick-imbalance signal. It requests a package-scoped model aggregate containing only percentages, rates, imbalance, and sample count; the model keeps transaction traversal internal and preserves the 50-sample window and caller clock.
- Career `getRecentTransactions()` and `getTransactionHistory()` now reject raw history reads; raw attribution queries and `TransactionListener` registration reject Career as well. Model-owned scalar metrics and the Main Force summary still read the journal internally without returning `Transaction` values. Legacy／Sandbox retain raw API behavior. `TransactionHistoryViewer` and `GameSessionSnapshotService` remain coded against raw APIs; Career access fails at the model guard, while session/model aliases and other raw paths remain open. This endpoint-family denial does not open or complete Gate B.
- `mvn -q -DskipTests compile` passed for this increment. No tests or runtime checks were run. E3A.7 remains `PENDING` pending targeted denial/compatibility evidence and the other Gate A consumers.

## Gate A Progress — Retail AI owner-owned trading context (2026-11-12)

- The production `StockMarketModel.initializeRetailInvestors()` path constructs each `RetailInvestorAI` and immediately binds its model-owned `OrderBook` and `Stock` through `bindTradingContext()`.
- The late `model.getOrderBook()`/`model.getStock()` fallback now runs only for Legacy／Sandbox; Career uses the already-bound owner references and cannot fetch a raw book or stock through these model getters. Cleanup also uses its bound `Stock` in Career.
- `StockMarketModel.initializeRetailInvestors()` is the only production construction path found and binds `OrderBook`/`Stock` immediately. Static source review confirms every remaining late getter call in `RetailInvestorAI` is behind the non-Career condition. This migration does not close model getters used by other callers.
- Build and targeted source-use check passed for this increment; no tests or runtime/UI checks were run. E3A.7 remains `PENDING`.

## Gate A Progress — controller player-account reads (2026-11-12)

- Risk-order sizing/evaluation and the limit/quick-trade prechecks and status reads now use the session's detached `PlayerAccountSnapshot` rather than dereferencing `getUserInvestor().getAccount()`. `GameSessionRuntime.readCurrentPlayerAccount()` captures generation and player account inside one root-session boundary for these synchronous consumers.
- The snapshot exposes only the current player's account. Limit and quick-trade commands still perform their existing authoritative validation through `PersonalTradeCoordinator`; this read remains a precheck/display input, not a reservation or execution authority.
- `StockMarketController` still retains the live player account for `PersonalStatisticsManager`, and raw OrderBook/model/session aliases remain. This is one Gate A consumer migration, not raw-access denial or Gate B closure.
- Independent review verified account-field equivalence and retained command validation, and found a stale-generation race in the first version. `GameSessionRuntime.readCurrentPlayerAccount()` now captures generation and account atomically; re-review passed with no P0/P1/P2. At that increment, the only remaining `StockMarketController.getUserInvestor()` read was the live player account reference held by `PersonalStatisticsManager`. `mvn -q -DskipTests compile`, `git diff --check`, and targeted source-use checks passed after the fix; tests and runtime/UI checks were not run. E3A.7 remains `PENDING`.

## Gate A Progress — Career personal statistics account provider (2026-11-12)

- Career `StockMarketController` now initializes `PersonalStatisticsManager` with a provider of detached `PlayerAccountFacts` obtained through the atomic `readCurrentPlayerAccount()` query. `PersonalStatistics` no longer retains a Career `UserAccount` or `PersonalAI` reference; its legacy constructors and Legacy／Sandbox controller wiring remain available.
- Career OrderBook trade notifications run through the existing publication executor before the statistics callback, so the new typed read is not invoked inline while the matching engine lock is held. Risk, limit, and quick-trade command paths remain unchanged.
- No view layout or UI acceptance was changed. `mvn -q -DskipTests compile`, `git diff --check`, and targeted source-use checks passed; the remaining `getUserInvestor()` constructor branch is guarded by `!model.isCareerSession()` and retains Legacy／Sandbox behavior. Terra Max local review passed with no findings. Tests and runtime checks were not run. E3A.7 remains `PENDING`.

## Gate A Progress — sandbox-only market intervention boundary (2026-11-12)

- `MarketInterventionService` now rejects Career sessions at the model callback entry before it reads `OrderBook`, `MainForceStrategyWithOrderBook`, or the player actor. The existing Legacy／Sandbox intervention sequence is unchanged.
- This follows the target architecture rule that manual intervention and true-state tools belong to Sandbox／Debug, not Career. At that point, it closed this service as a Career raw-owner consumer; the later lifecycle callback slice also denies Career use of the general `GameSessionRuntime.withCurrentSession(Function)` route, while unrelated raw model aliases remain open.
- `mvn -q -DskipTests compile` and scoped `git diff --check` passed. No tests or runtime/UI checks were run. E3A.7 remains `PENDING`.

## Gate A Pending — remaining trusted consumer migrations (2026-11-12)

- `StockMarketController` Career personal statistics now use a model-projected player-only fill notification with side, price, and quantity; Legacy／Sandbox retain the raw OrderBook listener. Career no longer receives the raw event containing both order IDs and trader-type labels.
- The dedicated implementation slice is tracked in [Phase 3B.10 E3A.7 Gate A — Career player-trade notification](PHASE_3B_10_E3A_7_PLAYER_TRADE_NOTIFICATION.md). Its targeted model/lifecycle/manager acceptance passed 19/19, and the AC6 Terra Max re-review found no P0–P3 after fixing one test-evidence P2. The child Phase remains `PENDING_ACCEPTANCE`: bounded queue rejection and manager supplier status are now dynamically tested, while controller Career/Legacy/Sandbox branching and cross-generation publication remain source-only or unavailable. Its bounded claim/detach contract does not drain callbacks or enable Career publish/swap.
- `FormalTradingQueryFacade.snapshot()` and `readWorkspace()` now use fixed-purpose runtime queries; the query DTOs are assembled under one captured generation and preserve the single OrderBook side-copy capture. Career best-level volume fields now use aggregated public depth, while Legacy／Sandbox retain first-order values. The slice is `DONE_WITH_RESIDUAL_RISK` after the two targeted test classes passed 9/9 and independent Terra Max review found no P0–P3; single-side unavailable and concurrency stress remain unverified. See [Phase 3B.10 E3A.7 Gate A — Formal Trading root queries](PHASE_3B_10_E3A_7_FORMAL_QUERY_ROOT_ROUTES.md). This does not complete Gate A.
- Career construction now binds order-fill owners with a one-use bootstrap permit before binding named-adapter alias guards; the validator no longer reads registry, named actors, or resolver through model getters. It is tracked by [Phase 3B.10 E3A.7 Gate A — owner bootstrap validation](PHASE_3B_10_E3A_7_OWNER_BOOTSTRAP_VALIDATION.md) and the [owner-bootstrap ADR](../architecture/adr-career-owner-bootstrap-validation-e3a7.md). The focused Career construction/OrderBook smoke passed 1/1; follow-up acceptance passed 5/5 for permit negatives, atomic owner-map failure and Legacy／Sandbox compatibility, and 7/7 in the trade-notification suite including an actual NoiseTrader fill through Career owner dispatch. Independent review found no unresolved P0/P1/P2; this child is `DONE_WITH_RESIDUAL_RISK`. Constructor failure cleanup, malformed-owner variants and organically generated tick liquidity remain unverified; see the child Phase for evidence and residuals. Other aliases stay open.
- `GameSessionRuntime` 的 tick、query/workspace、research、trade、speed、policy 與 route 已遷移至 private root-owned helper；Career 的兩個 public `withCurrentSession(Function)` overload 會拒絕外部 callback。Legacy／Sandbox 的 Supplier 相容路徑、detached restore 與 V1/V2 Legacy publish 保留。該 lifecycle child 由 [Phase 3B.10 E3A.7 lifecycle callback boundary](PHASE_3B_10_E3A_7_LIFECYCLE_CALLBACK_BOUNDARY.md) 追蹤，現為 `DONE_WITH_RESIDUAL_RISK`：callback／permit／shutdown detach、代表性 typed operation 與 Legacy／restore/publish 有定向證據，source reconciliation 和 Terra Max review 通過；完整 helper 動態矩陣、真實 async delivery race、Career-origin permit 與 workspace 外 callers 未驗證。這不完成 Gate A。
- `StockMarketController` 的兩處 News Sandbox policy read 已改用 fixed-purpose query；仍有四個 callback callsites（Main Force 手動設定、Elite Bots 設定兩處、event／retail tuning），Career 使用會被 public root callback guard 拒絕，Career controller 尚未成為正式入口。`MarketInterventionService` 已在 Career callback 入口拒絕。`currentModel()`、raw getters、listeners、diagnostics 等是獨立 Gate A escape routes。
- Controller 的 News Sandbox policy 讀取現已由 `GameSessionRuntime.isCurrentSessionNewsSandbox()` 固定用途 query 承接；建構與 `applyGameMode()` 不再透過 raw model／公開 callback 讀取該布林值。這個小切片由 [Phase 3B.10 E3A.7 Controller News Sandbox policy query](PHASE_3B_10_E3A_7_NEWS_SANDBOX_POLICY_QUERY.md) 追蹤，compile-only 通過，行為 acceptance 未驗證；不遷移 Controller 的 model field 或其他 raw paths。
- Career `getUserInvestor()` 現在拒絕回傳 live `PersonalAI`；Legacy／Sandbox getter 行為保留，Career account facts／交易使用 typed routes。由 [Career player strategy owner alias Phase](PHASE_3B_10_E3A_7_PLAYER_STRATEGY_ALIAS_BOUNDARY.md) 追蹤；linked acceptance passed 2/2 for Career denial, typed account query continuity, and Legacy／News Sandbox identity compatibility. 此 child 為 `DONE_WITH_RESIDUAL_RISK`；`getOrderBook()`、`getTraderSnapshots()` 及其他 aliases 仍各由自己的 Phase 管理。
- 2026-11-13 lifecycle acceptance update: `CareerCapturePermitTest` passed 2/2 for permit wrong-book/thread/generation/reuse rejection and consumption after pending-gate rejection. It does not verify public root callback rejection or Legacy／Sandbox／detached-restore compatibility; the child lifecycle Phase remains `PENDING_ACCEPTANCE`.
- 2026-11-13 callback boundary update: `GameSessionRuntimeCareerCallbackBoundaryTest` passed 4/4: both Career root callback overloads reject before user code, and Career, Legacy, and News Sandbox root overloads preserve null-first checks; Legacy／News Sandbox non-null callbacks remain callable, and stale Legacy generation rejects before callback invocation. RETIRED detach and detached-restore／publish compatibility remain unverified, so the child lifecycle Phase stays `PENDING_ACCEPTANCE`.
- 2026-11-13 Career model Supplier denial follow-up: the callback boundary test class passed 5/5 after adding non-null Career `withSessionLifecycle(Supplier)` reject-before-user-code coverage. Source inspection confirms the fixed-origin check precedes the model lifecycle lock; lock-acquisition ordering was not separately observed dynamically. Other lifecycle AC remain incomplete and Gate A is still pending.
- 2026-11-13 RETIRED detach follow-up: `GameSessionRuntimeCareerShutdownTest` passed 7/7. The test-only pending-delivery sentinel makes the close-time detach helper's `mayBeIncomplete` side effect observable; the test also verifies the subscription is inactive/unregistered, the model route is clear, and root/model reach `CLOSED`. It is not an asynchronous delivery-race test. At this point the restore／publish compatibility tests below had not run; the child remained `PENDING_ACCEPTANCE` and Gate A incomplete.
- 2026-11-13 restore／publish compatibility follow-up: `GameSessionRuntimePublishTest` passed 5/5 for Legacy publish paths; `GameSessionSnapshotSchema2ValidationTest` passed 13/13, including exact schema-2 detached restore and public-restore rejection. This covers the retained Legacy publish／RESTORING Supplier paths selectively; schema-2 root publish and remaining lifecycle AC are still unverified, so the child remains `PENDING_ACCEPTANCE` and Gate A is incomplete.
- 2026-11-13 schema-2 publish validation follow-up: `Schema2PublishValidationTest` passed 11/11 against the validation-only publish core, covering candidate, generation, failure, and listener paths. This does not open or verify public Career schema-2 publish; the lifecycle child and Gate A remain incomplete.
- 2026-11-13 representative typed-operation acceptance: `GameSessionRuntimeCareerMutationAdmissionTest` passed 1/1 after its Career fixture switched from direct model market-open to `runtime.openCareerMarket(generation, day)`. It verifies pending-checkpoint rejection for close/advance preserves day state, followed by successful close/advance after the gate completes. This is one typed command path only; Gate A and the lifecycle child remain pending.
- 2026-11-13 ACTIVE lifecycle permit acceptance: `GameSessionRuntimeCareerLifecyclePermitAcceptanceTest` passed 2/2. Test-only reflection issues a permit through the existing private issuer while holding the root lock; wrong-model binding consumes it before rejection without invoking the operation, and a correctly bound permit cannot be reused after the operation throws. No production seam or lifecycle behavior changed. Other permit invalidation dimensions and the lifecycle child remain pending; Gate A is incomplete.
- 2026-11-13 ACTIVE permit generation follow-up: the same targeted test class passed 3/3 after adding a synthetic wrong-generation permit. It has the correct root/model/thread but a non-current generation; the bridge rejects before callback, consumes the permit, and rejects retry. Test-only reflection invokes the existing private constructor to create this malformed fixture; the test uses a normal GENERAL model to exercise the shared permit boundary and does not validate Career-origin or real publish generation advancement. No production seam changed. At that 3/3 point, wrong thread/purpose and the rest of lifecycle acceptance remained pending; Gate A was incomplete.
- 2026-11-13 ACTIVE permit thread follow-up: the same test class passed 4/4. The issuing thread creates a permit under the root lock; a worker then acquires the root lock and invokes the bridge, which rejects before callback. Retrying on the issuing thread is rejected because the permit is consumed. At that 4/4 point, this verified thread binding on the shared GENERAL root-permit path, not async trade-delivery races or RETIRED-root ACTIVE-permit rejection; purpose and remaining lifecycle acceptance were pending, and Gate A was incomplete.
- 2026-11-13 RETIRED-root ACTIVE-permit follow-up: the targeted test class passed 5/5. Test-only reflection sets root lifecycle state to `RETIRED` while confirming the model remains open and unretired; a valid ACTIVE permit is rejected before callback, consumed, and rejected on retry. This synthetic state fixture does not exercise the real shutdown transition or detach race. At that stage purpose and remaining lifecycle state reconciliation were still open; the child was then closed with residual risk as recorded below. Gate A remains incomplete.
- 2026-11-13 lifecycle child reconciliation: the final source/caller and evidence review moved [the lifecycle child Phase](PHASE_3B_10_E3A_7_LIFECYCLE_CALLBACK_BOUNDARY.md) to `DONE_WITH_RESIDUAL_RISK`; Terra Max Reviewer found no P0–P3. Residuals are the complete helper dynamic matrix, real async delivery race, publish-driven generation mismatch, Career-origin permit behavior and workspace-external callers. E3A.7 Gate A remains incomplete; Gate B and Career persistence stay closed.
- Gate A is not complete; Gate B is not authorized. Migrate remaining trusted consumers before closing the remaining raw getter／listener aliases. The general Career callback guards are tracked separately by the lifecycle slice above. Formal Career application startup remains out of scope for this Phase.
- Career MainForce LIFT／SELL decision-factor output now uses a constructor-origin-fixed route: Legacy／Sandbox retain the existing CSV, while Career stores detached factor values in a bounded model-owned private buffer and does not use a general sink. The implementation is tracked by [Career Main Force decision-factor diagnostics](PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_DECISION_FACTOR_DIAGNOSTICS.md); compile/source/diff checks passed, but dynamic behavior and compatibility evidence are pending. This closes only two factor-log outlets; MainForce `MarketLogger`／`LogicAudit`, other logs, and Career `ModelListener` dispatch remain unresolved. Gate A remains incomplete and Gate B is not authorized.
- All 66 MainForce `MarketLogger` calls now route through an instance-bound facade. Career uses a separate model-owned 256-entry text sink; Legacy／Sandbox preserve the original singleton APIs and throttle parameters. See [Career MainForce MarketLogger route](PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_MARKET_LOGGER_ROUTE.md). Compile/source/diff checks passed; dynamic parity remains pending, and MainForce `LogicAudit`, other logs, Career `ModelListener`, remaining raw aliases and Gate A/B are still open.
- MainForce's 15 `LogicAudit.info` calls now route through the injected model to a Career-private bounded audit sink; Legacy／Sandbox keep the same `LogicAudit.info` call. See [Career MainForce LogicAudit route](PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_LOGIC_AUDIT_ROUTE.md). Compile/source checks passed; runtime parity remains pending. `StockMarketModel`／`MarketBehavior` audit sources and other Career information outlets remain open.
- The three StockMarketModel inventory audit calls and three roster-validated MarketBehavior start/cancel audit calls now route to a model-owned private Career sink. See [Career model and MarketBehavior LogicAudit route](PHASE_3B_10_E3A_7_CAREER_MODEL_MARKET_BEHAVIOR_LOGIC_AUDIT_ROUTE.md). Compile/source checks passed; dynamic parity remains pending. Model/MarketBehavior MarketLogger, other logs, ModelListener and raw aliases remain open.
- All 41 `StockMarketModel`-owned MarketLogger producers now use an instance-bound route; Career stores bounded diagnostics in a private 256-entry sink, while Legacy/Sandbox use the same singleton APIs. The `validateMarketInventory()` error output is included. Five MainForce GENERAL delegates remain direct singleton calls. StockMarketModel resolves that singleton lazily only on GENERAL routes. Other actor static logger fields remain outside this slice and may still initialize the global logger in Career. See [Career StockMarketModel MarketLogger route](PHASE_3B_10_E3A_7_CAREER_STOCK_MARKET_MODEL_MARKET_LOGGER_ROUTE.md). Production compile/source checks passed; independent Reviewer re-review found no P0–P3 after resolving eager initialization. Runtime parity and overflow/failure behavior remain unverified. MarketBehavior/other actor logs, ModelListener and raw aliases remain open; Gate A/B and Career launch are incomplete.
- The 92 `MarketBehavior` MarketLogger producers now route through an instance facade bound to their constructor-injected model; Career uses a private bounded sink and General sessions preserve the singleton methods. Constructor initial-account messages route before roster insertion using exact injected-model identity, without changing the separate LogicAudit roster guard. Production compile/source checks passed; dynamic behavior and independent review are pending. Other actor static logger fields, OrderBook async logs, ModelListener, raw aliases and Career launch remain open; Gate A/B stay incomplete.
- The seven PersonalAI-owned MarketLogger producers (info 6, warn 1) now route by its constructor-captured final model owner to a separate private Career sink; Legacy/Sandbox retain the original singleton calls. The actor constructor message routes before userInvestor assignment using exact model identity. Production compile and source checks passed; independent Reviewer found no P0–P3. No tests ran, and runtime parity, overflow/error handling remain pending. RetailInvestorAI superclass initial-cash logging and its 118 producers now have a separate source route; production compile passed and independent Reviewer found no P0–P3, while runtime acceptance remains pending and is tracked in [Career RetailInvestorAI MarketLogger route](PHASE_3B_10_E3A_7_CAREER_RETAIL_INVESTOR_AI_MARKET_LOGGER_ROUTE.md). See [Career PersonalAI MarketLogger route](PHASE_3B_10_E3A_7_CAREER_PERSONAL_AI_MARKET_LOGGER_ROUTE.md) for the separate seven-producer sink. Other actor logs, OrderBook async logs, ModelListener, raw aliases, Gate A/B and Career launch remain open.
- Follow-up source audit removed MainForceStrategyWithOrderBook eager static MarketLogger initialization; it now resolves the singleton lazily only for its no-model GENERAL compatibility helper. After correction, the Maven compile command returned BUILD SUCCESS; a subsequent verbose invocation reported “Nothing to compile,” so the exact source was also compiled with UTF-8 `javac` against `target/classes` into a temporary directory. Source checks confirmed 66 facade callsites and singleton access only through the no-model GENERAL helper. Independent Reviewer re-review found no P0–P3 and cleared the prior compile-structure finding. No tests ran, so runtime parity remains unverified.
- NoiseTraderAI's sole strategy-fallback `debugThrottled` producer now routes through a model-owned Career-private bounded sink; GENERAL/null-model keeps the same message/category/key/interval. Compile/source checks passed; independent Reviewer found no P0–P3. Runtime parity/privacy/overflow evidence remains pending; tests were not run. See [Career NoiseTraderAI MarketLogger route](PHASE_3B_10_E3A_7_CAREER_NOISE_TRADER_AI_MARKET_LOGGER_ROUTE.md). Other actor outputs, OrderBook async output, ModelListener, raw aliases, Gate A/B and Career launch remain open.
- Historical 2026-11-12 Career NPC-aggregate change skipped `onMarketStateChanged` before reading NPC aggregates and originally preserved `onUserAccountUpdated`. That contract was superseded on 2026-11-13 by the adopted [Career legacy ModelListener dispatch closure](PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md): Career now suppresses every callback through the public mutable legacy list; player account values use typed queries. The focused callback and indicator tests cover the current contract. See the [superseded NPC aggregate child](PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_NPC_AGGREGATE_ISOLATION.md) for the old record. Other aliases remain separate Gate A work.

## Gate A Progress — Career Controller NPC-truth consumers (2026-11-12)

- Controller ranking, Elite status, retail aggregate, participant snapshot and MainForce status consumers now return before Career NPC truth reads. Public formal-screen and technical-indicator refresh remains. The guard uses a final fixed information-route accessor and the same captured model reference for policy and any General-route reads.
- At the time of the Controller isolation slice, `capturePublicParticipantFacts()` selected the approved static Career roster through that immutable route, while the raw `getTraderSnapshots()` getter awaited a separate fail-closed Phase. That child is now `DONE_WITH_RESIDUAL_RISK` after source-only acceptance. Controller construction and raw `onOrderBookChanged()` remain Career startup blockers; no Career launch is enabled.
- `onPriceChanged()` still continues after `updateCompetition()` to risk-order evaluation. Production compile/source checks passed; tests, runtime callbacks and native UI were not run. See [Career Controller NPC-truth consumer isolation](PHASE_3B_10_E3A_7_CAREER_CONTROLLER_NPC_TRUTH_CONSUMER_ISOLATION.md).

## Gate A Endpoint Denial — `getTraderSnapshots()` (2026-11-12)

- Career now throws before any participant/account read from `getTraderSnapshots()`. Its only other production use, `capturePublicParticipantFacts()`, takes the immutable static Career roster branch first; the Controller consumers were isolated in the preceding child Phase.
- Legacy／Sandbox retain the existing snapshot builder. Compile/source checks and source-only acceptance passed; independent Reviewer found no P0–P3. Tests and dynamic parity were not run. Career Controller constructor, `onOrderBookChanged()` raw book delivery and other aliases still block launch. The child is `DONE_WITH_RESIDUAL_RISK`. See [Career trader snapshots fail-closed](PHASE_3B_10_E3A_7_CAREER_TRADER_SNAPSHOTS_FAIL_CLOSED.md).

## Gate A Consumer Isolation — raw OrderBook callback (2026-11-12)

- Career `onOrderBookChanged()` keeps formal trading screen refresh but no longer passes the live book to the legacy View; Legacy／Sandbox retain the old callback. Production compile/source checks passed and independent Reviewer found no P0–P3; tests and runtime callbacks were not run. This is a single-consumer migration only. The getter and other direct OrderBook consumers remain open pending inventory and sequential migration. See [Career OrderBook View callback isolation](PHASE_3B_10_E3A_7_CAREER_CONTROLLER_ORDERBOOK_VIEW_CALLBACK_ISOLATION.md).

## Gate A Endpoint Denial — `getOrderBook()` (2026-11-12)

- `StockMarketModel.getOrderBook()` now throws before returning the live book for the immutable Career information route; Legacy／Sandbox retain the original object result. No public raw-book escape API was added.
- Seven existing Career fixture classes now use the test-only `CareerModelTestAccess.orderBook()` helper. The EventPolicy DIRECT/GENERAL fixture and Lifecycle's Legacy getter remain unchanged.
- Remaining Career-ineligible production consumers include Controller OrderViewer/matching-engine setup and MainView slippage read/write. Career application startup, persistence capture, restore and publish remain gated. This closes one model alias only; it does not finish E3A.7 Gate A.
- `mvn -q -DskipTests test-compile`, scoped caller checks, and `git diff --check` passed; independent Reviewer found no P0–P3. Tests, runtime behavior and UI were not run. The getter child Phase is complete with residual behavior/parity risk; E3A.7 Gate A remains `PENDING`.

## Gate A Endpoint Denial — `GameSessionRuntime.currentModel()` (2026-11-12)

- `currentModel()` rejects the immutable Career information route before returning the live model. The legacy `StockMarketController` model-taking constructors preflight Career before root creation to avoid claim/scheduler side effects; this does not add a Career controller or launch path.
- The old `CareerCapturePermitTest` successful getter assertion now expects fail-closed behavior. Initial compile/source review left the route child `PENDING_ACCEPTANCE` because tests and runtime behavior were not exercised. The later source-only review passed AC 1–6 and Terra Max found no unresolved P0–P3; the child is now `DONE_WITH_RESIDUAL_RISK`. Runtime denial, non-Career behavior, adapter behavior, and constructor side effects remain residuals. Other raw aliases, session publication callbacks, Gate A/B and Career launch remain open.

## Gate A Endpoint Denial — fixed Career owner getter route (2026-11-12)

- The shared `rejectCareerNpcOwnerAlias()` guard now checks the immutable Career information route for its 13 registry/resolver/actor-runtime/NPC-owner getters. `getUserInvestor()` uses the same fixed route before returning the mutable player-strategy owner; neither guard depends on mutable `sessionOrigin`.
- GENERAL／Legacy／Sandbox and detached restore getter paths retain their existing return behavior. Production compile and targeted source checks passed; tests and dynamic compatibility were not run. The child Phase remains `PENDING_ACCEPTANCE`.
- This closes only these getter-route checks. Other owner aliases, ModelListener/session callbacks, diagnostics, Gate A／B and Career launch remain open. See [the implementation Phase](PHASE_3B_10_E3A_7_CAREER_OWNER_ALIAS_FIXED_ROUTE.md).

## Gate A Endpoint Denial — retail strategy snapshot alias (2026-11-12)

- `getRetailBotStrategyForSnapshot(Trader)` now denies the fixed Career route before inspecting the caller-supplied Trader or returning a model-owned `BotStrategy`. The only production callsites remain Legacy snapshot capture and detached restore services; their behavior is unchanged by source structure.
- Production compile and source-callsite checks passed. Tests and dynamic compatibility were not run, so the child Phase remains `PENDING_ACCEPTANCE`.
- Career exact strategy continuation remains unavailable until a trusted E3B／E3C DTO route exists. This closes one snapshot alias only and does not complete Gate A／B or E3A.7. See [the implementation Phase](PHASE_3B_10_E3A_7_CAREER_RETAIL_STRATEGY_SNAPSHOT_ALIAS.md).

## Gate A Endpoint Denial — raw session-listener registration (2026-11-12)

- Career `GameSessionRuntime.addSessionListener()` rejects before inserting a listener because `onPublished` carries old/new live models. Legacy／Sandbox and restored Legacy retain the existing code path. Source-only acceptance and Terra Max review set the child to `DONE_WITH_RESIDUAL_RISK`; runtime denial and dynamic parity were not tested.
- Terra Max recorded an out-of-scope P2: public direct Career UI injection can remove the old trading panel before the new panel fails registration. The registration check and insertion are also not atomic with publication; Career publish remains closed until E3C defines a typed non-model notice and synchronization contract. UI and publish behavior were not changed here. See [the implementation Phase](PHASE_3B_10_E3A_7_CAREER_SESSION_LISTENER_REGISTRATION_DENIAL.md).

## Gate A Progress — Migrated ModelListener account/trade consumers (2026-11-12)

- Career `notifyAccountState()` now returns before reading or dispatching NPC and player account fields. The direct Career `onInfoMessage(String)` trade summary is suppressed; the detached `PublicMarketTradeListener` projection remains enabled.
- Legacy／Sandbox retain the original player/NPC account callbacks and free-form trade summary. This does not alter public market price/indicator/volume callbacks or enable Career Controller/UI.
- Production compile/source checks, acceptance evidence and independent review are recorded in [the implementation Phase](PHASE_3B_10_E3A_7_CAREER_REMAINING_MODEL_LISTENER_PAYLOAD_ISOLATION.md) and its [acceptance child](PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_PAYLOAD_ACCEPTANCE.md), both `DONE_WITH_RESIDUAL_RISK`. The targeted test passes 2/2; new buyer-initiated samples after the pre-fill baseline sum to the player's partial `ExecutionResult.filledVolume()`, and Legacy／News Sandbox payload/order compatibility is retained. Exact EDT scheduling, generation binding and retired-model delivery remain unverified. This closes only the two migrated payload paths; overall Gate A remains `PENDING` and Gate B remains unauthorized.

## Gate A Progress — Career event facts fail closed without delivery provenance (2026-11-12)

- `capturePublicMarketEventFacts()` now returns the existing `PublicEventFacts.unavailable()` on Career before obtaining `ScenarioEventEngine`; it no longer exposes a live active frame or internal history as public facts without delivery provenance.
- Legacy／Sandbox event projection remains on the existing path. PublicMarketFactProvider and formal snapshots retain an explicit unavailable state; this does not change event RNG, tick behavior, News, UI, or persistence.
- Production compile/source checks and independent review are recorded in [the implementation Phase](PHASE_3B_10_E3A_7_CAREER_EVENT_FACTS_UNAVAILABLE.md). Runtime event behavior and Legacy/Sandbox parity were not tested, so the child Phase remains `PENDING_ACCEPTANCE`. Overall Gate A is incomplete and Gate B remains unauthorized.

## Gate A Progress — Career personal statistics diagnostic isolation (2026-11-12)

- `PersonalStatistics` and `PersonalStatisticsManager` now avoid eager/shared `MarketLogger` use on detached Career player-facts routes. Career diagnostic buffers accept fixed category codes only, are bounded at 256 entries, have no general read path, and mark incomplete/drop on overflow or append failure; exception messages and account/trade values are not stored.
- Career statistical summary failure returns a safe result without asking the player to inspect shared logs. General/Legacy/Sandbox logging messages and categories remain on the original call paths; singleton initialization is lazy on first general log call.
- Production compile and narrow source checks passed; independent Reviewer found no P0–P3. No tests or runtime parity/privacy checks were run, so the child Phase remains `PENDING_ACCEPTANCE`. This closes only these two producer paths; overall Gate A remains incomplete and Gate B remains unauthorized. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_PERSONAL_STATISTICS_DIAGNOSTIC_BOUNDARY.md).

## Gate A Endpoint Denial — NPC strategy configuration getters (2026-11-12)

- Career now rejects `getNoiseTradingConfig()`, `getNoiseAdaptiveConfig()`, `getNoiseSignalQuality()`, and `getRetailStrategyConfig()` before field reads. RetailInvestorAI uses a package-private actor-decision route to read the same model-owned retail config; its fallback and per-tick source remain unchanged.
- The existing mutation-admission fixture reads those fields through test-only reflection helpers. This preserves the fixture's setter-admission purpose without restoring a public Career query.
- Production compile, bounded source/callsite checks, scoped whitespace check, and independent review are recorded in [the child Phase](PHASE_3B_10_E3A_7_CAREER_NPC_STRATEGY_CONFIG_GETTER_DENIAL.md). A later source-only acceptance confirmed AC 1–5; the child is `DONE_WITH_RESIDUAL_RISK`. No tests, runtime getter denial, NPC behavior replay, or Legacy/Sandbox dynamic parity ran. The unsupported Career MainView settings consumer remains a deferred UI follow-up.
- This closes only four configuration/performance getters. Other actor mode/belief aliases, remaining listeners/raw routes, Gate A/B, Career persistence/startup and E4 remain incomplete.

## Gate A Endpoint Denial — NPC runtime mode and belief getters (2026-11-12)

- The fixed Career route now denies public mode, belief, candidate, observe-only, Kevin cadence/strategy, and Lao Wang V2-history getters before reading model/actor state. Observe-only helper predicates retain their calculations through private model-owned paths.
- Legacy snapshot capture and publish validation still use these getters for GENERAL/restored Legacy models. Career capture/publication remains blocked by its existing persistence gate; no continuation contract changed.
- Production compile, scoped source/callsite checks, whitespace check and independent review are recorded in [the child Phase](PHASE_3B_10_E3A_7_CAREER_NPC_MODE_AND_BELIEF_QUERY_DENIAL.md). Tests and runtime/parity checks were not run; the child Phase remains `PENDING_ACCEPTANCE`.
- This closes only the listed mode/belief query family. Other actor values, diagnostics, raw aliases, Gate A/B, Career persistence/startup and UI remain incomplete.

## Gate A Endpoint Denial — RNG continuation queries (2026-11-12)

- `getSeedReference()`, `captureAllRngStates()`, and `getRngStreamIds()` now reject the fixed Career route before reading deterministic seed or registered stream state. General snapshot assembly keeps its old getter calls; `captureSnapshot()` rejects Career before the assembler runs.
- Career lifecycle fixtures use `CareerModelTestAccess.rngSnapshot()` to preserve their no-RNG-advance assertions without reopening production query access. The test-only Career event-policy fixture retains its GENERAL-route RNG access.
- Source-only acceptance is `DONE_WITH_RESIDUAL_RISK`; production compile, scoped caller/source checks, whitespace check, and independent review with no unresolved P0–P3 are recorded in [the child Phase](PHASE_3B_10_E3A_7_CAREER_RNG_CONTINUATION_QUERY_DENIAL.md). Tests and dynamic Career denial/Legacy-Sandbox replay were not run and remain residual risks.
- This closes only three RNG query routes. Career exact continuation/storage, other raw aliases, E3A.7 Gate A/B, Career startup, and UI remain incomplete.

## Gate A Progress — Career NPC MarketAnalyzer read migration (2026-11-12)

- Main Force、RetailInvestorAI 與 MarketBehavior 的 analyzer reads 已改用 model-owned package-private primitive methods。Career 走 model 私有 analyzer；GENERAL／Legacy／Sandbox 仍由原 public getter 提供同一組逐項呼叫。
- `calculateVolatility()` 的 cache 更新、`getVolatility()` 的快取讀取、每個指標的原呼叫順序與錯誤處理均保留。OrderBook 成交 analyzer writes 與 public getter 未改。
- `mvn -q -DskipTests compile`、窄 actor getter scan、`git diff --check` 與獨立 review（無 P0–P3）通過。未做動態同 seed／跨模式相容性驗證，child Phase 維持 `PENDING_ACCEPTANCE`。此切片只遷移三個可信 NPC consumers，不完成 Gate A/B、Career 存讀／啟動或 E4。見 [child Phase](PHASE_3B_10_E3A_7_CAREER_NPC_MARKET_ANALYZER_READ_BOUNDARY.md)。

## Gate A Progress — Career OrderBook MarketAnalyzer committed-fill capability (2026-11-12)

- Model now privately owns a Career analyzer-recorder capability, injects it only during construction of its Career OrderBook, and rejects fixed Career OrderBook constructors without the same-model capability before executor allocation.
- Terra Max independent review found no P0/P1 and recorded a P2: static evidence supports the non-Career getter/null-check/executor route, but current dirty General `updateVolumeChart()` exception ordering differs from Git HEAD and cannot be attributed to this slice. It remains a separate compatibility follow-up.
- `OrderBook.recordTransactionActive()` invokes the capability at its original Career fill-publication point after `addTransaction` and the existing retirement check; analyzer transaction and price history remain in the same order. GENERAL／Legacy／Sandbox keep the existing getter and executor path.
- `mvn -q -DskipTests compile`、窄 capability/source checks 與 `git diff --check` 通過；Terra Max review 已完成（無 P0/P1、一項非歸屬本 slice 的 General callback-order P2），文件窄 re-review 已修正 AC/compatibility wording。未執行測試，runtime receipt/failure 與跨模式相容性仍待驗收。此 writer migration 不封閉 public `getMarketAnalyzer()`，也不完成 Gate A/B、Career persistence／startup 或 E4。見 [child Phase](PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_MARKET_ANALYZER_PUBLISH_CAPABILITY.md)。

## Career player trade error output (2026-11-12)

- 使用者核准保留可安全分類的業務拒絕；例外與內部錯誤回固定安全訊息。新增的 [trade error child Phase](PHASE_3B_10_E3A_7_CAREER_PLAYER_TRADE_ERROR_BOUNDARY.md) 覆蓋 Career OrderBook market/limit 結果、model/runtime/formal/coordinator 輸出、撤單中性結果，以及 frozen snapshot/rethrow 的安全文案。
- 只有 OrderBook 與標準 AccountRiskPolicy 的明確業務分支固定理由可細分；捕捉到的例外先替換成內部錯誤訊息，避免以文字相等誤判。成交後處理失敗沿用 E0 frozen/no-resubmit 語義；公開訊息確認已有成交及交易暫停，不猜測權威記錄或 observer dispatch 哪一段失敗，也不含 cause/suppressed。後續被拒的命令則明示本次未執行。
- Career FOK 沒有正式玩家命令入口；現有內部 FOK 結果有 Career-safe 投影，但不代表已接線玩家玩法。這項子 Phase 不封閉 Gate A/B，不開 Career 啟動或存讀；production compile 與窄 source scan 通過，Terra Max review 未發現 P0/P1，另記兩項 P2 residual。

## Gate A Progress — Career MarketAnalyzer raw getter closure (2026-11-12)

- `StockMarketModel.getMarketAnalyzer()` now denies the fixed Career information route before exposing the live owner. Career actor reads and committed-fill writes continue through the already-migrated model-owned paths; GENERAL/Legacy/Sandbox retain the existing getter dispatch and analyzer identity.
- Remaining Controller and capture callers are behind existing Career gates; restore uses a detached RESTORING candidate. Career mutation-admission fixtures use a test-only reflective accessor.
- A clean targeted run of `StockMarketModelCareerAliasGuardTest`, `StockMarketModelCareerMutationAdmissionTest`, `GameSessionSnapshotCaptureTest`, and `GameSessionSnapshotSchema2ValidationTest` passed **32/32**. Independent review found no P0–P3 findings; the child Phase is `DONE_WITH_RESIDUAL_RISK` because its test/helper sources are untracked and have no Git baseline diff. This child does not complete Gate A/B, Career continuation/persistence/launch, or UI. See [the getter-denial child Phase](PHASE_3B_10_E3A_7_CAREER_MARKET_ANALYZER_GETTER_DENIAL.md).

## Gate B Endpoint Denial — Elite AI status and count (2026-11-12)

- `getEliteAiStatus()` and `getEliteBotCount()` now reject the fixed Career route before exposing Elite opponent activation/provider/count details. The Controller status consumer remains behind its existing Career early return; no production count consumer needs migration. Legacy/Sandbox and detached RESTORING behavior remain available.
- `StockMarketModelCareerAliasGuardTest` and `GameSessionSnapshotRestoreTest` passed **9/9**; independent review found no P0–P3 findings. The child Phase is `DONE_WITH_RESIDUAL_RISK` because the test source is untracked and has no Git baseline diff. This closes two query methods only; other raw aliases, remaining listener/diagnostic evidence, Gate A/B completion, Career startup/continuation and UI remain open. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_ELITE_AI_STATUS_QUERY_DENIAL.md).

## Gate A Endpoint Denial — technical-indicator continuation state (2026-11-12)

- `captureTechnicalIndicatorsState()` returns bounded detached price-history and EMA/MACD continuation fields used by legacy snapshot assembly. Career has no production consumer: `captureSnapshot()` rejects Career before the snapshot service runs.
- The getter now rejects the fixed Career information route before reading the calculator. Legacy and News Sandbox keep the existing empty-state behavior; the snapshot assembler/format and restore path are unchanged.
- `StockMarketModelCareerAliasGuardTest` plus `GameSessionSnapshotCaptureTest` passed **12/12**. Independent review found no P0–P3. The child is `DONE_WITH_RESIDUAL_RISK`; it does not enable Career capture/storage or close other continuation owners. Gate A remains `PENDING`.

## Gate A Endpoint Denial — NPC initial-capital baselines (2026-11-12)

- `getInitialRetailCash()` and `getInitialMainForceCash()` expose NPC funding baselines not included in the adopted Career public facts. Both now reject the fixed Career route before returning values; `getInitialPersonalCash()` remains available for the player's own account.
- Legacy and News Sandbox retain their existing 5,000,000 retail and 8,000,000 Main Force values. `StockMarketModelCareerAliasGuardTest` passed **3/3**; independent review found no P0–P3.
- This closes two scalar queries only. It does not add participant-wealth display or close Gate A/B, Career startup, or persistence. The child is `DONE_WITH_RESIDUAL_RISK`; see [the child Phase](PHASE_3B_10_E3A_7_CAREER_NPC_INITIAL_CAPITAL_QUERY_DENIAL.md) for the test-source baseline limitation.

## Gate A Progress — Career Main Force stock read migration (2026-11-12)

- `MainForceStrategyWithOrderBook.manageOutdatedOrders()` now reads Career's current price from the `Stock` already injected into the actor at model bootstrap. GENERAL, Legacy, and Sandbox keep the existing `model.getStock().getPrice()` call.
- Focused tests verify that Career maintenance completes when the model's private Stock reference is temporarily unavailable, and that Legacy maintenance still completes when only the actor's injected Stock is unavailable. The targeted classes passed **6/6**; independent review found no P0–P3.
- At this child Phase's completion, only the Main Force consumer had migrated and `getStock()` remained open for OrderBook, GameSessionRuntime, and other consumers. The later OrderBook read/write and six runtime-symbol slices are tracked below; other consumers remain and overall E3A.7 Gate A is still `PENDING`. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_STOCK_READ_BOUNDARY.md).

## Gate A Progress — Career runtime market-symbol projection (2026-11-12)

- `StockMarketModel.getCareerMarketSymbol()` is a fixed-purpose Career-only String query; it reads the immutable symbol from the model-owned Stock and does not take lifecycle/engine locks or return the owner. Six active/root-claim `GameSessionRuntime` reads now use it for Career; GENERAL retains its old getter.
- The detached RESTORING `publishAtBoundary()` stock-name read was left unchanged. `StockMarketModelCareerAliasGuardTest`, `GameSessionRuntimeCareerCaptureTest`, and `GameSessionRuntimePlayerResearchTest` passed **23/23**; independent review found no P0/P1/P3 and recorded a P2 residual because per-projection symbol values are not directly asserted in every DTO.
- The child is `DONE_WITH_RESIDUAL_RISK`. At this child Phase's completion, OrderBook price reads/writes and other consumers still required `getStock()`; the following OrderBook read/write children have migrated those two categories. Other consumers remain, so Career owner-alias closure and E3A.7 Gate A are incomplete. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_RUNTIME_STOCK_SYMBOL_READ_MIGRATION.md).

## Gate A Progress — Career OrderBook stock-price read capability (2026-11-12)

- Career OrderBook price reads now use a private-constructor, model-owned capability bound to the exact book. It resolves the Stock after bootstrap and returns only the current-price scalar; both market-order reference reads and `getCurrentStockPrice()` use it. GENERAL keeps the prior getter.
- At this child Phase's completion, the fill write path remained unchanged: `applyBookFillLocked()` / `updateStockPriceLocked()` still used the existing model Stock and its receipt-checked setter; tick `processOrders(stock)` was unchanged. `StockMarketModelCareerAliasGuardTest` passed **8/8**, including Career read, market-buy reference, Legacy/Sandbox compatibility, and cross-model book rejection. Independent Terra Max review found no P0/P1 and one P2 residual: no assertion yet proves how a changed reference price affects the slippage boundary.
- The child is `DONE_WITH_RESIDUAL_RISK`. At this child Phase's completion, Career committed price writes still used `getStock()`; the following committed-write child migrated that path. At that child Phase's completion, the raw getter remained open for other consumers; the later getter-closure child is recorded below. Gate A remains incomplete. The review could not reconstruct a clean pre-slice Git baseline because the worktree has extensive earlier uncommitted changes. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_STOCK_PRICE_READ_CAPABILITY.md).

## Gate A Progress — Career OrderBook committed price-write capability (2026-11-12)

- Career `applyBookFillLocked(...)` now delegates its existing committed execution-price write through a separate model-issued exact-book writer. The reviewed quote reader remains read-only. The writer rechecks current admission and calls the same model-owned `Stock.setPrice()`; it is only called at the existing committed-fill point.
- FOK, tick, market buy, and market sell still converge on that point. Legacy/GENERAL/Sandbox caller-stock routing and the model-null-owner no-op remain unchanged. Constructor descriptors are retained and Career writer validation precedes publication-executor creation.
- The four scoped test classes passed **39/39**, including TICK and actual Career player market-buy receipt fills with current/previous-price assertions, cross-model writer rejection, post-commit failure/freeze, direct unauthorized Stock write rejection, and Legacy matching. Terra Max review passed with no P0/P1/P2; one P3 historical-wording suggestion in `gaps.md` was fixed.
- The child is `DONE_WITH_RESIDUAL_RISK`. At this child Phase's completion, Career `getStock()` remained open; the subsequent getter-closure child is recorded below. Gate A remained incomplete. Full Maven suite/UI were not run; FOK, player market sell, and null-owner behavior were reviewed by source/call-chain evidence rather than separate new runtime cases. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_COMMITTED_PRICE_WRITE_CAPABILITY.md).

## Gate A Progress — Career Stock getter fail-closed (2026-11-12)

- The public `StockMarketModel.getStock()` now throws a fixed safe `IllegalStateException` before returning the live owner on the constructor-fixed Career route. The method stays public, virtual, and lock-free; GENERAL/Legacy/News Sandbox and detached RESTORING behavior retains the same Stock identity.
- The focused 11-class selection passed **64/64**. At that validation point, a separate `StockMarketModelCareerCloseTest` run reported 7 errors: five stale custom Career OrderBook proxy constructions without the model-owned analyzer capability, and two raw transaction-history getter calls denied by the separate history boundary. The later E2 fixture follow-up restored that class to 9/9; the raw transaction access acceptance below records broader endpoint evidence. These are not defects caused by `getStock()` denial.
- Terra Max independent review found no unresolved P0/P1; the child is `DONE_WITH_RESIDUAL_RISK` with documented P2 compatibility-evidence, CareerClose test, and Git-baseline limitations. This closes only the Career Stock owner alias. E3A.7 remains `PENDING`; no Career launch/persistence or UI acceptance is enabled. See [the child Phase](PHASE_3B_10_E3A_7_CAREER_STOCK_GETTER_FAIL_CLOSED.md).

## Career raw transaction endpoint acceptance (2026-11-12)

- The fixed-route children for raw listener dispatch and raw history/attribution access now have behavioral acceptance evidence. `StockMarketModelCareerListenerBoundaryTest`, `StockMarketModelCareerCloseTest`, and `StockMarketModelCareerLifecycleTest` passed **22/22**; Career's five raw entry points reject, an injected Career raw listener receives no committed fill, typed public trade facts remain available, and GENERAL/News Sandbox preserve history/attribution and typed → raw → summary callback order.
- Independent review found no unresolved P0–P3. Residual evidence limits: reflective `sessionOrigin` mutation was not dynamically injected, and test files are untracked so Git cannot reconstruct their original baseline. See [the acceptance Phase](PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE.md).
- This accepts only the transaction endpoint family. E3A.7 remains `PENDING`; other consumers, aliases, listener payloads, Gate A/B inventory, and Career startup/persistence remain incomplete.

## Gate A endpoint denial — aggregate market inventory (2026-11-13)

- `StockMarketModel.calculateMarketInventory()` now rejects ordinary Career callers before reading any participant account. The value aggregates available and frozen holdings across player and NPC accounts; no public Career holding-total projection is authorized by this phase.
- Career `validateMarketInventory()` now calls the private model-owned calculation helper, preserving its initialization/conservation audit. Legacy/Sandbox retain the prior virtual public call path, result, and detailed audit behavior.
- Production caller search found no Career consumer of the public method. The focused child acceptance passed 2/2; Career reject-before-owner-read, internal audit, Legacy virtual dispatch/value, and Sandbox value/audit are recorded in [the child Phase](PHASE_3B_10_E3A_7_CAREER_MARKET_INVENTORY_AGGREGATE_DENIAL.md). Independent review found no unresolved P0/P1. This closes one alias only; Gate A/B and E3A.7 remain `PENDING`.

## Gate A Progress — Career public candle facts and continuation query boundary (2026-11-13)

- `StockMarketModel.capturePublicMarketCandleFacts()` returns immutable bucket/OHLC/volume/closed facts under the model lifecycle lock. It does not return the raw `CandlePatternTracker.State`, signal, or tracker configuration.
- `PublicMarketFactProvider` uses the fixed projection. `FormalTradingSnapshotProjector` uses it on the Career route and retains the raw-state mapping for Legacy/Sandbox. The public `captureCandlePatternState()` rejects the fixed Career information route before reading the tracker.
- The legacy snapshot assembler still uses the raw getter, but Career capture rejects before assembly and detached restore remains non-Career. Career candle continuation DTO/persistence remains `PENDING` under E3B/E3C; this child does not reopen capture or storage.
- This child is tracked in [the candle continuation query Phase](PHASE_3B_10_E3A_7_CAREER_CANDLE_CONTINUATION_QUERY_BOUNDARY.md). Focused dynamic acceptance passed 2/2 for Career public projection, provider/formal mapping, immutable detached facts, reject-before-tracker behavior, and Legacy/News Sandbox raw/formal compatibility. V1/V2 snapshot round-trip tests were not rerun because persistence code was unchanged; Career capture remains fail closed before the assembler. The child is `DONE_WITH_RESIDUAL_RISK`; Gate A/B remain open.

## Gate A Progress — Career legacy ModelListener dispatch closure (2026-11-13)

- Career now skips all legacy `ModelListener` callbacks at dispatch points, including price/indicator refresh, labels/account refresh, volume, order-book refresh, and free text. This closes the public-list replacement bypass at dispatch rather than relying on `addModelListener()`.
- The model still calculates/caches technical indicators before suppressing the legacy update callback; Career typed public trade facts and formal/player query routes remain available. Legacy/Sandbox callback paths are unchanged.
- No Career Controller/view is enabled. A future Career view needs a typed immutable, generation-bound notification contract.
- See [the dispatch closure child Phase](PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md). Focused acceptance passed 2/2 for direct-list Career suppression, typed committed-fill facts, and Legacy/News Sandbox callback payload/order; the separate current-tick indicator acceptance passed 3/3. Independent review found no unresolved P0–P3; generation-bound and retired-session delivery remain unverified. This does not complete Gate A/B or Career startup/persistence.

## Gate B Progress — Career candle-pattern signal getter closure (2026-11-13)

- The accepted candle facts contract contains OHLC/volume facts but no derived pattern signal. The public `getCandlePatternSignal()` Career route now fails closed before reading the tracker.
- `createMarketSnapshot()` and `createInstitutionalMarketSnapshot()` retain their model-owned signal read through a private helper; Legacy/Sandbox retain the public virtual getter behavior.
- `StockMarketModelCareerCandlePatternSignalAcceptanceTest` passed 2/2: the Career public getter denied before tracker access; both NPC snapshot producers kept the signal; Legacy virtual dispatch and News Sandbox getter/producer behavior were preserved. Independent review found no unresolved P0–P3. This closes one Gate B query only and does not complete the E3A.7 parent Phase.

## Gate A Progress — News Sandbox policy query acceptance (2026-11-13)

- The fixed-purpose `GameSessionRuntime.isCurrentSessionNewsSandbox()` query returned `false` for a standard Legacy session, `true` for News Sandbox, and `false` for Career in the focused acceptance test (**1/1**).
- Source scan confirmed the query returns only `boolean`, reads the final model policy through the root-owned helper, and both Controller policy callsites use the query.
- Independent Reviewer PASS, no P0–P3. The acceptance child and existing policy-query Phase are `DONE_WITH_RESIDUAL_RISK`. This closes only the behavior acceptance for the existing policy query; E3A.7 Gate A/B, Career startup/persistence, E3B/E3C, E4, and UI remain incomplete.
