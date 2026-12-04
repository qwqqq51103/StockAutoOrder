# Phase 3B.10 E3B.36A：Career 玩家成交歷史 owner-only capture

## Phase ID 與狀態

`PHASE_3B_10_E3B_36A_CAREER_COMMITTED_PLAYER_TRADE_OWNER_CAPTURE` — `DONE_WITH_RESIDUAL_RISK` (2026-11-17)

## Goal

為 E3B.2 已確認成交 owner 建立可信 root 到 OrderBook 的只讀 detached capture，並在擷取時拒絕未預留、已結算未發布、序號不連續或 coverage 不完整的歷史。此 Phase 不開啟 Career save/load。

## In Scope

- Revision 1 `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY` immutable detached owner DTO。
- 對 E3B.2 原始 owner 的 quiescent、coverage 與序號一致性檢查。
- 綁定 trusted root/model/Career identity 與 day/phase/tick/symbol 的單次、同執行緒 capture authority。
- 既有鎖序 root lifecycle → model lifecycle → model `orderBookLock` → OrderBook `engineLock` → owner copy。
- 更新 E3B ADR、owner inventory、gaps、E1–E4 Phase 索引與 GDD 進度紀錄。

## Out of Scope

- E3B.36 all-owner frame、跨 owner atomicity、shared capture coordinator。
- Career codec、repository、save/load、restore、publish、generation rebind；Career storage 仍 `UNSUPPORTED`。
- E3B.2 writer/settlement/publication 調整、bounded TransactionJournal 回補、任何帳戶鎖、玩家 query、UI、Legacy/Sandbox 行為。
- `CLOSE_PENDING` capture、動態 fault injection、測試或無關驗收。

## Architecture Decision Reference

- [E3B exact continuation ADR：E3B.2 與 E3B.36A addenda](../architecture/adr-career-exact-continuation-e3b.md)
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)
- E3B.36 Architect 裁定：all-owner frame 保持 `BLOCKED`；本 Phase 僅執行其指定的最小 owner-only 子切片。

## Dependencies

- E3B.2 trusted Career owner `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY` revision 1 與 typed settlement/publication 路徑。
- E3A trusted root/model quiescent capture boundary、E3B owner-only capture patterns 與既有 OrderBook engine-lock API。

## Affected Modules / Files / Contracts

- `CareerCommittedPlayerTradeHistoryOwner`：原始欄位、reservation/sequence/coverage 驗證與 immutable copy。
- 新增 `CareerCommittedPlayerTradeHistoryOwnerSnapshot`、capture permit。
- `GameSessionRuntime`：可信 root capture route 與 lifecycle/stamp 檢查。
- `StockMarketModel`、`OrderBook`：model/book authority、lock boundary、前後 stamp 與 owner copy。
- 本文件、E3B ADR、owner inventory、`docs/architecture/gaps.md`、E1–E4 Phase 規格、GDD 09。

## Acceptance Criteria

1. **Trusted identity：**僅 active trusted Career root 可擷取其 exact model 內的 E3B.2 owner。root/model/CareerId/generation/day/phase/phaseEpoch/tick/symbol/thread 任一不符、stale stamp、錯誤 owner 或 permit 重用皆 fail closed；`CLOSE_PENDING` 拒絕。
2. **Quiescent boundary：**capture 經 root lifecycle → model lifecycle → `orderBookLock` → engine lock；拒絕 active root tick permit、in-flight admission/publication、settlement/history failure、close-in-doubt 或已退休/關閉的 root/model。capture 不取得 account lock、不呼叫 callback、不做 I/O。
3. **Pending/sequence proof：**owner 在 engine lock 下要求 `preparedReservations == 0`、coverage 為 `COMPLETE`、entry sequence 從 1 起連續遞增，且 `lastSequence == entries.size()`。因此 settled-but-unpublished、IN_DOUBT、sequence gap 或不一致狀態都拒絕且不修改 owner。
4. **Exact detached values：**revision、producer kind/instance、CareerId、coverage start tick、last sequence、實際 owner coverage 與所有 entry 原值/順序完整保留。允許 playerBuyer/playerSeller 同為 true；transactionId 不作穩定 identity。DTO 不含 live Trader/Order/account/counterparty/owner alias，亦不由 bounded journal 重建。
5. **Continuation boundary：**snapshot 將 owner 實際 coverage 與整體 `UNKNOWN_UNPROVEN`/`INCOMPLETE` 分開表示。無 all-owner frame、codec、repository、save/load/restore/publish/rebind、query、Career capability 或 UI；Legacy/Sandbox/舊 Career 與交易行為不變。
6. **Evidence and review：**production compile 通過，並由獨立 Reviewer 對照 ADR、此 Phase、Git diff 與 source 檢查 owner field mapping、鎖序、permit/stamp、pending publication/sequence fail-closed、相容性與 scope。依使用者要求不新增或執行測試；動態鎖交錯與失敗注入須保留為 residual。

