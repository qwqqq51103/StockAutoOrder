# Phase：E3B.27 Career Kevin Cadence／Support／Tactical Cache Owner

## 狀態

DONE_WITH_RESIDUAL_RISK。ADR owner manifest 與 guarded Java public bridge surface 已由 Architect 確認；AC-SOURCE-0 與 runtime implementation 均獲獨立 Reviewer `PASS_WITH_RESIDUAL`，無未解 P0–P3。Revision 1 snapshot、受限 capture permits、focused test class 已實作；production compile 通過，focused test 4/4。首輪 child-monitor stamp re-entry 已修正，Architect 的 `CLOSE_PENDING` phase ruling 已落實；public surface P2 已收斂，current locators 已同步。保留動態鎖交錯、完整 permit 錯誤矩陣、完整交易日 phase 流程、Legacy/Sandbox parity 與 dirty worktree 完整歸因等 residual；此狀態不代表 Kevin 全角色或 Career 可存讀續玩。

## Phase ID 與 Goal

- Phase ID：E3B.27
- Goal：為 trusted Career 中 actor.kevin／RETAIL_INVESTOR:4 的 cadence、support cache 與 tactical decision cache 建立 revision 1 detached immutable owner snapshot，不改變現有玩法。

## In Scope

- 新增 CAREER_KEVIN_CADENCE_SUPPORT／PRIMARY owner DTO，revision 1，coverage 保留 UNKNOWN_UNPROVEN／INCOMPLETE。
- 依 ADR 擷取 model 與 policy 兩份 cadence profile、cadence raw state、KevinRuntimeSupport cache 欄位及 KevinTacticalPolicyAdapter decision cache。
- 新增 Kevin 專用 root→model→actor private-constructor one-use capture authority 與固定用途 bridge。
- 新增 ADR 明列的最小 guarded Java `public` bridge surface 與 immutable DTO symbols；不改既有 gameplay/query/command API 的簽名、資訊可達性或行為。
- 在 E3B.27 AC-SOURCE-0 獨立複審通過後，實作 DTO、capture seam、單一 focused test class 與指定文件。

## Out of Scope

- 不保存 KevinGoalDiagnostics 歷史、trace 或統計；不保存無狀態 LegacyBotDecisionTacticalAdapter 物件引用。
- 不重複保存 E3B.20 named-agent runtime、E3B.23 paired BotStrategy、E3B.R2 News policy。
- 不涵蓋 RiskRecoveryPolicy、Kevin Goal/mode、Belief、完整 actor、其他 NPC、all-owner frame、restore、publish、Career save/load、E3C、E4 或 UI。
- 不改 cadence/profile 初值、策略、News 行為、Legacy／Sandbox 相容性、OrderBook、Account 或 production test seam。
- 不新增一般 public owner getter、raw-state API、任意 callback、permit factory，亦不改任何既有 public gameplay/query/command API。
- 不宣稱此 owner 是完整 Kevin continuation 或 Career storage readiness。

## Architecture Decision Reference

- E3B exact continuation ADR。
- E3B.27 Kevin cadence／support／tactical cache addendum：固定 owner identity、field manifest、News gate、permit authority、capture lock order、residual、rollback/reopen conditions。
- E3B.20 named-agent runtime、E3B.23 paired Retail BotStrategy、E3B.R2 Event/News disabled-policy owner 作既有分離邊界。

## Dependencies

- E3B.20 Kevin named-agent runtime owner 已有 exact generic Goal/runtime snapshot。
- E3B.23 paired Retail BotStrategy owner 已另行保存 Kevin 的共享 source strategy。
- E3B.R2 保持 Career Event/News disabled。
- E3B.25B root transition owner 與 E3B.26 Black Shark Belief owner 只提供 capture pattern；不得重用其 authority 或 owner DTO。
- AC-SOURCE-0 source-crosswalk review、runtime implementation 與受影響 call-path review 均已通過；AC 結果及未驗證範圍見下方 implementation evidence。

## Affected Modules／Files／Contracts

