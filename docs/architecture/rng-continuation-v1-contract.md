# RNG Continuation V1 Contract

## 1. 目的與範圍

本合約定義 `StockMainAction` Phase 2F.0.1 的 gameplay RNG continuation seam。它只保存與還原模擬中實際參與玩法決策的隨機串流狀態，供未來完整 Save/Load 使用；本階段不宣稱完整世界狀態 persistence。

本合約不改變 `OrderBook` 撮合、`UserAccount`／`AccountLedger` 帳務、事件效果、tick 順序、Goal、Tactical、Risk、Execution 或 OrderIntent 語意。RNG 還原只能在既有 POST_SETTLEMENT logical boundary 使用。

## 2. State ownership

- `StockMarketModel` 擁有一個 `DeterministicRandomRegistry`，負責登錄、排序、捕捉與嚴格套用所有 model-owned gameplay streams。
- `rng.market.master` 負責市場層的 opportunity allocation 與 child seed allocation。
- 每個 actor 的決策隨機性由該 actor 自己持有的 stream 負責；Institutional 的 decision source 與 legacy cadence 共用同一條 actor stream，不重複登錄。
- Retail profile 與 AdaptiveBot 是兩個不同的 deterministic stream：profile stream 只在初始化期間消耗，AdaptiveBot stream 是 runtime gameplay stream。
- Elite fallback 是可選的 actor-owned stream；`configureEliteBots` 會在設定邊界以 stable ID 加入或移除，不建立第二個 Trader 或 Account。

## 3. Stream identity

Stream ID 是持久化契約的一部分，不可依物件 hash、記憶體位址、UUID 或啟動順序臨時產生。預設模擬的 canonical IDs 為：

```text
rng.market.master
rng.event.scenario
rng.actor.main_force
rng.actor.market_maker.1 .. rng.actor.market_maker.5
rng.actor.retail_investor.1 .. rng.actor.retail_investor.15
rng.actor.retail_investor.1.profile .. rng.actor.retail_investor.15.profile
rng.actor.retail_investor.1.adaptive_bot .. rng.actor.retail_investor.15.adaptive_bot
rng.actor.institutional.foreign.1 .. rng.actor.institutional.foreign.2
rng.actor.institutional.investment_trust.1 .. rng.actor.institutional.investment_trust.2
rng.actor.institutional.dealer.1 .. rng.actor.institutional.dealer.3
rng.actor.personal
rng.actor.personal.profile
rng.actor.noise.1 .. rng.actor.noise.8
```

Elite fallback 使用 `rng.actor.elite_bot.1` 至 `rng.actor.elite_bot.3`，只在該 fallback 被配置時存在。Registry 以 ID 的 lexicographic order 作為 canonical snapshot order。

## 4. Algorithm contract

`DeterministicRandom` 實作 Java 17 `java.util.Random` 相容的 48-bit LCG：

```text
algorithmId      = JAVA_RANDOM_LCG_48
algorithmVersion = 1
state             = (seed XOR 0x5DEECE66D) AND ((1 << 48) - 1)
next              = (state * 0x5DEECE66D + 0xB) AND ((1 << 48) - 1)
```

所有 inherited `nextInt`、bounded `nextInt`、`nextLong`、`nextBoolean`、`nextFloat`、`nextDouble`、`nextBytes` 仍經由 overridable `next(int)`。Gaussian 使用相同 Java Random 的 polar method，並將 cached Gaussian value 一併保存。未使用 reflection 讀取 `java.util.Random` 的 private seed。

## 5. Snapshot data

`RngStreamState` 是 immutable pure data，包含：

- `streamId`
- `algorithmId`
- `algorithmVersion`
- 48-bit LCG current state
- Gaussian cache 是否存在與 cached value
- underlying `next(int)` draw count

`RngSnapshot` 只包含 format version 與 immutable stream state list。它不是 market、OrderBook、Account、Goal、event lifecycle 或 UI snapshot。

## 6. Capture / restore protocol

1. 在一個 tick 完成撮合、結算、既有 post-settlement hooks 與市場分析更新後，呼叫 `StockMarketModel.captureAllRngStates()`。
2. Capture 只讀 stream state，不呼叫任何 random API，也不推進 tick、clock 或事件。
3. Restore 先檢查 snapshot format、duplicate ID、missing ID、extra ID、algorithm ID、algorithm version 與每一條 state range。
4. 所有 stream 都通過 validation 後，才依 canonical registry order 呼叫 restore；任何 validation 失敗都不得改動任何 stream。
5. 本 seam 只還原 RNG；呼叫者仍須由未來的 full Save/Load phase 還原整個 world prefix，不能只還原 RNG 後宣稱世界可繼續。

## 7. Compatibility

`StockMarketModel(long, Clock)` 與預設 constructor 使用 project-owned deterministic master，因此相同 seed/config 的 fresh run 保留原 Java Random sequence。`StockMarketModel(Random, Clock)` 保留既有相容入口；若呼叫者傳入未實作 `StatefulRandom` 的 legacy Random，該外部 master 不會被假裝成可捕捉 state，model 仍可照既有方式執行，但 RNG continuation 的 capture／restore／registry diagnostics 會明確拒絕，避免回傳缺少 master 的不完整 snapshot。未來若要讓任意 injected Random 成為可持久化來源，必須另開 contract，不得以 reflection 或 draw-count 推測補救。

## 8. Boundary and safety invariants

- 不新增第二個 matcher、Account、Portfolio 或 Trader。
- 價格仍只能因 `OrderBook` 實際成交改變。
- capture／restore 不建立 Order、Trade、OrderIntent，也不改帳務或掛單。
- UUID Order/Trade identifiers 仍是 non-gameplay identity metadata；不進入 RNG snapshot。
- UI 不讀取 raw RNG state；這是 runtime/debug/test boundary。
- `System.nanoTime()` 只保留在 Elite API request throttle，不作 gameplay RNG state，也不納入該 seam 的 stream。
- registry 不允許同一個 stream object 以兩個 ID 登錄，避免 state ownership alias。

## 9. Rollback / future migration

本 seam 可由 caller 在受控 boundary 停用或忽略，不改 production default。下一階段若要做完整 persistence，必須在本合約之上增加 world state、OrderBook、AccountLedger、event state、actor mutable state 與 versioned migration；不得把 `RngSnapshot` 擴張成含糊的全局 truth object。
