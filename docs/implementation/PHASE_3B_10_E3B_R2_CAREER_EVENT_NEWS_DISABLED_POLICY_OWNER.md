# Phase 3B.10 E3B.R2：Career Event/News disabled-policy owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_R2_CAREER_EVENT_NEWS_DISABLED_POLICY_OWNER` — `DONE_WITH_RESIDUAL_RISK`

## Goal

為新 trusted Career 建立版本化且明確的 Event/News disabled-policy owner snapshot，作為日後 E3B all-owner manifest 的一個 owner；任何 policy/runtime/latch 狀態不符時拒絕擷取。

## In Scope

- 新增 immutable owner revision 1 DTO，包含穩定 Career identity、producer identity、generation/day/phase/logical-tick capture stamp、固定 `CAREER_EVENT_ISOLATION` policy key，以及明確 `DISABLED` Event/News capability。
- 只新增 trusted `GameSessionRuntime.createCareer(...)` root 可使用的一次性 root/model capture route；root → model lifecycle lock 內驗證 exact identity/stamp 與 owner state。
- 僅當 Career policy 正確、Event/News runtime 與 event frame absent、News latch 關閉、bootstrap 完成且 capture boundary quiescent 時回傳 DTO；其他狀態 fail closed。
- 更新 E3B owner inventory、E3B master Phase、GDD 進度與 Gap evidence。

## Out of Scope

- 建立或啟用 Career event/news、公開新聞、actor recipient/interpretation 或市場效果。
- 一般 Career query、UI、full owner frame、history owner、restore、save/load/publish、E3C durability 或 E4 跨日玩法。
- 改變 Legacy、Sandbox、V1/V2、RNG topology、OrderBook、帳務或交易行為。

## Architecture Decision Reference

