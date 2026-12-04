# Phase Specification：3B.8D.2.3-L2 — Bootstrap 與 Child 安全發布

## 狀態

**PASS（2026-11-05 獨立 Terra Max Review，無未解 P0–P3）；L1 另行 re-review 亦 PASS。** 本 Phase 的 one-shot bootstrap、restore guard 先綁後發布、private constructor failure cleanup 與 owner guard 繼承邊界均通過 review；L1 PASS 仍不代表 D2.3 Gate 通過。

**Implementation／Review Evidence：**`StockMarketModelBootstrapPublicationTest`、`StockMarketModelRngContinuationTest`、`StockMarketModelG06LifecycleTest`、`GameSessionSnapshotRestoreTest`、`GameSessionSnapshotSchema2ValidationTest`、`GameSessionRuntimePublishGateRaceTest`、`GameSessionSnapshotCaptureTest` 共 **48/48**（failures/errors/skips 皆 0）。L2 Reviewer 核對 AC1–8，判定 PASS；限定 `git diff --check` 與新增 L2 spec／測試尾端空白檢查通過。Constructor-tail failure 與 cleanup-failure 分支以完整 private cleanup source path 審查，未動態注入；未做舊版 gameplay fingerprint golden 比較。外部 subclass 若覆寫 guard 的 source/binary 相容性風險依 ADR 記錄。

**Entry Stop Gate（2026-11-05 已完成目前 source inventory）：**六類 actor constructors 與可達 helper 已查閱；目前只保存 model／OrderBook／Stock 欄位、建立帳戶及 deterministic strategy state；Institutional cadence adapter 僅由 actor 私有持有，不註冊外部 callback、registry 或 worker。初始化階段沒有 actor listener 註冊或 scheduler 啟動。OrderBook executor 在建構時建立、提交工作後才建立 worker；constructor 不提交工作。`StockMarketSimulation` 與 `TradingDesktopDemo` 在 EDT 建立模型；`GameSessionRuntime` 的 current slot 以 `AtomicReference` 發布；restore candidate 由 restore service 在 constructor 完成後持有並於 restore 驗證完成後才返回。此結論支持開始實作；若修改中發現新的 child／callback／executor／外部 caller 或無法證明 guard-before-publication/happens-before，仍須停止並交回 Architect／Planner，不得猜測，也不得新增 production test bypass。

## Phase ID

`3B.8D.2.3-L2_BOOTSTRAP_SAFE_CHILD_PUBLICATION`

## Goal

使 `StockMarketModel` 只經一次私有 constructor bootstrap 建成；所有帶 model restore authority 的 child 在可由 getter、collection 或 callback 到達前先完成 owner guard 綁定；任何 bootstrap failure 都使 constructor 失敗並清理本 constructor 實際擁有的資源，不返回可觀察的 partial model。保留 `public void initializeSimulation()` ABI 簽章，但將重複／重入呼叫收緊為無副作用 fail-fast。

## Current-State Evidence 與相容性假設

