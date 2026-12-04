# Phase 3B.10E3A.11：Career Event/News disabled-owner 與 AC5 source inventory 對帳

## 狀態

`DONE_WITH_RESIDUAL_RISK` — source/docs 對帳完成；獨立 Reviewer PASS，無 P0–P3。未修改 runtime，未執行測試或建置。

## Phase ID 與 Goal

- **Phase ID：** `3B.10E3A.11`
- **Goal：** 完成 E3A AC5 中 Events/News owner 的 source/mutation row，並把既有 owner 子項彙整為可查的 cross-owner inventory 狀態。明確區分「目前 Career runtime 被固定 policy 關閉」與「未來 continuation DTO 已能保存此狀態」。

## Scope

### In Scope

- 核對 `StockMarketModel` 的 Career／Legacy／News Sandbox policy 選擇、Event/News owner 建立、tick 推進、命令、查詢與 actor observation 接線。
- 核對 `GameSessionRuntime` 與 `FormalTradingQueryFacade` 的 typed News command/query 轉送。
- 更新 Career continuation owner inventory、E3A parent gate 與 architecture gap，標示 AC5 owner/source inventory 收斂狀態及尚未完成的 DTO／runtime proof。

### Out of Scope

- 不新增、啟用或改動 Career Event/News runtime、NPC reaction、UI、G-06、保存格式、schema、fingerprint 或 restore/publish。
- 不決定 Career Event/News 的來源、頻率、publication/delivery contract 或內容。
- 不把 Sandbox News latch 改成 Career latch，也不由 `null` 或空查詢投影推定保存狀態。
- 不重跑 G11、News Sandbox、E3A 或 Maven 測試；這是 source/docs-only slice，沿用子 Phase 已記錄的既有驗收證據。

## Architecture Decision Reference

- [ADR：Career 事件政策與 G-11 湧現故事隔離](../architecture/adr-career-event-policy-g11.md)
- [ADR：世界事件與新聞傳播分離](../architecture/adr-event-news-separation.md)
- [ADR：Career E3A 一致擷取與嚴格儲存閘門](../architecture/adr-career-persistence-e3a.md)
- [E3A parent Phase](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md)
- [Career continuation owner/mutation inventory](../architecture/career-continuation-owner-inventory.md)

## Dependencies

- Career Event policy 已由 `3B.10G11` 建立為 constructor-fixed internal isolation policy；其既有 Legacy／Sandbox 相容性驗收不在本 Phase 重跑。
- Career E0 已採納未來 News reaction 方向；此決策不等於 Career News runtime、來源／頻率或 continuation contract 已完成。
- E3A.8、E3A.9、E3A.10 與 RNG source inventory 已提供其他 owner 子項的 source crosswalk。

## Affected Modules／Files／Contracts

- Source read only：
  - `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - `StockMainAction/src/main/java/StockMainAction/model/ProductionNewsRuntime.java`
  - `StockMainAction/src/main/java/StockMainAction/model/StatefulNewsDeliveryRuntime.java`
  - `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
  - `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java`
- Documentation updated：
  - `docs/architecture/career-continuation-owner-inventory.md`
  - `docs/architecture/gaps.md`
  - `docs/implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md`
  - This Phase file.
- Contract boundary：Career 建場 policy 固定於 model constructor；Career capture/save/load/restore/publish 仍由既有 persistence capability fail closed。

## Source Findings

- `StockMarketModel.createCareerSession()` 選擇 `CAREER_EVENT_ISOLATION`（`StockMarketModel.java:2118-2122`）。`sessionGamePolicy` 是 private final；`bootstrapOnce()` 只在 `LEGACY` 建立 `ScenarioEventEngine`（約 `2054-2058`），而 `initializeProductionNewsRuntime()` 只接受 fresh `SANDBOX_EVENT_NEWS`（約 `2064-2074`）。Career 不持有這兩種 production runtime。
- 每個 admitted tick 仍呼叫 `advanceIsolatedNewsDelivery()` 與 `advanceMarketEventState()`（約 `3801-3809`）。前者只推進非 null runtime；後者在 Career isolation 清除 tick event 並返回，不執行 event-driven order refresh。isolated News runtime 僅由 package-private direct-model 測試 fixture 安裝（約 `1468-1505`），不屬於 Career production owner。
- typed News command 雖由 root runtime 轉送（`GameSessionRuntime.java:596-600`），model 只接受 `SANDBOX_EVENT_NEWS`、`NEW_PRODUCTION` 且有 production News owner/latch 的場次（`StockMarketModel.java:1425-1438`）；Career 呼叫會拒絕。News truth query 同樣限制 Sandbox（約 `1450-1459`）。
- 玩家 News projection 只回傳既有 player recipient 的 delivered messages；沒有 production News owner 時回傳空列表（約 `1441-1447`）。`FormalTradingQueryFacade` 只轉送此投影（`FormalTradingQueryFacade.java:136-140`）。空列表不代表可保存或可恢復的 policy state。
- `setEventParams()` 對 Career 拒絕，`getEventEffect()` 回中性效果，Career threshold/position-scale query 走 neutral fallback（約 `1517-1538`、`2851-2885`）。Black Shark 與 Kevin 的 News observation/reaction 分支均以 `SANDBOX_EVENT_NEWS` 為條件（約 `3858-3863`、`4740-4750`、`4808-4812`）。
- bounded production caller scan 未發現 Career Event/News mutation、delivery、recipient projection 或 actor interpretation writer。這是 source evidence，不是動態隔離或 concurrency proof。

## Cross-owner AC5 Inventory Reconciliation

