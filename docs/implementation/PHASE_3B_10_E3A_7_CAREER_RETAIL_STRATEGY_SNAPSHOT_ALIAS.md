# Phase 3B.10 E3A.7：Career retail strategy snapshot alias

## 狀態

`PENDING_ACCEPTANCE`。`getRetailBotStrategyForSnapshot(Trader)` 現在在 Career fixed route 上、檢查輸入 actor 或回傳策略物件之前 fail closed。GENERAL／Legacy／Sandbox／detached restore 路徑未變。Production compile 與 source check 已完成；未執行測試或 runtime 驗證。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RETAIL_STRATEGY_SNAPSHOT_ALIAS`

## Goal

阻止一般 Career caller 透過舊版 snapshot seam 取得 model-owned retail `BotStrategy` continuation owner。

## In Scope

- 對 `StockMarketModel.getRetailBotStrategyForSnapshot(Trader)` 增加 constructor-fixed Career route denial。
- 保持方法現有 Legacy／Sandbox／detached restore actor-identity 與回傳語義。
- 記錄 E3A.7 raw-owner inventory、parent Phase 與 gaps 的狀態。

## Out of Scope

- Career BotStrategy exact DTO／restore bridge；此能力仍須等 E3B／E3C 的 trusted continuation authority。
- Retail actor decision、strategy 行為、撮合、player query、Controller／UI 或正式 Career 啟動。
- 其他 actor runtime、RNG、session listener、ModelListener 或 raw aliases。
- Career persistence、restore、publish、Gate B 或 E4 playable loop。

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)：Career NPC private strategy／continuation 不得成為一般 query，owner alias 要在回傳前隔離。
- [Career E3A capture/durability ADR](../architecture/adr-career-persistence-e3a.md)：exact continuation 需由 root 協調 owner DTO，不能透過一般 live owner getter 完成。

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` 為 final-backed constructor-fixed Career route。
- Career persistence／restore／publish 仍 fail closed；Legacy V1/V2 snapshot consumers 使用原 getter。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：snapshot-only strategy owner getter。
- `StockMainAction/src/main/java/StockMainAction/persistence/capture/GameSessionSnapshotService.java` 和 `persistence/restore/GameSessionSnapshotRestoreService.java`：既有 Legacy callsites，不修改。
- E3A.7 owner inventory、parent Phase、gaps 與本 Phase 文件。

## Acceptance Criteria

1. Career route 在讀取 actor identity 或回傳 `BotStrategy` 之前拋出 `IllegalStateException`，不以 `null` 表示功能不可用。
2. GENERAL／Legacy／Sandbox 與 `RESTORING` model 沿用既有 actor identity 選取及 snapshot／restore 行為。
3. 不新增 public Career continuation capability，不改既有 snapshot schema／V1／V2 wire。
4. 不宣稱 E3A.7、Career persistence、Gate B 或 E4 playable loop 完成。

## Test Strategy

- 依使用者「不要過度驗證」要求，不新增或執行測試。
- 執行 production compile、確認所有 production callsites 僅為既有 snapshot／restore seams 的 source check，以及 scoped diff check。
- 既有 G06 lifecycle restore-mutation 測試只覆蓋 Legacy/GENERAL actor，未提供 Career denial 或動態相容證據；本 Phase 不跑該測試。

## Expected Evidence

- Source check 確認 Career guard 為方法第一個資料分支，且在回傳任何策略物件前。
- Source callsite inventory 確認現有 production consumers 仍為 Legacy snapshot／restore service。
- `mvn -q -DskipTests compile` 成功；獨立 Reviewer 無未解 P0／P1。

## Risks

- 未來 Career exact restore 不能沿用此 public getter；需建立不向一般 caller 暴露 live strategy 的 trusted typed continuation path。
- 測試與 runtime／Legacy 相容性未驗證，且 `StockMarketModel.java` 有既存 dirty hunks，Git HEAD 無法單獨還原本 Phase 的完整基線。

## Rollback

若需暫停此 denial，維持 Career snapshot／restore 與 persistence gates 關閉；不可為了未完成 Career continuation 將 live `BotStrategy` getter 重新開放。

## Open Questions

- 無新增產品決策。Career strategy continuation 的 exact DTO、restore owner 與 publish 必須在 E3B／E3C 定義。

## Implementer Boundary

僅限此一 getter guard 與對應文件。不得修改 Strategy、snapshot wire、Career persistence、Legacy/Sandbox 行為或 UI。

## Implementation Evidence

- Production compile 通過；source check 確認 guard 位於 `trader` 檢查前，且生產 callsites 僅為 snapshot／restore service。
- 獨立 Reviewer 未發現 P0／P1／P2／P3；確認 Career guard 先於輸入與 owner 讀取，並確認兩個既有 production callers 未變。
- 未新增或執行測試；Career denial 與 Legacy／Sandbox／restore 相容性仍待動態驗收，Phase 維持 `PENDING_ACCEPTANCE`。
