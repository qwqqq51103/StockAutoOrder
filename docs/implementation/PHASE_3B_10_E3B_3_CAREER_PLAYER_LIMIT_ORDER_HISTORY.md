# Phase：E3B.3 Career 玩家限價委託歷史

## 狀態

`DONE_WITH_RESIDUAL_RISK`。使用者已採納完整提案；E3B 與 E0 ADR addenda 經 Architect 複核通過。E3B.3 原 review 曾確認 owner、命令來源、普通/FOK joint reservation、取消歷史及受限 owner capture，未發現下列兩條已封鎖 Career raw getter 呼叫鏈。2026-11-14 source audit 發現限價撤單與 resting LIMIT fill classification 仍呼叫 `getUserInvestor()`；Career getter 會 fail closed，導致命令在既有 receipt 內拋例外。已以 owner-bound identity predicate 修正，production compile 通過，AC13 獨立 source re-review PASS、無 P0–P3。未執行動態成交／撤單驗證；原始結案未執行 fault injection 或 UI；後續共用編譯證據列於下。Career save/load/restore/publish 仍未開啟，`CareerStorageCapability` 維持 `UNSUPPORTED`。

**後續共用編譯證據（2026-11-14）：**E3B.17 follow-up 修復本 Phase 的兩項型別引用；後續 shared compile recovery 再修復其他 E3B owner blockers，`mvn -q -DskipTests compile` 通過，五個定向測試類別 22/22 通過，其中 AccountLedger owner-key authorization 1/1。這些測試未驗證 E3B.3 的 partial account/audit failure、撮合／撤單 fault injection、併發鎖序或 Legacy/Sandbox parity；Career persistence 仍關閉。

## Goal

為新 trusted Career 建立 authoritative `PLAYER_LIMIT_ORDER` owner，從玩家有效限價意圖通過 admission 起，保留拒絕、接受、掛單成交與取消歷史。令帳務、OrderBook、E3B.2 成交歷史及本 owner 的提交結果可分類；不能證明時 fail closed，保留已確認前綴。

## Architecture Decision Reference

