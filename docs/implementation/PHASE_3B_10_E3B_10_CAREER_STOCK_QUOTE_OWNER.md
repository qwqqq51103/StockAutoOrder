# Phase 3B.10 E3B.10 — Career Stock Quote Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_10_CAREER_STOCK_QUOTE_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

新增 revision 1 的 trusted Career model-owned immutable DTO，在同一 model lifecycle cut 精確保存 Stock quote 與模型最後成交量。這只代表目前 bounded owner state 可複製，不代表完整 quote history、all-owner frame 或 Career persistence 已完成。

## In Scope

- Owner kind `CAREER_STOCK_QUOTE`、stable instance `PRIMARY`、revision 1。
- Capture stamp：CareerId、generation、交易日、phase、completed trading ticks、phase epoch、simulation tick、symbol。
- 保存 `StockSnapshot.name`、`price`、`previousPrice`、`volume`，另獨立保存 model `lastTradeVolume`。
- Metadata 固定 `PRESENT`、production continuity `UNKNOWN_UNPROVEN`、history coverage `INCOMPLETE`。
- Root/model one-use trusted capture permit。

## Out of Scope

- Quote history、K 線、分析器、指標、OrderBook、帳務、actor、PlayerResearch、交易日 owner、完整 owner frame。
- Save/load/restore/publish、E3C、Career persistence 啟用或 UI。
- 修改 Stock／lastTradeVolume writer、演算法、更新時機、交易鎖序或 Career public query。
- 重新定義 `StockSnapshot.volume` 的產品語義；此 Phase 只保留原值。
- `initialStockPrice`：source inventory 尚未找到 bootstrap 後的 runtime writer 或 decision consumer，本 Phase 不納入。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`：owner DTO、trusted capture、coverage 與 E3C 邊界。
- `docs/architecture/career-continuation-owner-inventory.md`：Stock writer／capture boundary。
- 沿用 E3B.9 root→model capture pattern，不需新 ADR。若新增 Stock writer 或改 mutation boundary/鎖序，停止並升級架構審查。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.2 player trade-history owner 與 E3B.5 OrderBook active-state owner；capture readiness 依賴 active trusted Career owners/quiescent boundary。
- E3B.9 root/model owner capture pattern。
- Career storage `UNSUPPORTED` 與既有 legacy entry route 狀態維持不變。

## Source Crosswalk

- `Stock.snapshot()` 在 Stock monitor 內複製 name/price/previousPrice/volume；`StockSnapshot` 是 detached record。價格與成交量的來源驗證由 Stock 保留。
- Career 正常改價來自 OrderBook 已成交 fill，經 exact-book writer 呼叫 `Stock.setPrice()`；該 writer 要求 model lifecycle lock、OrderBook engine lock 與有效 mutation receipt。未找到 production `Stock.setVolume()` 呼叫點。
- `lastTradeVolume` 由成交發佈從 transaction volume 獨立寫入；它不可由 `StockSnapshot.volume` 推算。兩者都在 model lifecycle boundary 下擷取。
- `getCareerMarketSymbol()` 目前對應固定 Stock name；Career `getStock()` 仍拒絕 live owner。一般 `captureStockSnapshot()` 是 public detached quote query，不作 trusted owner permit。
- 擷取沿 root lifecycle → model lifecycle/既有 quiescent failure gate → Stock monitor；不取 OrderBook/account lock。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/CareerStockQuoteOwnerSnapshot.java`：revision 1 owner DTO 與 stamp。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：trusted internal capture route/model permit；不放寬 `getStock()`。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：generation-bound root permit/route。
- `docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md`：owner status/evidence。

## Acceptance Criteria

1. DTO 固定 revision/kind/instance/capability/continuity/coverage；`PRESENT` 只表示 bounded state 可複製。
2. Capture 僅由 active trusted Career root 授權，綁 root/model/CareerId/generation/thread/完整 capture stamp；root/model permits 單次使用並在 finally 撤銷。
3. Model 只在 lifecycle lock 與既有 quiescent/failure gate 下擷取；非 trusted、bootstrap 未完成、detached/retired/closed、frozen、close/in-doubt、settlement/publication failure 或 in-flight admission 均 fail closed。
4. 原樣保存 Stock snapshot 四欄與獨立 `lastTradeVolume`；不從成交、其他 owner、capture tick 或其他 quote 欄位推算。
5. 要求 Stock name 與 stamp symbol 相符、price/previousPrice 有限正值、Stock volume/lastTradeVolume 非負；缺失／不合法來源拒絕 capture。
6. Stock snapshot 與 `lastTradeVolume` 在同一 model lifecycle cut 捕捉；不執行 tick、撮合、restore、callback 或 owner mutation。
7. 不修改 writers、鎖序、Legacy/Sandbox、Career `getStock()` denial 或 `captureStockSnapshot()` contract。
8. DTO 不接 all-owner frame/V1/V2/persistence；Career storage 維持 `UNSUPPORTED`。

## Test Strategy / Expected Evidence

- 只建議狹窄驗收：DTO 欄位及非法值、Stock.volume 與 lastTradeVolume 不同時原樣保存、trusted root/one-use/stamp、quiescent/failure 拒絕、Career `getStock()` denial/source review。
- 依使用者「不要過度驗證」要求不新增或執行 tests/build；採 scoped source review 與 whitespace check，未動態驗證項目列 residual。
- 獨立 Reviewer 檢查 AC、lock/permit/caller boundary、owner scope 與文件。

## Risks

- 混淆 `StockSnapshot.volume` 和 `lastTradeVolume` 會破壞來源語義。
- 將一般 quote query 當成 trusted owner authority 會混淆 query 與 continuation。
- 發現其他未受 model lifecycle 管理的 writer 時，同切面假設不成立，必須停止並回報。
- 當前 quote 不代表完整 history 或 Career continuation。
- 工作樹有大量既存 dirty/untracked files；不得覆寫、整理或回退。

## Rollback

移除本 Phase DTO、root/model permit/capture route 與文件條目；保留 Stock guards、committed-price writer、一般 quote query、E3B.1–E3B.9 與既存 dirty work。

## Open Questions

沒有待決產品決策。`StockSnapshot.volume` 產品命名語義未定，但本 Phase 只保存原值。若發現新 writer 或欲讓 DTO 對一般 Career query 可見，停止並回報。

## Implementer Boundary

只實作 Stock quote owner DTO、trusted capture route 與對應文件；不得接完整 frame、改 writers、補 restore、清理其他 dirty files、改 E3C 或 UI。

## Implementation / Review Evidence

- AC1–AC8 passed independent source review; P0–P3 findings: none. Review covered DTO metadata/stamp, root/model one-use permits and `finally` revocation, the lifecycle/quiescent/failure gate, quote/source validation, existing getter/query boundaries, and absence of persistence/all-owner wiring.
- Targeted trailing-whitespace scan of the new DTO/Phase and E3B.10 source/doc excerpts found no trailing whitespace. `git diff --check -- docs/architecture/gaps.md` found no whitespace error; Git emitted only the file's existing LF-to-CRLF notice.
- No tests, compile, build, Maven, UI, or runtime capture were run, per the user's instruction to avoid over-validation. Permit replay/revocation, concurrent lock behavior, fail-closed runtime branches, and Legacy/Sandbox parity remain unverified residual risks.
- Career storage remains `UNSUPPORTED`; this owner-only copy does not enable Career save/load/restore/publish or complete continuation.
