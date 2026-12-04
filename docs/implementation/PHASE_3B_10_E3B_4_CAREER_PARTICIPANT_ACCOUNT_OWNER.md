# Phase 3B.10 E3B.4 — Career participant account/ledger owner snapshot

## Phase ID 與狀態

`PHASE_3B_10_E3B_4_CAREER_PARTICIPANT_ACCOUNT_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

為新建且 trusted 的 Career 場次建立 revision 1 的唯讀 immutable participant account/ledger owner snapshot，涵蓋固定 roster 中全部 37 個 participant 的帳戶狀態、帳本 audit high-water 與現存 bounded audit tail。這是 E3B 的單一 owner DTO，不是 all-owner frame，也不會開啟 Career persistence。

## In Scope

- 以既有 Career constructor roster 的固定 role 與 constructor ordinal 建立穩定 participant/account ID；不新增可變 registry。
- 同一次 `AccountLedger` monitor 取得每個帳戶的 `AccountSnapshot`、權威 private `auditSequence` 及完整現存 audit tail。
- 對 37 個 role slots、帳戶唯一性、Career mutation gate 綁定及 audit chain 做 fail-closed 驗證。
- 保留現有 1,000 筆 audit 上限，明確記錄 retained tail 起始序號與是否遭截斷。
- 新增與 E3A probe 分離的 root-authorized one-use account owner capture route，遵守既有鎖序。
- 更新 owner inventory、Gap、E1–E4 進度總表及本 Phase 執行紀錄。

## Out of Scope

- 重用或包裝 E3A `CareerCoreCaptureFrame`。
- OrderBook queue、order sequence/age/history、成交歷史、RNG、研究、Event/News、其他 owner DTO、all-owner frame 或跨 owner reservation reconciliation。
- Account settlement/write path、凍結／解凍語義、audit retention/capacity、鎖序、Legacy/Sandbox 行為。
- Restore、save/load、publish、repository、E3C、公開 Career account query、Career UI/native UI。
- 撰寫本 Phase 時尚未採納的 E3B.3 限價委託歷史提案及其他產品提案；E3B.3 後續已獲採納並另行完成，本 Phase 仍不包含該 order-history owner。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)。
- Architect E3B.R3 判定：沿用現有 AccountLedger owner，僅增加 immutable snapshot 且不改寫入、owner 或鎖序，無須新增 ADR；不得把 E3A probe 當 E3B continuation 輸入。
- 沿用鎖序：root lifecycle → model lifecycle → model `orderBookLock` → `OrderBook.engineLock` → account exclusive lease → ledger monitor。

## Dependencies

- E3A.6 capture admission 與 E3A.12 closeout。
- E3B.1 trusted Career origin/CareerId/generation。
- E3B.2 committed player-trade history owner 及 settlement outcome unknown/failure freeze。
- E3B.R1 RNG owner 與 E3B.R2 Event/News disabled-policy owner僅作 sibling route pattern；不得重用它們的 DTO 或 permit。
- 無 E3B.3 dependency。

## Current State Evidence 與固定 roster

- `StockMarketModel.initializeSimulationCore()` 以具體 constructor loops 建立 MainForce、market makers、retail investors、institutional investors、player 與 noise traders；named actor binding 在既有 actors 建立後執行，不新增 participant。
- 固定 Career slots 為 `MAIN_FORCE:1`、`PLAYER:1`、`MARKET_MAKER:1..5`、`RETAIL_INVESTOR:1..15`、`INSTITUTIONAL:FOREIGN:1..2`、`INSTITUTIONAL:INVESTMENT_TRUST:1..2`、`INSTITUTIONAL:DEALER:1..3`、`NOISE_TRADER:1..8`，共 37 slots。
- 每個 slot 以 participant role 與 constructor ordinal 識別；不使用 display name、物件身分、hash 或 `AccountLedger.ledgerSequence` 產生穩定 ID。可用物件身分只用於偵測重複 account alias。
- `AccountLedger` 另存 private `auditSequence`，現存 audit tail 上限 1,000；分開呼叫 `snapshot()` 和 `auditTrail()` 無法形成原子 owner copy。

## DTO 與 audit contract

- 新增 revision 1 DTO，固定 owner kind `CAREER_PARTICIPANT_ACCOUNT_LEDGER`、instance `CAREER_ROSTER`、capability `PRESENT`。
- Capture stamp 至少含 CareerId、generation、day、trading phase、`CareerTradingDaySnapshot.phaseEpoch`、completed trading ticks、simulation tick。
- 每個 participant row 含穩定 participant/account ID、role、ordinal、AccountSnapshot、權威 audit high-water、retained start/count、`auditTailTruncated` 與 defensive immutable audit entries。
- DTO 不得持有 Trader、UserAccount、AccountLedger、lock、gate、callback 或 mutable list alias。
- audit tail 必須不超過 1,000 筆；空 tail 僅允許 high-water 為 0；非空 tail 須 contiguous、末筆序號等於 high-water、每筆 `before` 等於前筆 `after`，且目前 state 等於末筆 `after`。不一致時拒絕 capture。
- tail 首序號大於 1 時明確標記截斷；此 bounded tail 不宣稱完整生涯或 30 日 history coverage。不得延長保留或改寫 `AccountLedger.record()`。

## Acceptance Criteria

1. Revision 1 DTO 僅可從 active trusted Career root 取得，包含正確 capture stamp 與完整 37 個固定 role/ordinal slots；未知、缺漏、重複 slot、數量偏差或重複 account reference 均 fail closed。
2. 每個 row 的 AccountSnapshot、audit high-water 與 retained tail 在同一 ledger monitor acquisition 下複製，並依 audit contract 驗證；不從 tail 推導 high-water。
3. Capture 使用獨立 one-use permit，綁定 exact root/model/book/CareerId/generation/day/phase/phaseEpoch/ticks/simulationTick/thread；拒絕 stale 或重複 permit、untrusted/Legacy origin、bootstrap 未完成、非 quiescent boundary、account gate 不匹配，以及 settlement unknown、committed-audit、close/publication 等既有 failure latch。
4. 實際鎖取得遵循 ADR 次序；capture 不呼叫 callback/I/O、不改 account/audit/order/RNG/game state，也不回傳 mutable aliases。
5. Audit tail truncation 明確保留；上限仍為 1,000，文件不宣稱此 tail 滿足 30 日或完整歷史。
6. 不修改 Legacy/Sandbox 行為、Career 公開讀取邊界、帳務寫入／撮合、E3B.3、V1/V2 bytes、restore/save/load/publish、UI 或 E3C；本 DTO 不得被描述為 complete frame。

## 驗收結果

1. **PASS（source）** — snapshot 依 revision 1 固定 role/ordinal 驗證 37 個 slots；model 驗證各 roster 數量、具體 actor/account 類別、法人型別與 account reference 唯一性。reference 僅用於拒絕 alias，不產生 ID。
2. **PASS（source）** — `AccountLedger.captureCareerOwnerState()` 在同一 synchronized monitor 內複製帳戶 state、實際 private `auditSequence` 與 retained tail；拒絕 high-water 不一致、序號不連續、before/after 斷鏈或目前 state 不等於尾端 state。
3. **PASS（source）** — root one-use permit 綁定 trusted active root、model、generation、thread 與完整 day/phase/phaseEpoch/tradingTicks/simulationTick；model 在 bootstrap 完成、quiescent boundary、failure latch、roster 與 gate 條件不符時拒絕。
4. **PASS（source）** — capture route 依 root → model lifecycle → model `orderBookLock` → `OrderBook.engineLock` → account exclusive lease → ledger monitor 執行；DTO 不持有 owner、lock、gate 或 callback alias。
5. **PASS（source）** — DTO 保留 retained audit 起始序號、筆數與 `auditTailTruncated`；仍受 1,000 筆上限，不聲稱完整或 30 日歷史。
6. **PASS（source scope）** — 新路徑與 E3A `CareerCoreCaptureFrame` 分離；未修改寫帳、結算、撮合、公開 Career query、Legacy/Sandbox 契約、V1/V2、restore/save/load/publish、E3B.3 或 UI。

## 實作、驗證與獨立 Review

- 新增 `CareerParticipantAccountOwnerSnapshot`、`CareerParticipantAccountCapturePermit`；在 `AccountLedger`、`UserAccount`、`CareerAccountMutationGate`、`OrderBook`、`StockMarketModel`、`GameSessionRuntime` 加入受限 owner-copy/capture seam。
- Bounded source/call-chain 檢查確認 37 個 constructor slots、authority 綁定、gate membership、immutable DTO、audit 原子複製與 fail-closed 檢查。Scoped `git diff --check` 通過（僅有既有 CRLF/LF 提示）；另對本 Phase 相關的新增／untracked Java 與文件執行 trailing-whitespace scan，沒有命中。
- Terra Max 獨立 source review：**PASS，P0/P1/P2/P3 = 0**；審查範圍限於 E3B.4 新增路徑，不能替整份原有 dirty worktree 背書。
- 未執行 compile/build/tests、動態 permit/thread/lock、audit 0/1,000/1,001 邊界與 Legacy/Sandbox 動態 parity；依本 Phase 驗證限制留為 residual risk。
- 此 Phase 只完成 account/ledger owner DTO，尚未整合 all-owner frame、OrderBook reservation reconciliation 或 Career persistence；Career storage 仍 `UNSUPPORTED`。

## Test Strategy 與 Expected Evidence

- 依使用者「不要過度驗證」要求，不跑 Maven suite、UI 或寬範圍 runtime matrix；本 Phase 僅做 bounded source/call-chain review、field-to-owner 對照、permit/lock-order/roster/audit validator source check、scoped diff review 與 `git diff --check`。
- 不新增或執行測試；動態 permit、thread/lock、Audit 0/1,000/1,001 邊界與 Legacy/Sandbox parity 列為未驗證事項與 residual risk。
- 預期證據：GameSessionRuntime root route → StockMarketModel deterministic manifest → OrderBook engine/account gate → AccountLedger single-monitor copy 的可追蹤呼叫鏈；37 slot 清單與 constructor loop 一致；所有 fail-closed guard 可定位；scoped diff 僅含 owner route 與進度文件；獨立 Reviewer 逐項核對 AC 且無未解 P0/P1。

## Risks 與 Residual Risk

- Roster constructor count、type、order 或 1:1 account 建立若變動，需更新 owner revision/manifest；本 revision 必須拒絕未核准 roster。
- 目前 audit tail 有界且無時間戳，舊帳務記錄不在 DTO 中；不得把 truncation marker 說成 30 日 retention proof。
- AccountLedger 曾有 committed audit failure / settlement unknown 邊界；此類場次不得被 capture 成可信完整 owner state。
- 本 DTO 尚未與其他 owners 原子整合；不能作為可存檔或可 restore 的狀態。

## Rollback

移除本 Phase 新增的 DTO、one-use permit、root/model/OrderBook/account capture route 與本 Phase 文件／進度索引。本回退不得改動既有 E3A probe、E3B.1/.2/R1/R2、AccountLedger write path、現有 dirty work 或 Career storage `UNSUPPORTED` 狀態。

## Open Questions

- 無待使用者決策。若實作時發現固定 roster 數量／ordinal、唯一帳戶建立或 failure-latch 判斷與上述 evidence 不符，停止相關 AC，標記 `PENDING` 並回到 Architect/Planner；不得猜 ID 或放寬 capture gate。

## Implementer Boundary

僅修改新的 E3B.4 DTO/permit 與 `AccountLedger`、`UserAccount`、`CareerAccountMutationGate`、`OrderBook`、`StockMarketModel`、`GameSessionRuntime` 中為此 owner 必要的 additive capture seam，以及本 Phase 指定的進度文件。不得改帳務 settlement/write 行為、撮合、一般 API、E3A probe、其他 owner DTO、E3B.3、all-owner frame、persistence/E3C 或 UI。保留所有既存未提交與 untracked 工作，不回退其他 agent 的改動。

涉及玩家帳戶/持久化的實作與獨立審查使用 `gpt-6.1-terra/max`。實作完成且獨立 Reviewer 未發現 P0–P3 後，本 Phase 定為 `DONE_WITH_RESIDUAL_RISK`；未執行的動態驗證如本文件所列。