- [E3B exact-continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：E3B.3 owner、intent identity、聯合 reservation、DTO 與 capture boundary。
- [E0 Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)：Career account/book mutation typed outcomes、unknown/freeze、撤單與 FOK reservation failure contract。
- [採納的 E3B.3 proposal](../architecture/proposal-e3b3-career-player-limit-order-history.md)。

## Dependencies

- E3B.1 trusted Career identity/origin 與 E3B.2 committed-player-trade history owner。
- E3B.5 active OrderBook owner、E3B.11 day/tick owner、E3B.16 Market Maker owner已完成；僅沿用其現有 boundary。
- Existing E1 order admission、E2 close cancellation 與 E3A.7 safe player-facing error projection。
- E3B/E0 ADR addenda approved on 2026-11-14.

## In Scope

1. 新 trusted Career 專用、model-private revision 1 `PLAYER_LIMIT_ORDER` owner；在 bootstrap 前安裝，綁定 CareerId、exact model/root origin，記錄單調 intent/event sequence、coverage/completeness 與 immutable internal events。
2. 玩家正式限價 BUY/SELL 的 intent context。Generation、preview 與權威輸入有效性檢查先於 receipt 和 history identity；有效命令於 risk evaluation 前取得 intent ID。可安全分類的風險業務拒絕保留固定安全原因；stale、preview、無效輸入與 Career admission 前拒絕不建立事件。
3. 來源受限的一次性玩家命令 capability，明確區分玩家 limit intent、一般 TICK／NPC nested order、玩家 MARKET、手動撤單、cancelAll 與 CAREER_CLOSE_CANCEL。不可只以 generic TICK 或 PLAYER_CANCEL receipt 代表玩家來源。
4. ACCEPTED event 綁定 OrderBook world sequence，記錄 submitted/adjusted price、original quantity、day/tick 及必要 side/lifecycle。Rejected、accepted、fill、cancel 的 payload 在權威 mutation boundary 捕獲 immutable scalar；不保存 live Order/Trader/account、對手方私有資料或自由格式錯誤。
5. 普通與 FOK 成交的 E3B.2/E3B.3 joint pre-reservation。每筆有玩家參與的成交預留一筆 E3B.2；每個被消耗的玩家 resting LIMIT order 各預留一筆 E3B.3 fill event。NPC↔NPC 不建立玩家事件。玩家 MARKET synthetic 參與仍保留 E3B.2 entry。FOK 在 initiator freeze 和 batch settlement 前為完整 plan 預留；預留失敗不得開始該成交/batch。已確認前綴依原順序保留。
6. 對手方同為玩家 resting LIMIT 時，以一筆 E3B.2 trade sequence 關聯兩筆 E3B.3 order fill event。Fill 與 fill-after remaining quantity 由 engine mutation cut 產生，之後不得重讀可變 Order。
7. 手動單筆取消、`cancelAll` 與 Career close 使用封閉取消來源；撤單事件只在 OrderBook/account outcome 確認後提交，記錄取消時 remaining quantity。批次僅承諾已完成前綴。
8. Career-only typed mutation outcome：`SUCCESS`、`NOT_COMMITTED`、`COMMITTED_WITH_AUDIT_FAILURE`、`UNKNOWN`。`NOT_COMMITTED` 可表示帳務與簿未提交、而必要 audit tail 未變或已完整追加正確的失敗 audit；容量預留不足且尚無 receipt/account/book mutation 是零 mutation 拒絕。一般 boolean/exception 不自動映射安全結果。
9. 已提交但 history/audit 發布失敗時保留已確認狀態、標 `INCOMPLETE` 並 sticky freeze；結果不明時保留 reservations、標 `IN_DOUBT`/`INCOMPLETE` 並阻止重試、unfreeze、tick/day advance。engine lock 內僅可無等待發出 pending latch；root/model freeze 在既有鎖序下完成。
10. 必要的 internal immutable owner copy/capture seam，只允許 trusted active Career、quiescent boundary、無 in-flight admission 或未決 reservation 且 owner complete 時取得；不接入 all-owner frame。

## Out of Scope

- 玩家 MARKET whole-intent history、玩家發起 FOK、NPC 全委託歷史、普通 Career public history query 或 UI。
- Legacy/Sandbox 或舊 Career entry path 語義、E3B.2 producer contract、OrderBook 撮合價格與既有 observer 順序變更。
- E3B all-owner frame、Career save/load/restore/publish、E3C durability、branching 或 close recovery。
- 新的 history hard cap、eviction、retention policy；不得以存檔 byte limit 猜事件配額。
- 原生 UI 驗收或其他 UI 修改。

## Affected Modules / Files / Contracts

- 新的 `StockMainAction.model` Career player limit-order history owner、immutable DTO/event/reservation/result types。
- `StockMarketModel`：trusted Career bootstrap、intent/context admission、typed receipt/source、owner publication/capture、cancelAll 與 close seam、sticky failure。
- `OrderBook`：Career-only submit/cancel/fill outcomes、resting player LIMIT fill payload、普通/FOK joint reservation，保留 Legacy/Sandbox 舊 contract。
- `AccountLedger` / `UserAccount`：Career reserve/release typed outcome 或能提供相同 positive proof 的窄 seam；不改一般 boolean contract。
- `PersonalAI`、`PersonalTradeService`、`StrategyPipeline`、`IntentExecutor`：僅在必要處傳遞 authoritative limit-intent identity/source，避免 TICK nested NPC 誤認為玩家。
- `GameSessionRuntime`：傳遞已驗證 generation 的正式 Career player limit/cancel command boundary；維持 root→model→book→account 鎖序。
- 本 Phase、E3B/E0 ADR、owner inventory、`docs/architecture/gaps.md` 與 Career parent status。

## Acceptance Criteria

- AC1：只有 fresh trusted Career 在首個 bootstrap mutation 前安裝 owner；舊 Career、Legacy、Sandbox 不會升格或回填。
- AC2：invalid/stale/preview/admission 前拒絕不產生 intent/event；有效 Career 限價命令在 risk check 前取得穩定 intent ID；已知業務拒絕能保存固定安全分類。
- AC3：權威來源 capability 可證明是玩家限價命令，且不會將 nested NPC/TICK action 誤記為玩家；不能證明時在 account/book mutation 前拒絕並 fail closed。
- AC4：接受事件只在明確接受後提交，包含權威 world sequence 和核准 scalar 欄位；拒絕、接受、成交、取消事件序號單調且不回用。
- AC5：每筆玩家參與 fill 一筆 E3B.2；NPC↔NPC 零玩家事件；每個消耗中的玩家 resting LIMIT 產生對應 E3B.3 event；雙玩家掛單共用一筆 E3B.2 reference；MARKET synthetic 不被誤記為 resting LIMIT。
- AC6：普通及 FOK joint reservation 發生於任何相關 settlement 前；FOK initiator reservation 在所有預留成功前不 freeze。可證明未提交時按 policy release；未知時保留並 latch。
- AC7：撤單 source 精確區分手動 single/cancelAll/close；只記錄確認完成的撤單；批次失敗保留成功前綴；未知撤單不重試。
- AC8：四種 typed outcome 互斥且完整涵蓋確認成功、未提交且 audit 狀態可證明、已提交但 publication 失敗、以及 domain/audit outcome 不明。舊 boolean/exception 不被直接解讀成安全 outcome。
- AC9：Career committed publication failure 與 unknown 分別標記；不回滾已確認 mutation、不重送、不 unfreeze；freeze 遵守鎖序且不在 engine lock 反取 root lock。
- AC10：owner DTO 不洩漏 private counterparty data/live alias/freeform exception；capture 僅限可信、quiescent、complete boundary；Career storage 保持 `UNSUPPORTED`。
- AC11：Legacy、Sandbox、舊 Career path、E3B.2 owner、E1/E2 lifecycle、E3A.7 safe player-facing errors、V1/V2 bytes/fingerprint 及 UI 均維持既有語義。
- AC12：Phase 文檔、owner inventory、gaps 與 parent status 對應實際完成程度，清楚記錄 source-only 證據與動態 residual。
- AC13（rework）：Career player LIMIT owner 判斷只能透過既有 private-constructor `CareerOrderBookTradePublicationAuthority`，並驗證 exact OrderBook、active receipt、model lifecycle 與 engine lock；撤單和 fill reservation 不得呼叫被封鎖的玩家 owner getter，也不得公開玩家 actor alias。判斷在原 reservation/account/book mutation 前完成，NPC／MARKET 行為維持原語義。

## Test Strategy / Expected Evidence

- 依使用者「不要過度驗證」要求與本次 source-only 範圍，不新增或執行 Maven tests/build/compile、fault-injection、runtime、UI 或廣泛驗收。
- 完成後做定向 source/call-chain review、核對所有 career-only submit/cancel/fill/reservation/freeze 分支，以及變更檔 whitespace scan；由獨立 Reviewer 檢查本 Phase AC、ADR、diff scope、failure paths 與 mode compatibility。
- 未執行的動態行為（partial account mutation、audit append failure、FOK/cancel injected failure、lock/concurrency、Legacy/Sandbox parity）逐項保留 residual，不以 source review 宣稱 runtime proof。

## Risks

- 既有 AccountLedger/OrderBook API 先 mutation 再 audit/rollback；任何無法取得正面 typed evidence 的分支必須 `UNKNOWN` 並 freeze。
- 玩家 limit path 目前可能在 generic TICK receipt 下進入下游策略，必須精確約束 command source，否則會把 NPC nested orders 誤認成玩家。
- FOK 需以完整 execution plan 同時預留多個 E3B.2/E3B.3 records；清理 reservation 只可針對可證明仍 `PREPARED` 的項目。
- 本 Phase source-only，不證明 VM resource exhaustion、partial write、lock behavior 或 mode parity；Career history owner 不等於可存檔。

## Rollback

停用新 trusted Career E3B.3 owner/mutation capability，維持新 owner 不完整並拒絕取得其 capture。已確認帳務、OrderBook 與已發布 history 不回滾；任何 `UNKNOWN`/publication failure 場次保持 frozen/incomplete。不得移除或降版 E3B.2 owner、舊 V1/V2 slots、Legacy/Sandbox 行為或既有 dirty work。

## Open Questions

無待使用者決定的產品問題。owner 不設硬容量、淘汰或 retention；無法證明提交結果時保留未決狀態並凍結 Career。

## Implementer Boundary

只修改本 Phase 所列 Career E3B.3 runtime seam、新 owner/types、必要既有 call-chain files 與對應 docs。保留現有未提交與 untracked 工作。不得修改 UI、E3B.2 DTO contract、Legacy/Sandbox semantics、persistence capability、V1/V2、E4 或其他 owner DTO。發現需要改 lock ordering、public contract 或 owner domain boundary 時停止並重開 ADR。

## 執行與複審結果（2026-11-14）

- **AC1–AC4：PASS（source review）** — fresh trusted Career 才安裝 owner；有效玩家限價命令在風險路徑前建立 intent；OrderBook 確認入簿後發布 ACCEPTED；ordinary/FOK 消耗玩家 resting LIMIT 時保存 fill scalar 並引用同一筆 E3B.2 producer sequence。
- **AC5–AC6：PASS（source review）** — ordinary 與 FOK 在 settlement 前聯合預留 E3B.2/E3B.3。`NOT_COMMITTED` 清理失敗時不重試，仍為 PREPARED 的 reservation 逐項 best-effort 標為 IN_DOUBT，然後 sticky freeze。
- **AC7–AC9：PASS（source review）** — 手動撤單、cancel-all、Career close 以不同 admission purpose 記錄確認成功的逐筆前綴；typed account outcome 與 committed-publication failure 走保留已提交狀態、未知則 freeze 的邊界。
- **AC10–AC11：PASS（source review）** — root/model/book permit 產生 immutable owner-only DTO；in-flight、frozen、incomplete、未決 reservation 或 OrderBook 對帳不符時拒絕 capture。未接 all-owner frame/persistence；Legacy/Sandbox 舊路徑維持既有分支。
- **AC12：PASS** — Phase、owner inventory、gaps、E3B/E0 ADR 狀態與 E1–E4 master progress 已同步。
- **Reviewer：**初審提出 ordinary/FOK reservation-release failure 缺少 fail-closed 的 P1；修正與 helper 收斂後複審確認該項已解，無未解 P0/P1。source review 不代表動態證明。
- **Whitespace：**OrderBook、AccountLedger、UserAccount 的 scoped `git diff --check` 通過；新 owner/DTO/Phase/proposal trailing-whitespace scan 無命中。整體工作樹檢查仍報 `StockMarketModel.java:2523` 一行既有、非本 Phase 尾端空白，保留未改。
- **驗證狀態：**E3B.3 原始結案時依使用者要求未跑測試、Maven、compile/build、runtime、UI 或 fault injection。E3B.17 follow-up 修正兩個 E3B.3 符號解析問題；該次 compile 仍因其他 E3B owner blockers 停止。後續 shared compile recovery 修復其餘 blockers，production compile 通過，五個定向測試類別 22/22。partial account/audit failure、permit/lock/concurrency 與 Legacy/Sandbox parity 未動態驗證。共享 tracked source 有先前 dirty edits，Git HEAD 無法完整隔離本 Phase diff；列為 scope-attribution residual。

## Rework：Career 玩家 LIMIT 身分判斷（2026-11-14）

- **Source finding：**`OrderBook.cancelTrustedCareerOrder` 和 `prepareCareerPlayerLimitOrderFillReservation` 曾透過 `StockMarketModel.getUserInvestor()` 比對玩家身分；Career restricted getter 明確丟出 `IllegalStateException`。因此玩家 resting LIMIT 撤單與限價成交預留在 reservation 前可能中止。這是 source/call-chain 推論，未做動態重現。
- **修正：**兩處改呼叫既有 `CareerOrderBookTradePublicationAuthority.isPlayerLimitOrder(candidate, order)`。model predicate 先驗證 bound authority/book、active Career admission receipt、phase epoch、model lifecycle lock 與 OrderBook engine lock，再只回傳 exact player + LIMIT 的 boolean；不傳出 `PersonalAI` alias，不改一般 getter。判斷在撤單/成交 reservation 及 account/book mutation 前。
- **原 Review 限制：**原 E3B.3 review 未涵蓋這兩個 raw getter 呼叫鏈，不能視為此 rework 的驗收證據。
- **Reviewer：**AC13 獨立 source review PASS，P0–P3 無發現。確認 authority/book identity、active receipt、phase epoch、lifecycle lock 與 engine lock 均有驗證；撤單及 fill predicate 位於 E3B.3 reservation／account／book mutation 前；不重複消耗 close receipt、不暴露 `PersonalAI` alias，OrderBook 無 raw getter call，Legacy/Sandbox 舊分支保留。
- **驗證：**`mvn -q -DskipTests compile` 通過；未新增或執行測試。未做動態成交、撤單、收盤撤單、併發或 fault-injection 驗證。