- 新增 StockMainAction/src/main/java/StockMainAction/model/CareerKevinCadenceSupportOwnerSnapshot.java。
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinCadencePolicy.java：核准欄位的 private exact-copy seam。
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinRuntimeSupport.java：核准 callback/cache 欄位的 detached copy。
- StockMainAction/src/main/java/StockMainAction/model/agent/policy/KevinTacticalPolicyAdapter.java：last decision/tick capture 與 News-null gate。
- StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java、NamedAgentRuntime.java：固定 child binding/capture route，依 source review 結果限縮。
- StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java：model-authorized root bridge、exact participant/strategy binding 及 child permits。
- StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java：root-private capture permit 與 Career lifecycle boundary。
- 新增一個 StockMainAction/src/test/java/StockMainAction/persistence/session focused owner-snapshot test class。
- 更新本 Phase、career-continuation-owner-inventory.md、gaps.md、GDD 09 與必要 ADR implementation status。

固定 identity 為 CAREER_KEVIN_CADENCE_SUPPORT／PRIMARY／actor.kevin／RETAIL_INVESTOR:4；禁止以顯示名稱辨認。既有 root/model APIs 只能由不可偽造的 private-constructor permit 授權，不新增一般 Career owner getter。

### 核准的新增 Java public symbols（E3B.27 限定）

依 ADR E3B.27 public-bridge addendum 實作下列固定用途表面；方法名稱可遵循既有命名調整，但責任、參數與授權範圍不得擴大：

- `GameSessionRuntime.CareerKevinCadenceSupportOwnerCapturePermit`：public nested type、private constructor；root 內 package-private capture route 簽發，不新增 public root query。
- `StockMarketModel.CareerKevinCoordinatorCapturePermit` 與 `captureCareerKevinCadenceSupportOwnerSnapshotFromRoot(rootPermit)`：僅由有效 root permit 授權 exact model capture。
- `KevinGoalCoordinator.CareerKevinTacticalCapturePermit` 與 `captureCareerKevinCadenceSupportOwnerSnapshotFromModel(modelPermit)`：僅複製核准 owner 欄位並簽發 tactical child permit。
- `KevinTacticalPolicyAdapter.captureCareerKevinTacticalStateFromCoordinator(tacticalPermit)`：僅複製 detached decision/tick，並在 adapter monitor 下拒絕 non-null News observation。
- `CareerKevinCadenceSupportOwnerSnapshot` 及必要 immutable nested value types/accessors：無一般 public construction/publish，無 live root/model/actor/runtime/strategy/permit reference。
- `KevinRuntimeSupport`、`KevinCadencePolicy` 的複製入口與必要 `NamedAgentRuntime` binding helper 均維持 package-private；不得新增一般 raw-state getter。

每個 public capture bridge 都必須在讀取 live owner 前驗證 private-constructor、thread-bound、one-use、exact-bound permit；permit 不得從 DTO、getter、callback 或 query 外洩。Immutable DTO value/accessor 不接觸 live owner，不以 permit 作一般建構參數。每層 permit 在 `finally` revoke，完整 capture stamp 進出 child 前後重驗。若 implementation 需要超出以上表面的 public API，停止並回 Architect。

## AC-SOURCE-0：實作前 source crosswalk hard gate

下表記錄 AC-SOURCE-0 審查時的 production source、呼叫鏈、狀態欄位與同步邊界；其中行號是 runtime implementation 插入前的歷史位置。獨立 Reviewer 已核准 source gate，結果與範圍限制記於本節後方；行號可能因本 Phase 新增程式碼而位移。現行 implementation locator 另列於下方；source evidence 不等同動態併發證明，也不把 runtime capture 成功描述為完整 Kevin/Career continuation。

