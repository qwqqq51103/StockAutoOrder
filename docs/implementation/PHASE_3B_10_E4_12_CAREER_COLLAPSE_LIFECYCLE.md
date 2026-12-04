# Phase 3B.10 E4.12：Career Collapse in-memory lifecycle

## 狀態

`DONE_WITH_RESIDUAL_RISK`。使用者已採納 E0-4「收盤後自願結束」，並已採納[生命週期 ADR 增補](../architecture/adr-career-day-lifecycle-e0.md#addendum-e412-career-after-market-voluntary-collapse)。Runtime 與 formal command/query 已接線，production compile 與窄幅獨立 review 通過；未新增或執行測試。Career storage 與原生 UI 仍在範圍外。

## Goal

依已採納 E0-4 規則，為淨資產低於 NT$100,000 的 Career 提供可操作的結束流程：舊場次保留結算與研究供唯讀查詢，並可建立無繼承的獨立新 Career。

## In Scope

- 使用已採納的 `< NT$100,000` Collapse 門檻；現值沿用 E0-4，不調整資金、資產或角色成長規則。
- 由 `GameSessionRuntime` 擁有與線性化 Collapse gameplay state；不得把 gameplay 結束等同 root 技術 `close()`／`retire()`。
- 在使用者選定的觸發點，以同一 root-owned command boundary 讀取正式玩家帳戶與行情估值。
- Collapse 成功後拒絕新的 tick、下單、交易、速度變更及次日 lifecycle mutation；保留舊 root 的結算、交易歷史與 PlayerResearch 唯讀查詢。
- 使用既有 `GameSessionRuntime.createCareer(...)` 路徑建立新 Career，驗明新的 CareerId、NT$10,000,000 初始資金、零持股與無舊假設／證據繼承。
- 新增直接描述觸發方式、net asset snapshot、latch 原子性及唯讀保留語義的窄幅 lifecycle ADR addendum。

## Out of Scope

- Career save/load、restore、跨程序保留、E3 storage enablement；`CareerStorageCapability` 維持 `UNSUPPORTED`。
- 原生 UI、Career News、事件來源／頻率、Legacy／Sandbox 行為。
- 改變 E0-4 的門檻、初始資金、研究保留或資產繼承規則。
- 清除或刪除舊 Career 記錄，關閉舊 root，或將資料搬到新 Career。

## Architecture Decision Reference

- [Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md#addendum-e412-career-after-market-voluntary-collapse)。
- [E0-4 Collapse trigger decision](../design/CAREER_E0_4_COLLAPSE_TRIGGER_DECISION.md)，`ADOPTED_OPTION_A`。

## Dependencies

- E1 root-owned tick/command admission。
- E2 `CLOSE_PENDING`／`AFTER_MARKET` lifecycle 與 DAY 委託撤單（僅 AFTER_MARKET 方案依賴既有 close outcome）。
- E4.1 generation-bound command/query facade、E4.2 in-memory Career root、E4.4 settlement summary、E4.5 player trade history、E4.11 research attachments。
- `PlayerAccountSnapshot.toView(double)` 現有正式估值語義；所有價格與帳務資料須來自同一 root-owned admission。

## Affected Modules / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：Collapse state、觸發命令、唯讀／寫入 admission 分界與結果查詢。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：必要時加入 root-authorized Career gameplay gate；不得以 UI gate 代替 model／OrderBook mutation gate。
- `StockMainAction/src/main/java/StockMainAction/application/formal/`：generation-bound Collapse 與結果 DTO/command；只在已選定語義要求時新增。
- `docs/architecture/adr-career-day-lifecycle-e0.md`、`docs/architecture/gaps.md`、本 Phase 與 E1–E4 索引。

## Acceptance Criteria（決策選定後定稿）

1. 只接受玩家明確命令；同一 root-owned admission 綁定 CareerId、generation、expected day，確認 `AFTER_MARKET`、E2 close completed/summary confirmed、無 working orders 或未核對 reservation，再以同一 root→model lock 讀正式玩家帳務與行情估值。`portfolioValue() < NT$100,000` 才符合，等於門檻不符合；無效行情、非有限估值或來源不完整時不得 latch。
2. 沒有玩家命令時即使低於門檻仍可繼續原 Career。成功命令原子提交不可逆 Collapse result/latch；同一 generation/day 重複呼叫回傳既有結果，stale generation 拒絕。不得部分關閉交易又允許後續 tick。
3. Collapse 後所有可變 root command、scheduler tick、委託／交易、速度變更與進入新交易日皆在首副作用前被拒絕；唯讀結算、成交與研究查詢保留。E2 DAY 委託收尾不重複執行，也不重複釋放資產。
4. 舊 root 仍可讀取本人結算、成交歷史、已建立研究假設與附件；這些查詢不會透過 lazy update 推進市場或改寫 root。
5. 新 Career 建立新的 CareerId/root，初始現金 NT$10,000,000、零持股，且不帶入舊 Career 的資產、研究或交易歷史。
6. Legacy／Sandbox 與已開啟的其他 root 不受影響；Career save/load 仍明確回報 `UNSUPPORTED`，不宣稱跨程序保留。
7. Production compile 通過；執行一次窄幅獨立 source review。依使用者「不要過多驗證」指示，不新增或執行測試；動態觸發與鎖交錯列為未驗證事項。

## Test Strategy / Expected Evidence

- Production compile。
- Source review 核對估值輸入、門檻邊界、觸發命令首副作用前的 root/model admission、所有變更路徑共用 latch、唯讀查詢不推進、DAY order close boundary 與獨立新 root 建立路徑。
- 不啟動 UI、不執行全面測試、不宣稱實際觸發與並行交錯已動態驗證。

## Risks / Rollback

- Collapse 是不可逆的同場次玩法終止；latch 或命令 admission 不完整會造成已結束場次仍可交易。
- 舊場次保留只限目前記憶體 root；程序結束後資料遺失，直到 E3 exact continuation 完成。
- Rollback 停用 Collapse command 並移除尚未發布的新 root/model latch；不得重設或搬移帳務、交易、結算與研究資料。若已建立新 Career，保留兩個 root 的獨立 identity，不合併歷史。

## Outcome / Evidence

- `endCareerAfterClose(...)` 綁定 expected generation/day，在 root→model admission 核對 AFTER_MARKET、completed close、已確認 summary 及無 working orders／未核對 reservation，再用 `PlayerAccountSnapshot.toView(price).portfolioValue()` 計算同切面淨資產。`< 100000.0` 才發布終止結果；未達門檻只回傳 `NOT_ELIGIBLE`，不 latch。
- Collapse result 與 root 的技術 lifecycle 分開保存。Collapse 成功後由 model mutation admission、Account mutation gate 與 root scheduler／publish guard 拒絕玩法寫入；結果、結算、成交與研究查詢保留。排程 handles 在 root lock 下摘除，清理在鎖外執行。
- `FormalTradingCommandGateway.endCareerAfterClose(...)` 與 `FormalTradingQueryFacade.readCareerCollapseOutcome(...)` 提供 generation-bound command/query。既有 `GameSessionRuntime.createCareer(seed, clock)` 每次配置新 CareerId/root，建立新的 10,000,000 現金、零初始持股個人帳戶與空白研究簿。
- Verification: `mvn -q -DskipTests compile` 通過。獨立窄幅 review 與 publish guard re-review 均無 P0/P1/P2。依使用者要求未新增或執行測試；實際門檻觸發、跨執行緒鎖交錯與 scheduler 清理故障仍未動態驗證。

## Open Questions / Stop Conditions

- 若同 root 同時讀寫估值、不能證明 close summary 與 DAY 委託收尾、唯讀 research command 會隱性 mutate，或 root/model lock order 無法線性化，停止相關實作並重開 lifecycle ADR。

## Implementer Boundary

僅實作採納的 in-memory Career Collapse lifecycle。不得啟用 storage、改動新聞／NPC 規則、加入 UI 或擴及其他模式。
