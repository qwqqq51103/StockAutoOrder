# Phase 3B.10 E3A.7 Gate A：Career trader snapshots fail closed

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Source-only acceptance review 對 AC 1–6 全數 PASS；production compile/source checks 與既有獨立 Reviewer 結果均通過。依 Phase 明定範圍未執行測試，Career denial 與 Legacy／Sandbox 動態相容性仍是 residual。本 child 不代表 E3A.7 Gate A/B 完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_TRADER_SNAPSHOTS_FAIL_CLOSED`

## Goal

Career 直接呼叫 `StockMarketModel.getTraderSnapshots()` 時，在讀取任何參與者或帳務資料前拒絕；Legacy／Sandbox 維持既有快照行為，Career 靜態名冊投影照常運作。

## In Scope

- 僅在 `getTraderSnapshots()` 開頭以 `isCareerInformationRestricted()` 判斷。
- Career 以 `IllegalStateException` fail closed；不回傳空清單、部分資料或假快照。
- 更新 ADR migration 狀態、Phase、gaps、owner inventory 與 raw-information progress。

## Out of Scope

- Controller／View／ModelListener、tick、交易、帳務或 persistence owner 修改。
- 其他 raw aliases、Career Controller 啟動、Career 動態排名或 E3A.7 Gate A 完成宣告。
- 新增或執行測試、完整 Maven suite、動態 callback 或原生 UI 驗收。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md`：NPC 帳務快照不作一般 Career query；規則 6 只核准中性靜態角色名冊。
- `isCareerInformationRestricted()` 使用 constructor-selected private final `mainForceDiagnosticRoute`；不得改用可變 `isCareerSession()`、`sessionGamePolicy` 或 UI state。
- 前置消費端隔離：`PHASE_3B_10_E3A_7_CAREER_CONTROLLER_NPC_TRUTH_CONSUMER_ISOLATION`。

## Dependencies

- Controller 排名與參與者真值消費端已先 Career-guard。
- `capturePublicParticipantFacts()` 的 Career 路徑使用固定 route 並在呼叫 getter 前回傳靜態三人名冊。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - 在既有 `getTraderSnapshots()` getter 開頭加入 Career deny。
- 本 Phase 文件、`docs/architecture/adr-career-information-boundary-e3a7.md`、`docs/architecture/gaps.md`、`docs/architecture/career-continuation-owner-inventory.md` 與 `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`。
- 公開方法簽名、DTO、Legacy／Sandbox 回傳內容與 persistence wire 不變。

## Acceptance Criteria

1. Career route 在讀取 `stock`、NPC／玩家帳戶、資產、持股、PnL 或 phase 前拋出 `IllegalStateException`。
2. Career deny 不執行既有快照建構邏輯，也不把拒絕表成空清單或「沒有參與者」。
3. `capturePublicParticipantFacts()` Career 分支仍回傳三個 `STATIC_WORLD_ROSTER` 名稱與空描述，且不呼叫本 getter。
4. Legacy／Sandbox 的快照內容與可呼叫性保持既有路徑。
5. 不改 tick、GameSessionRuntime continuation、存檔／載入、交易或其他 owner getter。
6. 其他 raw aliases 與 E3A.7 Gate A 仍標示開放。

## Test Strategy

- 遵循使用者「不要過度驗證」要求，不新增、不修改或執行測試。
- 執行 production compile、呼叫端／guard source check 與 scoped `git diff --check`。
- 不做原生 UI、runtime 或 Legacy／Sandbox 動態相容驗收。

## Expected Evidence

- Production compile 成功。
- Source evidence 證明 getter guard 在任何 owner／帳務讀取之前，且使用 immutable information route。
- 呼叫端檢查證明 Career Controller consumers 已早退，靜態 roster Career 分支不呼叫 getter；非 Career 分支仍呼叫原快照實作。
- 明確記錄沒有執行測試與動態相容驗收。

## Risks

