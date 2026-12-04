# Phase 3B.10 E3B.36I：可信 Career 公開情報 Tick Input History

**Phase ID：** `PHASE_3B_10_E3B_36I_TRUSTED_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`；Architecture Decision `ADOPTED_WITH_GATES`（2026-11-18）。  
**Architecture Decision：** [E3B exact-continuation ADR — E3B.36I addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36i-trusted-public-intelligence-tick-input-history)

## Goal

只為可信新 Career 保存實際交給 L1、model pre-tick inference、player post-pass inference 的三條公開情報輸入流，並在同一 root/model lifecycle cut 中與 E3B.36E transition archive 及 E3B.36G seven-owner cut 對帳。不得因此宣稱完整 public history 或 all-owner continuation。

## In Scope

- 建立私有 owner `CAREER_PUBLIC_INTELLIGENCE_TICK_INPUT_HISTORY / PRIMARY`，只由 trusted `GameSessionRuntime.createCareer` 安裝，且早於首次 journal produce 或 prior-frame delivery。
- 分別保存三條 stream；各自使用獨立 producer kind、sequence、baseline 與 confirmed high-water。
- 對實際 immutable frame、availability/status、source tick、pass/consumer identity 與 coverage 保存原值；不重新查詢、替換、合併或按 tick 去重。
- 建立 tick preflight reservation 與 `PREPARED → CONFIRMED / PREVENTED / IN_DOUBT` 邊界；處理 journal pass 完成後至 player post-pass consumer 的獨立 failure scope。
- 至少保留最近 30 個交易日詳細輸入；不得為了容量自行設 per-owner eviction cap 或靜默丟資料。
- 將 input history snapshot 接入 E3B.36G same-admission capture，核對 E3B.36E delta、counts、archive prefix/high-water 及 shared stamps。
- 更新 ADR、Phase、owner inventory、gap、GDD 進度與 E1–E4 索引。

## Out of Scope

- E3B.36J 的 tick 間 OrderBook activity、quote/depth event history、30 日 event mapping、G-06 observation links 及合資格舊資料的 60-tick summary。
- E3B.36K 的 bootstrap no-gap、所有 source/reference reconciliation、full all-owner frame 與容量 gate。
- 完整 public history、Career save/load/restore/publish、storage、E3C strict durability、跨程序續玩、UI 或玩法變更。
- 修改 E3B.36E transition semantics、E3B.36G standalone API、Legacy/Sandbox/V1/V2 行為或 consumer 決策。

## Dependencies

- E3B.25B trusted journal 安裝、producer wiring、coverage-start baseline 與 failure gate。
- `PublicMarketFactProvider`、`SimulationOwnedPublicIntelligenceJournal` 既有 producer 流程。
- `StockMarketModel.runSimulationTickFromRoot` 的實際 pre-tick frame consumer。
- `GameSessionRuntime` tick orchestration 與 player post-pass consumer。
- E3B.36E delta/count/archive evidence、E3B.36G seven-owner same-admission capture，以及已完成的 E3B.36H trusted account-writer fence。

## Affected Modules／Files／Contracts

- `persistence/session/GameSessionRuntime.java`：trusted 安裝、tick orchestration、post-pass failure authority、36G same-admission capture composition。
- `model/StockMarketModel.java`：model pre-tick frame 的實際消費接點。
- `application/intelligence/PublicMarketFactProvider.java`、`SimulationOwnedPublicIntelligenceJournal.java`：保留實際交付 L1 的 fact frame，維持既有 `completePass` 順序。
- `CareerNamedActorInferenceEvidenceFrame` 與 player accumulator consumer：保留實際 PRE_TICK／POST_PASS 輸入及 status。
- 新增 private owner、三種 stream record、snapshot、capture/failure permits；不得新增可任意寫入的 public authoring API。
- 本 Phase、E3B ADR、`career-continuation-owner-inventory.md`、`gaps.md`、GDD 09 進度與 E1–E4 索引。

## Source Evidence

