# ADR：E3A.7 Career raw-information boundary closure

## 狀態

已核准，供 Phase 3B.10E3A.7 實作遵循（使用者於 2026-11-12 採納 Architect 七項建議全文）。此 ADR 不開啟 Career capture、save、load、restore、publish 或正式 Career 啟動；已核准語義仍須經實作與驗收才能提供。

## Context

Career 必須讓玩家取得公開市場事實、自己的帳戶／委託／研究，同時隔離 NPC 真實資產、策略、信念、記憶、未送出委託與事件真值。現有 E3A 已封住部分帳務寫入與 NPC owner getter，但 raw read alias 仍可從 OrderBook、成交、session callback、listener 與 diagnostics 取得。

若先直接拒絕 `getOrderBook()` 或 history，`PublicMarketFactProvider`、玩家成交研究和 `FormalTradingQueryFacade` 會失去資料來源，Career tick／研究查詢可能中斷。因此必須先遷移可信消費者，再封 Career raw 出口。

## Current State Evidence

- `StockMarketModel.getOrderBook()` 回傳 live book；`getBuyOrders()`／`getSellOrders()` 回傳的 detached `Order` copies 仍持有 live `Trader`／`UserAccount` 參照：`OrderBook.java`、`model/core/Order.java`。`OrderBookSnapshot` 則是另一種 detached 資料型別。
- `PublicMarketFactProvider.capture()` 與 `FormalTradingQueryFacade` 直接讀 live OrderBook、交易歷史及玩家／角色資料。
- `getUserInvestor()` 暴露 live `PersonalAI`，其成本與停利 setter 可直接修改玩家策略欄位。
- `getTransactionHistory()`、`getRecentTransactions()`、Transaction listener 和 attribution API 可取得 live `Transaction` 或角色歸因；`getTraderSnapshots()` 暴露 NPC 帳務／階段。
- `GameSessionRuntime.currentModel()`、公開 `withCurrentSession(Function)`、session publication listener 可交出 live model 或執行任意 callback。
- `StockMarketModel.listeners` 是公開可變清單；Career 只禁止 listener 註冊不足以關閉派送端。`ModelListener.onMarketStateChanged` 帶有主力現金、持股、目標價與成本。
- `MarketLogger` 及 model-owned continuation／RNG／散戶平均帳務 API 也包含非玩家查詢資料。
- 既有玩家曝險 ADR、NPC 匿名深度 ADR、PlayerResearch trade-evidence contract 各自有不同欄位與失敗語義，不能直接視為同一公開查詢 contract。

## Constraints

- Career 不公開 NPC Goal、Strategy、Belief、Memory、Portfolio、未送出委託、真實成交歸因或未公開事件真值。
- 公開市場與玩家私人資料必須分離；玩家本人身份由 model 內部判定，呼叫端不能指定任意 Trader。
- 沿用既有撮合、帳務、tick、RNG、E3A admission／鎖序、V1/V2 wire 與 G-06／News latch。
- 不用 E3A.6 OrderBook/account probe 作玩家查詢或完整 continuation；Career persistence 繼續 fail closed。
- Legacy／Sandbox 的既有 query、listener、存檔語義保持相容。
- 不新增 UI；不得以隱藏 UI 元件代替資料邊界。

## Decision

### 公開市場、玩家私人與可信內部分界

Career-safe query 使用 immutable 純資料，分三種用途：

1. **公開市場**只包含經核准的價格、匿名聚合深度、公開成交與方向統計；不可含逐筆 NPC owner／order ID／帳戶／真實 attribution 或玩家私人曝險。
2. **玩家私人**只包含目前玩家自己的帳戶、working orders、曝險、成交與研究證據。本人 working-order ID 可供本人撤單；玩家身份由 model 決定。
3. **可信內部**包含 actor、account、raw Order／Transaction、resolver、RNG 與 continuation，只能經固定的內部資料路徑使用，不得成為 Career query 或一般事件 payload。

現有 `PlayerOrderBookExposureSnapshot` 僅依其玩家私人 ADR 使用；不可替代公開深度。`PublicMarketDepthObservation` 是 actor-local NPC observation，也不可直接當作公開 intelligence DTO。`OrderBookSnapshot` 雖沒有 live reference，仍含逐筆 ID、sequence、原始量與 trader type，不符合 Career 公開深度契約。

### Model、session 與 callback 邊界

- 先遷移 `PublicMarketFactProvider`、公開情報 journal、玩家研究成交證據、玩家曝險與正式查詢的可信 consumers，再對 Career 拒絕 `getOrderBook()`、`getUserInvestor()`、raw history／attribution 與其他可追到 owner 的 getter。
- Career root 不對一般呼叫端提供 live `currentModel()` 或任意 `withCurrentSession(Function)`；替代路徑是固定用途 typed query／command，含場次身分的查詢於 root lock 內檢查 expected generation。Model 本身的 raw getter 仍須設防，因呼叫端可能在 root 建立前持有 model。
- Career 不派送 raw `Transaction` listener。敏感 `ModelListener` 資料需在派送端隔離；公開可變 `listeners` 清單使「只禁止註冊」不足。
- `SessionListener` 不得把 old/new live model 傳給 Career 呼叫端；E3C 啟用 trusted publish 前必須使用不暴露 model 的通知契約。
- `getTraderSnapshots()`、raw attribution、NPC continuation、RNG continuation、零售帳務平均值及敏感 MarketLogger 訊息不作一般 Career query。
- `NamedAgentAdapter` 保留建構期 owner 驗證；不得把可變 inventory、resolver 或可重綁 capability 暴露給一般呼叫端。
- Career `StockMarketModel.getStock()` owner-alias migration sequence, including the Career-only symbol query and the deferred OrderBook capability constraints, is recorded in [`adr-career-stock-owner-alias-migration.md`](adr-career-stock-owner-alias-migration.md). Migrate all reachable internal consumers before denying this getter; keep detached RESTORING publication semantics unchanged.

### Gate A subdecision — Career player-trade notification

`StockMarketController.personalTradeListener` currently subscribes directly to `OrderBook.TradeExecutedListener`. Its statistics consumer needs only the player's side, execution price, and quantity, while the event also carries both order IDs and both trader-type labels. The callback is registered by the controller at `StockMarketController` construction and rebound by the session listener.

For Career, preserve the authoritative existing path `OrderBook.recordTransactionActive()` → `StockMarketModel.addTransaction()`. At `addTransaction()`, after committed participants have been captured and before the transaction enters the public listener path, the model compares each actual buyer/seller object by identity with its own `userInvestor`. It emits one immutable player-private fill value per matching side containing only `OrderSide`, price, and quantity. A player on both sides yields BUY then SELL notifications, preserving the current statistics update order. No transaction timestamp, tick, order ID, trader type, counterparty, or caller-selected Trader is included; personal statistics already acquire their clock when processing a fill.

Career subscribes through a fixed-purpose `GameSessionRuntime` API bound to an expected session generation and receives no model, OrderBook, actor, or account. Under the root → model lock order, the root binds one fixed-purpose internal sink through its `CareerRootPermit`; this sink accepts only already-projected player fills and only enqueues them without blocking, taking the root lock, or calling consumers. Subscription installation is linearized under the root lifecycle lock after validating the current generation and installing a generation/token-bound route in the model lifecycle boundary; it does not backfill earlier fills. Transaction projection and route install/detach are serialized on the model lifecycle boundary, so the generation/token is captured at enqueue time and a later subscription cannot receive an earlier pending fill.

Runtime delivery is serialized. A delivery worker takes root → model locks to verify the current model, generation, route token, and subscription state, then atomically claims the event. The worker releases both locks before invoking the external callback. This barrier also covers direct root-owned model trade commands that do not enter through a `GameSessionRuntime` command; the producer only enqueues and never waits for the worker, so it cannot deadlock while holding the model lifecycle lock. The claim is the delivery linearization point, not a guarantee that callback execution finishes before a later detach.

Detach is linearized under the root lifecycle lock by marking the subscription inactive. After that point, no additional queued event can be claimed. An event claimed before detach may start or finish its callback afterward; unclaimed events may be discarded. The contract is ordered, at-most-once callback invocation for successfully queued events in one active generation. Under normal executor operation, successful consumer return, and no detach/close, each queued event receives one callback. The notification queue is bounded (the initial implementation holds up to 1,024 pending submissions); overflow rejects the new notification and marks the subscription incomplete. Executor rejection, callback failure, close, or process interruption does not promise delivery or durability; failures must be recorded so consumers do not treat incomplete statistics as complete. Observer failure never rolls back an already committed trade or enters the trade-commit failure path.

This bounded contract does not claim a drain barrier across session publication. Career publish/swap remains closed in E3A.7. Any future Career publish must isolate statistics and account queries by generation and define how view side effects are fenced. If strict pre-publish delivery or drain is required, add a separate quiesce protocol that stops old-generation admissions and waits outside root/model locks before revalidating and committing; callback-triggered close/publish must not wait synchronously for itself. Do not use an unsynchronized generation check followed by callback invocation; the locked state transition to claimed is required.

Legacy／Sandbox keep the existing raw OrderBook listener path for compatibility until separately migrated. The player-private projection does not make the legacy controller a supported Career application entry point: its remaining competition/participant-table paths still use raw Career-ineligible data and are deferred to the Career application integration phase. Career publish remains closed until the trusted publication and continuation phases complete.

This decision refines the previously approved E3A.7 data boundary and does not add a new product rule. Reopen it if the payload changes, player identity stops being model-owned object identity, notification ordering changes, callback delivery becomes authoritative, strict drain/durable delivery is required, or session-generation/publication ownership changes.

### 已核准產品／資料語義（2026-11-12）

使用者已採納 Architect 提案全文。Career 實作必須依下列值，不得改回假值、靜默截斷或把未取得資料當空資料：

1. **Tick size：**以有效當前價格套用既有 `OrderBook.getTickSize` 級距。價格或 tick 來源無效時回報 `UNAVAILABLE`；限價委託規則仍按輸入價格自身對應級距處理。
2. **深度與逐筆行情：**買賣側各自提供 `AVAILABLE`／`UNAVAILABLE`；`AVAILABLE` 且無價位才代表成功讀取的空簿。數量以 `long` 加總並檢查溢位，來源無效或溢位時整側回 `UNAVAILABLE`，不得部分截斷。Tape 最多代表最近 64 筆已記錄樣本；明示來源失敗或範圍不完整，空樣本不代表市場沒有成交，也不宣稱完整成交帶。
3. **買賣側一致性：**兩側獨立擷取，不承諾跨側同時；價差是非同時參考值，可為負值，不宣稱為立即可成交價差。
4. **對手方與具名活動：**Career 玩家本人交易對手使用 typed `UNKNOWN`。具名活動只可從公開痕跡形成可反駁的「疑似」推論；若要顯示正式公開揭露，須另有來源、時間與接收者授權契約。
5. **最佳價數量：**取同一側最佳價位的全部有效剩餘量總和，並與該側深度來自同一份擷取；空側沒有最佳價或數量。
6. **靜態角色名冊：**只提供中性名冊「林國雄、Black Shark Capital、Alpha Trading」，不提供描述。列名不代表角色當下正在交易。
7. **玩家可見日誌：**只使用該場次已核准公開事實、玩家本人委託／成交與安全錯誤結果。敏感診斷留在可信內部路徑，不經一般 Career query、listener、日誌視窗或一般輸出提供。

