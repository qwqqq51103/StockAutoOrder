# Phase 2F.0.1 — RNG Persistence & Deterministic Continuation 實作報告

## 1. Executive Result

本階段判定為 ACCEPT_RNG_CONTINUATION，並達成 RNG_CONTINUATION_READY。

本階段只處理 P1-RNG-STATE-CAPTURE：建立專案自有、可驗證、可捕獲與可還原的 gameplay RNG 狀態 seam。這不是完整 Save/Load；市場、OrderBook、帳戶、委託、成交、事件與其他世界狀態仍不在本階段的 snapshot 內。

實作保留既有 fresh-run 行為與 legacy Random 相容路徑，未重寫 golden output，未處理 Phase 2F.0.2 的 Order sequence / FIFO state capture。

## 2. Baseline

修改前 baseline：

- mvn -q test：501 tests、0 failures、0 errors、2 skipped。
- 既有 regression 與 Phase 2C／2D 行為維持通過。

修改後最終回歸：

- mvn -q test：513 tests、0 failures、0 errors、2 skipped。
- 無 golden rewrite。
- 既有 Phase2B、Phase2C、Phase2D 與核心不變量測試均未被刪除或放寬。

## 3. RNG Inventory

完成 production gameplay RNG inventory。現有 gameplay 隨機來源如下：

- StockMarketModel master RNG。
- ScenarioEventEngine event RNG。
- MainForceStrategyWithOrderBook。
- MarketMakerStrategy／market maker actor streams。
- NoiseTraderAI。
- RetailInvestorAI 的 gameplay、profile 與 RegimeAware AdaptiveBot activity streams。
- InstitutionalLegacyCadenceAdapter、InstitutionalDecisionSource、InstitutionalTraderAI 所共用的 institutional actor stream。
- PersonalAI 與 personal profile stream。
- AdaptiveBotStrategy，以及其由 RegimeAwareBotStrategy 與 EliteBotCoordinator 暴露的 gameplay stream。

預設模型完整 registry 為 70 個 stream：master 1、event 1、market maker 5、main force 1、retail gameplay 15、retail profile 15、retail adaptive activity 15、institutional 7、personal gameplay 1、personal profile 1、noise 8。Elite bot 啟用時依實際數量增加 1 至 3 個 actor stream。

BotStrategyEvaluator 的 seeded Random 經 inventory 確認是 synthetic strategy evaluation support，不在 live gameplay runtime registry 中，故未把它誤列為可還原的 live stream。

未發現 production gameplay 使用 ThreadLocalRandom、SplittableRandom、Math.random 或 SecureRandom。

## 4. RNG Ownership

StockMarketModel 擁有 deterministic master 與集中式 DeterministicRandomRegistry。模型只負責以穩定 stream ID 註冊、捕獲與還原；各策略／actor 仍擁有其實際 Random 狀態與 draw 行為。

每個 actor 的 gameplay RNG 由該 actor 或其策略持有。RetailInvestorAI 的 profile Random 是獨立且穩定命名的初始化／profile stream；InstitutionalDecisionSource 與 InstitutionalLegacyCadenceAdapter 仍共用同一 institutional actor stream，沒有新增第二份狀態。

Registry 不改變 domain ownership，也不把 RNG 變成新的市場、帳務或撮合真相來源。

## 5. Stable Stream IDs

採用固定且可讀的 stream ID。主要 pattern 如下：

- rng.market.master
- rng.event.scenario
- rng.actor.market_maker.1 至 rng.actor.market_maker.5
- rng.actor.main_force
- rng.actor.retail_investor.1 至 rng.actor.retail_investor.15
- 對應的 .profile 與 .adaptive_bot suffix
- rng.actor.institutional.foreign.1 至 .2
- rng.actor.institutional.investment_trust.1 至 .2
- rng.actor.institutional.dealer.1 至 .3
- rng.actor.personal、rng.actor.personal.profile
- rng.actor.noise.1 至 rng.actor.noise.8
- rng.actor.elite_bot.1 至實際啟用的數量

Registry 以 stream ID 的 lexicographic 順序建立 canonical capture／restore 順序。重複 ID 與同一 stateful Random object 以兩個 ID 註冊都會被拒絕。

## 6. Selected RNG Contract

新增專案自有 StatefulRandom contract，提供 algorithmId、algorithmVersion、captureState、validateState 與 restoreState。

RngStreamState、RngSnapshot 與 RngSnapshotValidationException 是純資料／驗證型別。snapshot 使用 defensive immutable copy；capture 與 restore 不透過反射，也不修改 java.util.Random 的私有 seed。

restore 採先完整驗證、後統一 mutation 的兩階段協定，避免部分 stream 已還原而後續 stream 驗證失敗。

