# Phase 3B.10 E4.10：Career 玩家成交歷史分頁

**Phase ID：** `PHASE_3B_10_E4_10_CAREER_PLAYER_TRADE_HISTORY_PAGES`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`；E4.10 ADR 為 `ACCEPTED_WITH_GATES`

## Goal

透過 generation-bound `FormalTradingQueryFacade`，讓 trusted Career 玩家以固定 20 筆、newest-first 頁面查詢已確認的本人 committed-trade 歷史。

## In Scope

- 新增 Career formal page query、不可變 opaque cursor、detached row projection 與 opaque owner-sequence row identity。
- 每次查詢沿用 E3B.36A 完整 immutable owner capture；不新增直接 owner paging。
- 第一頁以 captured `lastSequence` 作 anchor `H`；後續頁固定在 `H` 範圍內，不納入分頁期間新增的交易。
- 更新本 Phase、owner inventory、gaps 與 E1–E4／GDD 進度紀錄。

## Out of Scope

Evidence attachment、UI、storage／save／load／restore、跨 generation continuation、source-history join，以及修改既有 bounded trade query、E3B.2 writer／publication 或 E3B.36A capture。

## Architecture Decision Reference

[E3B exact-continuation ADR：E4.10 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e410-career-player-committed-trade-history-pages)、E3B.2 committed-trade owner、E3B.36A capture boundary。

## Dependencies

- E3B.2 trusted `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY` owner 與 E3B.36A capture route。
- Trusted active Career generation、complete owner coverage，以及既有 root re-entry、active history pass、sticky／in-doubt、`CLOSE_PENDING` 和 owner capture gates。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java`：新增 generation-bound Career page query。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：驗證 Career 與 cursor，沿用 E3B.36A trusted capture gates。
- 在 `GameSessionRuntime` 中新增只能由可信 capture 路徑建構的 detached page、immutable opaque cursor 與 opaque row identity DTO。
- 重用 `CareerCommittedPlayerTradeHistoryOwnerSnapshot`；不暴露 owner snapshot。
- 本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E1–E4 規格索引及 `docs/gdd/09-next-phase-gameplay-plan.md`。

## Acceptance Criteria

1. 只接受 active trusted fresh Career。Stale／foreign／invalid cursor、missing／incomplete owner、unconfirmed state 或既有 close/history failure 均拒絕；不得以空頁表示不可用。
2. 第一頁捕捉 complete owner，設定 `H = lastSequence`。`H = 0` 時回傳空頁且無 next cursor；否則從 `H` 開始，每頁最多 20 筆、producer sequence 由新至舊。
3. 後續 cursor 不可變且無 public constructor／setter，綁定 CareerId、generation、producer kind／instance、anchor `H` 及 next inclusive sequence。每次驗證 `1 <= next <= H <= captured lastSequence`；回傳 `next` 至 `max(1, next - 19)`，只有仍有正序號時才回傳下一 cursor。Anchor 之後新增的交易不進入既有分頁行程。
4. Row identity 為 `(CareerId, PLAYER_COMMITTED_TRADE, PLAYER_PRIMARY, producerSequence)`，以 opaque immutable equality token 提供，不公開原始 owner identity／sequence。
5. Row 只投影本人 transaction reference、symbol、price、quantity、simulation tick、timestamp，以及 `playerBuyer`／`playerSeller` 兩個旗標。Self-trade 維持單一 row 且兩旗標均為 true；不得拆成兩筆或猜測方向。
6. 保留 exact stored values；不得以 bounded `TransactionJournal` 為權威、推造缺漏交易，或將 transactionId 當 Career-lifetime 唯一鍵。既有最近 100 筆 query、研究附件及其 dedup／expiry 語義不變。
7. DTO／cursor 不暴露 live references、counterparty／NPC truth、raw owner 或 internal high-water。此 query 不改既有 host ADR、V1／V2 或 Career storage `UNSUPPORTED`。
8. Production compile 通過，獨立窄幅 source review 無未解 P0／P1。

## Test Strategy

只執行 production compile 與獨立窄幅 source review；不新增或執行 tests。Review 核對 trusted capture gates、cursor anchor／範圍、row projection、self-trade 語義、既有 API 相容性及無 owner alias 洩漏。

## Expected Evidence

Compile 結果；formal facade → runtime → E3B.36A capture 的定位證據；page／cursor／row identity contract 與最小 projection 的 source evidence；獨立 review 結果。

## Risks

每次分頁沿用完整 owner copy，成本為 **O(n)**；歷史掃描及配置發生於 existing engine-lock capture 範圍，須列為 residual，不得宣稱 bounded paging cost。Stale／foreign cursor、duplicates、self-trade、分頁間新增交易、並行交錯、不完整歷史及配置壓力均未動態驗證。

## Rollback

移除新增 query、cursor、row identity、page projection 與直接文件索引；保留既有 bounded query、owner、交易及 publication，不刪除、修復或重播歷史。

## Open Questions／Stop Conditions

無待使用者決策。若必須改 owner／producer identity、sequence／retention、history failure gates、lock order、page size／排序，暴露原始 identity，或加入 source join／attachment，停止並重開 ADR。

## Implementer Boundary

僅實作 E4.10 formal query 與其 detached projection、cursor、identity DTO 和直接文件更新。不得新增 host／runtime bypass、owner paging、evidence attachment、storage、restore 或 UI。

## Implementation Evidence

- **AC1–AC3：PASS（source review）** — Formal facade 綁定預期 generation；每次 runtime 查詢先重新執行既有 E3B.36A trusted owner capture，沿用 fresh Career、active history、reservation、coverage、close 及 failure gates。首頁以已確認 `lastSequence` 固定 H，20 筆倒序；游標 next inclusive 範圍有效且後續新增 sequence 不會進入該 traversal。
- **AC4–AC7：PASS（source review）** — Row identity 以 Career／producer／sequence 作 opaque equality token；投影只含本人成交資料並保留兩側旗標與儲存原值。Page、Cursor、RowIdentity 建構與 snapshot projection factory 皆限制在 `GameSessionRuntime` 私有建構路徑；未暴露 owner snapshot、對手或 internal high-water。既有 bounded query、research attachment、host facade、V1/V2、storage 與 UI 邊界未改。
- **AC8：PASS** — `mvn -q -DskipTests compile` 通過（exit code 0）；獨立 Reviewer re-review `PASS_WITH_RESIDUAL`，無未解 P0／P1／P2。首輪發現的公開舊 snapshot page factory P1 與字串 `strip()` P2 已修正並完成全 Phase re-review。
- 沒有新增或執行 tests，依本 Phase 的驗證邊界。

### Residual Risk and Follow-up

每頁仍複製完整 Career owner，O(n) 配置、掃描並增加 engine-lock 擷取成本；不宣稱 bounded page-capture cost。Stale／foreign cursor、重複 transaction ID、自成交、分頁期間新增成交、動態 lock interleaving、history failure injection 與配置壓力未動態驗證。多數同目錄工作檔已有未提交／untracked 狀態，Git diff 不能單獨證明完整 Phase 歸屬；本次只核對批准檔案與呼叫鏈，未清理其他變更。

### Rollback Evidence

移除 E4.10 formal query overload、`GameSessionRuntime` nested page/cursor/identity DTO 與本 Phase/直接進度文件索引即可回退。既有最近 100 筆查詢、E3B.2 owner/writer、交易、research attachments 與 storage capability 不需重設或回滾。
