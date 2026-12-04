# Phase 3B.10 E4.11：Career 歷史成交附加至研究假設

**Phase ID：** `PHASE_3B_10_E4_11_CAREER_HISTORICAL_TRADE_RESEARCH_ATTACHMENT`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`。  
**Architecture Decision：** E3B exact-continuation ADR，E4.11 addendum，`ADOPTED_WITH_GATES`

## Goal

讓玩家能從 E4.10 已確認的 Career 本人成交歷史頁，選擇一筆舊成交作為證據附加至既有研究假設。附件只記錄玩家選擇回顧該成交，不代表成交驗證，也不表示該成交造成或證明假設。來源必須由不透明列識別子定位可信成交 owner；同場次可用，不宣稱跨場次 source link 或 Career continuation。

## In Scope

- 在 E4.10 `CareerPlayerTradeHistoryPage.RowIdentity` 的私有狀態加入簽發 generation；由可信頁面投影簽發，不新增公開建構器或 raw getter，既有四元組 `equals`／`hashCode` 保持不變。
- 新增 Career-only formal command，接受假設 ID、RowIdentity、證據角色與註記；不接受 caller 提供的 Trade projection。
- 在單一 trusted root → model lifecycle admission 中使用 E3B.36A complete owner capture，從該 owner 依 producer sequence 找出 row，並在 mutation 前確認其 transaction ID 在完整 owner 中恰好唯一。
- 抽取 E3B.36A private already-admitted helper 時，保留既有 standalone capture API、root `holdCount == 1`／re-entry gate 與 permit `finally` 撤銷。
- 只接受 player buyer/seller XOR；拒絕自成交。以 authoritative row 建立既有 evidence snapshot，交易對手設為 UNKNOWN，沿用既有假設容量、role/note、generation + transactionId dedup/remove。
- 更新本 Phase、owner inventory、`gaps.md`、E1–E4 規格索引與 GDD 進度。

## Out of Scope

- 改動 evidence snapshot/owner schema、加入 producer sequence 至附件、升版 notebook 或處理跨代 source identity。
- 重複 transaction ID 的附件支援、來源完整留存狀態、attachment/source history join 或回填既有附件。
- All-owner frame、restore/rebind、存檔／讀檔／publish、E3C Windows backend、Career storage 啟用或 30 日行情保證。
- 修改 bounded recent-trade attachment、公開成交頁、撮合、NPC、Legacy/Sandbox 行為、Swing UI 或 native UI acceptance。
- 新增或執行測試；依 ADR，本 Phase 驗證限 production compile 與獨立窄幅 source review。

## Dependencies

- E3B.36A trusted `PLAYER_COMMITTED_TRADE / PLAYER_PRIMARY` complete owner capture 與現有 capture gates。
- E4.10 Career trade-history page、opaque RowIdentity、正式 query facade。
- 現有 `PlayerResearchNotebook` trade-evidence snapshot、dedup/remove、hypothesis capacity 與 role/note 驗證。
- E3A root/model lifecycle admission、Career mutation lease、close/history failure gates。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：RowIdentity 簽發 generation、E3B.36A already-admitted helper、Career history-row attach route 與 owner-authoritative resolution。
- `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingCommandGateway.java`：新增 generation-bound Career attach command。
- `docs/architecture/adr-career-exact-continuation-e3b.md`：E4.11 adopted addendum。
- 本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E1–E4 specifications、`docs/gdd/09-next-phase-gameplay-plan.md`。

## Architecture Decision Reference

[E3B exact-continuation ADR — E4.11 Career historical trade research attachment](../architecture/adr-career-exact-continuation-e3b.md#addendum-e411-career-historical-trade-research-attachment)，`ADOPTED_WITH_GATES`。E4.10 page contract 與 E3B.36A owner capture 保持有效。

## Acceptance Criteria

1. 只有 trusted page projection 能建立 RowIdentity。Command 驗證其 Career ID、producer kind/instance/sequence 與 private `issuedGeneration`，且 `issuedGeneration == expected generation == active generation`；不以 equals/hashCode 或 UI/cache 作 generation 驗證。
2. 命令在單一 root → model admission 內捕捉 E3B.36A trusted complete owner。既有 fresh Career、active-history-pass、sticky/in-doubt、in-flight、close/CLOSE_PENDING、quiescence、generation、permit 和 owner coverage gates 均保留；standalone capture 仍拒絕 root re-entry。
3. 只由 owner sequence 解析 row，並驗證同一 Career、generation、producer、complete coverage、有效 contiguous sequence/high-water 及 exact row。Foreign/stale token、missing owner/row、owner 不完整、capture failure 或 metadata mismatch 均在 notebook mutation 前拒絕。
4. 在完整 captured owner 中，該 row 的 transaction ID 必須恰好出現一次；重複或不存在均 fail closed。Self-trade（buyer/seller flags 相同）拒絕；不得從 caller 提供的 Trade 欄位、transaction ID 單獨查詢或最近 100 筆補造 source。
5. 交易簿 engine/book capture 完成並釋放其鎖後，仍在原 root/model admission 下才取得 Career research mutation lease。禁止先取得 mutation lease 再取 engine/book lock。所有 capture permits 在成功與失敗路徑依既有 `finally` 撤銷。
6. Attached evidence 由 owner entry 建立，保留既有 snapshot 格式與 side/price/quantity/tick/generation/transactionId semantics；counterparty 固定 UNKNOWN，symbol 沿用既有 snapshot `strip()`。假設容量、role/note、generation+transactionId dedup/remove 行為不變。
7. Expected source/hypothesis business rejections return safe classified messages. Internal gate/capture failures return the fixed Career-safe message without exposing raw exception text.
8. E3B.36A standalone capture、E4.10 history page、bounded recent-trade attachment、既有 notebook evidence、Legacy/Sandbox 與 Career storage capability 不變；storage 仍 `UNSUPPORTED`，無 UI 行為變更。
9. `mvn -q -DskipTests compile` 通過；獨立窄幅 source review 無未解 P0/P1。依 ADR 不新增、不執行測試；未動態驗證項目需列作 residual。

## Test Strategy

- 僅 production compile：`mvn -q -DskipTests compile`。
- 獨立窄幅 source review：核對 token generation issuance/validation、trusted complete owner resolution、ID uniqueness/self-trade 拒絕、engine/book lock 先釋放再取得 mutation lease、permit cleanup、既有 API/模式相容性與 storage/UI 邊界。
- 不新增或執行測試；不啟動應用、長跑或 native UI。

## Expected Evidence

- Production compile exit status。
- Formal command → `GameSessionRuntime` → E3B.36A already-admitted capture → owner sequence resolution → notebook mutation 的呼叫鏈。
- 確認 caller payload 未被採信、完整 owner ID scan、self-trade/XOR 與錯代 token 在 mutation 前拒絕的 source evidence。
- Reviewer 結果及 residual 清單。

## Risks and Residuals

- 每次 attach 會完整 capture 並掃描所有成交，成本為 O(n) 並增加 owner capture lock work。
- 附件仍只保存 generation + transactionId；當下唯一不代表日後永遠唯一，後續 ID 重用可能使既有 dedup/remove 或來源顯示產生歧義。
- `sourceCurrentlyRetained` 仍只反映 bounded research options：舊成交附加後可立即顯示 false，即使它仍在 complete owner；後續 ID 重用也可能誤報 true。該旗標不是來源驗證。
- Evidence symbol 依既有 snapshot `strip()`，不宣稱完全保留 page row 原始字串。
- Old/foreign token、duplicate ID、自成交、捕捉失敗、動態鎖交錯、mutation lease 失敗與未來 ID 重用未動態驗證。

## Rollback

移除新 formal command、runtime attach route、RowIdentity 的 issued-generation 私有欄位與專用 helper（若仍有其他呼叫者則保留 helper），並回復直接 Phase/progress 文件索引。不得刪除既有研究附件、重設 notebook、修改成交 owner 或回播歷史；已附加 snapshot 保持舊格式可讀取與移除。

## Open Questions／Stop Conditions

目前無待使用者決策。若實作要求在附件保存 producer sequence、支援重複 transaction ID、改變 sourceCurrentlyRetained/dedup/remove semantics、重排 lock order、改變 E4.10 RowIdentity equality/generation contract、做跨 generation restore，或啟用 storage，停止並重開 ADR。

## Implementer Boundary

只新增 Career history-row-to-research attach 命令、可信 owner resolution、為此路徑所需的 E3B.36A private helper 與直接文件更新。不得改變既有附件資料格式、recent-trade attach、交易/研究領域規則、其他模式、storage 或 UI。

## Implementation Evidence and Closeout

- **AC1–AC4：PASS（source review）** — trusted page projection 為 row token 簽發 `issuedGeneration`；command 逐次核對 expected、active owner generation 與 token generation，並依 opaque producer sequence 從 complete E3B.36A owner 解析 authoritative row。完整 owner 的 transaction ID 僅接受恰好一筆；stale／foreign／missing／duplicate source 在 mutation 前拒絕。
- **AC5–AC7：PASS（source review）** — self-trade 在 notebook mutation 前拒絕。RowIdentity 只選取 source，成交欄位不信任 caller projection；對手固定 UNKNOWN。Owner capture permit、book/engine locks 已於取得 research mutation admission 前結束。Generation／snapshot mismatch 或負 tick 於 mutation 前成為內部錯誤並走固定安全訊息；已分類來源／研究輸入拒絕提供安全拒絕訊息。既有 dedup/remove、snapshot、recent attachment 與模式邊界不變。
- **AC8–AC9：PASS** — `mvn -q -DskipTests compile` 通過（final compile exit code 0）。獨立窄幅 Reviewer 最終 re-review `PASS_WITH_RESIDUAL`，無未解 P0–P3。未新增或執行測試。
- 首輪 review 的 P2（generic Career command 可能回傳內部例外原文）已修正；第二輪 P2（把 notebook generation/tick 內部不一致誤分類成業務拒絕）亦已修正並通過 re-review。

### Residual Risk

附件 snapshot 仍以 generation + transactionId 表示來源，不保留 producerSequence；附加時唯一不保證日後 ID 不重用。`sourceCurrentlyRetained` 仍只代表 bounded research option window，對較舊但仍在 complete owner 的證據可能為 false，日後 ID 重用也可能為 true。每次 attach 全量 capture/掃描為 O(n)。舊/foreign token、重複 ID、自成交、>100 筆歷史 row、capture/mutation failure、動態鎖交錯及後續 ID 重用均未動態測試。這不完成 all-owner continuation、E3C persistence/restore、跨程序續玩或 UI。

E3B.36A complete coverage 僅表示該 committed-trade owner 內 sequence 完整，不保證涵蓋所有已結算 fills。附件只記錄玩家選擇回顧該成交，不保證來源歷史全量或其與假設的因果關係。

### Rollback Evidence

移除新增的 Career attachment command、runtime route、RowIdentity 私有 `issuedGeneration` 欄位與無其他呼叫者的 helper 即可回退；保留 E4.10 query、既有 bounded attachment 與已建立的 detached evidence snapshot，不重置或重建成交 owner／notebook。

### E3B.36K.6 follow-up

[E3B.36K.6](PHASE_3B_10_E3B_36K_6_E411_TRADE_EVIDENCE_SOURCE_RECEIPT.md) adds a private 36A producer-sequence receipt to newly attached trusted-Career E4.11 evidence. The receipt is stored and removed with the same immutable evidence item, copied in Career PlayerResearch owner revision 2, and reconciled only in the private 36K candidate. Generic/older attachments and player-facing views remain unchanged; unresolved links remain `UNKNOWN`. Career storage remains `UNSUPPORTED`.