## 7. Algorithm / Version

目前實作使用 JAVA_RANDOM_LCG_48，algorithm version 1。

DeterministicRandom 以 Java 17 java.util.Random 的 48-bit LCG multiplier、addend、mask、seed scrambling 與 next(int) 行為為基準。nextGaussian 使用同等的 polar Box-Muller 演算法與 cached Gaussian semantics，並使用 StrictMath.sqrt／StrictMath.log 對齊 Java 17 結果。

## 8. Current-state Representation

每個 RngStreamState 保存：

- streamId
- algorithmId
- algorithmVersion
- 48-bit LCG current state
- Gaussian cached flag
- cached Gaussian value
- drawCount

state record 會驗證 ID、algorithm metadata、48-bit state、非負 drawCount 與 finite Gaussian value。沒有 cached Gaussian 時，cached value canonicalize 為 0。

drawCount 是 bounded diagnostics 與驗證資料，不會被用來猜測或重播隨機結果。

## 9. Registry

DeterministicRandomRegistry 使用 TreeMap 維持 canonical stream order，支援 register、unregister、streamIds、captureAllRngStates 與 restoreAllRngStates。

capture 會再次確認 stream 回傳的 state ID 與 registry key 一致。restore 會檢查 snapshot format、null、duplicate、missing、extra、algorithm ID、algorithm version 與每個 state 的 validity，所有檢查通過後才依 canonical order restore。

Elite bot 的動態生命週期會同步更新 registry；測試已驗證 2 個、1 個、0 個 Elite stream 的 72 → 71 → 70 變化且無重複 ID。

## 10. Master/Child Streams

StockMarketModel 的 default 與 seeded constructor 改用 DeterministicRandom。既有 Random constructor 保留，若注入的 Random 不是 StatefulRandom，模型照舊執行，但 continuation API 會明確拒絕不完整的 capture／restore，而不是產生虛假的 partial snapshot。

childRandom(streamId) 保留既有每個 child 正好消耗一次 master nextLong 的配置順序，新增的 stream label 不增加 gameplay draw。ScenarioEventEngine 仍在既有建構時機以相同 seed transformation 建立 event stream。

## 11. Actor Streams

所有 live actor gameplay stream 都由 StockMarketModel 以 stable ID 註冊。actor 內部的 Random API 呼叫未被改寫為不同的 draw 順序；改動集中在 stateful implementation、stream labeling 與 model registry seam。

Dynamic Elite stream 的 register／unregister 在 simulationLifecycleLock 下執行，避免 capture 與動態 actor 設定看到部分 registry。

## 12. Event Stream

ScenarioEventEngine 的內部 RNG 改為 DeterministicRandom，並透過 gameplayRandom 暴露給 model registry。事件本身仍遵守原有 tick 與 market event 邊界；本階段沒有改事件效果、事件排序或價格寫入路徑。

## 13. MainForce

MainForceStrategyWithOrderBook 的 default RNG 改為 DeterministicRandom，並由 model 以 rng.actor.main_force 註冊。strategy decision、OrderIntent 與 OrderBook 邊界沒有新增 Belief 或其他 cognition 輸入。

## 14. MarketMaker

五個 market maker actor 使用 rng.actor.market_maker.1 至 .5。每個 stream 的 state、drawCount 與 Gaussian cache 都由同一個 registry 管理；沒有新增 matcher 或改變 OrderBook ownership。

## 15. Retail

RetailInvestorAI 的 gameplay、profile 與 adaptive activity 分別命名並註冊。profile stream 沿用 trader ID hash seed semantics；gameplay stream 保留既有 draw behavior。其他 Retail actor 的 production policy 與 default mode 未被改為新 cognition 或新 execution 路徑。

## 16. Institutional

foreign、investment trust、dealer 各 actor 以 stable institutional ID 註冊。既有 InstitutionalTraderAI、InstitutionalDecisionSource 與 InstitutionalLegacyCadenceAdapter 的共享 RNG 關係保留，沒有重複註冊同一邏輯 stream。

## 17. Noise

八個 NoiseTraderAI actor 使用 rng.actor.noise.1 至 .8。Noise stream 只保存其既有 stateful Random 狀態；沒有加入新的隨機來源，也沒有把 noise draw 移到 OrderBook 或 AccountLedger。

## 18. PersonalAI

PersonalAI gameplay 與 personal profile 各有明確 stream ID。PersonalAI default constructor 使用 DeterministicRandom；model registry 只捕獲 live model 實際使用的 stream。

## 19. AdaptiveBot

