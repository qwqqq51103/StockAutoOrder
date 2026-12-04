# Phase 3B.10 E3B.36L-R — Bytes Diagnostic Retail BotStrategy Restore

## Status

`DONE_WITH_RESIDUAL_RISK`。本 Phase 只將私有 canonical-bytes diagnostic 延伸至 slot 35；不啟用 Career storage、publication 或可玩續玩。

## Phase ID and Goal

**Phase ID:** `E3B.36L-R.BYTES-RETAIL-BOT-STRATEGY-RESTORE-1`

從同一 canonical revision-3 bytes cut 還原並讀回固定 15 槽 paired Retail BotStrategy owner；必須在 callback-sensitive owners `25 → 26 → 27 → 29 → 28 → 30 → 31` 完成後才恢復 slot 35，candidate 全程隔離並在所有結果下銷毀。

## In Scope

- 從固定 manifest slot 35 解碼既有 `CareerRetailBotStrategyOwnerSnapshot` revision 1。
- 增加只供 bytes diagnostic 使用的一次性私有 authority child，綁定 canonical cut、snapshot、candidate、thread、來源 generation N 與 checked target N+1。
- 重用既有 model restore seam、owner DTO/codec、strategy coordinator authority、固定 15-slot identity binding 與逐 delegate raw-state readback。
- 將 restore/readback 插入既有私有 diagnostic；更新本 Phase、E3B ADR、`gaps.md`、owner inventory 與 E1–E4 進度索引的 closeout 狀態。

## Out of Scope

- Slots 32–34 不簽發 restore authority 或安裝候選狀態；其他 owners、full source/shared-cut reconciliation 或 all-owner consistency 亦在範圍外。沿用 envelope codec 對既有全部 owner slots 的解碼驗證。
- RNG restore，或宣稱 strategy delegate 與 RNG stream 的動態 binding 已證明。
- E3B.23 owner capture、source-bound permit、model restore seam、DTO/codec、public API、envelope/manifest、鎖序或玩法規則變更。
- Career storage、save/load、seal、publish、tick/gameplay、UI、terminal continuation 或 playable restart。
- 由 config、retail core 或其他 owner 推導、正規化或重建策略狀態。

## Architecture Decision Reference

- [E3B.36L-R 私有 bytes Retail BotStrategy 恢復（slot 35）](../architecture/adr-career-exact-continuation-e3b.md)，`ADOPTED_WITH_GATES`。
- [E3B.23 Career Paired Retail BotStrategy Owner](../architecture/adr-career-exact-continuation-e3b.md) 與 [原 owner Phase](PHASE_3B_10_E3B_23_CAREER_PAIRED_RETAIL_BOT_STRATEGY_OWNER.md)。

## Dependencies

- 同一 canonical revision-3 37-owner envelope、既有 bytes candidate 與前置 readback：slots `25 → 26 → 27 → 29 → 28 → 30 → 31`。
- 既有傳遞前置 owners：NamedAgent slot 23、Institutional Core slot 22、participant accounts slot 5、OrderBook slot 6。
- Career identity、來源 generation N／target N+1、model lifecycle、固定 retail roster、News/Event disabled boundary。
- revision-1 owner snapshot/binary codec、model restore seam、strategy coordinator 與 per-slot raw readback。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：bytes cut、私有 authority/child、slot35 編排、readback、cleanup。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：重用 `restoreCareerRetailBotStrategyOwner(...)`；不改 source-bound 行為或方法簽章。
- `CareerRetailBotStrategyOwnerSnapshot.java`、`CareerRetailBotStrategyOwnerBinaryCodec.java`：沿用既有 revision-1 contract，不改 schema。
- `RegimeAwareBotStrategy`、`AdaptiveBotStrategy`、`CareerRetailBotStrategyCoordinatorRestorePermit`：沿用固定 15 槽配對與精確 raw-state readback。
- `docs/architecture/gaps.md`、owner inventory、E1–E4 status index 與本 Phase：實作後同步狀態，不宣稱完整續玩。

## Acceptance Criteria