- `StockMarketModel` 私有建構式先設定 RNG/session 欄位，呼叫 `initializeSimulation()`，之後才建立 `technicalCalculator`、`marketEvents`、綁 event guard 並註冊 event RNG。
- `initializeSimulation()` 為 public；目前先建立 OrderBook、Stock、做市商、MarketAnalyzer、主力、散戶、法人、玩家與噪音角色，再呼叫 `bindAccountRestoreMutationGuards()`；catch `Exception` 後記錄而不往 constructor 傳遞。
- repository source scan 目前只找到 constructor 呼叫 `initializeSimulation()`，但不可據此假設外部 source/binary caller 不存在。
- Constructor 改呼叫 private bootstrap 後，不再對 public、可覆寫的 `initializeSimulation()` 做 virtual dispatch；base constructor 不會再呼叫 external subclass override。Base method binary signature 保留，正常完成後直接呼叫 fail-fast；若有相依子類須停止並重開 ADR。
- 六類 model-owned `UserAccount` facade 分屬 main force、personal、market maker、retail、institutional、noise。`UserAccount.ledger` 是 `private final AccountLedger`；兩個 `UserAccount.restoreState()` overload 先執行 facade guard 再委派 ledger。Ledger 無 model guard；不改 ledger authority，也不改 standalone `AccountLedger` 行為。
- 四個具名 runtime initializer 目前先寫入可讀欄位再 bind/configure：Black Shark、Yongsheng、Kevin、Lao Wang。對應欄位為 volatile，且有公開 getter／verification getter。`MarketAnalyzer` 目前先存入 model 欄位再綁 guard；`ScenarioEventEngine` 在 constructor 後段先寫入 owner 欄位再綁 guard；Stock 建構時已收到 owner guard。
- `OrderBook` constructor 建立 model-owned single-thread publication `ExecutorService`，worker thread 於提交工作時才建立；`OrderBook.close()` 會 shutdown 並等待。`StockMarketModel` 的 scheduled simulation executor 僅於 `startAutoPriceFluctuation()` 啟動，不是 constructor 已啟動的 worker。Cleanup 只涵蓋此 model 實際擁有的 resource，不得把未啟動 scheduler 當作已啟動 worker，也不得清理 process-wide shared logger。
- L2 Review 另確認：`StockMarketModel.close()` 與其呼叫的 `stopAutoPriceFluctuation()` 可被 subclass 覆寫；constructor 失敗時呼叫它們會在 base construction 期間動態派送。公開 `assertRestoreMutationAllowed()` 原可覆寫，所有綁定 callback、actor 與 OrderBook direct guard call 均存在 no-op override 繞過可能。Architect 已新增 owner guard 繼承邊界決策，要求只將該 guard 方法設為 final，保留 model 可繼承。
- Production 初始建場在 `StockMarketSimulation` EDT 內建立 model，再交給 `GameSessionRuntime`；其 `current` 使用 `AtomicReference<SessionSlot>`。Restore candidate 由 `GameSessionSnapshotRestoreService` 呼叫 `createRestoreCandidate()` 建立。Implementer 仍須核對這些 root publication route 及新增／測試 caller。
- L1 獨立 review No Pass 的兩個 P1 為：named runtime 欄位先發布後綁 guard；初始化 exception 被吞後 constructor 可返回 partial model，尚未綁 guard 的 facade 可由 actor getter／collection 到達。第二次 `Random.nextLong()` failure 是已知可注入的 partial market-maker 初始化 fault point。既有定向通過結果不能替代本 Phase。
- Actor constructors 會收到 `StockMarketModel this`。是否同步 callback、登錄可對外 registry 或提交非同步工作，仍須逐一盤點；未核明前維持 Entry Stop Gate。

## Architecture Decision Reference

- `docs/architecture/adr-lao-wang-depth-v2-continuation-3b8d.md`：「Model bootstrap 與 child restore guard 安全發布增補（2026-11-05）」及先前 restore authority／lock-order 決策。
- `docs/implementation/PHASE_3B_8D_2_3_L1_RESTORE_LOCK_AUTHORITY_SPEC.md`：L2 原為 L1 完成之前置；L2 PASS 後，L1 AC1–7 已另行獨立 re-review 並通過。
- `docs/implementation/PHASE_3B_8D_2_3_SCHEMA_2_FORMAL_PERSISTENCE_SPEC.md` 與 `...REPORT.md`：D2.3 正式 Gate 維持 Pending／fail closed、AC11 歷史 V1 provenance 維持 PARTIAL；G-06／Event-News persistence policy 不變。

## Dependencies

1. Architect 上述 addendum 為已採納決策；若實作需要 live reset、staging model 對 caller 可見、改變 restore authority，或整張 transactional object graph builder，交回 Architect。
2. L1 guard／lock-order 程式與 fixtures 保留；L1 原 No Pass 已由 L2 修正並完成獨立 re-review，L1 AC1–7 現為 PASS。
3. D2.3 V2 restore/publish release gate、G-06／News session-latched persistence gates 保持 fail closed；validation-only 測試不代表正式 V2 save/load/publish 證據。
4. 本專案沒有 Project Worker Agent；依 Project AGENTS 由 Main Agent 實作。完成後由獨立 Reviewer 檢查本 Phase 的 ADR、AC、source inventory、diff、定向驗證與 rollback。

## 初始化逸出盤點（實作前完成）

Implementer 需針對每項補上 source evidence 與結論：