AdaptiveBotStrategy 使用以 activity seed 建立的 DeterministicRandom，透過 gameplayRandom 暴露。RegimeAwareBotStrategy 與 EliteBotCoordinator 只提供既有 stream 的 adapter／exposure，不新增第二個決策 RNG。

## 20. UUID Classification

Order 的 UUID 與 OrderBook TradeExecuted event 的 UUID 經 static inventory 與 call-site 檢查，屬於 identity／metadata，不是 gameplay RNG。未發現其參與 decision、FIFO、sorting、branch、matching 或 account settlement，因此本階段沒有把 UUID 當作 RNG stream。

本階段沒有將 UUID 改成 deterministic ID；該議題不屬於 P1-RNG-STATE-CAPTURE，且不影響本次已驗證的 gameplay continuation。

## 21. Snapshot Boundary

capture／restore 的正式 logical boundary 定義為 POST_SETTLEMENT：一個 tick 的 observation、decision、execution、matching 與 settlement 完成後，且下一 tick 尚未開始。

StockMarketModel API 以 simulationLifecycleLock 保護並拒絕 closed model。這是 RNG-only continuation seam，不宣稱能獨立重建完整世界。

## 22. Capture

captureAllRngStates 依 canonical stream order 讀取各 stateful stream 的純資料 state。capture 不呼叫 random draw API；targeted test 以 drawCount 與狀態相等性驗證 capture 前後無額外消耗。

snapshot 的 stream list 與各 state 都是 immutable／defensive data，caller 無法透過修改輸入集合改變 registry。

## 23. Restore

restoreAllRngStates 先驗證 snapshot format、stream set、algorithm metadata 與 state value，完成後才開始任何 stream restore。每個 DeterministicRandom 的 restoreState 也會先驗證自身 state，再以單一 state assignment 更新 current LCG state、Gaussian cache 與 drawCount。

restore 不呼叫 next、nextInt、nextLong、nextGaussian 或其他 Random draw。Gaussian cache 也可正確跨 snapshot 還原。

## 24. Missing/Extra Stream Validation

registry 對 snapshot stream ID set 採 strict equality：

- snapshot 缺少 registry stream 時拒絕。
- snapshot 多出 registry stream 時拒絕。
- duplicate stream ID 拒絕。
- null stream、錯誤 format、錯誤 algorithm ID 或 version 拒絕。
- 所有 validation 必須完成後才允許 mutation。

Dynamic Elite 設定變動後，舊 snapshot 會因 stream set mismatch 被拒絕，避免將錯誤 actor state 套入不同 runtime topology。

## 25. Restore-time Draw Audit

DeterministicRandom 的 restore 僅更新已驗證的 state 欄位。Registry restore 不會為了校驗而抽樣；unit test 對 master、child 與 Gaussian cache 狀態驗證 drawCount 在 restore 前後沒有隱性增加。

RngSnapshot 也不包含 startup seed-only replay 或 draw-count replay workaround。

## 26. Mixed Random APIs

DeterministicRandomStateTest 對相同 seed 的 java.util.Random 與 DeterministicRandom 交錯執行 nextInt()、bounded nextInt、nextLong、nextBoolean、nextFloat、nextDouble、nextGaussian 與 nextBytes，結果逐次相等。

另有 Gaussian cached state snapshot／restore continuation test，確認 snapshot 發生在 Gaussian pair 已產生但第二個值尚未取用時，suffix 仍與原 stream 相等。

## 27. Fresh-run Parity

既有 constructor 的 random allocation 順序維持：master child 每個仍消耗一次 nextLong，事件 seed transformation 未改變，actor 的 draw API 未被替換成不同語義。

StockMarketModelRngContinuationTest 的相同 seed／clock fixture 比對 price、volume、account fields、非 UUID order fields、非 UUID transaction fields 與 RNG snapshot；fresh prefix 與 continuation suffix 均通過。

## 28. Mid-run Continuation

固定 read-only Clock 下，世界 A 先執行 prefix 並在 POST_SETTLEMENT capture；世界 B 執行相同 prefix 後 restore；兩者再執行相同 suffix。測試同時比對 prefix snapshot、semantic world fingerprint、final snapshot 與 final fingerprint。

五組 mid-run continuation 全部通過：

- 42：500 → capture → continue 1500。
- 1001：500 → capture → continue 1500。
- 20260911：500 → capture → continue 1500。
- 987654：500 → capture → continue 1500。
- 987654：2500 → capture → continue 5000。
- 987654：5000 → capture → continue 10000。

## 29. Formal Seeds

本階段 formal matrix 使用 42、1001、20260911、987654 四個 1500-tick seed，以及 987654 的 2500-to-5000 與 5000-to-10000 continuation case。測試在同一 seed、相同 clock、相同 model configuration 下建立兩個獨立世界，不使用 future state 或 debug truth。