上述規則已不再是產品決策 blocker；相依欄位在實作與驗收完成前仍保持未提供，E3A.7 仍是 `PENDING`。

### Career `StockMarketModel` MarketLogger boundary (2026-11-12)

`StockMarketModel` 自身的一般 `MarketLogger` 診斷來源必須依建構時固定的初始 session origin 路由。Career 只將 bounded level/category/message 純文字寫入該 model 的 private 256-entry buffer；滿載、欄位超限或 non-fatal append failure 標記不完整並丟棄，不 fallback 至全域 logger。`error(Throwable, category)` 在 Career 僅保存 exception class/message 摘要並標明 stack trace 未保存，不保留 `Throwable` reference。General singleton 僅在 GENERAL route 呼叫，StockMarketModel 不會因 static 欄位在 Career 載入時觸發它。既有其他 actor 類別的 static `MarketLogger.getInstance()` 欄位仍可能初始化全域日誌基礎設施，留待各 actor logger Phase；不表示本 model 的 41 個 producers 將 Career 診斷送入該 logger。Legacy／Sandbox 仍呼叫同一 `MarketLogger` singleton 與既有 overload。這個 child slice 不涵蓋 MainForce delegate、MarketBehavior／其他 actor producers、ModelListener 或 raw aliases；Gate A／B 與 Career launch 仍未完成。

### Career `MarketBehavior` MarketLogger boundary (2026-11-12)

`MarketBehavior` 的 92 個普通 `MarketLogger` producer 依其 final constructor-injected model owner 路由。Career 只寫入獨立 private 256-entry sink，沒有 query/read route；writer 驗證 producer 綁定的 model identity，不以 roster membership 作為必要條件，因 constructor 的初始帳戶日誌發生在 `marketMakers` roster 登錄前。這項 owner 檢查不構成 actor registration 或公開資訊授權，既有 LogicAudit roster guard 不變。Legacy／Sandbox 仍使用原 logger level／overload／呼叫順序，null-model constructor 保留原 singleton fallback。MarketBehavior 自身不再用 eager static logger 欄位；其他 actor 的 static logger 仍可能在 Career 初始化全域 writer，須由各自 Phase 處理。此切片不涵蓋其他 actor、OrderBook async logger、ModelListener、raw aliases 或 Career launch；Gate A／B 仍未完成。

### Career PersonalAI MarketLogger boundary (2026-11-12)

PersonalAI 自身 7 個一般 MarketLogger producers（info 6、warn 1）依 constructor 捕獲的 final diagnostic model owner 路由，不讀取 makeDecision 可更新的 operational model 欄位。Career writer 驗證 producer 綁定的 model identity，將 diagnostics 寫入獨立 private bounded sink；Legacy／Sandbox 保留原 singleton overload、category 與呼叫順序，且只有 GENERAL route 才載入 singleton。PersonalAI constructor 的自有初始化訊息在 userInvestor 指派前發出，因此不得依賴 roster／userInvestor membership。這只封閉 PersonalAI 自身 7 個 producers：Java superclass RetailInvestorAI 的 constructor 先執行，其 initial-cash log 與 118 個 base producers 已由獨立 source route 收入另一個 private sink；該 child Phase 的 dynamic compatibility／privacy／failure acceptance 仍 pending，不能與本 slice 合併宣稱繼承鏈已驗收。其他 actor static logger／producer仍留待獨立 Phase。此 slice 不涵蓋 OrderBook async logger、ModelListener、raw aliases 或 Career launch；Gate A／B 仍未完成。

### Career RetailInvestorAI MarketLogger boundary (2026-11-12)

RetailInvestorAI 自身 118 個一般 MarketLogger producers 依 constructor 捕獲的 final diagnostic model owner 路由，包含 constructor 的 initial-cash 訊息與 PersonalAI superclass construction。GENERAL route 保留原 logger level／overload／category／message 及呼叫順序；唯一 debugThrottled producer 保留 key=retail 與 60,000 ms interval。Career 訊息進入與 PersonalAI 自有 diagnostics 分離的 private bounded sink，沒有 read route，full／invalid／non-fatal append failure 不 fallback 至 global logger。RetailInvestorAI 的 eager static logger 已移除；logOptionalFailure 改為 instance helper以使用 actor owner。其 constructor 日誌在 retail roster 登錄前產生，因此 writer 以獨立 source-specific method 驗證 exact constructor model identity，不要求 roster membership。此 source implementation 的 dynamic compatibility／privacy／failure acceptance 仍 pending；其他 actor static logger、OrderBook async logger、ModelListener、raw aliases、Gate A／B 與 Career launch 仍未完成。

### Career NoiseTraderAI MarketLogger boundary (2026-11-12)

NoiseTraderAI 唯一的一般 MarketLogger producer（選配策略降級 `debugThrottled`）依其 final model owner 路由。GENERAL 與 null-model 相容路徑保留原訊息、`STRATEGY_FALLBACK`、key `noise`、60,000 ms interval 及既有呼叫點；eager static logger 已移除。Career writer 檢查 producer 綁定的 exact model identity，將 tick、sequence、bounded message/category/key/interval 寫入 source-specific private 256-entry sink；sink 無 read route，固定檢查此 producer 的既有 category/key/interval，滿載、超限、無效資料或 non-fatal append failure 標 incomplete/drop，絕不 fallback 至 global logger。此 slice 不改策略、隨機數或交易行為。Compile/source checks 已通過，獨立 Reviewer 未發現 P0–P3；runtime parity、Career privacy、overflow／append failure 動態行為仍待驗收；其他 actor、OrderBook async logger、ModelListener、raw aliases、Gate A／B 與 Career launch 仍未完成。

### Career personal statistics diagnostic boundary (2026-11-12)

`PersonalStatistics.fromPlayerAccountFacts()` 與 `PersonalStatisticsManager.fromPlayerAccountFacts()` 是 Career 本人統計路徑。該路徑不初始化或呼叫共用 `MarketLogger`；固定分類碼才可寫入各自 private bounded sink，sink 無 query route，容量滿或 append 失敗時標記不完整並丟棄，不保存 `Throwable`、exception message、現金或交易明細。統計 manager 的 Career success/info logs 不進共用日誌，摘要失敗回傳安全錯誤結果。GENERAL／Legacy／Sandbox 保留原 logger level、文字、category 與呼叫點語義；其 singleton 改在首次一般記錄時 lazy 初始化。這只封閉兩個統計 source，不代表 `StockMarketController` 或其他 Career logger producer 已隔離；Career launcher、UI、Gate A/B 仍未完成。Runtime privacy／overflow 與 Legacy/Sandbox parity 尚待動態驗收。

## Alternatives

- 直接回傳 `OrderBookSnapshot`：仍帶逐筆身份類欄位，不符合匿名公開深度。
- 只封 mutation API：raw Order／Transaction 仍能回溯到 actor/account。
- 先封所有 getter：會中斷公開情報 tick、研究與正式查詢。
- 只隱藏 UI 或禁止 listener 註冊：不能封閉 raw API 與公開可變 listener 清單的派送。

## Trade-offs

Career 會同時保留 Legacy/Sandbox raw 路徑與 Career typed projection，短期增加投影與接線工作；換得資料用途和權限可被直接檢查。既有 DTO 數量、可用性與一致性語義不同，不應透過一次型別替換抹平差異。

## Migration

1. 先盤點每個可信 consumer 對 raw order、transaction、player account 的實際欄位需求。
2. 建立窄用途 immutable 路徑，遷移 public fact provider／journal、玩家私人成交研究與玩家曝險。
3. 遷移正式玩家查詢所需的本人帳務與 working order；未決欄位不以假值補齊。Retail AI 繼續使用 model 建構時持有的 book，不依賴 Career 公開 getter。
4. 封閉 Career raw getter、任意 model callback、raw listener／敏感 callback、logger 與 diagnostics 出口。
5. 以隱私 sentinel、正常 Career tick／交易／研究與 Legacy／Sandbox 相容證據驗收；未決語義不標 PASS。

## Compatibility

Legacy／Sandbox getter、listener、counterparty label、交易與 V1/V2 persistence 語義不變。Career 的 projection 僅承諾明確核准的欄位。既有 E3A／E3B/E3C continuation 與 restore/publish 需使用受信任 owner DTO，不重用 public query 或 core probe。

## Rollback

遷移失敗時停用尚未完成的 Career query／玩法入口，維持 Career persistence fail closed。不可重新公開 raw model／NPC owner 作為回退方式，不改 V1/V2 wire，也不解除 G-06／News latch。

## Reopen Trigger

新增或改變 public/private 欄位、tick size、overflow／unavailable、跨側一致性、對手身份、actor 可見性、owner alias、鎖序或 Career restore/publish 權限時，重開本 ADR 或相關產品決策。

## 對後續 Phase 的限制

- **E3A.7**：先遷移 consumers，再拒絕 Career raw access；只封 getter 不足以完成資訊邊界。
- **E3B/E3C**：完整 continuation 必須使用完整受信任 owner DTO 與新的 capture/publish authority。
- **E4**：只接已核准公開事實、玩家私人資訊與已送達 News；Career logger 不能繼續外洩角色真值。
- **UI**：玩法完成後才處理；不取代本 ADR 的 runtime/query boundary。

### Gate A addendum — `ImportantActorRegistry.defaults()` factory boundary (2026-11-12)

**Context / current-state evidence.** `ImportantActorRegistry.defaults()` is a public static method without session context. It creates six canonical identity descriptors, legacy bindings, categories, and descriptions. The repository production callsite was the `StockMarketModel` field initializer; three existing test callsites used the factory directly. Career already has a separate three-name neutral public roster. No evidence shows a player-facing view currently calls this factory, and it does not expose live actor goals, accounts, or orders.

**Constraints.** Preserve all six descriptors and their order/content, registry uniqueness/size validation, actor binding, owner validation, and failed-bootstrap cleanup. Legacy, Sandbox, and detached restore model getters must keep the full registry. The same no-session static method cannot reliably reject Career callers while preserving a Legacy-only return.

**Decision.** Keep the old public static method descriptor as an unconditional fail-closed tombstone; it must not return an empty, partial, or fabricated registry. Preserve construction through a model-bootstrap-only factory requiring an unforgeable, single-use capability. Create the capability only from the `StockMarketModel` private constructor path, bind it to the exact model, constructor thread, and pre-bootstrap state, consume it once, and revoke it on success and every failure path. Never expose it through callers, callbacks, DTOs, or listeners. Change the model registry to a blank `final` field assigned after origin/session-policy initialization and before `bootstrapOnce()`.

**Alternatives.** Do not infer session through thread-local or global mode; the factory has no trusted session and may run across concurrent sessions. Do not delete the old method, which would also break binary linkage. Do not return three, empty, or fabricated descriptors, which violates the six-entry invariant and may alter actor binding. UI-only hiding does not close the API route.

**Trade-offs / compatibility.** Legacy and Sandbox model construction and getters remain unchanged, but every direct call to the old static factory now fails, including Legacy callers. Retaining the descriptor preserves source/binary linkage only; it does not preserve runtime behavior. External direct callers are unknown. This closes only the no-session factory route and does not provide same-JVM secrecy: Legacy model construction and its non-Career getter remain available, and the constants exist in the program. No current player-facing leak through this static method has been confirmed.

**Migration.** A dedicated child Phase migrates model initialization to the capability factory, converts the old static method to a tombstone, and moves the three repository test fixtures to obtain the canonical registry from a Legacy model. Career's approved roster projection remains unchanged. Record the external compatibility risk and do not claim full cross-mode compatibility.

