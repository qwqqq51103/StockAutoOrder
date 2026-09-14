# Phase 2B.1 — Kevin Goal Path Hardening / Long-run Validation / Activation Decision

日期：2026-09-11  
目前分支：`codex/phase1-gameplay-spec`  
驗證範圍：Kevin-only Goal → Strategy → OrderIntent vertical slice。  
本階段沒有開始 Phase 2C，也沒有把 Goal 診斷資料接到公開 UI、Competition Intelligence、Market Intelligence、持久化或存檔。

## 1. Baseline

Phase 2B 已完成 Kevin 的最小垂直切片，預設旗標仍為關閉：

- 只有命名 actor Kevin 走 Goal 路徑；其他 RetailInvestorAI 沿用既有流程。
- 路徑為 `Goal → LegacyRetailExecutionStrategy → ExecutionProposal / OrderIntent → 既有風控與 OrderBook → 既有結算帳戶 → 結算後 Goal progress`。
- `OrderBook`、`UserAccount`、`AccountLedger`、交易結算與公開 TraderSnapshot 仍是既有單一真實來源。
- Phase 2B 原有 200 tick integration test，尚不足以證明長時間運作、阻擋率、停滯與風險恢復。
- 本階段保留 `StockMarketModel` 的 Kevin migration flag default `false`；沒有以測試通過為理由強制開啟。

前一階段工作樹本來就包含 Phase 1／Phase 2B 的未提交變更；本報告只記錄本階段新增的驗證與 hardening，未回復或清理使用者既有修改。

## 2. Diagnostics Added

新增的 runtime-only diagnostics 位於：

- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnostics.java`
- `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnosticsSnapshot.java`
- `StockMainAction/src/test/java/StockMainAction/model/KevinGoalLongRunValidationTest.java`

診斷觀察既有結果，不參與決策、不新增 random draw、不建立第二個帳戶或第二套撮合。收集內容包括：

- Goal lifecycle：建立、BUILD／REDUCE、完成、abort、pause、resume、failed、方向轉換、Goal duration。
- 決策與執行：BUY／SELL／HOLD、normal directional denominator、`BLOCKED_BY_GOAL`、allowed proposal／intent、risk override、提交、拒單、取消、立即成交、partial fill、submitted tick、fill tick。
- 市場與帳務：Kevin 成交、買賣量、全市場成交／量／價格區間、結束資金／持股／資產、peak assets、drawdown。
- 停滯與風險：active no-progress window、dead／stalled warning、pause condition、resolved check、恢復延遲、paused-at-end。

防止長時間 session 的 runtime 資料無限制成長：

- `KevinGoalCoordinator` 的 Goal history 上限為 512 筆。
- 未成交 Kevin 限價單的診斷追蹤 ID 上限為 4096 筆。
- 以上都是記憶體內驗證資料，不是 persistence、save/load、DB 或 `TradingDayState`。

`ExecutionProposal` 額外保留來源 `BotDecision.Action`，讓 diagnostics 能區分原始 BUY／SELL／HOLD 與 Goal blocking／risk override，不改變 proposal 的執行結果。

## 3. Long-run Method

測試檔：`StockMainAction/src/test/java/StockMainAction/model/KevinGoalLongRunValidationTest.java`。

方法：

1. 每個 tick 使用固定一秒的 `TickClock`，避免牆上時間影響結果。
2. 使用固定 seeds `42`、`1001`、`20260911`、`987654`，各執行 1500 ticks。
3. 再以 seed `987654` 執行 5000 ticks。
4. 每 tick 等待 Swing EDT 排空後，檢查既有市場庫存、帳戶資金、持股、open order 數值。
5. 每 tick 比對 Kevin `decisionCycleCount` 增量，禁止同一 tick 產生兩次 strategy cycle。
6. 比對 Goal history，禁止不同 Goal 在同一 tick 出現「前一個完成、下一個建立」的交叉執行。
7. 以相同 seed `42` 執行 migration OFF／ON，提供 Legacy 與 Goal path 的數值對照；不要求兩者完全相等，因為 Kevin 行為與市場回饋本來就會不同。

Block rate 定義為：

`blockedByGoalDecisions / normalDirectionalDecisions`

其中 normal directional 只包含一般 BUY／SELL 決策；HOLD 與 RISK_OVERRIDE 不放入分母。

判定門檻：

- Churn：`≤ 1` 次相反方向轉換／100 ticks 為 GREEN；`>1` 為 REVIEW；`>3` 或出現週期性震盪為 HIGH。
- Block rate：`<20%` 為 GREEN；`20–40%` 為 REVIEW；`>40%` 為 HIGH。
- Dead／stalled：active no-progress 超過 300 ticks 才警告；risk-paused 的 ticks 不算進 active no-progress。
- Risk recovery：風險條件已解除後仍長時間保持 PAUSED 才算恢復異常；單純「風險條件一直未解除」不誤判為 recovery lag。

## 4. 1500 Tick Results

| seed | goals / build / reduce | completed / aborted / paused / resumed / failed | b2r / r2b | max Goal / avg completed | strategy cycles | block rate | max active no-progress | market tx / volume | end state |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|:---|
| 42 | 14 / 5 / 9 | 11 / 2 / 21 / 21 / 0 | 2 / 2 | 252 / 61.64 | 1110 | 160/255 = 62.75% | 62 | 7764 / 1,341,744 | ACTIVE |
| 1001 | 16 / 8 / 8 | 9 / 6 / 4 / 2 / 0 | 7 / 7 | 812 / 13.33 | 349 | 37/94 = 39.36% | 48 | 7526 / 1,710,968 | PAUSED |
| 20260911 | 16 / 5 / 11 | 13 / 2 / 11 / 11 / 0 | 3 / 2 | 553 / 80.15 | 957 | 140/195 = 71.79% | 94 | 6581 / 1,780,790 | ACTIVE |
| 987654 | 25 / 9 / 16 | 21 / 3 / 15 / 13 / 0 | 6 / 6 | 370 / 40.71 | 1048 | 156/270 = 57.78% | 152 | 6872 / 1,617,542 | PAUSED |

所有 1500 tick run：

- Goal 都有建立與 strategy cycle；`failed=0`。
- `dead=0`、`stalled=0`。
- `maxCyclesInOneTick=1`，沒有 double execution。
- Goal history 分別為 83、53、69、102，低於 512 上限。

## 5. 5000 Tick Result

seed `987654`、Kevin migration ON：

| 項目 | 結果 |
|:---|---:|
| goals / build / reduce | 36 / 13 / 23 |
| completed / aborted / paused / resumed / failed | 29 / 6 / 20 / 18 / 0 |
| BUILD→REDUCE / REDUCE→BUILD | 8 / 8 |
| longest Goal / average completed Goal | 1663 / 93.72 ticks |
| decision ticks / strategy cycles | 5000 / 1410 |
| BUY / SELL / HOLD | 212 / 142 / 4646 |
| normal directional / blocked | 334 / 198 |
| block rate | 198/334 = 59.28% |
| allowed proposals / intents | 136 / 136 |
| risk override | 20 |
| attempts / submitted / rejected / cancelled | 156 / 153 / 3 / 118 |
| immediate fills / partial fills | 16 / 2 |
| submitted ticks / fill ticks | 153 / 98 |
| market transactions / volume | 21,165 / 4,720,478 |
| market min / max / ending price | 7.42 / 30.40 / 9.69 |
| ending total cash / shares / assets | 5,054,637.43 / 7,409 / 5,126,430.64 |
| peak assets / max drawdown | 5,279,152.78 / 3.10% |
| max active no-progress / end no-progress | 152 / 0 |
| dead / stalled warnings | 0 / 0 |
| Goal history | 145 / 512 |
| ending Goal state | PAUSED |

5000 tick 未發現 history 爆量、strategy cycle 超過 tick 數、double execution、帳務負值或市場停止成交。

## 6. Goal Churn Analysis

以 `(BUILD→REDUCE + REDUCE→BUILD) / ticks × 100` 計算相反方向轉換／100 ticks：

| seed / ticks | opposite transitions | churn / 100 ticks | 判定 |
|:---|---:|---:|:---|
| 42 / 1500 | 4 | 0.27 | GREEN |
| 1001 / 1500 | 14 | 0.93 | GREEN |
| 20260911 / 1500 | 5 | 0.33 | GREEN |
| 987654 / 1500 | 12 | 0.80 | GREEN |
| 987654 / 5000 | 16 | 0.32 | GREEN |

本套 fixed-seed trace 沒有出現超過 3／100 ticks 的方向震盪，也沒有觀察到規律性 BUILD↔REDUCE 週期。Churn 因此不是目前阻止啟用的原因。

## 7. Goal Blocking Analysis

結果如下：

- seed 42：62.75%，HIGH。
- seed 1001：39.36%，REVIEW。
- seed 20260911：71.79%，HIGH。
- seed 987654／1500：57.78%，HIGH。
- seed 987654／5000：59.28%，HIGH。

4 組 1500 tick 中有 3 組 HIGH，5000 tick 仍為 HIGH。這些數字是以 `BLOCKED_BY_GOAL` proposal disposition 計算，未把 risk override 混入，因此不是分母誤算。

目前觀察到的原因是 Goal compatibility boundary 會阻擋仍在進行中的 Goal 與其方向不一致的普通 legacy BUY／SELL；這個行為符合 Phase 2B 的保守相容策略，但在目前 Legacy strategy 輸出分布下，會使一般方向決策大量無法形成 intent。它不是撮合或帳務錯誤，但已經是玩法／代理反應性上的 activation blocker。

本階段不放寬 blocking 規則，因為那會改變 Goal 與 Legacy strategy 的責任邊界，應留給後續玩法設計與 Phase 2C 決策。

## 8. Goal Completion / Stall Analysis

健康結果：

- 1500 與 5000 tick 的 `failed=0`。
- 所有 run 都有完成 Goal；5000 tick 完成 29 個。
- active no-progress 最大值為 48、62、94、152；均未超過 300 tick 警戒線。
- dead／stalled warnings 所有 run 均為 0。
- 5000 tick 的 longest Goal 為 1663 ticks，但其中包含長時間 PAUSED；Goal 總 duration 不直接等於 active stall，因此未把它誤判為 dead Goal。
- Goal history 在 5000 tick 為 145 筆，並由 512 筆上限提供長 session 保護。

本階段曾發現一個 diagnostics false positive：初版把 PAUSED 的日曆時間算進 active no-progress，導致 5000 tick 出現 `dead=1`、`stalled=2`、最大 no-progress 約 1646 tick。追蹤後確認 Goal 本身是在風險暫停，不是「active 且無進展」。修正為 resume 時重設 active no-progress window，並要求 dead 同時符合 progress=0 與 allowed proposal=0；重跑後變為 `dead=0`、`stalled=0`、最大 active no-progress=152。這是 diagnostics 正確性修正，不是掩蓋 gameplay failure。

同一 tick 的 Goal lifecycle 也已驗證：允許同一 Goal 在結算後完成，但不允許不同 Goal 在同一 tick 交叉完成／建立；所有長跑均通過。

## 9. Risk Pause Analysis

| seed / ticks | pause count | pause condition checks / resolved checks | resumed | resolved→resume max lag | longest pause | paused at end / end paused ticks |
|:---|---:|---:|---:|---:|---:|:---|
| 42 / 1500 | 21 | 391 / 21 | 21 | 0 | 94 | no / 0 |
| 1001 / 1500 | 4 | 1144 / 2 | 2 | 0 | 757 | yes / 334 |
| 20260911 / 1500 | 11 | 544 / 11 | 11 | 0 | 361 | no / 0 |
| 987654 / 1500 | 15 | 435 / 13 | 13 | 0 | 117 | yes / 30 |
| 987654 / 5000 | 20 | 3573 / 18 | 18 | 0 | 1489 | yes / 1582 |

恢復 predicate 本身是健康的：所有已觀察到「風險條件已解除」的 checks，都在同一決策 tick resume，沒有 resolved-but-still-paused 的延遲。`resolvedAtEnd=false` 也確認結束時不是「條件已解除卻沒恢復」。

但 rollout 風險仍存在：部分 run 的風險條件長時間沒有解除，導致 Goal 在結束時仍為 PAUSED；5000 tick 的 longest pause 為 1489 ticks、結束時 PAUSED 1582 ticks。這不是 recovery deadlock，卻會使 Kevin 在一局中長時間不具備正常行動能力，故整體風險判定為 ISSUE，不適合預設開啟。

## 10. Legacy vs Goal Comparison

相同 seed `42`、1500 ticks：

| 指標 | Legacy OFF | Goal ON | 差異解讀 |
|:---|---:|---:|:---|
| market transactions | 7,743 | 7,764 | 市場仍持續成交，非精確等值 |
| market volume | 1,374,849 | 1,341,744 | Kevin 行為改變市場供需後的自然差異 |
| ending price | 22.85 | 26.60 | 市場回饋差異，不視為錯誤 |
| other retail limit fills | 692 | 668 | 其他 Retail actor 仍有成交，未被移除 |

這個對照的用途是找架構異常，不是要求 ON／OFF 的市場結果相等。沒有觀察到 ON 導致其他 actor 停止成交、市場無成交、價格 NaN／非正值或交易引擎崩潰。

## 11. Market / Accounting Integrity

每個長跑 tick 都檢查：

- `calculateMarketInventory()` 等於初始 inventory。
- 所有 TraderSnapshot 的 available／frozen cash 與 stocks 非負。
- 全市場 total cash（available + frozen）與初始值差異不超過 `$0.01`。
- 所有 open order volume 為正，price 為 finite 且大於 0。
- 市場交易數、成交量、最低／最高／結束價格均為有效值。

長跑市場範圍：

| seed / ticks | min price | max price | ending price | transactions | volume |
|:---|---:|---:|---:|---:|---:|
| 42 / 1500 | 9.98 | 50.70 | 26.60 | 7,764 | 1,341,744 |
| 1001 / 1500 | 8.43 | 24.85 | 13.65 | 7,526 | 1,710,968 |
| 20260911 / 1500 | 7.60 | 24.70 | 24.65 | 6,581 | 1,780,790 |
| 987654 / 1500 | 8.91 | 30.40 | 16.35 | 6,872 | 1,617,542 |
| 987654 / 5000 | 7.42 | 30.40 | 9.69 | 21,165 | 4,720,478 |

Kevin 財務結果也保持有限且可解釋：

| seed / ticks | ending total cash | shares | assets | peak assets | max drawdown |
|:---|---:|---:|---:|---:|---:|
| 42 / 1500 | 5,066,850.90 | 4,920 | 5,197,722.90 | 5,285,773.70 | 1.97% |
| 1001 / 1500 | 4,851,081.15 | 8,289 | 4,964,226.00 | 5,059,865.45 | 2.47% |
| 20260911 / 1500 | 4,995,820.65 | 9,170 | 5,221,861.15 | 5,221,861.15 | 2.12% |
| 987654 / 1500 | 5,042,846.93 | 6,836 | 5,154,615.53 | 5,251,572.48 | 1.96% |
| 987654 / 5000 | 5,054,637.43 | 7,409 | 5,126,430.64 | 5,279,152.78 | 3.10% |

診斷的 Kevin transaction／volume 也都有正值；沒有建立第二本帳或從既有帳戶旁路扣款。

## 12. RNG / Other Actor Integrity

- Diagnostics 只讀取已產生的 proposal、execution result、transaction、account snapshot、OrderBook membership；沒有新增 random draw。
- Kevin 仍由既有命名 actor 綁定；沒有把其他 Retail actor 遷移到 Goal path。
- 相同 seed 的 OFF／ON 對照中，其他零售仍有 692／668 筆限價成交，市場總成交持續存在。
- ON／OFF 結果不可能逐數字相同，因為 Kevin 本身提交的訂單會改變市場供需與後續 random consumption 的可見結果；本次以「無崩潰、無 NaN、其他 actor 仍運作、成交流仍存在」作為架構健康證據。
- 沒有修改 `OrderBook`、`UserAccount`、`AccountLedger`、`MainForceStrategyWithOrderBook`、`InstitutionalTraderAI`、`MarketBehavior`、`NoiseTraderAI` 或 `ScenarioEventEngine`。

## 13. Issues Found

### ISSUE-1：Goal block rate 過高

3/4 組 1500 tick 與 5000 tick 都超過 40%；長跑 seed987654 為 59.28%。這會造成 Goal path 的實際行動密度偏低。它是玩法與相容策略問題，不是帳務／撮合 correctness failure。

### ISSUE-2：未解除的 risk pause 可能持續很久

已解除的風險條件恢復沒有延遲，但風險條件本身可能持續，造成 1001／1500 與 987654／5000 在結束時 PAUSED，最長 pause 分別為 757 與 1489 ticks。這是啟用風險，應在後續玩法設計中處理 pause policy、保護條件或替代行動。

### ISSUE-3：初版 diagnostics 把 PAUSED 誤算為 active stall

已定位並修正為 active window 計算問題；重跑證明修正後 dead／stalled 均為 0。此項不再是未解問題。

未發現：market/account invariant failure、OrderBook 負值、double strategy execution、Goal cross-tick lifecycle violation、RNG 額外消耗、其他 actor 遷移或市場 deadlock。

## 14. Hardening Changes

本階段採 evidence → root cause → minimal fix → re-run：

1. 先用 fixed-seed long run 發現 diagnostics 的 pause／stall false positive。
2. 確認 root cause 是把 PAUSED calendar duration 納入 active no-progress window。
3. 只調整 diagnostics 的 active window：Goal resume 時重新開始 active no-progress；dead 判定保留 progress=0 且 allowed proposal=0 條件。
4. 為 ExecutionProposal 保留來源 action，讓 diagnostics 的方向分母可驗證。
5. 增加 bounded runtime Goal history（512）與 bounded limit-order ID tracking（4096）。
6. 增加 `KevinGoalLongRunValidationTest`，涵蓋 4×1500、1×5000、OFF／ON 對照、帳務／庫存／OrderBook、double execution 與 cross-Goal lifecycle。
7. 修正後重新執行長跑與完整 Maven regression；結果一致通過。

沒有為降低 block rate 而放寬 Goal compatibility，也沒有為縮短 pause 而改動風控、撮合或帳戶核心。

## 15. Default Flag Decision

決策：`KEEP_DEFAULT_OFF`。

理由：

- 技術 correctness 通過，但 Goal block rate 的長跑結果為 39.36%～71.79%，5000 tick 為 59.28%，超過可接受的 GREEN 門檻。
- risk recovery mechanism 本身沒有 lag，但長時間未解除的 pause 造成多組 run 以 PAUSED 結束。
- Churn、market/account invariants、RNG hygiene 與其他 actor stability 均不是 blocker。

因此不把 `kevinGoalStrategyMigrationEnabled` 的 default 改成 true。需要試玩時仍可透過既有測試／受控旗標開啟，以便後續調整 Goal policy 與 block／pause 設計。

## 16. Final Test Result

執行結果：

- `mvn -q -DskipTests compile`：PASS。
- `mvn -q -Dtest=KevinGoalLongRunValidationTest test`：PASS；3 tests、0 failures、0 errors、0 skipped，內含 4×1500、1×5000 與 OFF／ON comparison。
- `mvn -q test`：PASS；273 tests、0 failures、0 errors、2 skipped。
- `git diff --check`：PASS；只有既有工作樹的 LF→CRLF warning，沒有 whitespace error。

## 17. Git Diff Summary

本階段相關檔案：

- 新增 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnostics.java`。
- 新增 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalDiagnosticsSnapshot.java`。
- 新增 `StockMainAction/src/test/java/StockMainAction/model/KevinGoalLongRunValidationTest.java`。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/agent/KevinGoalCoordinator.java`，加入 diagnostics hooks 與 512 筆 history 上限。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`，觀察既有結算／帳戶／OrderBook 結果。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/strategy/ExecutionProposal.java` 與 `LegacyRetailExecutionStrategy.java`，保留來源 action metadata。
- 新增本報告：`docs/implementation/phase-2b1-kevin-goal-hardening-report.md`。