1. Slot 35 僅從相同 canonical envelope 解碼；驗證 owner kind、stable instance ID、revision/capability、CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick、symbol 與 envelope capture stamp 完全一致。任何 mismatch 都 fail closed，不補 default、不重建策略。
2. 維持固定 15 槽順序及 `RETAIL_INVESTOR:1..15` 對 `RETAIL_BOT_STRATEGY:1..15` 配對；檢查 exact wrapper/delegate types、身份唯一、personality roster、`learningEnabled == false`、Career elite-bot roster 為空。
3. 僅在 slots `25 → 26 → 27 → 29 → 28 → 30 → 31` 及傳遞前置 owners 完成 readback 後簽發 bytes child；child 綁定同 cut/snapshot/candidate/thread/source N/checked N+1，拒絕重用或跨界消耗。
4. 不假冒 active source root、不建立 capture permit、不讓 bytes 走 source-bound authority；既有 source-bound root 驗證、permit issuance/consumption 與 model 呼叫維持不變。
5. 任何 slot mutation 前完成 stamp 與 roster preflight；接著 consume bytes child，重用既有 model seam 與 coordinator authority，完成全部 15 槽 restore。
6. 每個 delegate 均需 exact raw state `equals` readback；保留 config/activity、ordered signal history、EMA/ATR、imbalance/close、完整 regime×arm bandit value/count、previous arm/regime/action、equity/stocks/peak、cooldown、risk pause、inventory 與 reference price 原值及 null/sentinel。
7. 每槽 Career event effect 必須仍等於 `Effect.none()`；不讀寫 RNG。`UNKNOWN_UNPROVEN`／`INCOMPLETE` 保持原狀；`TRUSTED_FACTORY` 不視為來源真實性或 same-cut proof。
8. 只有 15 槽 readback 全成功、coordinator 確認全部消耗後才記錄 slot35 readback。部分成功、permit consumed 或單槽相等均不得標記完整。
9. 所有結果皆 revoke child/authority 並銷毀 candidate；不得重試、回傳、publish 或暴露部分變更 candidate。保留主錯誤與 suppressed cleanup error。
10. `diagnostic complete` 僅代表本私有 owner 子集完整；不得 tick、執行 gameplay、seal、store、publish、安裝 terminal state 或宣稱 playable/exact continuation。沿用 envelope 對全部 slots 的既有解碼驗證；本 Phase 不為 slots 32–34 簽發 restore authority 或安裝其候選狀態。

## Test Strategy / Expected Evidence

遵照使用者要求，不新增或執行測試。執行一次 `mvn -q -DskipTests compile`（`StockMainAction/`），並由獨立 Reviewer 對 canonical decode、依賴順序、authority 綁定、15-slot identity/readback、source-bound preservation、News/Event gate 與 cleanup 做一次窄幅 review；不得有未解 P0/P1。保留 AC 對應的程式位置及 compile/review 結果。

## Risks / Residuals

- Slot25、29 callback 可能刷新 cooldown；slot35 順序不可提前。
- 第 N 個 delegate 失敗時前面槽可能已 mutation；candidate destroy 是隔離措施，沒有 per-slot rollback。
- 此 owner 不證明 RNG binding、完整 Career shared cut 或 all-owner consistency；slots32–34 與其他 owners 仍未涵蓋。
- Malformed input、wrong-thread、partial mutation、cleanup failure、lock interleaving 依 compile-only 限制仍無動態驗證。

## Rollback

只移除 slot35 bytes decode、私有 authority/child、ordered restore 與 readback；回到 slot31 後關閉 candidate。保留 E3B.23 owner capture、既有 model seam、source-bound permits、先前 bytes owners 與 gameplay。

## Stop Conditions / Open Questions

若前置 readback 缺失/順序錯誤、stamp/metadata/roster/delegate/personality/learning/Event effect 不符、需正規化或補值、source-bound gate/public boundary/lock order 必須放寬、15 槽任一無法精確讀回、cleanup 無法限制 candidate，或需要改 owner schema/codec/RNG/storage/publish，停止並重開 ADR。Compile 失敗或獨立 review 有未解 P0/P1 時不可標 Done。無待決玩法值。

## Implementer Boundary

只把 slot35 接入既有 private canonical-bytes diagnostic，位置在 slots `25 → 26 → 27 → 29 → 28 → 30 → 31` 之後。不得修改 E3B.23 capture、source-bound authority、model API signature、DTO/codec、玩法、slots32–34 或 storage/publish。沒有 Project Worker，Main Agent 依核准 Phase 實作；完成後另行取得獨立窄幅 Reviewer。

## Implementation Closeout

- **AC 1–3, 5–8:** slot 35 now decodes from the same canonical envelope with full capture-stamp/owner metadata checks; all 15 slot identities and config/activity values are preflighted before mutation. The bytes-only one-use child requires prior readbacks through slot 31 and binds the exact cut/snapshot/candidate/thread/N→N+1 target. Restore reuses the existing model/coordinator seam and records readback only after all 15 delegate states compare exactly.
- **AC 4, 7, 9–10:** source-bound issuance/consumption and model API remain unchanged. Career News/Event isolation and `Effect.none()` behavior are preserved. The candidate stays diagnostic/private and is revoked/destroyed on failure or success; slots 32–34 receive no restore authority or installation while the existing envelope codec continues validating all fixed slots.
- **Evidence:** `mvn -q -DskipTests compile` exited 0. Independent re-review returned `PASS_WITH_RESIDUAL`; the original P1 config-normalization and P2 envelope wording findings were fixed, with no remaining P0–P3. No tests were added or run.
- **Residual:** malformed bytes, wrong-thread use, partial mutation, cleanup failure, lock interleavings, and RNG cross-owner binding remain dynamically unverified. `TRUSTED_FACTORY` remains a decoded DTO assertion, not source/same-cut proof. This private candidate is not stored, published, executable, or playable.