**Rollback.** If the capability factory cannot initialize the model, fail model construction and keep Career entry gated; never fall back to the old public factory. A full rollback restoring the old static behavior must also keep the Career information boundary open and must not be represented as Gate A closure.

**Reopen trigger.** Revisit if registry contents, identity bindings, bootstrap ownership, capability exposure, multi-session ownership, or the required same-JVM threat boundary changes, or if a verified external Legacy caller requires the old static runtime behavior.

This addendum does not change the seven adopted product rules, close other raw aliases, complete Gate A/B or E3A, or enable Career persistence/startup.

### Gate A addendum — Institutional strategy-profile no-session API (2026-11-13)

**Context / current-state evidence.** `InstitutionalTraderAI.Type` exposes eight public numeric getters for cooldown, position/cash limits, decision weights, and quantity limits. `InstitutionalProfile.from(Type)` returns the combined values, and `new InstitutionalDecisionSource(Type, Random).profile()` provides another route to the canonical profile. `InstitutionalDecisionSource` uses these values to produce actual actor decisions. The repository has no view/controller/service callsite for these APIs and no evidence that a Career query or session payload currently exposes them; the gap is the no-session public Java API itself, not a confirmed live actor/account leak.

**Constraints.** Preserve the canonical values and all in-game actor decision behavior. Do not infer Career/Legacy/Sandbox from global or thread-local state. Preserve the existing public method and constructor descriptors. Keep the public caller-supplied `InstitutionalProfile` path usable, while preventing a Type-based source from returning its canonical profile. Career formal capture remains fail closed.

**Decision.** Keep the eight public `Type` getter descriptors and `InstitutionalProfile.from(Type)` as unconditional fixed-message `IllegalStateException` tombstones. Add package-scoped internal accessors/factory methods for the model package to read the same canonical constants. Keep `InstitutionalDecisionSource(Type, Random)` operational through that internal path, but make `profile()` reject readback for a Type-created source. A source constructed with an explicitly caller-supplied `InstitutionalProfile` may still return that caller-owned profile. Do not use a Career-specific check on these APIs: they have no trusted model/session argument.

**Alternatives.** Leaving the APIs public would preserve direct Legacy/Sandbox behavior but keep the adopted no-session information boundary open. Changing visibility to package-private would break source and binary access instead of retaining the existing descriptor. A new model-bound profile query is out of scope; if a non-Career client requires this data, add a separate mode-aware query and migrate that caller.

**Trade-offs / compatibility.** The old public descriptors remain linkable, but direct calls to the eight getters and `InstitutionalProfile.from(Type)` now fail in every mode; `profile()` fails for a Type-created source. This intentionally changes external Legacy/Sandbox runtime behavior when callers use those no-session routes. In-repository model decisions and the explicitly caller-supplied profile path retain behavior. No same-JVM secrecy is claimed; this is an ordinary application API boundary, not protection from reflection, bytecode inspection, or arbitrary code in the model package.

**Migration.** Internal callsites move to the package-scoped canonical profile factory. Record the API compatibility exception and keep Career persistence closed. A future requirement to serve Legacy/Sandbox callers must introduce a model-bound query that checks the fixed information route rather than restoring the no-session method behavior.

**Rollback.** Restoring values from the public no-session routes reopens this E3A.7 boundary. Any rollback must keep Career launch and persistence gated and must record this item as open again.

**Reopen trigger.** Revisit if a verified external Legacy/Sandbox caller requires these exact public routes, if the canonical profile becomes an approved public product fact, or if actor construction/query ownership changes. If compatibility requires every old direct call to continue succeeding, the conflict must be resolved before changing this decision.

This addendum applies the existing Career Strategy confidentiality rule and the no-session tombstone precedent. It closes only these canonical Institutional profile routes; it does not close E3A AC5, other owner aliases, Gate A/B, Career persistence/startup, or the playable loop.

### Gate A addendum — Career diagnostics and legacy ModelListener boundary (2026-11-12)

**Context / current-state evidence.** Career player-visible output is limited to approved public facts, the player's own orders/trades, and safe error results. Sensitive actor strategy/account diagnostics must remain internal. `MarketLogger` is a sessionless global singleton that fans messages to a general file, optional console, and public listeners; `LogViewerWindow` subscribes to those listeners. `DecisionFactorLogger` writes decision fields to a Desktop CSV, and `LogicAudit` writes to a separate Desktop audit file. `StockMarketModel.ModelListener` includes NPC account balances, holdings, target price, and cost; `listeners` is a public mutable list and `sendInfoMessage` accepts arbitrary text. Career actor constructors can emit logs before the session root attaches. The application has no formal Career launch, and this decision does not make the existing Controller Career-compatible.

**Constraints.** Preserve Legacy/Sandbox log content, listener behavior, and persistence semantics. Do not infer session identity from a global mode, thread-local, UI state, or mutable `sessionOrigin`; restore can change that field. Create the Career logging route during model private construction from its initial origin. A partial slice must not claim the remaining logging/listener paths are closed.

**Decision — diagnostics.** Each model owns a distinct immutable diagnostic route selected in its private constructor from the initial session origin. Career producers receive only a controlled write path. Career sensitive records must not reach `MarketLogger`, its general listeners, console, general log file, `DecisionFactorLogger` Desktop CSV, or `LogicAudit` Desktop file. The Career path is model-lifetime, bounded, and stores detached values only; when full or unavailable it records internal loss/incompleteness and never falls back to a general sink. Capacity exhaustion, invalid values, and recoverable non-fatal append failures must not change matching, accounting, or trade outcomes. `VirtualMachineError` and `ThreadDeath` remain fatal and propagate; no continuation guarantee applies after them. It is non-durable. Legacy/Sandbox retain their existing output paths and content. General callers cannot inject an arbitrary sink or read the Career buffer.

**Decision — ModelListener.** After its trusted consumers have migrated, isolate the legacy `ModelListener` at Career dispatch, including sensitive account callbacks and arbitrary info strings. Blocking only `addModelListener` is insufficient because `listeners` is public and replaceable. Reuse existing fixed-purpose public trade, player-account, and formal query paths only after field-by-field semantic confirmation; unavailable values remain unavailable rather than receiving fabricated defaults. Any future Career player notification must carry approved immutable values, bind to its source generation, invoke consumers outside locks, and prevent retired-session pending events from reaching a later session. This does not establish a drain guarantee or authorize Career publication.

**Alternatives.** Changing only `MarketLogger` misses `DecisionFactorLogger` and `LogicAudit`; hiding the viewer or changing log levels leaves other sinks available. Rewriting all loggers together would combine independent sources and rollback boundaries. Discarding all Career diagnostics would violate the trusted-internal diagnostic contract. Using mutable `sessionOrigin` or UI mode would misroute restored or concurrently active models.

**Trade-offs.** Career diagnostic history becomes bounded, in-memory, and non-durable; overflow is represented internally as incomplete. During migration, unhandled sources remain open and E3A.7 stays pending. This protects application output boundaries, not same-JVM reflection or a user's direct access to pre-existing files. No existing log files are deleted.

**Migration.** The first child Phase creates the model-owned bounded diagnostic path and moves only MainForce's two `DecisionFactorLogger` producers (LIFT and SELL) to it for Career; its runtime/compatibility acceptance remains pending. Child phases have since routed MainForce's 66 `MarketLogger` callsites and 15 `LogicAudit.info` producers, three `StockMarketModel` and three rostered `MarketBehavior` LogicAudit producers, 41 `StockMarketModel` and 92 `MarketBehavior` MarketLogger producers, PersonalAI's seven and RetailInvestorAI's 118 MarketLogger producers, and NoiseTraderAI's single `debugThrottled` producer through source-specific model-owned Career sinks. Legacy/Sandbox keep their original APIs and arguments. These routes have source/compile evidence, while runtime parity and sink failure behavior remain pending acceptance. `ModelListener`, remaining actor outputs, OrderBook's asynchronous route, raw aliases and formal Career startup remain for later phases. Complete the listener consumer migration and dispatch isolation only after its trusted consumers are ready; no individual outlet closes the full Gate A.

**Compatibility.** Existing Legacy/Sandbox model construction and outputs remain on their old paths. Restore of existing non-Career models keeps its current route. A future Career restore must reopen the route-ownership contract before implementation. The rule protects general application outputs and is not a same-JVM security boundary.

**Rollback.** Revert a diagnostic route and its producer migration together. If reverted, mark that outlet open again and keep Career launch/persistence gated; never send Career-sensitive records back through a general sink while claiming the boundary is closed.

**Reopen trigger.** Revisit if Career diagnostics become durable, downloadable, queryable across sessions, or gain a new consumer; if Career restore/publish or session ownership changes; or if a strict listener drain guarantee is required. Product approval is needed only for new player-visible log fields or copy outside the seven adopted rules.

### Gate A subdecision — Career NPC aggregate ModelListener callback isolation (2026-11-12)

**Context / current-state evidence.** `StockMarketModel.notifyAccountState()` calls `ModelListener.onMarketStateChanged()` with retail cash/holdings, MainForce cash/holdings/target/cost, and market-maker cash/holdings, then calls `onUserAccountUpdated()` with the player's own account fields. The only repository production consumer of the aggregate callback is `StockMarketController.onMarketStateChanged()`, which updates market-state labels. In contrast, `StockMarketController.onPriceChanged()` also updates player alerts/statistics and evaluates Controller-owned risk orders; disabling all ModelListener delivery would alter these paths. `notifyListenersOfUpdates()` calculates and stores MACD/KDJ values before listener dispatch, and NPC strategies consume those stored values. `getTraderSnapshots()` currently lacks a Career guard; Controller competition and trader-table consumers can therefore expose NPC truth if a Career Controller becomes reachable.

**Constraints.** Use the immutable constructor-selected `mainForceDiagnosticRoute`, not mutable `sessionOrigin` or UI mode. Skip only the sensitive NPC aggregate callback and its data reads in Career. Preserve player-account callbacks, price/indicator calculations, Legacy/Sandbox payloads, callback order, and existing EDT scheduling. Do not move order evaluation into the model tick or alter RiskOrder execution timing in this slice.

**Decision.** In `notifyAccountState()`, when the fixed route is `CAREER_INTERNAL`, do not evaluate the NPC aggregate arguments and do not call `onMarketStateChanged()`. Continue to call `onUserAccountUpdated()` at its existing position. For GENERAL sessions, keep the full existing aggregate and player-account calls. Keep `notifyListenersOfUpdates()` calculations and price/indicator callbacks intact; do not return early for Career. This closes only this one payload, not the ModelListener interface or Gate A.

**Alternatives.** Suppressing all Career ModelListener callbacks would also suppress the price callback that currently drives RiskOrder evaluation and player alert/statistics updates. Returning from the top of `notifyListenersOfUpdates()` would stop cached indicators used by NPC decisions. Blocking only `addModelListener()` is insufficient because `listeners` is public and replaceable. Moving risk execution into the model tick would change ordering relative to tick admission, receipts, and `CLOSE_PENDING`.

**Trade-offs.** Career no longer receives the legacy NPC aggregate labels. `onPriceChanged`, player-account callback, indicators and other listener routes remain temporarily; `sendInfoMessage`, `onOrderBookChanged`, the public listener list, raw aliases and other callbacks still require separate migration/isolation. Career Controller is not a formal launch path.