- `PublicMarketFactProvider.capture(model)` 實際產生送入 L1 的 `PublicMarketFactFrame`；provider 只保留 latest frame 與 bounded depth predecessor samples，journal 評估後不保留該完整 delivered frame。
- `GameSessionRuntime` 對 model pre-tick 與 player post-pass 分別建立/交付 `CareerNamedActorInferenceEvidenceFrame`；兩次輸入的 tick、availability、內容與完成狀態不得假定相同。
- Journal `completePass` 先於 player `acceptCareerInferenceFrame`；36I 必須在兩者間保有獨立 failure authority，不可延長舊 archive reservation 或留下未保護的 post-pass failure window。
- E3B.36E transition archive 僅證明語義 transition prefix；E3B.36G 捕捉順序為 candidate → research → journal → trade/book/account/player LIMIT。36I 新 owner 應先 detached copy 並釋放自身 monitor，再捕捉後續 owners。
- 持續以 Architect 指定的 source callsites 作為實作核對錨點；若目前程式呼叫順序與 ADR 不一致，停止該路徑並回報，不得以推測接線。

## Acceptance Criteria

1. 三條 stream 分別保存實際消費的 immutable input 與原始 status；不合併、不補 empty/null、不替換 frame、不按 tick 去重。Stream identity 分別為 `CAREER_PUBLIC_MARKET_FACT_INPUT / PRIMARY`、`CAREER_MODEL_PRE_TICK_INFERENCE_INPUT / PRIMARY`、`CAREER_PLAYER_POST_PASS_INFERENCE_INPUT / PRIMARY`，事件穩定鍵為 `(CareerId, producer kind, PRIMARY, producerSequence)`。
2. Trusted owner 在 `createCareer` root claim 初期、首次 journal produce／prior-frame delivery 前安裝；exact root/model/journal/CareerId/generation/thread 綁定，不回填舊場次、不允許 Legacy/Sandbox/general model 升格。
3. 每條 stream 有獨立 baseline、checked monotone sequence、confirmed high-water 與明確 pending/in-doubt 狀態。只有實際 consumer 與該 tick/pass outcome 完成後才確認 prefix。
4. `PREPARED → CONFIRMED / PREVENTED / IN_DOUBT` 分流正確：mutation-free pre-advance no-op 可以 `PREVENTED`，不推進 confirmed sequence；已推進 tick 的 append/consumer/confirmation 未知結果保留 prefix、標記 `IN_DOUBT` 並 freeze continuation，不 rollback、不重跑、不回用序號。
5. Journal pass 保持先完成；獨立 failure authority 覆蓋 archive complete 到 player post-pass consumer 完成的區間，精確綁 root/model/journal/generation/pass/thread，permit 均在正確 `finally` 撤銷。
6. 每條 stream 至少保留最近 30 個交易日詳細輸入；不得對該視窗內資料套用 60-tick summary。決策／研究引用資料尚未證明符合 lossy eligibility 時保留原值；不得將 128 MiB encoded／256 MiB decoded 整份存檔上限轉成 per-owner 靜默淘汰 cap。此 Phase 不實作存檔。
7. 同一 root/model lifecycle admission 內捕捉新 owner、journal 與既有 36G seven-owner cut。核對各 stream origin、stamp、baseline、順序/high-water、pass/consumer counts、pending/sticky failure，以及 E3B.36E delta/count/archive evidence；任何缺漏、重複、逆序、未確認、錯 stamp 或 `IN_DOUBT` 均拒絕整體 input evidence，不修補 live state。
8. 唯一正向 coverage 為 `POST_INSTALL_TICK_INPUTS_COMPLETE`，且只涵蓋 trusted-install 至 capture 間這三條 consumer streams。整體 continuation 仍 `UNKNOWN_UNPROVEN / INCOMPLETE`；`CareerStorageCapability` 維持 `UNSUPPORTED`。
9. E3B.36E／36G 原語義與 standalone APIs、匿名投影及既有模式行為不變；不得宣稱 E3B.36J event history 或 E3B.36K all-owner/bootstrap reconciliation 完成。
10. Production compile 與獨立窄幅 Terra Max review 完成，無未解 P0/P1；未執行的容量、allocation/failure、lock interleaving 風險明列 residual。依使用者要求不新增或執行 tests、不跑 full suite、soak 或 UI。

## Test Strategy

只執行 production compile 與獨立窄幅 source review。Review 核對三 stream fidelity、安裝時機、reserve/confirm/`PREVENTED`/`IN_DOUBT`、post-pass failure boundary、30 日詳細保存、36E/36G cross-stamps；不擴大到 full suite、soak 或 UI。