| Gate | 已觀察到的 production source route／目前證據 | 獨立 Reviewer 要確認的條件 |
|---|---|---|
| Trusted root／model lifecycle | trusted `GameSessionRuntime.createCareer()` 建立並 claim root（GameSessionRuntime.java:3085–3101）。既有 root capture 路由 `captureCareerNamedAgentRuntimeOwnerSnapshot()` 進入 `withRootOwnedSession()`（:4692–4703、:5333–5344）；`withRootModelLifecycleLocked()` 要求 root lock 已持有，再呼叫 model bridge（:5369–5380）。`StockMarketModel.withRootOwnedLifecycle()` 在 `simulationLifecycleLock` 下驗證 root permit 與 active model（StockMarketModel.java:8872–8890）。既有 `assertCareerRootPublicIntelligenceOwnerReadyLocked()` 檢查 trusted active root/model、snapshot boundary、freeze/failure、in-flight receipt 與 active publication（StockMarketModel.java:10127–10154）。 | 新 Kevin root permit 只能在同一 root→model 順序簽發；model bridge 必須沿用上述完整 quiescent admission 或等價條件，不能只檢查 boundary boolean。capture 綁 trusted root、model、CareerId、generation/day/phase/tick/epoch/symbol/thread，child copy 前後重驗完整 stamp。 |
| Tick／snapshot boundary／exception | `GameSessionRuntime.runSimulationTick()` 先進 `withRootOwnedSession()`（GameSessionRuntime.java:3352–3355）；trusted Career 建 root 時安裝 `careerHistoryFailureBinding`（:3035–3047），因此走 history-failure preflight 分支（:3365–3406）並以 `runSimulationTickFromRoot()` 呼叫 model。model tick 開始關閉 snapshot boundary（StockMarketModel.java:5224–5227），散戶路徑例外會被記錄後繼續處理（:5324–5331），外層 finally 會重開 boundary 並完成 phase 收尾（:5441–5452）。 | boundary 只證明 capture 時可取一個 quiescent raw cut；不能推論 Kevin execution callback 成功或未成功。`onExecution` 不清除 `lastCadenceProposal`／`lastCadenceGate`／tick，因此 non-null proposal 不代表 callback 尚未執行，boundary 重開亦不代表 callback 已完成；逐欄原值複製且保持 UNKNOWN_UNPROVEN／INCOMPLETE。 |
| Goal／paused recovery／prepare | Goal admission：`StockMarketModel.executeRetailInvestorDecisions()` 呼叫 coordinator `ensureGoalBeforeStrategy()`（StockMarketModel.java:6059–6061）→ coordinator（KevinGoalCoordinator.java:162–165）→ runtime（NamedAgentRuntime.java:363–370）。paused Goal 在 `ensureGoal()` 先走 `riskPolicy.assess()`（NamedAgentRuntime.java:694–699）；Kevin risk adapter 會透過 `decisionFor(tick)` 讀 tactical cache（KevinRiskPolicyAdapter.java:76–81；KevinTacticalPolicyAdapter.java:50–53）。一般決策在同一 model tick 由 model→coordinator synchronized `prepare()`（StockMarketModel.java:6171–6189；KevinGoalCoordinator.java:138–159）→ synchronized `NamedAgentRuntime.prepare()`（NamedAgentRuntime.java:117–234）。 | review cache readers/writers 的完整 call graph；不得因為一般 tactical assess 會覆寫 cache 就排除 paused recovery 所讀的 raw lastDecision/tick。Coordinator→runtime route 只能由受 model lifecycle 保護的 Career tick 到達。 |
| Profile／support／cadence writers | support 的 `onRetailRuntimeExtension`、`beforeSourceEvaluation`、`recordSourceEvaluation`、`onGateDecision`、`onDecision`、`onExecution`、`configureCadence`／`resetCadence` 皆 synchronized；相關 raw fields 在 KevinRuntimeSupport.java:34–38, 55–145, 189–229, 277–292。support 進 cadence monitor 更新 policy deadlines/counters/evaluation（KevinCadencePolicy.java:58–70, 100–165, 180–290）。model profile cache 初值在 StockMarketModel.java:160–162，setter 寫 model cache 並更新 coordinator（:8252–8265）；mode setter/wrappers 為 :8280–8297。 | 逐項確認所有 repo-reachable writer 均在 model lifecycle 下；model profile cache 與 policy profile 分開原值保存，不用互相推導。Goal history callback `NamedAgentRuntime.appendHistory()`→`support.onGoalTransition()`（:766–772；KevinRuntimeSupport.java:189–191）目前只更新 diagnostics；若 reviewer 找到其他 owner-field writer，停止並回 Architect。 |
| Tactical cache／writer lock graph | `KevinTacticalPolicyAdapter.assess()` synchronized 並寫 lastDecision/tick；`configureNewsObservation()` synchronized 且只接受 non-null（KevinTacticalPolicyAdapter.java:33–58）。`NamedAgentRuntime.prepare()` 持 runtime monitor；assess/risk 會進 tactical monitor，`KevinRuntimeSupport.onDecision()` 持 support monitor 時 `sourceDecisionFor()` 會呼叫 `tacticalPolicy.decisionFor()`（NamedAgentRuntime.java:117–234；KevinRuntimeSupport.java:118–145, 329–334）。 | reviewer 要分開確認 writer graph 與 capture graph：writer route 至少包含 model→coordinator→runtime→tactical，以及 model→coordinator→runtime→support→cadence／tactical。核准 capture graph 是 root→model→coordinator→support→cadence；釋放 support/cadence 後仍持 coordinator/model cut，再讀 tactical monitor；capture 不取得 runtime monitor、不執行 callback/RNG/I/O、不拿 OrderBook/account lock。所有 writer 必須由 model lifecycle 序列化，否則 gate 不過。 |
| Execution／settlement／committed transaction | prepared intent 由 model 同步執行並立即回報 coordinator execution（StockMarketModel.java:6190–6200）→ `KevinGoalCoordinator.recordPreparedIntentExecution()`／runtime synchronized method（KevinGoalCoordinator.java:251–254；NamedAgentRuntime.java:431–439）→ `KevinRuntimeSupport.onExecution()`（:199–229）可更新 cadence outcome，但不清除 proposal/gate/tick。settlement route 在 StockMarketModel.java:5395–5399→coordinator:167–176→runtime:387–398，寫 Goal progress／diagnostics；committed transaction route 是 StockMarketModel.java:7008–7010→coordinator:256–259→runtime:448–450→support:232–235，目前只寫 excluded diagnostics。 | 確認三條 callback 無 model lifecycle 外的 Career 呼叫者；不要由同步 call-site 或 boundary 推斷 callback 一定成功；清冊以 raw state 為準，未知 outcome 不轉換成完成/待執行標記。committed transaction 若發現任何核准欄位 writer，需重開 manifest/Architect。 |
| Setters／Career News | Career 初值為 mode `LEGACY`、model cadence profile disabled（StockMarketModel.java:160–162；Kevin 初始化將 model profile 傳入 coordinator，:4995–5011）。Cadence/mode setter 經 `withCareerActorConfigurationAdmission()`（:8258–8297、:4034–4045）；root-owned Career 直接設定會拒絕。News config 呼叫只出現在 Sandbox policy 分支（StockMarketModel.java:6175–6177）；adapter 欄位預設 null，Career E3B.R2 News disabled。 | 確認 Career 不能經公開 setter/News query 到達 raw writer；tactical monitor 下仍需於 capture 實測 `newsObservation == null`，若非 null fail closed。Focused test 中的 non-null News 將以 test-only fixture 注入，不宣稱是正常 Career 可達狀態。 |
| Aliases／identity／paired strategy | Kevin index 固定 3（StockMarketModel.java:138）；初始化用 identity resolver 的 `actor.kevin` 綁定 `retailInvestors[3]`，拒絕 delegate 不相同，並以 `localBotStrategies[3]` 建 coordinator（:4995–5011）。`KevinGoalCoordinator` constructor 將 owner/source/tactical/support/runtime 設為 final graph（KevinGoalCoordinator.java:34–41, 97–132）；model roster validator（StockMarketModel.java:10884–10967）各自檢查同一 model coordinator、runtime uniqueness 與 resolver/participant identity，但不直接比較 coordinator private owner 與 `retail[3]`。paired strategy slot identity 另以 `kevinCoordinator.legacyStrategy() == localBotStrategies[3]` 驗證（:10763–10770）。Career getter 入口拒絕 mutable aliases：actor/resolver（:7741–7753）、coordinator（:8300–8308）、retail list（:8731–8734）、paired strategy（:8741–8745）。 | 確認無 repo-reachable Career alias 或替代 coordinator/support/tactical writer；新 coordinator permit/capture 必須直接核對 private owner、runtime、tactical、support、retail[3] 與 paired source 的 exact identity，不可把舊 roster validator 誤當成已做此比較。Permit 亦須綁 exact root/model/CareerId/generation/day/phase/tick/epoch/symbol/coordinator/runtime/retail[3]/paired strategy/thread，而非顯示名稱。 |
| Restore-only writers | model 初始化把 `assertRestoreMutationAllowed()` 綁到 Kevin runtime（StockMarketModel.java:4995–5011）；guard 要求持 model lifecycle lock、unpublished RESTORING candidate、未 root-owned/未退役（:9333–9341）。`NamedAgentRuntime.restoreContinuationState()` 與 `restoreExactContinuationState()` 都先呼叫 restore guard，再透過 `refreshCadenceMode()` 可能 reset cadence/support cache（NamedAgentRuntime.java:597–629、:507–519；:400–414）。 | 確認兩種 restore route 都只可由 detached restore candidate 到達，不能由 trusted live Career root 呼叫，且 restore/capture 不會並行或繞過 root/model permit。 |