| 項目 | 建立／目前發布點 | 必查內容 |
|---|---|---|
| `OrderBook`、`Stock` | constructor／model field | `this` 傳遞、executor／listener 建立、failure cleanup 與等待位置 |
| market maker、retail、institutional、noise、main force、personal actor | 六類 actor constructor 與 model field／list | actor constructor 與 reachable helper 是否 callback、保存外部 alias、啟動／提交工作；每個帳戶 guard 是否先於 actor field/list publication |
| local bot strategies、actor identity resolver/adapters | strategy／identity construction 與 field/list | getter、registry、callback 是否在 bootstrap 完成前可達 |
| Black Shark、Yongsheng、Kevin、Lao Wang runtime | 四個 initializer 與 volatile fields/getters | local config → 所有 nested guard binding → volatile publication 的順序 |
| `MarketAnalyzer`、`ScenarioEventEngine` | constructor 與 owner fields/getters | guard 綁定、constructor-tail failure 與 resource ownership |
| model listeners、transaction listeners、callbacks | constructor/bootstrap call graph | 是否在 constructor 結束前註冊／執行或把 model／child 傳出 |
| root publication | `StockMarketSimulation`、`GameSessionRuntime`、restore candidate factory | 完整 model 發布時的 synchronization／happens-before；新增 caller 亦須列入 |

若任一項存在未盤點外部 alias／callback／worker，或無法證明 guard-before-publication 與可見性，先停下更新 Phase／ADR，不得以測試猜測。

盤點依據：六類 actor 的 constructor body 與其初始化 helper；`ImportantActorBinder` 只從已建立的 actor 解析 identity 並回傳 immutable adapters；model/transaction listener 僅由 `StockMarketController` 在 model 完成後註冊。Production root 的初建由 Swing EDT 同步串接，restore root 另由 `GameSessionRuntime` 的 atomic slot 建立發布邊界。`StockMarketModel` repository caller scan 只有 constructor 內呼叫 `initializeSimulation()`；此結果不排除外部 caller，因此 public signature 行為收緊仍列相容性風險。

## In Scope

1. **One-shot bootstrap state：**constructor 只呼叫私有一次性 bootstrap；`public void initializeSimulation()` 簽章保留，但對已開始、進行中或完成 bootstrap 的呼叫，在 logger、RNG、resource、model field 或 collection 任何副作用前拒絕。狀態轉移封住重入與並行重呼叫；失敗 instance 不可重試或復用。
2. **完整 constructor failure boundary：**失敗處理邊界涵蓋 `initializeSimulation()` 內及其後所有 constructor 工作，包括 `technicalCalculator`、`marketEvents`、event RNG 註冊及 inventory 確認的 model-owned resource。失敗時 constructor 不返回 model，保留原始 failure；cleanup failure 僅附為 suppressed／診斷，不遮蔽原始錯誤。釋放 `simulationLifecycleLock` 後才可等待／關閉 worker；不得在 lifecycle monitor 內呼叫會 await 的 `OrderBook.close()`。
3. **Account facade guard-before-publication：**六類 model-owned actor 所持 `UserAccount` facade 各自 one-time bind `this::assertRestoreMutationAllowed`，且必須先於 actor 存入 model field/list、getter 可達或 callback 可執行。移除／停用造成重複 bind 的最後批次 `bindAccountRestoreMutationGuards()`。main force、personal、每位 market maker／retail／institutional／noise actor 都納入逐物件 evidence。`AccountLedger` 保持 private、無 model guard；restore 經 facade owner guard／lifecycle 邊界，standalone ledger 不變。
4. **四 named runtime staged publication：**四個 runtime 均先 local 建構，完成 owner guard binding 與必要 initialization/mode 設定，再寫入對外可讀 runtime/coordinator 欄位。不得先寫 volatile 欄位後 bind。Kevin guard 綁於其 `NamedAgentRuntime`；Lao Wang／Black Shark 綁定須涵蓋 nested restore children；不更動 guard one-time `Runnable` 契約。
5. **其他 guarded child 與 root safe publication：**`MarketAnalyzer`、`ScenarioEventEngine` 等 guarded child 先 local 建立／設定／bind 再賦 owner field；保留 Stock 既有 constructor guard。Retail local strategies、identity adapters/collections、callback routes 與其他 guarded child 逐一證明無未完成 `this`／child escape。確認建構完成前沒有 callback 可執行；完整 model 對外發布 route 的 happens-before 必須有 source evidence。
6. **局部相容與合法流程：**成功建場保留既有市場／RNG／actor 初始化順序與 gameplay 結果，只調整 guard 前置與局部 staged assignment。正式 detached restore 仍由既有 lifecycle coordinator 執行，六類帳戶與四 named runtime 合法 restore 不被誤拒。