**Migration.** The child Phase `PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_NPC_AGGREGATE_ISOLATION` implements this narrow guard. The follow-up `PHASE_3B_10_E3A_7_CAREER_CONTROLLER_NPC_TRUTH_CONSUMER_ISOLATION` now disables Career ranking/trader-table NPC-truth reads while preserving public indicator refresh and the later risk-order call. A separate phase must still deny direct Career `getTraderSnapshots()` access before the controller is enabled. RiskOrder remains a later session-owned lifecycle Phase: its ACTIVE/PENDING state, OCO/partial quantities, continuation, DAY/close semantics, and last-tick admission order require their own approved specification. Do not use an ordinary UI observer as an authoritative trade trigger.

**Compatibility.** Legacy/Sandbox keep their current callbacks, payloads, scheduling, and Controller side effects. The Career callback omission is the direct application of the adopted no-NPC-truth rule; it does not change the shared callback signature.

**Rollback.** Reverting the Career guard restores this NPC aggregate output and reopens the information boundary. Keep Career launch/persistence gated until the safe behavior is restored or reimplemented through an approved typed projection.

**Reopen trigger.** Reopen if a Career feature requires a named or aggregate NPC dashboard, if ModelListener generation/delivery guarantees change, or if RiskOrder becomes Career-supported with new session ownership, continuation, close, or tick-receipt semantics.

### Gate A subdecision — Career Controller NPC-truth consumer isolation (2026-11-12)

**Context / current-state evidence.** `StockMarketController.updateCompetition()` reads `getTraderSnapshots()` and `getEliteAiStatus()`. `onTechnicalIndicatorsUpdated()` reads retail aggregate funds/holdings, MainForce account/phase, retail actors and trader snapshots. These are NPC truth, not the approved static Career roster. The same price callback runs `evaluateRiskOrders(price)` after competition refresh. ModelListener callbacks do not carry their source model or generation, and the Controller model reference is replaceable during session publication.

**Constraints.** Preserve public price/indicator refresh, player-account paths, Legacy/Sandbox behavior, risk-order invocation order and EDT scheduling. Do not enable Career Controller construction, UI, persistence or Career publication in this slice.

**Decision.** Add `public final boolean StockMarketModel.isCareerInformationRestricted()`, which directly compares the private final constructor-selected `mainForceDiagnosticRoute` to `CAREER_INTERNAL`. It must not delegate to mutable/overridable `isCareerSession()`, infer from `sessionGamePolicy`, UI mode or event state, take a callback, or expose model internals. `updateCompetition()` returns for Career before reading ranking/Elite data or updating its view. `onTechnicalIndicatorsUpdated()` first preserves the formal screen and public indicator refresh, then returns before the NPC-value presentation block. Each method captures one model reference and uses that same reference for route and remaining reads. This does not guarantee that delayed callbacks are bound to their source generation.

`capturePublicParticipantFacts()` uses the same fixed information route for Career's approved three-name static roster, so mutable restore origin cannot switch it to the Legacy actor-snapshot projection. Legacy/Sandbox continue using their current dynamic identities.

**Alternatives / trade-offs.** Using a root typed query would require changing Controller ownership and does not bind a later `model` read unless the entire callback is generation-bound. `sessionGamePolicy` is not equivalent: test fixtures can use Career event policy with a GENERAL information route. A final model accessor is a narrow stable decision point but can conflict with an external subclass method of the same name. Capturing a single model reference may change behavior under a concurrent model replacement; it avoids policy/read splits within each consumer but does not establish cross-generation delivery safety.

**Migration / compatibility.** The consumer migration preceded the separate `getTraderSnapshots()` Career denial, implemented in `PHASE_3B_10_E3A_7_CAREER_TRADER_SNAPSHOTS_FAIL_CLOSED`. Legacy/Sandbox retain the general branches. Career Controller startup is still blocked by constructor reads of retail averages and `getMainForce()`, and `onOrderBookChanged()` still passes a live `OrderBook`; other callbacks, aliases, RiskOrder ownership and Career continuation are separate work.

**Rollback.** Revert the accessor, static-roster route selection and both Controller guards together. Keep Career launch gated; if a later snapshot denial exists, retain the denial or revert it together with its consumers.

**Reopen trigger.** Reopen for Career restore/publish, generation-bound callback delivery, separation of information and diagnostic route ownership, or any request for dynamic Career rankings/participant metrics.

**Implementation status (2026-11-12; source-only acceptance reconciled 2026-11-13).** `getTraderSnapshots()` rejects the fixed Career information route before reading any owner or account. The Career static roster projection returns before calling the getter; the Controller ranking/trader-table consumers return before their raw snapshot calls. Production compile/source checks passed and independent review found no P0–P3. The child is `DONE_WITH_RESIDUAL_RISK`; runtime Career denial and Legacy/Sandbox compatibility remain unverified. This closes only the direct snapshot getter and does not close the other raw aliases or complete Gate A.

### Gate A subdecision — Career OrderBook View callback isolation (2026-11-12)

**Context / current-state evidence.** `StockMarketController.onOrderBookChanged()` refreshes the formal trading screen and then sends the live `OrderBook` to the legacy `MainView` order-book display. The formal screen already refreshes through typed public-depth and player-private queries. Career must not expose per-order owner references through the general View callback.

**Constraints.** Keep Career's typed formal-screen refresh; preserve Legacy/Sandbox refresh order and callback scheduling. Do not alter ModelListener dispatch, matching, trading, risk-order timing, Controller construction or UI layout.

**Decision.** Capture the Controller model once; call `refreshFormalTradingScreen()` first; then return for `isCareerInformationRestricted()` before calling `getOrderBook()` or `updateOrderBookDisplay(...)`. General routes continue through the existing raw View update. This isolates only one consumer and does not authorize a whole-getter denial until all required consumers and test fixtures are handled.

**Alternatives / trade-offs.** Denying `getOrderBook()` first would interrupt this callback before the Career branch could preserve the typed formal screen refresh. Passing `OrderBookSnapshot` is not an equivalent public projection because it retains per-order identifiers and trader types. The old Career OrderBook View no longer refreshes in this slice; a future public UI must use the approved anonymous depth and player-order projections.

**Migration / compatibility.** This precedes a separate Career `getOrderBook()` fail-closed Phase. NPCs keep their constructor-injected model-owned book; no public trusted raw-book getter is added. Career persistence remains fail closed and must later obtain a dedicated owner-scoped continuation path. Other Controller, Service, View and test consumers remain open until individually audited.

**Rollback / reopen trigger.** Reverting re-exposes the live book through this callback; keep Career launch gated. Reopen for Career publish/restore, a new raw-book consumer, or a supported Career OrderViewer/matching-panel feature.

### Gate A subdecision — Career raw OrderBook model getter denial (2026-11-12)

**Context / current-state evidence.** `StockMarketModel.getOrderBook()` returns the live matching book; working-order objects can lead to live `Trader` and account owners. The Controller's raw order-book callback was isolated first. Career player-exposure, player-research, capture-permit, day-close and lifecycle fixtures have test-only access to the owning book; they do not require a public runtime getter. Remaining direct production consumers include legacy order-view/slippage and matching-engine setup paths. Career Controller startup remains gated, and Career persistence capture/restore remains fail closed.

**Constraints.** Preserve Legacy/Sandbox getter identity and behavior, existing model-owned NPC book injection, matching and account rules, and the fixed information route. Do not add another public raw-book API, change persistence capability, or enable Career Controller startup.

**Decision.** `getOrderBook()` checks `isCareerInformationRestricted()` and throws before returning the live book for a constructor-fixed Career route. General routes continue to return the same `OrderBook` instance. Do not make the method final. Existing Career test fixtures use the test-only `CareerModelTestAccess.orderBook()` reflection helper; the DIRECT/GENERAL EventPolicy fixture and the Lifecycle suite's Legacy access keep their existing paths.

**Alternatives / trade-offs.** Returning `OrderBookSnapshot` is not equivalent because it includes per-order identity fields and does not satisfy the approved anonymous public-depth contract. A new public “trusted” raw-book getter would recreate the same escape route. The chosen denial means any remaining unsupported Career consumer fails closed until migrated; it does not authorize Career startup.

**Migration / compatibility.** This follows the Career Controller callback isolation. Legacy/Sandbox retain the existing method result. Known Career-ineligible Controller/View consumers, especially OrderViewer and slippage configuration, remain launch blockers; persistence remains gated. Later Career continuation must use a dedicated owner-scoped capture route rather than this getter.

**Rollback / reopen trigger.** Roll back the getter denial only together with its public Career consumers and keep Career launch disabled. Reopen when a supported Career feature needs book-derived values, or before enabling Controller, persistence, or restore paths that can reach the raw getter.

### Gate A subdecision — Career OrderBook warning diagnostics (2026-11-12)

**Context / current-state evidence.** `OrderBook` has 13 `safeLog` warning calls and one direct warning call. Messages can contain order identifiers or exception text. Its eager static `new AsyncMarketLogger(1024)` obtains the global `MarketLogger` and starts a daemon when the class initializes. Warnings can be emitted from the engine, publication, or EDT paths.

**Constraints.** Career diagnostics must not reach the general logger, listeners, files, or console. Preserve the public constructors, Legacy/Sandbox warning level/category/message and asynchronous queue behavior, matching/account results, committed-publication handling, callback order, and EDT scheduling. Do not create a query or persistence route for the private diagnostics.

**Decision.** Every `OrderBook` uses its final model's constructor-fixed `isCareerInformationRestricted()` route; a null model remains GENERAL. Route all 14 warning producers through one private instance writer. For Career, the book owns a private 256-entry sink holding only sequence, category, and message scalars. Accept only `ORDER_SUBMIT`, `ORDER_INVARIANT`, `ORDER_CALLBACK`, and `ORDER_RECORDING`; category length is at most 64 and message length at most 512. Append uses `tryLock`; contention, invalid input, capacity exhaustion, sequence exhaustion, or non-fatal append failure marks the sink incomplete and drops the entry. No truncation or fallback is allowed. The sink stores no `Throwable`, model, order, actor, or callback reference and has no getter/listener/I/O route. `VirtualMachineError` and `ThreadDeath` propagate.

GENERAL and null-model books continue using one process-wide `AsyncMarketLogger(1024)`, moved behind a lazy holder so Career class initialization does not obtain the global logger or start its worker. Constructors and public APIs remain unchanged. The only compatibility difference is that the shared logger initializes on the first GENERAL/null-model warning rather than when `OrderBook` loads. If that first warning happens while `engineLock` is held (for example, an order rejection), and both the async holder and `MarketLogger` singleton are still uninitialized, the call synchronously attempts log-file initialization; a slow filesystem can extend the lock hold and delay other book operations. If the `MarketLogger` singleton already exists, creating the async holder still starts its worker synchronously but does not reopen the file. This is a known P2 performance residual; no runtime duration was measured. Moving initialization to construction/preload would change this decision and needs a separate architecture review. A non-fatal failure while creating the GENERAL async holder is not fault-injected; if it occurs during a post-commit callback it could interrupt later callbacks, so GENERAL initialization failure and transaction non-interference remain unverified.

**Alternatives / trade-offs.** A model-owned writer plus opaque token could validate canonical book identity, but all current producers are inside `OrderBook`; its private instance method is sufficient and avoids a cross-package writer contract. A private sink preserves diagnostics in bounded memory without making them player-visible, but provides no user-facing or durable diagnostics.