### Runtime implementation current locators (2026-11-16)

| Surface | Current source locator |
|---|---|
| Trusted factory/root operation | `GameSessionRuntime.createCareer()` :3181; Kevin root capture route :4816; root permit class :2140; issuer :5205; `withRootOwnedSession()` :5481 and `withRootModelLifecycleLocked()` :5503 |
| Model gate/bridge | `StockMarketModel.assertCareerRootPublicIntelligenceOwnerReadyLocked()` :10276; Kevin model permit :1881; Kevin capture bridge :10717 |
| Kevin actor bridge/copies | `KevinGoalCoordinator` capture permit :37 and capture bridge :204; `KevinRuntimeSupport` copy seam :296; `KevinCadencePolicy` copy seam :283; `NamedAgentRuntime` exact binding helper :469; `KevinTacticalPolicyAdapter` News-gated copy :64 |
| Career decision writer | `StockMarketModel.executeRetailInvestorDecisions()` :6196; existing source crosswalk routes remain as historical anchors in the table above |

ADR addendum ruling: E3B.27 must reject every `CLOSE_PENDING` capture, including the normal 1,200-tick boundary; `AFTER_MARKET` at 1,200 remains admissible subject to the existing trusted/quiescent gate. This preserves the E3B.11 owner boundary and defers close-pending capture to E3C; it does not change the shared readiness gate or enable save/restore.