工作樹中原本存在的 Phase 1／Phase 2B 修改仍予以保留；本階段沒有回復、移動或清理無關檔案。沒有修改公開 UI、Competition tracker 的資料契約、Market Intelligence 或持久化結構。

## 18. Remaining Risks

- 高 block rate 會使 Kevin 的 Goal 行動密度偏低，可能造成玩家感受到「知道方向但不下單」。
- 長時間 risk pause 會讓 Goal 在一局後段缺乏行動；目前恢復條件的 lag 沒問題，但 pause policy 尚未達到可預設啟用的體驗標準。
- 本次 OFF／ON 只提供 seed42 的精確數值對照；因市場回饋與隨機路徑會改變，不能把它解讀為所有 actor 的逐筆 RNG 等價證明。
- 取消單是以已接受且追蹤的 Kevin 限價單 ID 與後續 OrderBook membership 推斷，屬 validation metric，不改變實際取消流程。
- 尚未進行正式遊戲企劃層的數值調整、玩家教學、UI 呈現或多局平衡分析；這些不屬於本 Phase 2B.1 的 activation gate 修正。

## 19. Phase 2C Readiness

判定：`NO`，不開始 Phase 2C。

Phase 2B.1 已證明垂直切片可長時間執行且核心資料完整性穩定，但在進入下一階段前，仍需先由玩法企劃決定：

1. Goal compatibility block 的可接受比例與允許的替代行動。
2. risk pause 的最長可接受時間、條件解除策略與玩家可理解性。
3. 是否要把 Goal／Strategy 行為轉成正式遊戲規則，而不是只作受控 migration flag。

在上述門檻未定義並重新驗證前，Kevin Goal path 維持受控開啟、default OFF；其他 Retail actor 不遷移。