**Migration / rollback / reopen trigger.** Migrate the 13 helper calls and the direct warning to the instance route without changing surrounding transaction control. Roll back the producer route and lazy holder together; Career must remain unable to fall back to the global logger while the Career route is claimed closed. Reopen if an external producer needs to write warnings, diagnostics must be queried/persisted, or Career book replacement/restore changes ownership. This decision does not close the separate `OrderSubmissionResult.failureReason` path that can carry exception text toward the formal command boundary; that data flow requires its own safe-error review.

### Gate A implementation status — Career arbitrary info dispatch (2026-11-12)

`sendInfoMessage(String)` now returns for the immutable Career route before scheduling `runOnEdt`; GENERAL routes keep the original asynchronous listener delivery. This implements the already-adopted dispatch-side isolation for arbitrary information strings and does not change the direct `addTransaction()` → `notifyTransactionAdded()` → `onInfoMessage` path. That public trade-summary callback still needs its own generation/lifecycle review; the implementation here does not claim the entire ModelListener boundary is closed.

### Gate A implementation status — Career retail aggregate getters (2026-11-12)

`getAverageRetailCash()` and `getAverageRetailStocks()` now fail closed on the immutable Career information route before reading the retail actor list or accounts. Legacy/Sandbox retain the existing calculations. This closes only these two aggregate aliases; Controller migration, other raw getters, and Career launch remain separate.

### Gate A implementation status — Career aggregate inventory query (2026-11-13)

`calculateMarketInventory()` also aggregates available and frozen shares across Main Force, retail, player, market makers, noise traders, and institutional accounts. Career general callers now fail closed before that participant/account read. The internal Career `validateMarketInventory()` audit uses the same calculation through a private model-owned helper, so Career initialization/audit does not need a public query. Legacy/Sandbox retain the prior public result, audit breakdown, and virtual public-call path. This does not define a public holdings/wealth fact or close the other owner aliases; the child Phase is `DONE_WITH_RESIDUAL_RISK` after focused behavior acceptance and independent review.

Production compile/source checks passed; `StockMarketModelCareerMarketInventoryAggregateAcceptanceTest` passed 2/2 for Career guard ordering/internal audit and Legacy/Sandbox value and audit routes. Independent review found no unresolved P0/P1; an ADR status mismatch was corrected and re-reviewed. This is a single-alias child and does not complete E3A.7 Gate A/B or Career persistence.

### Gate A implementation status — Career raw transaction listener dispatch (2026-11-12)

`notifyTransactionAdded()` now uses the immutable Career information route before dispatching to raw `TransactionListener`s. The typed public trade projection and direct public trade-summary callback are unchanged. This closes only the mutable-route dispatch gap; registration, listener lifecycle, other raw history/attribution access, and the overall ModelListener boundary remain separate.

The later `PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE` ran the listener boundary, Career close, and Career lifecycle classes (22/22) and independently reviewed the Career raw-listener sentinel plus GENERAL/News Sandbox callback order. This fixed-route child is `DONE_WITH_RESIDUAL_RISK`; dynamic `sessionOrigin` mutation and a Git-reconstructable test baseline remain unverified.

### Gate A implementation status — Career raw transaction access guard (2026-11-12)

`assertRawTransactionAccessAvailable()` now uses the immutable Career information route for raw listener registration, transaction history, recent history, and attribution queries. This closes only the mutable-route gap for these accessors; Career-specific research/public trade DTOs, listener lifecycle, other raw model aliases, and Career launch remain separate.

The later `PHASE_3B_10_E3A_7_CAREER_RAW_TRANSACTION_ACCESS_ACCEPTANCE` directly exercised all five Career raw entry points and GENERAL/News Sandbox history/attribution access; it also confirmed the Career test fixtures use test-only journal access. The fixed-route child is `DONE_WITH_RESIDUAL_RISK` after 22/22 targeted tests and independent review; dynamic `sessionOrigin` mutation and a Git-reconstructable test baseline remain unverified.

### Gate A decision addendum — Career `currentModel()` denial (2026-11-12)

**Context.** `GameSessionRuntime.currentModel()` returned the live model under the root lifecycle lock. The production callers were the legacy `StockMarketController` constructor and deprecated `PublicMarketIntelligenceRuntime`; current public intelligence reads already use root-owned detached queries. Returning the live model permits callers to reach raw owner state and mutation aliases.

**Decision.** Keep `ensureUsable()` and the root lock, capture the current model once, and reject the constructor-fixed Career information route with `IllegalStateException` before returning the reference. GENERAL behavior and the deprecated adapter's GENERAL identity check remain unchanged. Do not add a model-identity oracle or callback for Career.

**Migration and compatibility.** The legacy `StockMarketController` does not support Career model injection; its two model-taking constructors must reject Career before constructing/claiming a `GameSessionRuntime`. Its existing-runtime constructor may fail through `currentModel()` but must not close or otherwise mutate the externally owned runtime. The deprecated intelligence adapter remains source-compatible for GENERAL sessions and is denied for Career; new consumers use `GameSessionRuntime.readPublicMarketIntelligence()`.

**Alternatives and trade-offs.** A public `isCurrentModel(model)` followed by a separate query would not make identity validation and reading atomic. A caller callback or capability returning the model would recreate the raw escape. Career callers lose the public raw-model API; fixed-purpose root queries remain available.

**Rollback and reopen trigger.** Removing the guard reopens a Career live-model alias and requires restoring the Career gate. Reopen this decision if Career Controller launch, restore/publish, or an expected-generation intelligence query is required; each needs a typed lifecycle contract. `readPublicMarketIntelligence()` currently has no expected-generation parameter and must not be described as generation-checked.

The child Phase's later source-only acceptance review mapped AC 1–6 to the current implementation and callsites; Terra Max independent review found no unresolved P0–P3. The child is `DONE_WITH_RESIDUAL_RISK`. Runtime denial, non-Career compatibility, Controller root/scheduler side effects, and deprecated adapter behavior remain unverified; this does not complete E3A.7 Gate A/B.

### Gate A implementation status — Career raw SessionListener registration (2026-11-12)

`GameSessionRuntime.addSessionListener()` preserves the null-check order and rejects the fixed Career information route before inserting the listener, because `SessionListener.onPublished` receives old and new live models. Source-only acceptance and Terra Max review found no P0/P1; the child is `DONE_WITH_RESIDUAL_RISK` with one out-of-scope P2 for direct Career injection through the public MainView/TradingDesktopPanel path. Legacy／Sandbox／restored Legacy keep the existing code path, but runtime parity was not executed. Career publish remains closed, and E3C must provide a typed non-model publication notification plus a registration/publication synchronization contract before it can be enabled.

### Gate A follow-up decision — migrated ModelListener account/trade consumers (2026-11-12)

**Context.** The fixed-purpose `PlayerAccountSnapshot` query and detached `PublicMarketTradeListener` facts provide the approved player account and public trade read paths. `StockMarketModel.listeners` remains a public mutable list, so Career cannot establish a trusted consumer set from `addModelListener()` alone. The legacy `notifyAccountState()` still dispatched the player's account fields, and `notifyTransactionAdded()` still sent a free-form trade-summary string through that list.

**Decision.** For these migrated fields, Career `notifyAccountState()` returns before reading or dispatching NPC or player account fields. Career also suppresses the direct `ModelListener.onInfoMessage(String)` trade summary; its detached `PublicMarketTradeListener` projection remains enabled. Legacy／Sandbox retain both original callback paths. Do not change public price/indicator/volume callbacks, trading, matching, or the fixed-purpose account/trade query routes. This closes only this per-consumer Gate A slice; overall Gate A remains incomplete and Gate B is not authorized by this decision.

**Trade-offs and migration.** A future Career view must consume the approved player account query and public trade facts; the old listener account/text refresh is intentionally unavailable. This does not make the Controller Career-compatible, add generation-bound listener notifications, or close the remaining ModelListener lifecycle and other callback paths.

**Rollback and reopen trigger.** Removing either guard reopens an unauthenticated mutable-list payload and requires marking this boundary open. Reopen only to define a typed immutable, generation-bound Career notification with retired-session delivery rules; do not restore the generic listener payload as a shortcut.

Production compile/source checks, acceptance evidence and independent review are tracked in `PHASE_3B_10_E3A_7_CAREER_REMAINING_MODEL_LISTENER_PAYLOAD_ISOLATION.md` and its linked `PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_PAYLOAD_ACCEPTANCE.md`; both are `DONE_WITH_RESIDUAL_RISK`. The targeted tests pass 2/2: newly delivered buyer-initiated samples after a pre-fill baseline sum to the player's partial `ExecutionResult.filledVolume()`, and Legacy／News Sandbox payload/order compatibility remains. Exact EDT scheduling, generation binding and retired-model delivery remain unverified. This per-consumer decision does not close overall Gate A or authorize Gate B.

### Gate A follow-up decision — event facts without delivery provenance (2026-11-12)

**Context.** `StockMarketModel.capturePublicMarketEventFacts()` previously read `ScenarioEventEngine.frame()` and `history()` and projected their title/description as public facts. That engine state has no Career delivered/publication provenance. The accepted E3A.7 contract requires public facts to come from an approved public source and forbids exposing undisclosed event truth.

**Decision.** On the constructor-fixed Career information route, return the existing `PublicEventFacts.unavailable()` before obtaining or reading the live event engine. Preserve Legacy/Sandbox projection. Career event facts remain unavailable until a separately approved source-owned typed delivery path exists; do not infer delivery from an active frame or history string.

**Trade-offs and reopen trigger.** Career public intelligence and formal snapshots will show event facts as unavailable even when ScenarioEventEngine has an active event. Reopen only after defining delivered-event provenance, public fields and generation/tick semantics; do not route the raw engine into Career query consumers.

The implementation and compile/source review are tracked in `PHASE_3B_10_E3A_7_CAREER_EVENT_FACTS_UNAVAILABLE.md`; dynamic event and compatibility behavior was not tested, so it remains `PENDING_ACCEPTANCE`.

### Gate A subdecision — Career NPC strategy configuration getters (2026-11-12)

**Context / current-state evidence.** `getNoiseTradingConfig()`, `getNoiseAdaptiveConfig()`, `getNoiseSignalQuality()`, and `getRetailStrategyConfig()` returned model-owned NPC configuration or performance state without checking the fixed Career information route. `RetailInvestorAI.makeDecision()` was the only production consumer of `getRetailStrategyConfig()` outside the unsupported legacy `MainView`; it needs the current model-owned configuration for its own decisions.

**Decision.** Each public getter rejects the fixed Career route before reading or returning its field. Preserve the same object result for GENERAL/Legacy/Sandbox. `RetailInvestorAI` reads the same field through a package-private actor-decision method on `StockMarketModel`; do not add a public trusted getter, copy strategy values, cache a different source, or change tick/RNG/order behavior. The Noise settings have no supported Career consumer, so no Career query substitute is added in this slice.

**Trade-offs / migration.** The old unsupported Career `MainView` settings path would now fail closed if invoked; formal Career Controller/UI startup remains gated and the future UI needs an explicitly scoped settings query/command. The package-private method is an in-process trusted-code seam, not a Java module sandbox. Other actor mode/belief getters and NPC configuration aliases remain separate work.

**Rollback / reopen trigger.** Reverting the guards reopens NPC Strategy/performance reads. Reopen before enabling a Career settings surface or Career AI consumer outside the model-owned actor route; define the minimum permitted fields and ownership contract first. This subdecision closes only four getters, not Gate A/B or Career startup.