### Source facts 的範圍與未證實項目

- 以上 source evidence 是靜態呼叫鏈。沒有測出併發交錯、permit replay/錯綁或跨程序失敗；這些不是 AC-SOURCE-0 的動態證明。
- Career `createCareer()` 的一般初始值是 LEGACY/disabled，root claim 後 setter 被拒。trusted Career capture 若要測 enabled/non-empty raw cache，Phase test 只可用 test-only reflection fixture 在可信 factory 建立的隔離 root 中注入核准欄位；不得新增 production test seam。另保留一個未注入狀態的 trusted factory capture/provenance case。non-null News 拒絕 case 同樣只驗 fail-closed，不能宣稱這是正常 Career 可達狀態。
- `KevinRuntimeSupport` 的 proposal/tick 是 raw cache；名稱不證明 callback 尚未執行或已完成。capture 不清空、不改寫，並明列 coverage incomplete。

若發現 repo-reachable Career mutable alias、lifecycle 外 callback/writer、restore guard bypass、反向鎖序、non-null Career News observation、exact binding/stamp 無法證明，AC-SOURCE-0 不通過，停止 runtime 部分並回 Architect；不得以 private field、單一測試或一次 compile 猜成安全。

### AC-SOURCE-0 獨立 source review 結果（2026-11-16）

- 結果：`PASS_WITH_RESIDUAL`；無未解 P0/P1/P2/P3。trusted root/model/quiescent admission、tick exception/raw cache 語義、paused recovery/prepare/cadence writers、writer/capture lock graph、execution/settlement/committed transaction、profile/mode/News 與 alias denial、paired source/final graph、兩個 restore-only routes 均通過 bounded static source review。
- 此 gate 不代替 runtime AC1–AC6。exact private child binding、live News-null runtime check、wrong/cross-root/replayed permit、partial-copy failure、immutability/no-side-effect 仍待 implementation 與 focused test 證據。
- 動態 lock interleaving、反射外洩面與跨程序行為未測；source review 只涵蓋目前 repo 可達靜態路徑。無未解 blocker，Phase 可進 runtime implementation，但不得宣告 Done。