## Out of Scope

- 不改 `AccountLedger` 的 guard、API 或 standalone 語義；不新增 ledger alias。
- 不重寫整個 object graph 為 transactional builder，不改 domain boundary、撮合、帳務、RNG topology／consumption order、schema、V1 payload／fingerprint、restore authority 或交易語義。
- 不支援 `initializeSimulation()` live reset／reinitialize；不做 partial-model recovery。
- 不宣稱重現或排除所有死鎖；不全面重寫一般同步查詢。
- 不開 D2.3 Schema 2 formal save/load/publish gate，不解 AC11 V1 provenance；不改 G-06／News continuation policy 或 native UI acceptance。
- 不清理 shared static/process-wide logger、其他 model instance 的 executor，或非 constructor 所有的 service。
- 不跑 broad Maven suite、long-run、UI/native acceptance 或正式 V2 persistence 驗收。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：constructor/bootstrap state、public initialize signature、actor/account/runtime/child publishing、event/calculator 建立與失敗 cleanup。
- `StockMainAction/src/main/java/StockMainAction/model/user/UserAccount.java`：只在現有 facade binding contract 有必要時確認 one-time guard 行為；除非 source evidence 顯示必要，不擴大修改範圍。
- `StockMainAction/src/main/java/StockMainAction/model/MarketAnalyzer.java`、`.../model/game/ScenarioEventEngine.java`、`.../model/core/Stock.java`：guard child bind/publication inventory；預期不改 guard contract。
- Actor constructors/account accessors：`MarketBehavior.java`、`RetailInvestorAI.java`、`InstitutionalTraderAI.java`、`NoiseTraderAI.java`、`PersonalAI.java`、`MainForceStrategyWithOrderBook.java`；只調整必要的 create-bind-publish 次序。
- Named runtimes：`BlackSharkRuntime.java`、`YongshengRuntime.java`、`agent/KevinGoalCoordinator.java`、`agent/LaoWangRuntime.java` 及其 guarded nested runtimes；只為 local configure/bind/field publish 所需改動。
- Resource contract：`model/core/OrderBook.java` 現有 close/shutdown；除非 cleanup 無法安全完成，否則不改 OrderBook；不得在 model lifecycle lock 持有時 await。
- Root publication evidence：`StockMarketSimulation.java`、`persistence/session/GameSessionRuntime.java`、`persistence/restore/GameSessionSnapshotRestoreService.java`。
- Targeted tests：新增或擴充單一 bootstrap publication test 與受影響的既有 lifecycle/restore tests；不擴成 broad D2.3 matrix。

## Acceptance Criteria

