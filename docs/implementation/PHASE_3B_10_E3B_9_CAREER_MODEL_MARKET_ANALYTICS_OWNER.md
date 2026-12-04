# Phase 3B.10 E3B.9 — Career Model Market Analytics Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_9_CAREER_MODEL_MARKET_ANALYTICS_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

為 `StockMarketModel` 私有市場分析狀態新增 revision 1 Career owner snapshot，在同一 model lifecycle cut 保存 `MarketAnalyzer`、`TechnicalIndicatorsCalculator`、`CandlePatternTracker`、Career fresh MACD/K sample provenance，以及供 NPC 使用的 last-known MACD/K cache。

這是 bounded owner copy，不代表完整市場歷史、all-owner frame 或 Career persistence 已完成。

## In Scope

- Owner kind `CAREER_MODEL_MARKET_ANALYTICS`、stable instance `PRIMARY`、revision 1。
- Capture identity：Career ID、generation、day、phase、completed trading ticks、phase epoch、simulation tick、symbol。
- `MarketAnalyzer.State` 完整欄位：週期與容量、價格／成交價／成交量 bounded histories、volatility 與加權總和快取、RSI periods/histories/averages/初始化旗標／前收。
- `TechnicalIndicatorsCalculator.State` 完整欄位：有序價格／高／低 bounded histories、MACD 設定與 EMA seed/累積狀態、Bollinger 設定、KDJ periods。
- MACD histogram 與簡化 K 的 fresh sample availability/value/source tick；可用樣本 source tick 必須等於 capture simulation tick。
- NPC last-known `lastMacdHist`、`lastK` 原始 double，包括 NaN sentinel；與 fresh sample 分離。
- `CandlePatternTracker.State` 完整欄位：ticks-per-candle、bucket、OHLC、volume、signal、closed candles。

## Out of Scope

