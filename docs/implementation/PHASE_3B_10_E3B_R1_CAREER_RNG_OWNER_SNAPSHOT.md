# Phase 3B.10 E3B.R1：Career RNG owner snapshot

## Phase ID 與狀態

`PHASE_3B_10_E3B_R1_CAREER_RNG_OWNER_SNAPSHOT` — `DONE_WITH_RESIDUAL_RISK`

## Goal

為新 trusted Career 提供一份只供 E3B 內部使用的 immutable RNG owner snapshot，保存完整 RNG stream state 與精確 capture stamp。此切片不構成 full continuation，也不開啟任何 Career save/load/restore/publish。

## In Scope

- 依 E3B ADR 建立 owner kind／instance、revision 1、CareerId、generation/day/phase/logical-tick stamp 與 `RngSnapshot` 的不可變 DTO。
- 只經 `GameSessionRuntime` generation-bound root route，在 root → model lifecycle lock 內、active trusted Career 的 quiescent boundary 擷取。
- 使用一次性 permit 綁定 exact model、CareerId、thread、generation 與 capture stamp；維持既有公開 Career RNG capture／stream-ID query 拒絕行為。
- 對 Career v1 固定且精確比對 69 條 stream manifest；缺漏、多餘、重複、未知、錯序、非預期演算法／版本或無效 state 一律拒絕。
- 修正本切片整合前置檢查發現的 `CareerId` package reference：canonical type 為 `StockMainAction.model.game.CareerId`；此修正不改變 identity 或 runtime 行為。
- 更新 owner inventory、進度 gap 與本 Phase 驗收結果。

## Out of Scope