## Expected Evidence

- 三個 producer/consumer 實際交付呼叫鏈與獨立 stream identity/sequence crosswalk。
- `createCareer` owner install 先於首次 journal produce／prior-frame delivery 的來源證據。
- Journal `completePass` 至 player post-pass consumer 間 failure authority 的生命週期與撤銷證據。
- 各 stream baseline/high-water/count 與 36E/36G stamps 對帳。
- Compile 與獨立 review 結果；未動態驗證的 allocation、lock、capacity 與 runtime failure residual。

## Risks and Residuals

- 三個 consumer frame 不一定同 tick、同內容或同 completion state；誤合併會破壞真實輸入歷史。
- Journal pass 完成後的 post-pass failure 若沒有獨立 authority 會留下 fail-open window。
- 30 日完整 frame 會增加記憶體與 capture 成本；本 Phase 不量測或承諾 128/256 MiB save fit。
- Compile/source review 不會動態證明 OOM、append/confirmation failure、鎖交錯、VM/process crash 或 30 日容量。
- E3B.36J tick 間市場事件、E3B.36K bootstrap/source/reference reconciliation、E3C storage/restore 仍未完成。

## Rollback

停止建立新的 trusted root；待活躍 session 結束後整體移除新 owner、producer/failure/capture wiring；不可對 live root 熱卸載，不可回填舊場次。保留 E3B.36E/G APIs 與現有 live state，不重置或重播歷史。

## Open Questions / Stop Conditions

無待使用者產品決策。若無法識別實際 consumer input、availability legality、install order、reserve/confirm boundary 或 post-pass failure interval，停止該路徑，不合成資料。若需要 per-owner eviction cap、tick 間 event/depth、跨 owner 完整 reconciliation、restore、storage 或改動既有 pass/failure semantics，退回 Architect 並留待 36J/36K/後續 ADR。

## Implementer Boundary

只實作三條逐 tick input streams、trusted install、各自 failure/state boundary 與 E3B.36G same-admission capture integration，並更新直接相關文件。不得改 producer 玩法語義、增加 generic writer、修改 36E/36G public query/API、宣稱解鎖 36J/36K。若現況呼叫鏈與 ADR 有衝突即停止並回報。

此為高風險 root lifecycle／歷史一致性 Phase；實作後須由 `reviewer` 以 `gpt-6.1-terra`、`max` 獨立審查。

## Implementation Outcome

- Trusted Career captures the exact L1 `PublicMarketFactFrame`, advanced model PRE_TICK inference frame, and player POST_PASS inference frame into three independent append streams. Each stream retains its own baseline, producer sequence, confirmed high-water, pass outcome, and consumer-time day/phase/epoch metadata.
- The owner installs during trusted `createCareer` before the first journal produce or prior-frame delivery. Tick preparation reserves all three entries; mutation-free pre-advance no-op is recorded as `PREVENTED`; uncertain post-advance outcomes mark the owner in doubt and freeze Career continuation. A separate root/model/journal/Career/generation/pass/thread-bound failure permit covers journal completion through player post-pass acceptance and rejects revoked reuse.
- The 36G same-admission capture includes this detached owner and cross-checks stream prefixes, pass counts/outcomes and stamps against 36E transition-archive evidence and the existing seven-owner cut. Positive coverage is limited to `POST_INSTALL_TICK_INPUTS_COMPLETE`.
- Follow-on E3B.36J.3B.1/.2 slices advance the private 36I snapshot to revision 3 and attach exact current- and prior-depth source receipts to each L1 fact input; they do not expand the three consumer streams or establish complete L1/actor/research provenance.
- Production compile `mvn -q -DskipTests compile` passed. Independent Terra Max review and re-review closed the three initial P1 findings and the follow-up inactive-permit P2; no unresolved P0/P1/P2 remains. No tests were added or run, per user direction.
- **Residuals:** 30-day capacity, allocation/append failure injection, runtime lock interleavings and process-level failure were not dynamically verified. This does not capture tick-between OrderBook activity, prove bootstrap no-gap or all-owner source/reference completeness, enable save/load/restore, or change `CareerStorageCapability.UNSUPPORTED`. E3B.36J and 36K remain required.
