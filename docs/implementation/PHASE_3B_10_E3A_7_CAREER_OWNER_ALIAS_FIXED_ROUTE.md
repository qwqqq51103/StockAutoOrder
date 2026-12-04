# Phase 3B.10 E3A.7：Career owner getter 固定路由

## 狀態

`PENDING_ACCEPTANCE`。NPC owner getter 共用的拒絕檢查與 `getUserInvestor()` 已改為使用建構時固定的 Career information route；Career 仍 fail closed，GENERAL／Legacy／Sandbox getter 保留原路徑。Production compile 與 source check 已完成，未執行測試或 runtime 驗證。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_OWNER_ALIAS_FIXED_ROUTE`

## Goal

確保 Career 場次即使其 mutable `sessionOrigin` 改變，也不會因 owner getter 的拒絕條件跟著改變而重新暴露 live NPC 或玩家策略物件。

## In Scope

- 將 `rejectCareerNpcOwnerAlias()` 的判斷改用 final-backed `isCareerInformationRestricted()`。此 helper 保護 `getImportantActorRegistry()`、`getActorIdentityResolver()`、`getNamedActors()`、`getNamedActor()`、Black Shark／Yongsheng／Lao Wang／Kevin runtime getter，以及 Main Force、MarketBehavior、NoiseTraderAI、InstitutionalTraderAI、RetailInvestorAI owner getters。
- 將 `getUserInvestor()` 的 `sessionOrigin == NEW_CAREER` 檢查改用相同固定 route。
- 記錄 owner inventory、E3A.7 parent Phase 與 gaps 的實作狀態。

## Out of Scope

- Career Controller／View 啟動或 UI。
- SessionListener、ModelListener、其他 raw getter／diagnostic、`getRetailBotStrategyForSnapshot()`。
- Career persistence、restore／publish、Gate B 授權或 E4 玩法循環。
- 新增 API、改 getter 回傳型別或改初始化／session origin 生命週期。

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)：已採納七項公開資訊規則及 owner/raw-access 隔離原則。
- [Career model lifecycle callback boundary ADR](../architecture/adr-career-model-lifecycle-callback-boundary-e3a7.md)：固定用途 Career route 與不可依賴 mutable／virtual policy 判斷的既有決策。

## Dependencies

- `StockMarketModel.isCareerInformationRestricted()` 為 final，讀取建構時固定的 Career route。
- Career persistence、restore、publish 與正式 Controller 啟動仍關閉；本 Phase 不改其 gate。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：owner alias 拒絕條件。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E3A.7 parent Phase 與本 Phase 文件。
- Java getter descriptor 與 GENERAL／Legacy／Sandbox 回傳契約不變。

## Acceptance Criteria

1. 受 `rejectCareerNpcOwnerAlias()` 保護的 owner、registry、resolver、runtime 與 adapter getters，回傳前使用固定 Career route 判斷。
2. `getUserInvestor()` 不再以 mutable `sessionOrigin` 決定 Career 拒絕；Career 仍在回傳 live `PersonalAI` 前丟出 `IllegalStateException`。
3. GENERAL／Legacy／Sandbox 與 detached RESTORING route 維持原 getter 路徑；不改資料、鎖序或 owner lifecycle。
4. 不宣稱 E3A.7 Gate A／B、Career launch、E3 persistence 或 E4 playable loop 完成。

## Test Strategy

- 依使用者「不要過度驗證」要求，不新增或執行測試。
- 執行 production compile、針對 getter guard 的 source check 與 scoped `git diff --check`；不啟動 UI 或模擬。
- Career／Legacy／Sandbox 動態相容性未驗證，明列為 residual。

## Expected Evidence

- Source check 確認兩個拒絕路徑皆依賴 `isCareerInformationRestricted()`，且 owner getter 在 guard 後才回傳。
- `mvn -q -DskipTests compile` 成功。
- 獨立 Reviewer 檢查 scope、GENERAL 相容與 raw owner 回傳路徑，且無未解 P0／P1。

## Risks

- Career restore 尚未開放；目前只能由固定 origin route 與 source 結構確認，不提供 restore 情境的行為證據。
- 此切片只固定這批 owner getter 的拒絕條件，不能代表其他 raw aliases、callbacks 或 diagnostics 已關閉。

## Rollback

若需要回退，只回退這兩個條件並維持 Career owner access／restore gate 關閉；不得以回退宣稱 owner aliases 已安全。

## Open Questions

- 無新增產品問題。剩餘 raw aliases、listeners、Career persistence／publish 與正式玩法入口依 E3A.7、E3、E4 個別 Phase 處理。

## Implementer Boundary

僅限上述兩個 Career route 判斷及對應進度文件。保留全部既存 dirty work；不得因本 Phase 開啟 Career Controller、UI、存讀或其他未核准路徑。

## Implementation Evidence

- Production compile 成功；source check 確認 13 個 NPC owner getter 共用固定 route helper，`getUserInvestor()` 也改用同一固定 route。
- 獨立 Reviewer 未發現 P0／P1／P2／P3；確認拒絕發生在 owner reference 回傳前，且 Legacy／Sandbox／restore 路徑未被本切片改動。
- 未新增或執行測試；Career 行為與 Legacy／Sandbox／restore 動態相容性未驗證。`StockMarketModel.java` 有大量既存 dirty hunks，無法單由 Git HEAD 還原本 Phase 的完整 before/after；Phase 維持 `PENDING_ACCEPTANCE`。