Production compile/source checks and independent review are tracked in `PHASE_3B_10_E3A_7_CAREER_NPC_STRATEGY_CONFIG_GETTER_DENIAL.md`. A later source-only reconciliation confirmed AC 1–5; the child is `DONE_WITH_RESIDUAL_RISK`. Tests and dynamic Career denial, Retail same-seed behavior, and Legacy/Sandbox parity were not run. The unsupported Career MainView settings path remains a UI-phase follow-up; this does not complete Gate A/B.

### Gate A subdecision — Career NPC runtime mode and belief query denial (2026-11-12)

**Context / current-state evidence.** `StockMarketModel` exposed the current/requested Black Shark and Lao Wang belief modes, Black Shark/Yongsheng/Lao Wang strategy modes and candidate flags, Kevin strategy/cadence configuration, and Lao Wang's depth-V2 history flag. These are model-owned NPC Strategy/Belief state even when the returned value is only an enum or boolean. The runtime verification getters and Kevin coordinator owner getter are separately guarded. Legacy snapshot capture reads mode values for compatibility; Career capture remains unsupported at the model/service boundary.

**Decision.** Every listed public mode, belief, candidate, observe-only, Kevin migration/cadence, and Lao Wang V2-history getter rejects the immutable Career information route before reading state. GENERAL/Legacy/Sandbox return the existing values. The two observe-only helpers calculate from the same private model-owned actor state instead of routing through the now-guarded public getter. Do not add a public Career projection of these values; player-facing interpretation remains based on the adopted public-trace rules.

**Compatibility / trade-offs.** Legacy snapshot capture and publish candidate validation continue to use these public getters on GENERAL/restored Legacy models. Existing Career persistence/publication gates run before these consumers and remain closed. Career callers holding a model now receive an explicit denial for these private states; future exact continuation must use a fixed-purpose owner capture contract, not reopen general query access. Actor setter, tick, RNG, or strategy execution is unchanged.

**Rollback / reopen trigger.** Reverting the guards reopens NPC Strategy/Belief disclosure. Reopen only for a specifically approved trusted continuation or a separate public projection with an explicit information boundary; do not make a UI/debug status flag generally readable in Career.

Production compile/source checks and independent review are tracked in `PHASE_3B_10_E3A_7_CAREER_NPC_MODE_AND_BELIEF_QUERY_DENIAL.md`; tests, mode-denial behavior and Legacy/Sandbox dynamic compatibility were not run, so the child Phase remains `PENDING_ACCEPTANCE`.

### Gate A subdecision — Career NPC MarketAnalyzer read migration (2026-11-12)

**Context / current-state evidence.** Main Force, RetailInvestorAI and MarketBehavior make their decisions from individual `MarketAnalyzer` calls. `calculateVolatility()` updates the analyzer's cached volatility while `getVolatility()` only reads it; changing call order or eagerly building a combined indicator snapshot can change later actor decisions. The Career OrderBook committed-publication path separately updates transaction and price history after engine settlement, under the model lifecycle boundary and an active transaction receipt. Legacy/Sandbox actor code may dispatch through an overridable `getMarketAnalyzer()` getter.

**Decision.** Add package-private, fixed-purpose actor methods on `StockMarketModel`, each returning only the primitive result of one existing analyzer operation (plus a presence check). The Career route selects the model's private analyzer; GENERAL/Legacy/Sandbox continue through the original public getter. Migrate each Main Force, retail and market-maker callsite one-for-one, preserving method, order, frequency, null checks, and try/catch boundaries. Do not combine indicators, precompute volatility, return `MarketAnalyzer`/history/continuation state, or expose a public bridge.

**Alternatives.** A single aggregate indicator DTO could evaluate metrics earlier or more often and alter volatility-cache timing. Directly accessing the analyzer from actors would preserve values but leave those trusted consumers dependent on the general raw-owner getter. A public adapter would create another generally callable route. The fixed-purpose package-private scalar methods avoid these changes.

**Out of scope and trade-offs.** The public `getMarketAnalyzer()` remains open. OrderBook writes, Controller, snapshot/restore, persistence, and UI stay on their existing paths; Career capture already fails closed before the Legacy snapshot assembler. This moves only three trusted NPC read consumers and is not a Java module security boundary. It does not complete Gate A/B or Career launch.

**Migration / compatibility.** The child Phase migrates Main Force, RetailInvestorAI and MarketBehavior only. GENERAL/Legacy/Sandbox still invoke the overridable public getter and receive the same analyzer; Career uses the same model-owned analyzer and operation sequence. No persistence or wire migration is required. Dynamic actor parity remains unverified until a separate acceptance run.

**Rollback / reopen trigger.** Revert the actor callsites together with the package-private helpers. Reopen before changing indicator method order/side effects, introducing an aggregate DTO, allowing Career restore, or closing the public getter; getter closure first needs a non-forgeable OrderBook-owned write callback that preserves the receipt and lock contract.

Implementation and compile/source review are tracked in `PHASE_3B_10_E3A_7_CAREER_NPC_MARKET_ANALYZER_READ_BOUNDARY.md`; dynamic same-seed and Legacy/Sandbox compatibility remain pending until explicitly verified.

### Gate A subdecision — Career OrderBook committed MarketAnalyzer publication capability (2026-11-12)

**Context / current-state evidence.** `OrderBook.recordTransactionActive()` calls `model.addTransaction()` and then updates `MarketAnalyzer` transaction history followed by price history. Career's committed-fill publication runs inline on the existing publication thread after `engineLock` is released, while the model lifecycle lock and an effective admission receipt that allows the `RECORD_TRANSACTION` mutation remain in force. `MarketAnalyzer.addTransaction()` and `addPrice()` each invoke the same model-bound mutation guard. General/Legacy/Sandbox use the existing publication executor and overridable `getMarketAnalyzer()` getter. Three Career NPC read consumers have been migrated to package-private primitive actor methods, but OrderBook remains a live-owner getter consumer.

**Decision.** `StockMarketModel` creates one final Career analyzer recorder with a private constructor and retains it without a public getter or setter. It injects that capability only into its own OrderBook construction. The capability confirms model identity, fixed Career information route, current owned OrderBook identity and that the caller already holds the model lifecycle monitor; it then invokes the same analyzer's `addTransaction` followed by `addPrice`. The two existing analyzer methods remain responsible for the receipt/checkpoint admission checks. `OrderBook.recordTransactionActive()` uses this capability at the existing location only for Career, after `model.addTransaction()` and the existing retirement/detach checks. If the analyzer is null, it preserves the existing no-op. Missing or mismatched Career capability fails closed and never falls back to `getMarketAnalyzer()`.

Existing public `OrderBook` constructor signatures remain. A fixed Career model constructed through a legacy constructor without its matching capability is rejected before the publication executor is allocated; GENERAL/Legacy/Sandbox constructors are unchanged. The model-owned Career constructor passes the capability during bootstrap, and runtime publication rechecks book identity. No lifecycle/engine lock acquisition, receipt-purpose widening, duplicate guard, executor move, retry, exception swallowing, callback reordering or public model write method is added.

**Alternatives.** Calling the public getter after getter denial would fail Career publication. Adding a generally callable model method accepting `(price, volume)` would let arbitrary callers attempt to write false analyzer history. An injectable public callback or setter would allow capability substitution. Reacquiring `simulationLifecycleLock` inside the publication callback risks lock-order/deadlock changes. Moving analyzer writes into `model.addTransaction()` changes ownership and ordering for other transaction producers. The private-constructor capability preserves the existing committed-fill authority and exact publication location.

**Trade-offs / compatibility.** This creates a public nested capability type and a constructor overload because `OrderBook` is in a different Java package, but ordinary callers cannot construct or retrieve the capability; the owner check binds it to one model and its current book. Existing public constructors remain source-compatible but now reject an unsupported direct Career OrderBook construction; source search found no repository caller constructing `new OrderBook(careerModel)`. This child preserves the General/Legacy/Sandbox getter/null-check/executor source route; it does not establish full dynamic callback-order parity. Terra Max review noted that the current dirty General `updateVolumeChart()` call sits outside the recording catch and differs from Git HEAD: a `RuntimeException` may skip the current listener and later fills, and chart dispatch may still occur after recording failure. The broad dirty worktree prevents attribution to this child; track it as a separate compatibility follow-up without changing callback order here. This is an in-process application boundary, not protection against reflection. At this child’s implementation time, `getMarketAnalyzer()` remained open; the separate getter-denial child closes it after remaining Career-capable consumers were proven gated or detached and Career test fixtures were moved to test-only field access.

**Migration.** The child Phase adds the capability and constructor validation, migrates only OrderBook's Career committed-fill writer, and records this contract in the owner inventory. It does not close the getter or enable Career capture, restore, save, load or publication.

**Rollback / reopen trigger.** Revert the capability injection and Career writer branch together, restoring the original Career getter write path; keep the getter and Career persistence gate open. Reopen this decision if committed-fill authority, publication thread/lock order, transaction receipt proof, analyzer null behavior, Career restore ownership or the need for a public/injectable writer changes. Closing the getter requires a separate all-consumer closure Phase.

Implementation and compile/source review are tracked in `PHASE_3B_10_E3A_7_CAREER_ORDERBOOK_MARKET_ANALYZER_PUBLISH_CAPABILITY.md`; runtime receipt/failure and Legacy/Sandbox parity remain pending until verified.

### Gate A subdecision — Career RNG continuation query denial (2026-11-12)

**Context / current-state evidence.** `getSeedReference()` exposed the master seed; `getRngStreamIds()` exposed the registered stream topology; `captureAllRngStates()` returned every stream's algorithm/version, internal state, Gaussian cache and draw count. The only production consumers are the legacy `GameSessionSnapshotService`; `StockMarketModel.captureSnapshot()` rejects Career at `ensureSnapshotCaptureSupported()` before invoking that assembler. No Career gameplay consumer requires these public query results.

**Decision.** These three public getters reject the constructor-fixed Career information route before reading seed/registry/state. GENERAL/Legacy/Sandbox keep the same results and snapshot assembler. Do not return an empty/placeholder snapshot or add a public trusted bypass. Existing Career lifecycle invariants may inspect the registry only through their test-source helper. Any future Career save/restore must use a separately authorized fixed-purpose continuation capability after E3B/E3C define the exact owner contract.

**Trade-offs / compatibility.** Direct Career diagnostics of seed and RNG state are unavailable to ordinary callers. `restoreAllRngStates()` remains on its existing unpublished RESTORING-only route; no registry, RNG draw, tick, behavior or wire schema changes. The Career event-policy test fixture uses a DIRECT information route and retains its separate event-isolation behavior; this is not a Career session.

**Rollback / reopen trigger.** Reverting the guards exposes deterministic RNG internals and can let an ordinary caller inspect future/random sequence state. Reopen only for an approved exact-continuation capability; never use public stream IDs or snapshots to implement Career persistence.

Production compile/source checks and independent review are tracked in `PHASE_3B_10_E3A_7_CAREER_RNG_CONTINUATION_QUERY_DENIAL.md`; source-only acceptance is `DONE_WITH_RESIDUAL_RISK` with no unresolved P0–P3. Tests and dynamic Career denial/Legacy-Sandbox behavior were not run and remain residual risks.

### Gate A subdecision — Career technical-indicator continuation query denial (2026-11-12)