## Test Strategy / Expected Evidence

- 不新增或執行測試。執行一次 `mvn -q -DskipTests compile`。
- 精準檢查 owner 寫入呼叫與 engine-lock 範圍、root/model permit 撤銷、前後 stamp，以及每個 Acceptance Criteria 對應的 source evidence。
- 獨立窄幅 source review；不跑完整 Maven suite、不啟服務、不做 UI 驗收。

## Risks

- 若 owner 的任一寫路徑不受 capture 鎖序保護，detached copy 可能不是同一 quiescent cut。
- 漏掉 settled-but-unpublished 對帳會錯誤宣稱 producer history 完整。
- Cumulative dirty/untracked workspace 限制完整 Phase diff attribution；production compile/source review 不等於動態 lock 或 failure proof。

## Rollback

移除新增 DTO、permit、root/model/book capture route 與其文件索引。保留既有 E3B.2 owner、成交寫入、freeze 與 reservation 行為；不得 reset owner 或由 bounded journal 回補。

## Open Questions

無新增產品決策。若發現 owner writer 可繞過既有 model/engine 邊界、rev1 entry 可壓縮，或捕捉需取得 account lock／改變 lock order，停止該路徑並重開 ADR。

## Implementer Boundary

只實作 E3B.2 player committed-trade owner 的可信 owner-only capture 與其直接文件。不得建立 E3B.36 all-owner frame、修改 E3B.2 settlement/writer、擴大到 CLOSE_PENDING、Career persistence、E3C、E4 gameplay 或 UI。

## Implementation Evidence and Acceptance Results

| AC | Result | Evidence |
|---|---|---|
| 1 | PASS_WITH_RESIDUAL | Root permit 綁定 trusted root、exact model/CareerId/generation/day/phase/epoch/tick/symbol/thread；root/model re-entry、stale stamp、錯 owner、CLOSE_PENDING 與 permit replay fail closed。錯誤 permit 組合未動態執行。 |
| 2 | PASS_WITH_RESIDUAL | Root→model→orderBookLock→engineLock route 使用既有 quiescent/history/close gates，拒絕 active tick/inference authority 與 in-flight admission/publication；copy 不取得 account lock、callback 或 I/O。動態 lock 交錯未驗。 |
| 3 | PASS | Owner copy 檢查 `preparedReservations == 0`、`COMPLETE` coverage、producer sequence 1..N 連續，且 `lastSequence == entries.size()`；settled-but-unpublished prefix 不能通過。 |
| 4 | PASS | Revision、producer、CareerId、coverage start/last sequence、實際 owner coverage 與每筆 raw 欄位/順序複製至 immutable DTO；允許雙 player flags，無 live alias 或 bounded-journal reconstruction。 |
| 5 | PASS | Snapshot 另標 continuation `UNKNOWN_UNPROVEN`/`INCOMPLETE`；未新增 frame、codec、repository、save/load/restore/publish/rebind/query/UI，Career storage 仍 `UNSUPPORTED`。 |
| 6 | PASS_WITH_RESIDUAL | `mvn -q -DskipTests compile` 通過。Terra Max 獨立窄幅複審 `PASS_WITH_RESIDUAL`，原 permit 提前撤銷 P1 已修正，無未解 P0/P1。依使用者要求未新增或執行測試。 |

## Residual Risk

錯執行緒／permit replay 的動態矩陣、鎖交錯、非空歷史 parity、publication failure 注入與實際 root entry 行為未執行；本 Phase 不證明跨 owner atomicity。E3B.36 all-owner frame 仍 `BLOCKED`，Career storage 仍 `UNSUPPORTED`。