## 30. Long Run

本階段的 RNG continuation long cases 為 seed 987654、capture at tick 2500 後繼續至 5000，以及 capture at tick 5000 後繼續至 10000；兩者都已通過 exact RNG snapshot 與 semantic world fingerprint 比對。

既有 Phase2C／Phase2D 1500、5000、10000 long-run 測試也在最終 regression 通過；那些是 frozen behavior regression evidence，不被重新包裝成 Phase2F.0.1 已完成的完整 Save/Load 或全世界 snapshot。

## 31. Determinism

同 seed、同 config、同 clock 的 DeterministicRandom A/B replay，以及 capture／restore suffix replay，均逐 stream、逐 API、逐語義 world fingerprint 相等。

本階段 determinism 要求是 GOAL／market runtime 在同一 RNG state 下可重現；不是要求 GOAL_SHADOW 與 GOAL_AWARE 的市場路徑 exact parity，也沒有以 startup seed 或 draw count 猜測後續序列。

## 32. Frozen Boundary Regression

本階段沒有修改 cognition、Goal threshold、Tactical、Risk、Execution、OrderIntent、OrderBook matching、AccountLedger ownership、event effect 或 tick ordering。Phase2C、Phase2D、rollback、activation、shadow 與 core integrity tests 維持通過。

最終 Maven regression 為 513 tests、0 failures、0 errors、2 skipped。未發現新增第二個 OrderBook、第二個 writable Account、直接 price mutation、double settlement、negative shares、duplicate source evaluation 或新增 architecture Random draw。

## 33. Remaining Risks

- 本 seam 只保存 gameplay RNG，尚未保存完整 world state；要做完整 Save/Load 仍需另行納入 market、OrderBook、orders、settlement、account、event lifecycle 與其他有序狀態。
- P1-2 Order sequence／FIFO state capture 尚未處理，明確保留給 Phase 2F.0.2。
- 注入非 StatefulRandom 的 legacy StockMarketModel 可以繼續執行，但 continuation API 會拒絕；呼叫端必須顯式使用 seeded/default stateful constructor 才能取得 continuation。
- Java Random 的父類別私有 seed 未透過反射同步；本階段所有 gameplay draw 都走覆寫的 stateful next 路徑，Java serialization／完整 Save/Load 仍是後續議題。
- public initializeSimulation 的重複初始化並非本階段的正式 boundary；若未來將其作為 runtime reset／save-load API，必須先定義 registry clear、actor replacement 與完整世界生命週期。
- Elite actor topology 改變會使既有 snapshot stream set 不相容；這是 strict safety 行為，未提供自動 migration。
- UUID 與 wall-clock metadata 仍未成為 gameplay input；若未來把它們引入 decision、sorting 或 replay，必須重新納入 continuation contract。

## 34. Decision

Code review 未發現 P0 或 P1 implementation defect。已完成的 strict validation、Gaussian state、dynamic registry、legacy guard、lifecycle locking 與 formal continuation tests 足以關閉 P1-RNG-STATE-CAPTURE。

本階段決定：

- ACCEPT_RNG_CONTINUATION
- RNG_CONTINUATION_READY
- 不宣稱 SAVE_LOAD_COMPLETE
- Production defaults、existing actor modes 與既有 domain ownership 維持不變

## 35. Recommended Next

本階段完成後停止，不自動開始後續 phase。

下一個需要明確指令的工作是 Phase 2F.0.2：Order sequence／FIFO state capture。只有在該 phase 另行完成並通過驗證後，才可評估更完整的 Save/Load continuation。

本階段實際新增／修改：

- 新增 production random classes：StatefulRandom、RngStreamState、RngSnapshot、RngSnapshotValidationException、DeterministicRandom、DeterministicRandomRegistry。
- 修改 StockMarketModel、RetailInvestorAI、PersonalAI、MarketBehavior、NoiseTraderAI、MainForceStrategyWithOrderBook、ScenarioEventEngine、AdaptiveBotStrategy、RegimeAwareBotStrategy、EliteBotCoordinator。
- 新增 DeterministicRandomStateTest、DeterministicRandomRegistryTest、StockMarketModelRngContinuationTest。
- 新增 docs/architecture/rng-continuation-v1-contract.md 與本報告。

Git diff summary：本次 Phase2F.0.1 的新增與修改如上；工作樹同時保留先前 Phase2B／2C／2D／2F.0 的既有 dirty changes，因此目前完整 git diff 不應被解讀為全部由本 phase 產生。未執行 reset、clean、checkout 或 restore unrelated files。