1. constructor 僅呼叫 private one-shot bootstrap；public `initializeSimulation()` JVM signature 不變。初始化 started/in-progress/completed 時重複、並行或重入呼叫在 RNG 次數、logger、resource identity、model field、collections、callbacks 任一副作用前 fail fast。
2. 所有已建立的六類 model-owned actor facade 在 getter／collection／callback 可達之前完成 one-time owner guard bind。公開取得 facade 後在 lifecycle lock 外 restore 皆 fail fast；正式 detached coordinator restore 仍可完成。Inventory 不得宣稱 `AccountLedger` 自有 model guard。
3. 四 named runtimes 在 getter／volatile field 可見前已完成設定與 nested guard binding；讀取者依已核實 publication route 能觀察 guard 綁定。其他 guarded child、collection、callback 按初始化逸出 inventory 逐項達標，無未完成 `this`／child／callback／worker escape。不能證明的項目即停，不以條件通過。
4. 注入第二次 `Random.nextLong()` failure 時 constructor throws 原始 failure，沒有呼叫端取得 partial model；cleanup failure 不遮蔽 primary failure。測試不得新增 production hook 或不可信 restore bypass。
5. Constructor failure cleanup 的 try/catch/finally 必須涵蓋 constructor 全 body（包含 `marketEvents` 建立之後的程式）；OrderBook publication executor 有明確 shutdown route。任何 worker await 均在不持有 `simulationLifecycleLock` 時執行。若無不侵入 production 的 constructor-tail fault injection route，該分支以 cleanup boundary source review 為證據並記錄未動態注入，不新增 test hook。
6. 重複呼叫 public `initializeSimulation()` 立即拒絕；對照呼叫前後 injected Random 次數、OrderBook／主要 actor／runtime identity 與 live state 均不變。成功建構的 RNG stream order、tick-0 初態與 gameplay output 維持相容，除明確記錄的 reinitialize／failure 行為收緊。
7. 既有合法 detached restore、G-06 lifecycle 及 D2.3 validation-only gate 行為保持；L1 已另行獨立 re-review PASS；不解 AC11，也不開正式 V2 save/load/publish gate。
8. `assertRestoreMutationAllowed()` 對所有 model-bound callback 與 direct child caller 不可被 subclass override；model class 仍可繼承。Lifecycle 外的 account facade 與 OrderBook restore 均拒絕且狀態不變；合法 detached restore 及 snapshot capture subclass 維持通過。

## Test Strategy

採最小風險相稱定向驗證，不跑完整 Maven suite。

- 新增／擴充 `StockMarketModelBootstrapPublicationTest`：constructor injected `Random` 第二次 `nextLong()` 失敗；檢查 constructor throws、保留相同原始 cause，且沒有呼叫 overridable `close()`／`stopAutoPriceFluctuation()`。private cleanup helper 只直接關閉已建立的 OrderBook；透過 production cleanup call-path 確認 executor shutdown，不新增 production hook。
- 以 reflection 確認 `assertRestoreMutationAllowed()` 為 final；在仍可繼承 model 的 subclass 中，驗證 lifecycle 外 account callback 與 OrderBook direct restore 均拒絕且狀態不變。選跑既有合法 detached restore 與 `GameSessionSnapshotCaptureTest.depthV2RequestAndDirectServiceCaptureAreSerialized`。
- 對成功建構 model 取得六類 accounts，呼叫各自 restore-only API，確認 lifecycle 外 fail-fast 且 state 不變；用既有正式 detached restore path 驗證合法授權仍成功。Named runtime 覆蓋實際受影響的已存在 restore tests；不得在 restore 完成後直接呼叫 restore-only API，也不得建立普通 live model 的偽 token。
- 使用 counting `Random` 記錄 successful construction 的呼叫數、field/child identity，再呼叫 public `initializeSimulation()`；確認立即拒絕、RNG 呼叫數與 live identity/state 不變。若測 reentrancy，不得新增 production hook。
- 依修改範圍選擇性執行 `StockMarketModelG06LifecycleTest`、`GameSessionSnapshotRestoreTest`、`GameSessionSnapshotSchema2ValidationTest`、`GameSessionRuntimePublishGateRaceTest` 的受影響方法／類別；必要時先 compile。
- 執行 `git diff --check` 與 scoped whitespace check。不跑完整 Maven、長時間測試、原生 UI 或 V2 正式 persistence matrix。

## Expected Evidence

1. 初始化逸出 inventory：每個 guarded child 的建立點、guard bind 點、field/list/callback publication surface、同步／happens-before 機制與 failure cleanup owner；另列 `AccountLedger` private facade path。
2. `initializeSimulation()` ABI/signature 與 one-shot state transition；重複呼叫前後 RNG/resource/model state 對照。
3. fault injection 結果（第二次 `nextLong()`）、原始 throwable/cause、cleanup/suppressed error 優先序；constructor-tail cleanup boundary 的 source evidence；OrderBook executor shutdown route 與 await lock ownership。
4. 六類 account 與四 named runtime 的未授權 fail-fast／狀態不變結果、正式 detached restore 正向結果、相容性定向測試結果。
5. 限定 diff、`git diff --check`、compile/test 命令與結果，以及獨立 Reviewer 對 AC／ADR／constructor escape/resource inventory／rollback 的結論。
6. 報告記錄 L1 PASS、D2.3 formal Gate Pending、AC11 PARTIAL、G-06/News policy unchanged。