- [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：固定 owner manifest、revisioned immutable DTO、明確 disabled capability；未知／缺漏狀態 fail closed。
- [E3A.11 Event/News owner source reconciliation](PHASE_3B_10_E3A_11_CAREER_NON_NPC_OWNER_AC5_RECONCILIATION.md)：Career 固定 `CAREER_EVENT_ISOLATION` 且沒有 Event/News runtime writer。
- [owner inventory](../architecture/career-continuation-owner-inventory.md)：Event/News owner row。

## Dependencies

- E3A parent closeout、E3B.1 stable identity、E3B.2 committed-player-trade owner 與 E3B.R1 RNG owner snapshot 已完成並保留其 residual risks。
- E3A.11 已完成 Career Event/News source/caller inventory；E3A.11 不等同本 Phase 的 exact DTO。
- 不依賴仍未採納的 E3B.3 玩家限價委託歷史提案。

## Affected Modules／Files／Contracts

- `StockMainAction.model.CareerEventNewsPolicyOwnerSnapshot`：producer kind `CAREER_EVENT_NEWS_POLICY`、instance `PRIMARY`、revision 1；欄位為 CareerId、generation、day、phase、logical tick、policy key `CAREER_EVENT_ISOLATION`、Event capability `DISABLED`、News capability `DISABLED`。
- `GameSessionRuntime`：package-private root capture route 與私有 issuer；permit 綁定 exact root/model/CareerId/generation/stamp/thread 並一次消耗。
- `StockMarketModel`：root-authorized model capture seam；在 model lifecycle lock 下檢查 root-owned active Career、`CAREER_EVENT_ISOLATION`、bootstrap complete、無 `ScenarioEventEngine`、無 `ProductionNewsRuntime`／isolated News runtime、News latch off、event frame null、event-order derived state empty、無 frozen/in-flight/failure boundary。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、`docs/gdd/09-next-phase-gameplay-plan.md`、本 Phase 與 E1–E4 master spec。

## Acceptance Criteria

1. 只有 active trusted Career root 能簽發 capture permit；permit 對 exact model、CareerId、generation、thread、day/phase/logical-tick 綁定，過期、重用、跨 root/model 或錯誤 stamp 均拒絕。
2. DTO revision 1 明確保存 `CAREER_EVENT_ISOLATION` 與 Event/News `DISABLED` capability，不以 null runtime 或空 query 結果推論 disabled。
3. Capture 前確認 bootstrap complete、Event/News runtime/frame/latch/derived event-order state 全部符合 disabled policy；任何不符皆拒絕，不輸出部分 DTO。
4. DTO 不含 WorldEvent truth、News plan/delivery、recipient、NPC interpretation、runtime alias 或可變 model owner。
5. 不放寬 Career raw Event/News getter、Sandbox-only command/truth/actor-observation 路由；Legacy/Sandbox 行為與 V1/V2 不變。
6. 此 Phase 只完成一個 owner-only snapshot，不接入 all-owner frame，不啟用 Career capture/save/load/restore/publish，也不宣稱 Career 可玩。

## Test Strategy

依使用者「不要過度驗證」要求，本 Phase 不新增或執行測試、compile 或 build。以 bounded source/caller inspection 核對所有 runtime 建立與 fixture 注入路徑、root permit issuer/consumer、lock order、exact state rejection、DTO 欄位及 Career query boundary；執行 scoped diff/whitespace check。這些證據不代表 Java 編譯或 runtime parity。

## Expected Evidence

- Source references 證明 Career factory 的固定 policy 與 event/news runtime 建立條件。
- Capture permit issuer 僅在 root lock、trusted lineage、active generation 與 exact model 成立時可執行；consume 驗證 once/thread/stamp/root membership。
- Model seam 持有 root → model lock，先拒絕非 quiescent/failure boundary，再檢查所有 disabled-policy 欄位。
- DTO immutable、revisioned、無 mutable owner/真值 payload。
- Legacy/Sandbox query/command/restore routes 未修改；diff 僅位於批准範圍。
- Reviewer 獨立複審無未解 P0/P1；compile/tests/runtime parity 列為未驗證事項。

## Risks

- 未來若 Career 開始建立 Event/News runtime，必須新增 owner revision 與對應完整 state DTO；不得沿用本 revision 1 的 disabled snapshot。
- 新增的 package-private fixture 若能進入 trusted root capture，會破壞 disabled-policy 保證；capture route 必須同時驗證 trusted origin 與實際 runtime absence。
- Source-only 證據不能證明 lock/runtime 行為或 Legacy/Sandbox 動態相容。

## 驗收結果與獨立複審

| AC | 結果 | 證據與限制 |
|---|---|---|
| 1. trusted root permit 與 exact stamp | PASS（source review） | root route、issuer、permit consume 與 root→model lifecycle call path 已核對；未動態驗證併發行為。 |
| 2. 明確版本化 disabled policy | PASS（source review） | DTO revision/policy revision 與 Event/News `DISABLED` 欄位固定且 immutable。 |
| 3. exact disabled state fail closed | PASS（source review） | model seam 檢查 policy、bootstrap、runtime、latch、event frame、derived state 及 frozen/in-flight/failure boundary。 |
| 4. 不含 truth/runtime aliases | PASS（source review） | DTO 僅含 stable identity/stamp/字串/enum scalar，無 event truth、delivery、recipient 或 model alias。 |
| 5. Career/Legacy/Sandbox boundary | PASS（source review） | 相關 query/command/factory 路徑維持原政策；R2 無放寬。動態 parity 未驗。 |
| 6. owner-only scope | PASS | 未接 all-owner frame，未開 Career save/load/restore/publish 或 Event/News gameplay。 |

獨立 Reviewer 結論 **Source review PASS；No findings；P0/P1/P2/P3 均為 0**。Scoped `git diff --check` 無 whitespace errors；tracked 文件有 LF/CRLF 提示，新檔以來源檢查確認。依 Phase 策略未跑 compile/build/tests，亦未驗證 runtime lock semantics 或 Legacy/Sandbox 動態 parity。

## 殘餘風險

- Java type integration/編譯與 runtime capture 行為未驗證。
- 未執行 Legacy/Sandbox 動態 parity；本 Phase 只證明 source route 未改動。
- DTO 尚未整合進 all-owner frame；Career save/load/restore/publish 仍關閉，Career Event/News 仍停用。

## Rollback

移除此 Phase 的 DTO、permit、root/model capture route 與進度更新。保留 Career `CAREER_EVENT_ISOLATION`、E3B.1/E3B.2/R1 owners 及 Career storage `UNSUPPORTED`；不改寫任何存檔。

## Open Questions

無新增產品決策。若實作前發現 active Career Event/News state、bootstrap policy 可變或 fixture 能取得 trusted root authority，停止對應部分並更新 ADR/owner inventory，不自行推定 disabled。

## Implementer Boundary

只修改本 Phase 所列 DTO、`GameSessionRuntime`/`StockMarketModel` capture seam 與對應 E3B/進度文件。不得修改事件／新聞玩法、玩家查詢、交易、帳務、RNG、Career persistence、已採納並完成的 E3B.3 owner、E3C、E4 或 UI。