## Acceptance Criteria

1. Identity：DTO owner kind/stableInstanceId/actorId/participantInstanceId/revision 固定符合 ADR，分別為 CAREER_KEVIN_CADENCE_SUPPORT／PRIMARY／actor.kevin／RETAIL_INVESTOR:4／revision 1；coverage 明確維持 UNKNOWN_UNPROVEN／INCOMPLETE，不宣稱完整 Kevin/Career continuation。
2. Field manifest：完整保存 ADR 指定的兩份 profile 原值、KevinCadencePolicy 欄位、KevinRuntimeSupport cache 欄位與 KevinTacticalPolicyAdapter lastDecision/tick；保留 nullable、sentinel、enum、long 及原始有序 intents/decision 值。不得以兩份值不一致推算或修復，也不由 cache 推斷 execution callback 的狀態。
3. Authority/binding：使用 Kevin 專用 private-constructor、thread-bound、one-use root→model→actor permits；綁 exact root/model/CareerId/generation/day/phase/trading tick/phase epoch/simulation tick/symbol/coordinator/named runtime/retail[3]/paired strategy/thread。每層 finally revoke；wrong/stale/replayed/cross-root/mismatched stamp 拒絕整份 capture。
4. Immutable/no-side-effect：DTO 深度 detached、無 actor/runtime/account/strategy mutable aliases；capture 僅複製、不執行決策/callback/RNG/I/O、不改動 live state；capture 前後值一致。
5. Fail closed：Career News observation 非 null、錯誤 Career root/model/phase、`CLOSE_PENDING`（包括 1,200 ticks）、invalid permit、identity/lock cut 不符或 partial copy failure 一律拒絕；`AFTER_MARKET`/1,200 僅依一般 trusted/quiescent gate 擷取；不得發布部分 snapshot。
6. Compatibility/scope：Legacy/Sandbox/News/交易/cadence 行為維持原語義；不接 restore/all-owner frame，不開 Career storage。所有超出 AC-SOURCE-0 核准範圍的發現停止並交 Architect。

## Implementation evidence and independent review (2026-11-16)

- AC1：實作固定 owner identity、revision 1、`UNKNOWN_UNPROVEN`／`INCOMPLETE`；focused test 驗證 trusted factory provenance 與 actor／participant identity。`PASS`。
- AC2：兩份 profile、cadence policy 全欄位、support cache、ordered intents、tactical decision/tick 均以 detached value fields 保存；focused test 覆蓋非空值與不同 profile。完整逐欄 runtime matrix 未執行。`PASS_WITH_RESIDUAL`。
- AC3：root→model→coordinator→tactical 的 private-constructor、thread-bound、one-use permit chain 綁定 stamp 與 exact coordinator/runtime/retail[3]/paired strategy；完整 root/model stamp 只在進入與返回 coordinator 前後驗證，child monitor 內僅驗本地 permit/thread/held-lock/exact refs。focused test 驗證 cross-root 與 root permit replay 拒絕。錯執行緒、stale stamp 及每個 child permit 單獨 replay未動態測。`PASS_WITH_RESIDUAL`。
- AC4：DTO 不含 live owner reference；proposal intents 深度複製且不可變，capture 後確認代表性 live cache 未改、後續修改 source proposal 不影響已捕捉資料。其他欄位的逐項 source-diff 與動態併發未驗。`PASS_WITH_RESIDUAL`。
- AC5：focused test 驗證 non-null News、`CLOSE_PENDING` 拒絕、`AFTER_MARKET` identity stamp 接受、cross-root、重播與中途 copy exception 均拒絕；修復 fixture 後仍可捕捉完整 snapshot，無部分結果外洩。錯綁／錯 thread 的全部 permit variants 未驗。`PASS_WITH_RESIDUAL`。
- AC6：runtime 只讀取 owner state，未改玩法、setter、Career storage 或 restore；Legacy/Sandbox parity 未動態測，且 dirty worktree 限制完整 Phase diff 歸因。`PASS_WITH_RESIDUAL`。
- 驗證：`mvn -q -DskipTests compile` 成功；`mvn -q -Dtest=GameSessionRuntimeCareerKevinCadenceSupportOwnerSnapshotTest test` 通過 4/4，含雙 intent 順序與 `CLOSE_PENDING`/`AFTER_MARKET` identity-phase gate。未跑 full Maven、UI、stress 或 long-run。
- Reviewer 首輪 finding 已處理：child monitor 內不再呼叫 root/model full-stamp validation；historical source-line anchors 已明確標示並附 current locators；測試改為兩筆 intent 並驗證順序；Architecture ruling 已加入 `CLOSE_PENDING` 拒絕。獨立 implementation re-review 為 `PASS_WITH_RESIDUAL`：AC1 `PASS`、AC2–AC6 `PASS_WITH_RESIDUAL`，無未解 P0/P1/P3。Public surface P2 已藉移除未使用 permit helper、縮小 root/model `revoke()` 可見範圍而關閉；文件 locator P2 已依目前 source 更新。Residual 不阻擋本 Phase Done。
- Final review 尚未動態驗證 wrong-thread 與所有 child-permit replay/stale-stamp 組合、lock interleavings、完整交易日 phase 流程、Legacy/Sandbox parity；完整 dirty worktree diff attribution 亦受既存變更限制。