- RNG restore、完整 continuation frame、disk codec、save/load、publish、close checkpoint、玩家或一般 public query。
- 新增／刪除 RNG stream、改變 stream 建立順序、seed、消耗時機、演算法、NPC 決策或 Career roster。
- 重用 `CareerCoreCaptureFrame`；Career persistence capability 維持 `UNSUPPORTED`。
- E3B.3 玩家限價委託歷史、其他 E3B owners、E3C、E4、UI 與原生 UI 驗收。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`：trusted Career identity、owner manifest、revisioned immutable DTO、capture 與 E3C persistence boundary。
- `docs/architecture/career-continuation-owner-inventory.md`：Career RNG source inventory。
- `docs/architecture/rng-continuation-v1-contract.md`：既有 `RngSnapshot`／`RngStreamState` 精確 state 欄位。

## Dependencies

- E3B.1 trusted origin 與 stable CareerId 已完成，狀態 `DONE_WITH_RESIDUAL_RISK`。
- E3B.2 committed-player-trade owner 已完成，狀態 `DONE_WITH_RESIDUAL_RISK`；其 owner 仍未接入 full frame。
- Career raw RNG capture 與 stream-ID query 已拒絕；restore 仍只允許未發布 detached `RESTORING` candidate。
- 來源清冊確認新 Career 預設 roster 固定為 5 個 market maker、8 個 noise trader、15 個 retail investor，以及 foreign 2、investment trust 2、dealer 3；Career 不啟用 Legacy event 或 Elite bot stream。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：root-authorized capture seam、manifest validation、CareerId reference。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：generation-bound internal route、one-use capture permit、CareerId reference。
- `StockMainAction/src/main/java/StockMainAction/model/CareerRngOwnerSnapshot.java`：新增 immutable owner DTO 與 v1 manifest。
- `StockMainAction/src/main/java/StockMainAction/model/CareerCommittedPlayerTradeHistoryOwner.java`、`StockMainAction/src/main/java/StockMainAction/persistence/session/CareerCommittedTradeHistoryBootstrapPermit.java`：CareerId canonical package import 修正。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、`docs/gdd/09-next-phase-gameplay-plan.md`、本 Phase 文件：更新有限的 E3B.R1 狀態與證據。

## Career v1 RNG Manifest

共 69 條，擷取順序使用既有 registry 的 lexicographic stream-ID order：

- `rng.market.master`、`rng.actor.main_force`、`rng.actor.personal`、`rng.actor.personal.profile`：4 條。
- `rng.actor.market_maker.1`–`.5`：5 條。
- `rng.actor.noise.1`–`.8`：8 條。
- `rng.actor.retail_investor.1`–`.15`，每個 actor 含根 stream、`.profile`、`.adaptive_bot`：45 條。
- `rng.actor.institutional.foreign.1`–`.2`、`rng.actor.institutional.investment_trust.1`–`.2`、`rng.actor.institutional.dealer.1`–`.3`：7 條。

不得出現 Legacy-only `rng.event.scenario` 或 Career-disabled `rng.actor.elite_bot.*`。owner revision 1 固定 `JAVA_RANDOM_LCG_48` algorithm version 1；變更 roster、stream identity 或 algorithm 必須提高 revision 並重開相應設計。

## Acceptance Criteria

1. 只有新 trusted Career 可走此 capture route；舊 Career entry、Legacy、Sandbox、detached restore 與錯誤 generation／CareerId／model／thread 均拒絕。
2. capture permit 為一次性，綁 exact model、CareerId、issuing thread、generation 與 day/phase/logical-tick stamp；capture 必須位於 active root → model lifecycle boundary，且為 quiescent、未 frozen 的 tick boundary。
3. DTO 保存 69 條精確 manifest；`RngSnapshot` format 1 與每條 `RngStreamState` 的 streamId、algorithmId、algorithmVersion、state、gaussianCached、gaussianNext、drawCount 原樣保留。capture 不消耗任何 RNG draw。
4. manifest 缺漏、多餘、重複、未知、錯序或演算法／版本／state 不符均 fail closed；不把目前 registry 的任意 stream set 自動視為 Career v1。
5. `captureAllRngStates()` 與 `getRngStreamIds()` 的 Career raw query 仍拒絕；`restoreAllRngStates()` 邊界不變。
6. Legacy／News Sandbox/V1/V2 行為、既有 RNG topology 與序列不變；Career storage 仍 `UNSUPPORTED`，不提供 full frame 或 persistence operation。
7. 結果只能宣稱完成 RNG owner snapshot，不宣稱完成 E3B、完整續玩或可存讀檔。

## Test Strategy 與 Expected Evidence

- 依使用者避免過度驗證的要求，不新增或執行測試，不跑 Maven compile/build。
- 以 bounded source inspection 核對 69 條註冊路徑、Career roster gate、RNG capture 無 draw、所有 state 欄位、root → model lock、permit 綁定與拒絕路徑。
- 檢查本 Phase 精確 diff、`git diff --check` 與 owner manifest 的逐項計數；由獨立 Reviewer 對 ADR、AC、鎖序、API 暴露及 Legacy/Sandbox 相容範圍複審。
- 未跑 compile/tests 的限制需保留在驗收結果與 residual risk；source inspection 不冒稱動態或 build PASS。

## Risks

- roster 或 RNG algorithm 改變若未同步提高 owner revision，將錯誤標記 v1 continuation。
- 若有 Career RNG draw 在 model lifecycle lock 之外發生，snapshot 可能不一致；本 Phase 僅接受已清冊的 model-owned routes。
- capability-gated model method 是同 JVM code boundary，不是反射安全沙箱。
- 不執行 compile/tests，無法證明 Java type integration、執行期 lock behavior 或各模式動態 parity。

## Rollback

移除本 Phase 的 root capture route、permit、owner DTO 與 manifest validator；保留既有 Career raw RNG query denial、`RESTORING` restore gate、E3B.1/E3B.2 owner 與 Career persistence `UNSUPPORTED`。已擷取的 in-memory DTO 不落盤，也不得被升格為完整 continuation。

## Open Questions

無產品值待核准。若來源檢查發現 Career 可變更 roster、Career-enabled RNG algorithm 不唯一，或 RNG draw 可在 model lock 外發生，停止對應部分並更新 owner inventory／ADR，不由實作者猜定。

## Implementer Boundary

只修改本 Phase 的 root/model RNG capture seam、DTO、capture permit、列出的 CareerId import reference 與對應架構／進度文件。不得修改其他 owner、交易行為、指標 getter、RNG draw topology、save wire、Career restore/publish、E3B.3、E3C、E4 或 UI。

## 驗收結果與獨立複審

| AC | 結果 | 證據與限制 |
|---|---|---|
| 1. trusted Career root route 與拒絕其他入口 | PASS（source review） | 只有 generation-bound package-private root route 可取得 DTO；issuer 要求 active root、當前 model/generation、trusted origin 與 Career model。編譯未驗證。 |
| 2. one-use exact capture permit 與 quiescent boundary | PASS（source review） | permit 綁 thread/model/CareerId/generation/day/phase/tick；model 在 root→model lifecycle boundary 驗證 frozen/in-flight/failure 狀態後才 capture。 |
| 3. 完整保留 RNG state 且不抽 draw | PASS（source review） | DTO 保留 format 1 `RngSnapshot` 與每個不可變 `RngStreamState`；registry 使用 `captureState` 並驗證 state，沒有呼叫 draw API。 |
| 4. 固定 manifest/algorithm fail closed | PASS（source review） | revision 1 精確檢查 69 個排序後 stream ID、唯一性、format 1、`JAVA_RANDOM_LCG_48` version 1。 |
| 5. Career raw query 與 restore gate 不變 | PASS（source review） | `captureAllRngStates()`／`getRngStreamIds()` 仍拒絕 Career；restore 仍僅限未發布 `RESTORING` candidate。 |
| 6. Legacy/Sandbox 相容與 persistence fail closed | PASS（source review） | 未改 Legacy/Sandbox RNG registration/decision route、V1/V2 或 restore；Career storage 維持 `UNSUPPORTED`。動態 parity 未驗。 |
| 7. 範圍標示 | PASS | 文件明示這是 RNG owner-only snapshot，不是 all-owner frame、完整 continuation 或存讀檔。 |

獨立 Reviewer 的 source re-review 為 **PASS WITH P2，無未解 P0/P1**。首輪 P1 是 DTO 缺少 `GameSessionRuntime` import；已修正，複審確認型別引用可解析。首輪 P2 是進度文件仍標示 re-review pending；本次已統一狀態文件。`git diff --check` 對 tracked 目標差異沒有 whitespace error，僅有 LF/CRLF 提示；untracked 新檔以來源檢查確認。依使用者要求，未跑 Maven compile/build/tests，也未做 runtime 或 Legacy/Sandbox parity 驗收。

## 殘餘風險

- 未執行 compile/build/tests；本 Phase 的 PASS 是 source/control-flow review，不等同編譯或執行期驗證。
- 沒有動態驗證 capture lock behavior、generation rollover、fault injection 或 Legacy/Sandbox parity。
- 此 owner snapshot 尚未接入 all-owner frame，不包含 OrderBook sequence 或其他 domain state；Career save/load/restore/publish 仍關閉。
