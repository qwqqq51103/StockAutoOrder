# Phase 3B.10 E3B.36C：成交歷史與帳戶／OrderBook 同切面擷取

## Phase ID 與狀態

`PHASE_3B_10_E3B_36C_CAREER_TRADE_BOOK_ACCOUNT_CAPTURE_CUT` — `DONE_WITH_RESIDUAL_RISK`（Architect `ACCEPTED_WITH_GATES`，Reviewer `PASS_WITH_RESIDUAL`，2026-11-17）

## Goal

在單一可信 Career root/model/OrderBook capture cut 內，先擷取 E3B.36A 玩家成交歷史，再沿用 E3B.5 同一帳戶獨占區擷取 37 個帳戶與 active OrderBook 並完成 reservation 對帳，輸出僅涵蓋三個 owners 的 immutable detached cut。

## In Scope

- 固定用途、package-private trusted root composite route；在一次 root lifecycle admission 中發行 E3B.36A 與 E3B.5 專用 root permits。
- 固定用途 composite child permit 與 `CareerCommittedTradeOrderBookAccountCaptureCut` DTO。
- 在同一 root lifecycle → model lifecycle → `orderBookLock` → OrderBook `engineLock` 範圍內，先複製 committed-player-trade owner，再進入既有 account-exclusive lease 擷取 participant accounts／ledger、OrderBook／sequence 並核對 reservations。
- 比對 root/model/book/owner/thread 與 CareerId、generation、day、phase、trading ticks、phaseEpoch、simulation tick；交易 symbol 由 E3B.36A identity 綁定並與 model symbol 對帳。
- 更新 E3B ADR、owner inventory、gaps、E1–E4 phase index 與 GDD 09 進度。

## Out of Scope

- 完整 all-owner frame、其餘 NPC/RNG/公開歷史 owners、E3B.36B Lao Wang support、restore/rebind、codec/repository、save/load/publish 或提高 `CareerStorageCapability`。
- 修改 E3B.5／E3B.36A writer、撮合、結算、帳務、reservation 語義、單 owner API、Legacy/Sandbox、V1/V2、News、玩法或 UI。
- 依 E3C.2 Windows backend source gate 建立檔案、寫入 bytes、rename 或宣稱 durability。

## Architecture Decision Reference

- [E3B exact-continuation ADR：E3B.5、E3B.36A 與 E3B.36C addenda](../architecture/adr-career-exact-continuation-e3b.md)
- [E3B.5 Career OrderBook active-state/account capture](PHASE_3B_10_E3B_5_CAREER_ORDERBOOK_ACTIVE_STATE_OWNER.md)
- [E3B.36A committed-player-trade owner capture](PHASE_3B_10_E3B_36A_CAREER_COMMITTED_PLAYER_TRADE_OWNER_CAPTURE.md)
- Architect E3B.36C decision: `ACCEPTED_WITH_GATES`.

## Dependencies

- E3A trusted root/model quiescent boundary 與 `CareerAccountMutationGate`。
- E3B.2 committed-trade owner，E3B.4 participant account/ledger owner，E3B.5 OrderBook owner，E3B.36A trusted capture permits。
- E3B.36C source gate：E3B.2 prepare/settlement/publication writer 必須持續經受控 model lifecycle；若發現可繞過路徑，停止本 Phase 且不得宣稱共同切面。

## Affected Modules / Files / Contracts

- `GameSessionRuntime`：composite root route、一次 root admission 下 permit 發行及 finally 撤銷。
- `StockMarketModel`：一次 model capture route、既有 root/history/close/tick/receipt/publication gates 與前後 stamp 核對。
- `OrderBook`：engine lock 連續持有時按指定順序擷取兩個既有 child owners。
- `CareerParticipantAccountCapturePermit` 與 `CareerCommittedPlayerTradeHistoryCapturePermit`：child lifetime/revocation 與同 cut 使用。
- 新增 `CareerCommittedTradeOrderBookAccountCaptureCut` immutable DTO，以及一個 focused regression test class。

## Acceptance Criteria