## Test Strategy／Expected Evidence

AC-SOURCE-0 通過後，執行 production compile 與新增的一個 focused owner-snapshot test class。測試保留 trusted factory 原始狀態 capture/provenance case；另用 test-only reflection fixture 在可信 factory 建立的隔離 Career root 中，呼叫 `GameSessionRuntime.stopAutoPriceFluctuation()` 停止 root-owned scheduler 後，再注入核准的 enabled/non-empty cadence、support/tactical cache 欄位，避免注入期間與 tick 並行。驗證 nullable 原值、有序 intent deep immutability、capture 前後 runtime state 不變、錯誤/重播 permit、錯誤 binding 與 partial-copy fail-closed。non-null News 以 test-only fixture 注入，只驗拒絕行為；不能宣稱它是正常 Career 可達狀態。不得新增 production test seam。

不跑 full Maven suite、UI、stress、long-run 或 E3C；若 source gate 發現與既有 scope 不同的 writer/lock，先停工，不用擴大測試替代架構決策。Expected Evidence 包含 AC-SOURCE-0 source/alias/lock crosswalk、compile/focused test output、AC-by-AC 結果、限定 scope 的變更清單及 implementation 後獨立 affected-call-path review。

## Risks／Residual

- Tick exception 可能在 finally 重開 snapshot boundary；不能由靜止切面或 proposal/tick 值推定 execution callback 是否完成。
- Runtime coordinator 與 child monitor 若存在反向回呼，capture 可能改變死鎖風險；source crosswalk 未證實即不得實作。
- Diagnostics history 未續接；Kevin Risk/mode/Goal、News owner 與其他 actor owners 未納入；all-owner consistency、restore、Career persistence、完整 diff attribution 仍是 residual。

## Rollback

只移除此 Phase 新增的 DTO、permits、capture seam 與文件接線；不回退或重設 live gameplay/cadence state，不改 CareerStorageCapability 的 UNSUPPORTED 狀態。若有 live root 已持有此 snapshot capability，先依 session lifecycle 退役後再 rollback。

## Open Questions／Stop Conditions

- AC-SOURCE-0 已關閉；runtime implementation 已獲准依此 Phase 開始。若 implementation 發現超出核准 public symbol、owner manifest、identity、News boundary、permit/lock contract 或 scope 的情況，停止相應部分並回 Architect。
- 若需要更改 owner manifest、capture identity、News boundary、permit/lock contract 或 scope，重新送 Architect；不得由 Implementer 猜測。
- 沒有待決產品數值；Career storage、E3C、E4 及原生 UI 仍在各自後續 Phase。

## Implementer Boundary

AC-SOURCE-0 獨立複審通過後，由 Main Agent 只修改 Affected Modules／Files 列出的 snapshot/capture/test/docs。不得修改 gameplay 行為、增加一般可呼叫 owner getter、production test seam、restore/save/load、all-owner frame 或 UI。發現任何 gate conflict 時停止相應部分。