**Context / current-state evidence.** `captureTechnicalIndicatorsState()` returns detached bounded price/high/low histories, indicator configuration, and EMA/MACD continuation state. Its only production caller is `GameSessionSnapshotService.captureAnalyzer()`; Career `StockMarketModel.captureSnapshot()` rejects in `ensureSnapshotCaptureSupported()` before invoking that assembler. No Career gameplay query needs this continuation state.

**Decision.** The getter rejects the constructor-fixed Career information route before reading `technicalCalculator` or returning an empty placeholder. GENERAL/Legacy/News Sandbox retain the same detached result. Public price/indicator scalar callbacks, calculations, restore behavior, and snapshot wire format are unchanged. A future exact Career continuation must use its separately approved fixed-purpose E3B/E3C capability.

**Trade-offs / rollback.** Direct Career diagnostics of indicator continuation are unavailable to ordinary callers. Removing the guard reopens an ordinary query to trusted-internal state; rollback must not enable Career snapshot capture or persistence.

Implementation and targeted evidence are tracked in `PHASE_3B_10_E3A_7_CAREER_TECHNICAL_INDICATOR_CONTINUATION_QUERY_DENIAL.md`; the two targeted test classes pass 12/12 and independent review found no P0–P3. This closes one public query only; Career continuation DTO/storage remains pending.

### Gate A subdecision — Career NPC initial-capital query denial (2026-11-12)

**Context / current-state evidence.** `getInitialRetailCash()` and `getInitialMainForceCash()` returned the model's NPC funding baselines (currently 5,000,000 and 8,000,000). The only production caller of the retail value is the Legacy Controller profit-chart path; the Career Controller is not an eligible Career consumer. No production caller was found for the Main Force value. The adopted Career public-information contract does not include NPC starting capital, while `getInitialPersonalCash()` is the player's own value.

**Decision.** Both NPC baseline getters reject the fixed Career information route before returning their values. `getInitialPersonalCash()` remains available. Legacy and News Sandbox preserve both existing values and their consumer path. Do not replace the Career denial with zero, a guessed aggregate, or a general owner query; any future Career wealth display needs a separate approved public projection.

**Trade-offs / rollback.** Direct Career callers lose access to NPC starting-capital baselines. Removing these guards reopens unapproved NPC portfolio-related information and requires recording this boundary as open again.

Implementation and targeted evidence are tracked in `PHASE_3B_10_E3A_7_CAREER_NPC_INITIAL_CAPITAL_QUERY_DENIAL.md`; `StockMarketModelCareerAliasGuardTest` passes 3/3, and independent review found no P0–P3. The child is `DONE_WITH_RESIDUAL_RISK` because the test source has no reconstructable Git baseline in the dirty worktree.

### Gate A subdecision — Career player trade errors and committed-failure output

**Context / current-state evidence.** `OrderBook.submitLimitOrder()` placed both fixed business rejection strings and `RuntimeException.getMessage()` into the same `OrderSubmissionResult.failureReason`. FOK settlement also concatenated exception text into `ExecutionResult.failureReason`; MARKET results could carry invariant failures. Standard `AccountRiskPolicy` emits fixed insufficient-funds/stocks rejections before OrderBook and these result values also reach player callers. `FormalTradingCommandGateway` exposed `failureReason` both through `FormalCommandResult.message` and its `value`, and copied caught exception messages into its output. `PersonalTradeCoordinator` used non-generation-bound runtime methods and copied the reason into `TradeOutcome`. Cancellation `false` can mean either an unknown order or a reservation-release invariant failure; cancel-all also ignored a failed cancellation and returned normally. Committed failures used one exception type for publication failure and post-commit engine failure, and a lock-free public rethrow could observe the frozen marker before its reason/failure snapshot. No Career player FOK entry point currently exists.

**Decision.** Keep business rejection wording only for reasons emitted by explicit, known OrderBook branches or standard AccountRiskPolicy's fixed insufficient-funds/stocks branches. Career player result projection preserves only these fixed reasons and already projected safe text; all other returned reasons become `交易處理發生異常，請先核對成交與委託狀態。`. A caught exception is replaced before result projection, so matching text cannot turn an exception into a business rejection. A cancellation `false` uses the neutral fixed message `無法確認撤單結果，請重新整理並核對委託狀態。`; Career cancel-all stops at that item, reports the neutral result, and does not imply earlier cancellations were rolled back. Formal/coordinator status treats the generic internal result as `FAILED`; known business declines remain `REJECTED`. Actual fill status and all committed quantities/prices/amounts remain unchanged.

Career's public snapshot freeze reason uses fixed safe text. The original throwable remains private; the player-facing committed message confirms that a fill was committed, follow-up processing could not be confirmed, and trading is paused. The post-settlement path also dispatches observers and may fail after authoritative recording succeeded, so player output does not guess the exact stage. A new command rejected after an earlier freeze gets a separate message saying that the current command was not executed. The model writes the safe reason and failure snapshot before publishing its volatile frozen marker; a `finally` keeps a snapshot-preparation failure fail-closed. Public rethrows contain no original cause or suppressed details. Career model command wrappers sanitize runtime exceptions without changing root/model/book lock ordering. A new fixed-route boolean query lets formal/coordinator callers distinguish Career-safe failure mapping without returning the live model.

GENERAL/Legacy/Sandbox keep their existing OrderBook result strings, exception propagation, cancellation messages and status classification. Existing FOK internals receive safe Career result reasons, but this decision does not create a player FOK route; any future Career player FOK command must use the same boundary before it can be exposed.

**Alternatives.** A whitelist over `failureReason` alone is unsafe because arbitrary exception text shares the same field. Sanitizing only `FormalCommandResult.message` still leaves its `value.failureReason()` accessible and misses direct model/runtime/coordinator callers. Replacing every failure with a business rejection would misclassify internal faults and could encourage a blind retry after a committed failure. A typed result schema could carry richer failure provenance but would change the public result contract; this slice keeps the existing result shape and uses a single truthful committed message plus a separate frozen-retry message.

**Trade-offs / compatibility.** An unmapped future Career rejection displays the generic message until its source is established and intentionally added. The public fixed-route boolean reveals only whether the current session uses Career information restrictions. `TradeOutcomeStatus.FAILED` is added and `successful()` explicitly accepts only submitted, filled, and partial-fill outcomes. Batch cancellation remains non-atomic; a false result stops the batch but leaves prior successful cancellations applied. Career result text is safer, but internal diagnostics remain private and are not made queryable. This is an in-process application boundary, not a defense against reflection.

The E0 `committed-but-publication-failed` marker remains an internal classification, not the Career player-facing string contract. Career model boundaries use a cause-free `CommittedTradePublicationException` factory so the exact approved fixed summary is not decorated with the internal exception prefix; ordinary constructors retain their existing Legacy/Sandbox prefix behavior. Focused runtime acceptance passed `CareerTradeFailureBoundaryTest` 6/6 and `StockMarketModelCareerLifecycleTest` 9/9 (15/15 total), covering partial-fill facts, committed freeze/retry, Legacy/News Sandbox compatibility, exception text colliding with a known business reason, Coordinator status classification, and cancellation exception after partial batch progress. The child Phase is `DONE_WITH_RESIDUAL_RISK`; the unrelated dirty General `updateVolumeChart()` callback-order difference remains separately unattributed.

**Migration / rollback / reopen trigger.** The child Phase changes OrderBook/model Career result projection, committed-failure kind, frozen snapshot publication order, cancellation failure output, runtime route query, formal command mapping, and coordinator status only. Roll back these pieces together; if raw Career exception messages return, keep Career command/startup gates closed. Reopen before adding a Career FOK player command, changing result provenance/status contracts, exposing diagnostic causes, altering cancellation atomicity, or changing E0 committed-publication freeze/retry semantics.

Implementation and current source evidence are tracked in [`PHASE_3B_10_E3A_7_CAREER_PLAYER_TRADE_ERROR_BOUNDARY.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_PLAYER_TRADE_ERROR_BOUNDARY.md). The focused acceptance passed; full Maven suite and UI remain unrun, and the callback-order follow-up is separate from this child Phase.

### Gate A subdecision — Career MarketAnalyzer raw getter closure (2026-11-12)

**Context / current-state evidence.** Career NPC indicator reads use model-owned scalar operations, and committed-fill writes use the model-owned recorder capability. Remaining production getter callers are Controller callbacks, which remain Career-gated; snapshot capture, which rejects Career before reaching the assembler; detached snapshot restore, which constructs a RESTORING model; and the OrderBook getter branch, which is used only for non-Career models. The two Career mutation-admission fixtures that inspect analyzer state use a test-only reflective field accessor.

**Decision.** `StockMarketModel.getMarketAnalyzer()` checks the constructor-fixed `isCareerInformationRestricted()` route and throws `IllegalStateException` before returning the live owner. Preserve its public signature, non-final/virtual dispatch, analyzer identity, and existing GENERAL/Legacy/Sandbox behavior. Do not add a production raw accessor to replace the closed getter; trusted Career reads and writes continue through the fixed-purpose model methods and committed-fill capability.

**Trade-offs / compatibility.** Direct callers holding a Career model can no longer inspect or mutate the live analyzer through this getter. Unsupported Career Controller and capture routes remain gated; restore remains detached. This closes only the MarketAnalyzer getter and does not complete E3A.7 or enable Career startup, continuation, persistence, or UI. The boundary is in-process and does not defend against reflection.

**Migration / rollback / reopen trigger.** Keep reflective access confined to `src/test`. If the getter guard is reverted, keep Career startup/capture/publish closed and mark this alias open again in the owner inventory and `gaps.md`. Reopen before enabling a Career consumer that needs a raw analyzer, or changing analyzer ownership, indicator semantics, committed-fill ordering, or the fixed Career information route.

Implementation and targeted test evidence are tracked in [`PHASE_3B_10_E3A_7_CAREER_MARKET_ANALYZER_GETTER_DENIAL.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_MARKET_ANALYZER_GETTER_DENIAL.md); this child does not close Gate A/B or Career launch.

### Gate B subdecision — Career Elite AI status/count query denial (2026-11-12)

**Context / current-state evidence.** `getEliteAiStatus()` reports whether Elite opponents are enabled, their count, and whether the provider is local adaptive AI or OpenAI. `getEliteBotCount()` exposes the same NPC configuration as a scalar. Neither value is part of the adopted Career public-market, player-private, or safe-error facts. The only production status consumer, `StockMarketController.updateCompetition()`, returns for Career before the getter call; no production code calls the model count getter. Detached snapshot restore is not a Career information route.

**Decision.** Both getters reject the fixed Career information route before reading model-owned Elite state. GENERAL, Legacy, Sandbox, and detached RESTORING callers retain the existing values and signatures. The Controller's Career gate remains in place; do not substitute an empty count or generic status.

**Trade-offs / rollback / reopen trigger.** Direct Career callers now receive `IllegalStateException`; this is an in-process query boundary and does not change Elite AI behavior, roster, RNG, or persistence. Revert only if this information is explicitly approved for a Career purpose; if reverted, update the owner inventory and `gaps.md` and keep unsupported Controller/UI routes gated.