| Owner family | Source inventory | Continuation / gate status |
|---|---|---|
| Career identity、交易日與 logical clock | 已列在 owner inventory；lifecycle/root command 與 tick admission 有 source 對應 | Career exact DTO／restore envelope 未完成，保持 unsupported |
| Stock、analyzer、candles、指標 | E3A admission/capture 子項已列出 owner 與 receipt 寫入來源 | Career exact DTO／window continuation 未完成 |
| OrderBook、orders、account/ledger | E3A.4／E3A.6 已記錄 lock、permit、reservation 與 shared account gate | queue/account binding 與完整 owner DTO/cross-check 留待 E3B |
| Transaction journal、attribution、歷史 | E3A.8 已對帳唯一 Career committed-fill source admission | 完整交易歷史／DTO revision 留待 E3B |
| RNG、order sequence | bounded RNG source inventory 已列出 master、actor streams、Legacy-only event stream與 guard | Career exact stream DTO/state 留待 E3B |
| Public intelligence、market activity | E3A.9 已列出 root journal、depth cache、OrderBook activity owner 及寫入來源 | exact DTO、完整歷史與 cross-owner restore 留待 E3B |
| PlayerResearch、facts | root generation-bound command path 已列入 inventory | Career identity/stable ID continuation 未完成 |
| G-06 actor-local state | runtime、tick/config mutation 與 persistence latch 已列入 inventory | exact DTO 未完成；既有受限 persistence operation 維持拒絕 |
| NPC decision state | E3A.10 已完成 Main Force、MarketBehavior、Noise、Retail/Bot、Institutional、Black Shark/Yongsheng、Kevin/Lao Wang source reconciliation | exact actor/strategy DTO 未完成；Institutional profile API 仍 `PENDING_ACCEPTANCE` |
| Events／News | E3A.11 完成本列；Career 固定 isolation，無 production Event/News runtime writer | envelope 必須保存明確、版本化的 disabled policy；不得從 null/空查詢推定；E4 continuation 前不啟用 |
| Scheduler、listeners、Swing/native UI | ephemeral lifecycle/UI state 已列入 inventory | 不屬 gameplay truth，不納入 E3 DTO；native UI acceptance 仍依使用者指示延後 |

## Acceptance Criteria

1. Events/News 的 Career owner、建立條件、mutation/query/recipient/actor caller 與 restore 邊界均有 source-located 對帳。**PASS（source-only）**。
2. owner inventory 明確記錄目前 Career Event/News disabled 狀態，並指出此狀態尚未成為可保存 continuation DTO。**PASS**。
3. AC5 cross-owner inventory 將已完成子項與 exact DTO、API acceptance、runtime/concurrency proof 等未完成項分開列示。**PASS（inventory reconciliation）**。
4. 不改動 runtime、save wire、Career policy、News/G-06 latch、既有 Legacy/Sandbox 行為或 UI。**PASS（diff scope）**。
5. 不宣稱 E3A save gate、E3B/E3C、E4 或完整 playable loop 已完成；Career persistence 仍 fail closed。**PASS**。

## Test Strategy 與 Expected Evidence

- 本 Phase 只做 source/caller 與文件交叉檢查；不新增或執行 JUnit、Maven build、UI 或 runtime stress，符合目前 source/docs-only scope 與「不要過度驗證」要求。
- 可定位 evidence：上述 `StockMarketModel` policy/owner/tick/command/query 行、`GameSessionRuntime` 轉送、`FormalTradingQueryFacade` 投影，以及更新後 owner inventory 與 parent gate。
- G11 與 News Sandbox 既有測試證據只引用其專屬 Phase/report；本 Phase 沒有重新驗證那些結果。

## Risks

- Source scan 不能取代動態 alias/concurrency proof；任何新 Career Event/News writer 都須新增 admission/source crosswalk。
- `readPlayerNews()` 的空投影只說明當下沒有可讀的玩家消息，不能代表 session policy、pending queue、delivery sequence 或 exact restore 狀態。
- E3B 若不把明確 disabled policy/version 放進 envelope，未來 restore 可能錯將缺欄或 unknown state 當作安全停用。
- E3A.3 scheduler 拒絕持續性仍有 concurrency-stress P2 residual；Institutional profile API 維持 `PENDING_ACCEPTANCE`；所有 Career exact DTO/history 與 cross-owner restore 仍未完成。

## Rollback

回退本 Phase 的文件增補即可；不需 code/schema migration。回退或文件狀態不明時，Career persistence 繼續 fail closed，不改動 Legacy/Sandbox Event/News 行為。

## Open Questions / Pending Gates

- Career News/Event 的 publication/delivery contract、來源與頻率仍依已採納架構與 GDD 待後續 Phase 核定；本 Phase 不補猜。
- E3B 必須定義並實作完整 immutable owner DTO/history 與明確 disabled-policy state；E3C 必須完成 strict Windows durability/restore-publish gate。
- E3A parent gate 仍 `IN_PROGRESS`；本 Phase 完成 owner inventory row reconciliation 不等於 Career persistence 或 E3A 全部 Done。

## Review Evidence

- 獨立 Reviewer 對照五個指定 production source 與四份文件：**PASS，無 P0–P3**。
- Reviewer 確認 Career fixed policy、Legacy/News Sandbox owner 初始化、tick/query/actor gating、empty News projection 與 continuation caveat、AC5 matrix 範圍及 parent gate 保持 fail closed 均與現況相符。
- Reviewer 僅依目前工作樹 source 核對；未將既有未提交 Java source diff 歸屬本 Phase。未執行測試或建置。

## Implementer Boundary

- 本 Phase 不授權任何 runtime、schema 或玩法變更。
- 如將來 Career 加入 Event/News writer、actor reaction 或 publication source，必須另走相應 Architecture/Phase Gate，並同步更新 mutation admission、information boundary 與 continuation revision。
