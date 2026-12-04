# ADR：E3B.21 Career Retail Decision-Core Owner

## 狀態

`ADOPTED`。本 ADR 核准新 Career 專屬、revisioned 的 RetailInvestorAI 決策核心 owner-only snapshot。它不構成完整角色續存，也不開啟 all-owner frame 或 Career persistence。

## Context／目前證據

- `StockMarketModel.initializeRetailInvestors()` 建立固定 15 個 exact `RetailInvestorAI`，依序使用 `RetailInvestor1` 至 `RetailInvestor15`，各自有唯一 `UserAccount`；E3B.20 已驗證固定 15-slot 名冊及 E3B.4 account gate 綁定。
- `RetailInvestorAI.makeDecision()`、交易更新與委託管理在 Career admitted model lifecycle 下寫入角色狀態。舊 `restoreContinuationState()` 會 clamp／正規化欄位，舊 snapshot getter 也會過濾或正規化，兩者都不能代表 exact capture。
- 散戶自身的帳戶由 E3B.4 負責；`OrderAgeTracker` 由 E3B.13 負責；actor/profile/adaptive-bot RNG 由 E3B.R1 負責；Kevin／老王的 NamedAgentRuntime Goal state 由 E3B.20 負責；G-06、Lao Wang/Black Shark cognition 及 paired `RegimeAwareBotStrategy` 仍是不同 owner。
- `riskPerTrade` 於 `makeDecision()` 從 model config 套用後供下單 sizing 使用。`retailCfgCache` 雖標示 transient，仍供 `onRealizedPnlDelta()` 與 `tickCooldown()` 讀取其中 `lossCooldownPerLoss`、`minTradeWaitTicks`，因此須保存 presence 與這兩個原值，不保存 config 物件 alias。
- `buyThreshold`、`sellThreshold`、`profile`、`riskFactor`、`marketOrderBias`、`fokBias`、`smaWeight`、`rsiWeight`、`volatilityWeight`、`maxOffsetRatio` 由 constructor 初始化且後續參與決策；capture 必須保存現值，不得重算或再次消耗 RNG。
- `PersonalAI` 雖繼承 `RetailInvestorAI`，Career 玩家以獨立 `userInvestor` 建立且不屬於 15-slot `retailInvestors` 名冊；本 owner 必須拒絕把玩家 base state 混入散戶清冊。

## 決策

1. 新增 `CAREER_RETAIL_CORE/PRIMARY` owner，revision 1，固定 15 slots，狀態標示 `PRESENT`、`UNKNOWN_UNPROVEN`、`INCOMPLETE`。固定順序為 `RETAIL_INVESTOR:1..15`，每槽同時記錄 `RetailInvestorN` 與 `ACCOUNT:RETAIL_INVESTOR:N` 的穩定身分引用。
2. 每槽 exact raw state 保存：
   - `careerProfileRandomTransferred`、`buyThreshold`、`sellThreshold`、`ignoreThreshold`。
   - profile 穩定名稱（enum `name()`，不使用 ordinal）、`riskFactor`、`marketOrderBias`、`fokBias`、`smaWeight`、`rsiWeight`、`volatilityWeight`、`maxOffsetRatio`。
   - `stopLossPrice`／`takeProfitPrice` 的 null/present 與原值、`averageCostPrice`、`realizedPnl`、`consecutiveLosses`、`lastTradeStep`、`cooldownSteps`、`peakPriceSinceEntry`。
   - `orderCancelCounter`、完整原始 `botOrderTicks` map（含 stale entry；不得以 OrderBook active orders 修復、過濾或相對化）。
   - `riskPerTrade`、`retailCfgCache` 是否存在，以及存在時的原始 `lossCooldownPerLoss`、`minTradeWaitTicks`。不保存 config object reference。
3. 驗證 exact actor/model/account 綁定、15-slot 順序、account gate 成員及 account identity 唯一性；任何缺槽、重複、錯綁、permit 過期或捕捉過程狀態變動皆 fail closed。
4. capture 沿用 trusted root → model lifecycle/quiescent boundary；使用專屬 root private-constructor one-use permit 及每個 actor 的 model-private、slot/thread/model 綁定 child permit。Root 在 `finally` 撤銷 permit。不得擴權重用 NamedAgentRuntime permit。
5. capture 只做 detached copy，不執行決策、callback、observer、RNG、I/O 或 mutation；不新增鎖序，也不取得 OrderBook/account-exclusive lock。若完整 writer source crosswalk 顯示存在未由既有 model lifecycle 序列化的 Career writer，停止並重開決策。
6. `initialCash` 是建構後唯讀且目前只供展示；`botExecutionStatus` 是診斷／呈現資料；兩者不屬決策核心。Account、market references、random streams、OrderAgeTracker、paired BotStrategy、PersonalAI player base state 均由其他 owner 負責或仍 pending。
7. DTO 維持 owner-only；不得接 all-owner frame、restore、save/load/publish 或更改 `CareerStorageCapability.UNSUPPORTED`。

## 替代方案與取捨

- 不沿用舊 restore/snapshot getter，因其會 clamp、轉換 sentinel、過濾 map entry，無法保持精確原值。
- 不依 trader ID/profile hash 重算 constructor 決策值，避免未來程式改動或 RNG 拓樸變化造成 silent divergence。
- 不合併 `BotStrategyContinuationState`、帳戶、RNG、OrderAge 或 named Goal runtime，避免重複 owner 和 restore 競爭。
- 代價是明確保存 constructor 決策輸入與 cooldown cache 原值；這使未來 continuation 能以版本化 owner 明確判斷缺漏，而不是從新版本設定推測舊狀態。

## 遷移／相容性

此階段只新增 immutable owner snapshot/capture seam，沒有已發布 Career bytes，無需 storage migration。Legacy、Sandbox、舊 Career entry path、V1/V2 bytes、既有 writers 與 gameplay 不變。所有 15 slots 綁定現有 E3B.4 participant/account identity；新舊 owner 仍不能合成完整 continuation。

## 回退與重開條件

- 回退時只移除本 owner snapshot、capture permits/seam 與 Phase 文件；不可改動既有 gameplay、其他 owner、V1/V2 或使用者 dirty work。若未來 owner frame依賴 revision 1，必須標 coverage incomplete 並拒絕 capture，不得補預設值。
- 新增 mutable decision field、出現 lifecycle 外 writer、Actor/account roster 變更、異步 writer、需要新鎖序、cache 讀取欄位變更、capture alias 外洩，或要加入 restore/publish 時，重開本 ADR；若改變跨 owner contract，再重開 E3B 核心 ADR。

## 後續限制

E3B.21 只新增 15-slot RetailInvestorAI owner-only snapshot。所有其他 NPC owners、玩家 PersonalAI base state、all-owner frame、E3C durable restore/persistence 與 E4 多日玩法仍未完成；Career storage 維持 `UNSUPPORTED`。
