# Phase 3B.10 E3A.7 — G-06 tick mutation admission

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_G06_TICK_MUTATION_ADMISSION` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## 目標

讓 Career 的 G-06 匿名活動觀察與注意度效果消耗只能在模型已接納的交易 tick 中改變 actor-local cognition state。

## 範圍內

- `StockMarketModel` 對 `AnonymousPlayerActivityRuntime.observe()` 的唯一生產呼叫點。
- G-06 pending effect 在 intent 執行前的模型 callback。
- 共用 tick-admission assertion 名稱與以上 consumer 接線。
- Career continuation owner inventory 與 Gap 2.94。

## 範圍外

- G-06 規則、參數、候選分群、信心、衰減或下單效果數值。
- 新增 runtime getter、設定 setter、Career query、測試 snapshot continuation 或 save/load DTO。
- 公開活動 journal 的保留容量／完整性契約。
- E3B exact continuation、Career persistence、原生 UI。

## 架構決策與依賴

- [G-06 anonymous trace ADR](../architecture/adr-player-anonymous-trace-attribution-3b8e.md)
- [Career E3A persistence/capture ADR](../architecture/adr-career-persistence-e3a.md)
- Career mutable owner state 必須在共享 TICK admission 與 model lifecycle boundary 內更新；Career 對外 persistence 仍 fail closed。

## 受影響模組、檔案與契約

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件

契約變更：fixed Career route 對模型內 G-06 observation／effect-consumption entry point，在非目前交易 tick 的呼叫會先拒絕，不會改變候選、attention 或 pending effect。一般模式不改變。

## 驗收條件

1. Career G-06 `observe()` consumer 在呼叫 runtime 前要求 active TICK receipt。
2. Career `applyLaoWangAnonymousAttention()` 在消耗 pending effect 前要求相同 active TICK receipt。
3. Assertion 驗證 lifecycle lock、current-thread receipt、receipt registry、phase/day 與可交易且未暫停狀態；一般模式維持既有 no-op。
4. Production callsite scan 確認所有 model-owned G-06 mutations 僅由已 admission 的 tick decision path 呼叫，且沒有 runtime getter/setter 生產 alias。
5. Production compile 與獨立 source review 通過；未執行動態拒絕／狀態不變測試須明列為殘餘風險。
6. G-06 exact continuation 仍 `PENDING`；本 Phase 不開啟 Career capture、save/load 或 publish。

## 驗證策略與殘餘風險

- 執行 production compile、窄範圍 caller scan、diff/文件檢查與獨立 review。
- 動態呼叫非 TICK 路徑後確認 state 不變、正常 Career tick 行為與 Legacy/Sandbox parity 未在此 Phase 驗證。

## 實作與驗收結果

- AC 1–4：**PASS（source）** — Career observer 與 pending-effect mutation 都在 runtime 狀態變更前呼叫共用 TICK admission assertion。source scan 確認唯一 production `observe()` 位於 `executeRetailInvestorDecisions()`，且該方法唯一呼叫在已建立 Career TICK receipt 的 tick 路徑；沒有 production runtime getter/setter alias。
- AC 5：**PASS** — `mvn -q -DskipTests compile` 通過。獨立 Reviewer 複審 PASS，無未解 P0–P3；exception 訊息與 assertion 文件已修正為涵蓋一般 model mutation 的措辭。
- AC 6：**PASS** — 沒有新增或執行測試。Career 非 TICK 拒絕、拒絕前後 state 不變、正常 Career tick 與 Legacy／Sandbox parity 尚未動態驗證。
- AC 7：**PASS** — G-06 exact continuation、Career capture/save/load/publish 維持關閉；E3A AC5 仍未完成。

Reviewer 另確認 G-06 測試透過 reflection 讀取 runtime 的 fixture 使用 `NEW_PRODUCTION`，不是 Career production alias，也不是 Career admission 的動態證據。

## 風險與回復

- 若任何合法 G-06 production caller 不在 admitted TICK path，Career 該呼叫將改為拒絕；發現此情況時先修正 owner admission，不得移除此 guard。
- 回復時只還原 assertion rename 與兩處 G-06 assertion callsites；保持 model-private owner alias 邊界及 Career persistence fail-closed。

## Open Questions

沒有待決玩法數值。E3B 必須先定義完整 G-06／public activity journal exact continuation DTO 與版本，再考慮 Career persistence。

## Implementer Boundary

只修改本 Phase 指定的 `StockMarketModel` tick-admission helper/callsites 與三份文件。不得修改 `AnonymousPlayerActivityRuntime` 算法或欄位、test source、G-06 調參、UI 或 persistence wire。