1. 新入口固定用途、package-private、typed、one-shot；不得巢狀呼叫兩個舊 root wrapper，不接受 callback、Supplier 或任意 owner getter。
2. 兩組 root permits 於同一 root lifecycle admission 發行，且綁相同 trusted root/model、CareerId、generation、day、phase、trading ticks、phaseEpoch、simulation tick 與 thread；trade symbol 等於當前 model symbol。子 permits 綁同一 model/book/owner/thread。任何錯綁、重放、過期或 stamp 差異均 fail closed。
3. 同一 engine lock 內先執行 E3B.36A 原成交 owner copy/驗證，再執行 E3B.5 原 account-exclusive account＋OrderBook copy 與 reservation reconciliation；兩段之間不釋放 engine/model/book/root boundary。
4. 保留 `preparedReservations == 0`、COMPLETE coverage、連續 producer sequence／high-water 與 E3B.5 資產凍結對帳。異常時不修補 live owners、不發布部分 cut。
5. 重用 root history/close failure、active history pass、`CLOSE_PENDING`、active root/model tick、in-flight receipt/publication、settlement in-doubt、closed/retired root/model 等 fail-closed gates。sticky failure 不因 capture 拒絕而清除。
6. 所有 root/child/composite permits 在 `finally` 撤銷；account lease、engine lock、`orderBookLock` 與 lifecycle boundary 依既有結構釋放。capture 不執行 tick、撮合、決策、RNG、callback 或 I/O。
7. Composite 只列出 `PLAYER_COMMITTED_TRADE/PLAYER_PRIMARY`、`CAREER_PARTICIPANT_ACCOUNT_LEDGER/CAREER_ROSTER`、`CAREER_ORDER_BOOK/CAREER_ORDER_BOOK` 三個 owners，保留既有 DTO 原值與 stamp；整體狀態明列 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。不宣稱 all-owner consistency 或開啟 persistence。
8. E3B.5／E3B.36A 單 owner API、Career/Legacy/Sandbox 與 V1/V2 行為均不變。
9. focused test 驗證真實 Career player fill 後三份 DTO stamp 相同且 reservation 對帳已完成；錯 generation 拒絕後，同場次合法 capture 仍可成功。只執行該測試類與 production compile，不跑 full suite/UI。

## Test Strategy / Expected Evidence

- `mvn -q -DskipTests compile`。
- 一個針對 composite route 的 focused test class：實際 player 成交、同 cut 三 owner stamp/high-water/reservation cross-check，以及無狀態改變的錯 generation 拒絕與後續合法 capture。
- 窄幅 source review：writer/model lock 來源、engine lock 連續範圍、account-exclusive lease、所有 failure gates、permit finally 與三 owner manifest。
- 動態競態、permit misuse 全矩陣、Legacy/Sandbox long-run parity、其餘 owners 與 complete dirty-tree attribution 明列為 residual。

## Risks

- 若 E3B.2 owner writer 能繞過 model lifecycle／engine boundary，成交 snapshot 與 account/book cut 不能宣稱一致，立即停止。
- 任一鎖在兩個 owner copies 間釋放、重入舊 root wrapper 或 permit 可重用，都會破壞共同切面。
- 三 owner cut 不代表完整 Career continuation、完整歷史或其他 owner 的共同狀態。

## Rollback

只移除 composite DTO、root/model/book composite route、相關 child-permit lifecycle seam 與本 Phase 文件索引；保留 E3B.5／E3B.36A 原 capture、live owner、writer 及 Career storage fail-closed 行為。

## Open Questions / Stop Conditions

無待定產品數值。若無法單次發行並比對兩組 root permits、無法在同一 engine-lock 範圍按順序 capture、找到可繞過 model lifecycle 的成交 owner writer、既有 failure gate 無法重用，或 permits/leases/locks 無法於 `finally` 撤銷及釋放，停止並維持 `PENDING`；不得放寬 gate 或改走其他路徑。

## Implementer Boundary

只實作 E3B.36C 三-owner composite cut 與直接文件及 focused test；不得加入其他 owners、完整 frame、storage/restore/publish 或 gameplay/UI 變更。完成後交獨立 Terra Max Reviewer。

## Implementation Evidence and Acceptance Results

- Production compile：`mvn -q -DskipTests compile` 通過。
- Focused regression：`mvn -q -Dtest=GameSessionRuntimeCareerCommittedTradeOrderBookAccountCaptureCutTest test` 通過，1/1。測試使用實際 Career player fill、保留一張 NPC working order／reservation，驗證三-owner stamp 與有效共同擷取；錯 generation 被拒後，合法擷取可成功。
- AC1–AC5、AC7–AC9：PASS。AC6：source review PASS；兩張 root permit 均在同一 `try/finally` 生命週期簽發／撤銷，第二張簽發或後續擷取失敗時已簽發 permit 會撤銷。
- 獨立 Terra Max review：`PASS_WITH_RESIDUAL`，原 AC6 permit 泄漏 P1 已修正，無未解 P0/P1。
- P2 residual：未動態注入第二張 root permit 簽發失敗，也未以不一致 reservation 驗證拒絕；這兩項依 source review 確認。本 Phase 未跑 full suite、stress 或 UI。
- 結果限制：DTO 僅含三個 owners，continuity 仍為 `UNKNOWN_UNPROVEN`、coverage 為 `INCOMPLETE`；all-owner frame、restore、storage、Career save/load/publish 仍未開放。