- Stock current price/volume：仍屬獨立 pending owner，本 Phase 不得宣稱該 inventory row 完成。
- Depth cache：`PublicMarketFactProvider` 深度歷史／快取屬 E3B.7；Lao Wang depth Belief/evidence 屬 actor owner；`latestDepthPressureShadow` 是 verification-only state。
- 指標、分析器或 K 線算法／更新點、Career public query/getter、UI、V1/V2 wire。
- Career save/load/restore/publish、all-owner frame、E3C 或跨 owner reconciliation。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`：owner DTO、trusted capture、bounded-history 與 E3C 邊界。
- `docs/architecture/adr-career-public-technical-indicator-samples.md`：fresh sample provenance 與 last-known cache 分離規則；Career scalar getters 維持拒絕。
- `docs/architecture/career-continuation-owner-inventory.md`：owner 與 mutation route crosswalk。
- E3B.7 root public intelligence owner：深度 predecessor/cache 的既有 owner boundary。

沿用已採納決策，不需新 ADR。若發現 writer 不受 model lifecycle 管理，或需要改變鎖序，停止該 capture 路徑並重開架構決策。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.5 OrderBook active-state mutation boundary。
- E3B.7 root public intelligence owner 與 E3B.8 G-06 owner snapshot。
- Career public MACD/K sample ADR 與已採納 Career getter-denial addendum。

## Source Crosswalk

- `StockMarketModel` 私有持有 `marketAnalyzer`、`technicalCalculator`、`candlePatternTracker`、last-known MACD/K caches 與兩個 Career sample 欄位。
- `TechnicalIndicatorsCalculator.captureState()`、`MarketAnalyzer.captureState()`、`CandlePatternTracker.captureState()` 已提供 synchronized immutable bounded copies；capture 不應呼叫 restore、計算、tick 或 sample update。
- Career analysis writers 由 model lifecycle tick／committed trade routes管理；擷取採 root → model lifecycle/quiescent → owner monitor 次序，不取 OrderBook/account lock。
- Existing direct Career `getLastMacdHist()`／`getLastK()` 拒絕語義維持；E3B.9 DTO 的 last-known 值僅供受信任 continuation owner capture。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：新增 trusted root/model capture seam；不放寬 getter/query。
- `StockMainAction/src/main/java/StockMainAction/model/CareerMarketAnalyticsOwnerSnapshot.java`：revision 1 DTO。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：generation-bound root permit/route。
- `docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md`：owner status/evidence。

## Acceptance Criteria

1. Snapshot revision/kind/instance/stamp 固定；`PRESENT` 只表示 bounded state 可複製，continuity 為 `UNKNOWN_UNPROVEN`、coverage 為 `INCOMPLETE`。
2. 僅 active trusted Career root 可授權；root/model permits 綁定 model、CareerId、generation、thread 與 capture stamp，且各只能使用一次並於 finally 撤銷。
3. Model 在 lifecycle lock 與既有 quiescent/failure gate 下擷取；只依序複製 owner state，不 tick、不計算、不 restore、不呼叫 callback。
4. DTO 保存完整 analyzer/calculator/candle state；嵌套 bounded collections detached immutable，保留原始 sentinel。
5. fresh samples 保存 availability/value/source tick；AVAILABLE source tick 必須符合 capture tick。NPC last-known caches 獨立保存，不由 fresh sample 替代。
6. 不增加 OrderBook/account 鎖，不修改作者、更新時機、演算法、Career getter/query 或舊快照 wire。
7. General/Legacy/Sandbox、detached RESTORING 舊語義維持；直接 Career scalar getters 持續拒絕。
8. Snapshot 不接入 all-owner frame 或 persistence；Career save/load/restore/publish 維持 fail closed。

## 驗收結果

1. **PASS（source）** — DTO 固定 revision/kind/instance/stamp、`PRESENT`、`UNKNOWN_UNPROVEN` continuity、`INCOMPLETE` coverage。
2. **PASS（source）** — root permit 綁定 active trusted root/model、CareerId、generation、thread 與交易日/tick/symbol stamp；model child permit 綁定 exact owner instances；兩層都 one-use 並於 `finally` 撤銷。
3. **PASS（source）** — model 使用既有 quiescent/failure gate，在 lifecycle lock 下依序複製 owner state；沒有 tick、計算、restore、callback 或 OrderBook/account 鎖。
4. **PASS（source）** — analyzer/calculator/candle 的完整 bounded fields 都來自既有 immutable state copies。
5. **PASS（source）** — fresh sample 的 AVAILABLE source tick 必須等於 capture tick；raw last-known caches 分開保存並保留 NaN sentinel。
6. **PASS（source）** — 沒有修改 writers、算法或鎖序；Career analyzer writer 仍受 lifecycle/交易 receipt admission 約束。
7. **PASS（source）；動態相容性未驗證** — Career public scalar getters 仍拒絕；Legacy/Sandbox/RESTORING 路徑未修改。
8. **PASS（source）** — DTO 僅由內部 trusted capture route 建立，未接 all-owner frame/persistence；Career storage 仍 `UNSUPPORTED`。

## Test Strategy / Expected Evidence

- 最小建議為 owner 欄位／初始 sentinel／fresh sample provenance／last-known raw cache／immutable copy 檢查，以及 trusted root/quiescent/one-use capture source review。
- 本次依使用者「不要過度驗證」要求不新增或執行測試／建置；只做範圍內靜態 source review、文件 crosswalk 與 scoped whitespace check。未動態驗證項目須保留為 residual risk。
- 獨立 Reviewer 已檢查 phase scope、AC mapping、lock/callback/privacy boundary、diff 與殘餘風險，結果記於下節。

## Reviewer 與驗證證據

- 獨立 source Reviewer：**PASS，P0–P3 = 0**；AC1–AC8 依 source evidence 通過，AC7 動態相容性仍是 residual。
- Scoped `git diff --check` 通過；`gaps.md` 只有既有 LF→CRLF 提示，沒有 whitespace error。新 DTO、Phase spec 與 owner inventory 的尾端空白掃描無命中。
- 沒有新增或執行 tests、compile、Maven、build、UI 或 runtime capture。permit 一次性/撤銷、執行期鎖序、同時 capture、immutable alias、sample tick 情境及 Legacy/Sandbox/RESTORING dynamic parity 未動態驗證。

## Risks

- 混用 last-known cache 與 fresh sample 會改變 NPC 決策或把舊值冒充為新鮮值。
- 呼叫 volatility/sample/candle 計算會改變來源狀態。
- 有限窗口不等於完整行情或 30 日歷史。
- 技術計算器的 NaN sentinel 必須原樣保留；Codec 是否支援非有限值屬 E3C。
- Root depth owner 與 actor depth Belief 分屬其他 owners。
- 工作樹包含大量既存 dirty/untracked files；Reviewer 僅檢查 E3B.9 symbols 與 Phase 文件，不替其他差異背書。

## Rollback

移除本 Phase 的 DTO、root/model permit/capture route 與 E3B.9 文件條目；保留既有 writer、Career sample query、Career scalar getter denial、E3B.7/.8 與使用者 dirty changes。

## Open Questions

沒有產品數值決策或需新增 ADR 的問題。若來源 writer 不受 model lifecycle 管理，停止 capture 並回報。

## Implementer Boundary

只實作 DTO、trusted root/model capture route，以及對應 owner inventory/gaps/Phase 文件。不得改算法、Career public API、OrderBook/account、actor depth Belief、E3B.7 depth owner、save/load/restore/publish、all-owner frame、E3C 或 UI。