Implementation and targeted compatibility evidence are tracked in [`PHASE_3B_10_E3A_7_CAREER_ELITE_AI_STATUS_QUERY_DENIAL.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_ELITE_AI_STATUS_QUERY_DENIAL.md); the child does not complete E3A.7 Gate A/B or Career launch.

### Gate A subdecision — Career candle facts projection and continuation query denial (2026-11-13)

**Context / current-state evidence.** `CandlePatternTracker.State` contains the bounded public OHLC/volume window plus the current strategy signal and tracker configuration (`ticksPerCandle`). `PublicMarketFactProvider` and the Career branch of `FormalTradingSnapshotProjector` were reading that raw state to construct candle projections. The legacy V1/V2 snapshot assembler also uses the raw getter, but Career `captureSnapshot()` rejects before invoking the assembler; detached restore is a non-Career route. The existing approved immutable `PublicMarketFactFrame.CandleFacts` already contains only bucket, OHLC, volume, and closed status.

**Decision.** Add `StockMarketModel.capturePublicMarketCandleFacts()` as a model-owned, lifecycle-locked projection of only those existing public fields. Migrate `PublicMarketFactProvider` to it, and route the Career formal snapshot through it. Career calls to `captureCandlePatternState()` now fail before reading the tracker. Preserve the raw capture and mapping behavior for Legacy/Sandbox and detached Legacy snapshot/restore paths. Preserve existing candle generation and public volume mapping; runtime Career accumulation supplies integer volume, so the existing round-to-long public fact remains equal to the prior formal Career value.

**Alternatives / trade-offs.** Leaving the getter open would keep unnecessary continuation fields reachable to ordinary Career callers. Removing candle facts entirely would discard already approved OHLC/volume history. Reusing `CandleFacts` provides the existing contract without creating a second candle schema; a future exact continuation mechanism still needs its own trusted E3B/E3C owner contract.

**Migration / rollback / reopen trigger.** If either migrated Career consumer needs a field outside this DTO, define and approve a dedicated typed contract before adding it. Roll back the provider/formal migration and guard as one unit only if the existing public facts cannot be preserved; keep Career capture/storage closed and do not restore raw Career access as a fallback. Reopen for exact continuation serialization, candle aggregation changes, or a new Career consumer that needs strategy/tracker internals.

Implementation and current evidence are tracked in [`PHASE_3B_10_E3A_7_CAREER_CANDLE_CONTINUATION_QUERY_BOUNDARY.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_CANDLE_CONTINUATION_QUERY_BOUNDARY.md). Focused dynamic acceptance passed 2/2 for Career typed facts/provider/formal mapping, immutable detachment, reject-before-tracker behavior, and Legacy/News Sandbox raw/formal compatibility. The V1/V2 round-trip tests were not rerun because this slice changes no persistence code; the Career capture gate still precedes the legacy assembler. The child is `DONE_WITH_RESIDUAL_RISK` and does not complete Gate A/B or enable Career persistence/startup.

### Gate A subdecision — Career legacy ModelListener dispatch closure (2026-11-13)

**Context / current-state evidence.** The adopted Gate A addendum requires isolating `ModelListener` at Career dispatch because `StockMarketModel.listeners` is public and replaceable. NPC aggregate account and arbitrary text routes were already suppressed, but the legacy callback batches for market price/indicators, volume, order-book refresh, and labels still iterated that list. The repository's only production `ModelListener` implementation is the legacy `StockMarketController`; its Career construction and raw OrderBook consumers remain gated. Career public trade facts and player/formal queries have separate typed paths.

**Decision.** On the constructor-fixed Career information route, skip every legacy `ModelListener` dispatch before scheduling or iterating the public list. In `notifyListenersOfUpdates()`, perform the existing technical indicator calculations and cache updates first; then skip only the observer callback. Keep `PublicMarketTradeListener` dispatch and Career typed queries unchanged. Legacy/Sandbox callback values, order, and EDT scheduling remain on their existing route.

**Trade-offs / compatibility.** Career no longer sends legacy UI price/indicator, account, volume, order-book, or free-text callbacks. This is consistent with the unsupported Career Controller and deferred UI integration; any future Career view needs an approved immutable, generation-bound typed event. The public mutable list remains in the type for Legacy compatibility, but it cannot receive callbacks from a Career model.

**Registration follow-up (2026-11-14).** `addModelListener()` now returns before retaining a listener on the fixed Career route. This avoids keeping a legacy Controller/listener reference that cannot receive Career callbacks. The dispatch guard remains authoritative because callers can still mutate the public list directly. Legacy/Sandbox registration and the Career typed public-trade route are unchanged; this does not add a Career UI/event contract.

**Rollback / reopen trigger.** Revert only the Career dispatch guards if source-owned Career behavior unexpectedly depends on these callbacks; keep raw information and persistence gates closed. Reopen before adding a Career Controller/view or any notification that needs retirement/generation delivery semantics.

Implementation and behavior evidence are tracked in [`PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_MODEL_LISTENER_DISPATCH_CLOSURE.md). `StockMarketModelCareerListenerBoundaryTest` passed 2/2 for direct-list Career suppression, independent typed fill delivery, and Legacy/News Sandbox callback payload/order. `StockMarketModelCareerIndicatorSamplesAcceptanceTest` passed 3/3 for Career current-tick indicator samples. Independent review found no unresolved P0–P3. Listener generation/retired-session delivery and full Maven/UI behavior remain outside this child; Gate A/B remain incomplete.

This 2026-11-13 dispatch-closure decision supersedes the earlier single-payload decision that retained Career `onUserAccountUpdated`; Career account values now come through the approved typed query, and no callback is sent through the public mutable legacy list.

### Gate B follow-up — Career candle-pattern signal query denial (2026-11-13)

The approved public candle contract contains bucket, OHLC, volume, and closed status; it does not include the derived `CandlePatternAnalyzer.Signal` fields. `StockMarketModel.getCandlePatternSignal()` therefore rejects the fixed Career information route before reading the tracker. The two existing model-owned NPC snapshot producers use a private model-decision helper so Career actor inputs remain intact; GENERAL/Legacy/Sandbox keep the public virtual getter path. No public Career query, research, or UI projection is added. Focused acceptance passed 2/2 for Career reject-before-tracker behavior, Retail/institutional NPC signal preservation, Legacy virtual dispatch, and News Sandbox compatibility. Independent review found no unresolved P0–P3; the child is `DONE_WITH_RESIDUAL_RISK`, with exact continuation and overall E3A.7 work still open. See [`PHASE_3B_10_E3A_7_CAREER_CANDLE_PATTERN_SIGNAL_QUERY_DENIAL.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_CANDLE_PATTERN_SIGNAL_QUERY_DENIAL.md).

### Gate A follow-up — Career Lao Wang exact-continuation query denial (2026-11-13)

**Context / current-state evidence.** `captureLaoWangExactContinuationState()` returns a `ContinuationState` containing Lao Wang's belief/evidence, current and historical goals, risk, and execution state. Its only production caller is the snapshot assembler. The formal capture route rejects Career before assembling; the validation-only assembler is a separate capability-bound path and must not be described as passing through the formal capture gate. A caller holding a Career model can nevertheless invoke the public method directly at a quiescent boundary.

**Decision.** Under `simulationLifecycleLock`, reject the constructor-fixed Career information route before reading the capture boundary or actor runtime. Preserve GENERAL, Legacy, Sandbox, and detached `RESTORING` behavior. Do not add an empty/null substitute, Career DTO, continuation capability, or capture/restore bypass.

**Trade-offs / rollback / reopen trigger.** Direct Career callers receive `IllegalStateException`; known snapshot assembly remains on its existing non-Career or capability-bound paths. Roll back only this guard and mark the query boundary open again; Career capture and persistence remain fail closed. Reopen if E3B/E3C introduces an approved fixed-purpose Career continuation capability or a supported Career consumer that needs this exact actor state.

Implementation evidence is tracked in [`PHASE_3B_10_E3A_7_CAREER_LAO_WANG_CONTINUATION_QUERY_DENIAL.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_LAO_WANG_CONTINUATION_QUERY_DENIAL.md): production compile and source checks passed; independent review found no unresolved P0–P3 after a documentation-scope correction. Tests and dynamic Career/non-Career behavior were not run. This closes one public query only and does not complete E3A AC5, continuation storage, Career persistence, or startup.

### Career recent trade metrics query boundary (2026-11-14)

**Context / current-state evidence.** `getRecentTPS(int)`, `getRecentVPS(int)`, and `getRecentTickImbalance(int)` are public primitive queries over the transaction journal. Their requested window is caller-supplied; empty data and caught source errors both return `0`, so the result has no availability or coverage meaning. TPS/VPS also use transaction timestamps and the model clock, while the approved `PublicMarketTradeFacts.TradeSample` has no timestamp and cannot reproduce those rates. Trusted model producers are MainForce's four reads, RetailInvestorAI's four reads, and one Black Shark pre-decision Belief observation. MainView uses the public getters on its existing non-Career path.

**Constraints.** The approved public data category still includes trade and direction statistics; this decision does not redefine them as private or impose the tape's 64-sample limit on every aggregate. Until a Career typed query defines availability, coverage, window, and rate-time semantics, ordinary Career callers must not receive these primitive values. Trusted NPC decisions retain the exact existing sample counts, separate journal reads, clock source, and exception boundaries. GENERAL／Legacy／Sandbox／detached RESTORING behavior must preserve the public virtual getter path.

**Decision.** Each public getter rejects the constructor-fixed Career information route before entering its existing `try/catch`, preventing the rejection from becoming a fabricated zero. MainForce, RetailInvestorAI, and the model's Black Shark observation use package-private final helpers. Those helpers call the model-private calculation on Career; all other origins delegate to the existing public virtual getter. VPS has no trusted NPC production consumer and needs no actor helper. Do not merge separate TPS and imbalance reads or clamp the requested window to 64.

**Alternatives.** Leaving public Career getters open preserves untyped values with no coverage status. Clamping `n` to 64 silently changes caller semantics and still cannot express unavailable data. Building a public typed metrics DTO requires additional product semantics for rate clock, window bounds, empty/source failure, and imbalance calculation; it remains a future query decision.

**Trade-offs.** Ordinary Career callers temporarily lose direct access to the three scalar getters. Trusted NPC calculations keep the original per-call behavior. The existing 64-entry tape contract and public-statistics category remain unchanged; no typed Career rate query is added.

**Migration.** The implementation Phase moves the nine trusted callsites to model-internal helpers before guarding the public getter family. It does not change `PublicMarketFactFrame`, journal retention, player query surfaces, UI, matching, RNG, or persistence.

**Compatibility.** GENERAL／Legacy／Sandbox and detached RESTORING calculations continue through the same overridable public getters with the same arguments. The Career helper retains existing calculations. The Career denial is observable only to callers invoking the public getter directly; MainView is unchanged and is not declared Career-supported.

**Rollback.** Revert the three public guards, both internal helpers, and the nine callsite migrations as one unit. Keep Career persistence closed and record this query family as pending again.

**Reopen trigger.** Before adding a Career player-facing TPS/VPS/imbalance query or changing the time source/window, define a generation-bound immutable DTO with explicit availability and coverage, then re-review the public/statistical semantics. This child does not close E3A AC5 or E3A.7 Gate A/B.

Implementation is tracked in [`PHASE_3B_10_E3A_7_CAREER_RECENT_TRADE_METRICS_BOUNDARY.md`](../implementation/PHASE_3B_10_E3A_7_CAREER_RECENT_TRADE_METRICS_BOUNDARY.md). Production compile and source/caller checks passed; Independent Reviewer found no P0–P3. Tests and dynamic Career／non-Career parity were not run, so the child is `DONE_WITH_RESIDUAL_RISK` and does not complete E3A AC5 or E3A.7 Gate A/B.