- 使用 `isCareerSession()` 會依賴 mutable `sessionOrigin`，可能在 restore-origin 改變後放行；本 Phase 必須使用 fixed route。
- 回傳空 list 會混淆「拒絕」與「市場沒有參與者」；必須明確拒絕。
- 誤改 getter 的 general branch 會影響 Legacy／Sandbox UI 與既有診斷消費者。
- `getTraderSnapshots()` deny 不封閉 `getOrderBook()`、raw transaction history、listener、session/model aliases 或其他 NPC owner routes。

## Rollback

回退 getter 的 Career deny 與文件記錄。回退後 NPC 資產快照出口重新開放；Career Controller 與其他 Career consumers 必須繼續 gated，直到 deny 恢復。

## Open Questions / Remaining Raw Aliases

本 getter 沒有未決產品語義。仍有 `getOrderBook()`、raw transaction／attribution、public listener list／callback、`currentModel()`／session publication、零售平均帳務與其他 owner aliases。Career Controller constructor 仍讀取零售平均資金與受限 MainForce；`onOrderBookChanged()` 仍接收 live OrderBook。此 Phase 不會使 Career Controller 可啟動或關閉 Gate A。

## Implementer Boundary

只在 `getTraderSnapshots()` 增加 fixed-route Career deny，並更新列明文件。不得修改 DTO、呼叫端、tick、persistence 或交易行為。

## Implementation Evidence

- `getTraderSnapshots()` 入口先檢查 `isCareerInformationRestricted()`；Career 拒絕後才會到達任何 snapshot allocation 或 actor/account getter。
- `capturePublicParticipantFacts()` Career 固定名冊分支與兩個 Controller consumers 已先隔離；Legacy／Sandbox 繼續到達原快照實作。
- `mvn -q -DskipTests compile` 成功；呼叫端 source check 確認 production getter callsites 在 Career 進入前均被擋住或先回傳靜態名冊。scoped `git diff --check` 未報 whitespace error（僅有既有換行格式提示）。未新增、修改或執行測試；動態相容性仍待驗收。
- 獨立 Reviewer 未發現 P0–P3；在後續 source-only acceptance 前，動態 Career 例外行為與 Legacy／Sandbox 相容性未驗收，因此該次記錄維持 `PENDING_ACCEPTANCE`。後續結論見下方 source-only review。

## Source-only Acceptance Review (2026-11-13)

依本 Phase 明定的不新增或執行測試範圍，完成 AC 1–6 的 source/callsite reconciliation，沒有修改 production：

1. **PASS — source.** `getTraderSnapshots()` checks the immutable Career route before allocating the result list or reading `stock`, actors, accounts, or snapshot fields.
2. **PASS — source.** The Career denial throws; it does not return an empty/partial list or enter the snapshot builder.
3. **PASS — source.** `capturePublicParticipantFacts()` returns the fixed three-name static roster on Career before reaching its non-Career loop that calls `getTraderSnapshots()`.
4. **PASS — source; runtime residual.** `StockMarketController.updateCompetition()` and `onTechnicalIndicatorsUpdated()` return on Career before their `getTraderSnapshots()` calls. The non-Career snapshot callsites still use the existing builder; Legacy/Sandbox result identity/content was not dynamically executed.
5. **PASS — scope/source.** The public signature and DTO are unchanged; no tick, persistence, trade, or other owner getter changed in this child.
6. **PASS — scope.** Other aliases and E3A.7 Gate A/B remain open; Career Controller launch is still blocked.

Residuals: dynamic Career rejection, Legacy/Sandbox availability/content, and Controller callback behavior were not tested, per this Phase's Test Strategy. `StockMarketModel.java` and Controller sources are already dirty from broader work, so Git HEAD cannot reconstruct a complete clean before/after baseline. The existing independent Reviewer found no P0–P3; this source-only child is `DONE_WITH_RESIDUAL_RISK`. No new test, full Maven suite, runtime/UI callback, or native UI work was run.