## Risks

- 外部 callers 可能依賴舊 `initializeSimulation()` 重建語義，或 subclass 依賴 base construction 期間的 virtual override；repository 目前只有 constructor caller，但不能排除外部 binary/source caller 或 subclass。若 live reset／partial recovery／override hook 是明確需求，停止並重開 ADR。
- One-shot state 時機錯誤可能仍在 logger／RNG 前產生副作用，或讓 concurrent/reentrant 呼叫穿過。
- Account facade guard 為 one-time；保留末端批次 binder 會二次綁定失敗。需逐一覆蓋六種類別及每個 actor。
- Actor constructor 收到 `this`；若任一 constructor/helper 註冊 listener、提交 callback 或 worker，staged fields 本身不足以保護，需先消除／延後 escape 或交回 Architect。
- `OrderBook.close()` 等待 publication executor；在 lifecycle lock 內 cleanup 可能造成 deadlock。Cleanup exception 也不可遮蔽原始 failure。
- Named runtime 是 volatile；只把 guard callback 欄位改 volatile 不能修正先 publish 後 bind。
- 重排 guard binding 可能影響 RNG consumption 或 actor 初始化順序；只移動 bind/configure，不改會消耗 RNG 的建構順序。
- 測試若依賴 reflection 或 test-only token bypass，可能證明錯誤邊界；維持 production authority path。

## Rollback

1. 優先保留 guard-before-publication、constructor failure propagation 與確定 cleanup；回退單一 test fixture 或局部 staged refactor 時，也不得恢復 unbound account/runtime 對外可見。
2. 若需回退 one-shot/failure cleanup 並恢復吞初始化 exception／partial model return，明確撤銷本 Phase PASS，L1 restore-authority safety 不成立；D2.3 restore/publish 與受影響 persistence gates 維持 fail closed。
3. 不回退或放寬 Schema 2、V1 fingerprint、AC11、G-06/News latch 或 existing restore guard gates；不以 rollback 把 validation-only 說成正式 persistence。
4. Rollback 後重新跑本 Phase 受影響的定向驗證與獨立 re-review；記錄構造失敗 resource 及 gate 狀態。

## Open Questions

- 外部 binary/source client 或 subclass 是否依賴重複 `initializeSimulation()`、partial-model recovery 或 base-constructor virtual override？Source tree 不能回答；若發現明確依賴即停止並 reopen ADR。
- `StockMarketModel` 傳入各 actor constructors 的 `this` 是否會經任何 reachable helper 同步 callback、registry publish 或 start/submit worker？未完全盤清前不得實作相關 publication 改動。
- 是否有除 OrderBook publication executor 外的 constructor-owned resource／child callback？目前 actor constructor 仍待 inventory 核實；不得由 rg 未命中推定不存在。
- 若必須新增 production injection hook 才能觸發 constructor-tail failure，是否超出測試邊界？預設不新增；以完整 constructor cleanup boundary source review 作證。若無法由 code structure 保證 cleanup，回交 Architect。
- 清理 helper 是否會間接 acquire lifecycle lock 或 wait callback？如無法證明不在持鎖時 await worker，停止並交回 Architect。

## Implementer Boundary

只改 `StockMarketModel` 私有 one-shot bootstrap/state、constructor 全流程 exception cleanup、`assertRestoreMutationAllowed()` final modifier、六類 facade guard-before-actor-publication、四 named runtime local configure/bind/publish、經 inventory 核實的 MarketAnalyzer／ScenarioEventEngine／其他 guarded-child publication，及必要的精確測試。`AccountLedger` 維持 private／無 model guard；restore 只經 `UserAccount` facade／lifecycle。不得改 schema／fingerprint／publish authority、一般同步 query、OrderBook matching/accounting、RNG topology/consumption order、G-06／News policy、UI 或整體 object graph architecture。若 constructor `this` escape、external caller、resource owner、safe-publication／happens-before 任一無法完整盤點，停止該部分，不得猜測。完成後由獨立 Reviewer 審查本 Phase；Reviewer 通過後仍須另行 re-review L1。
