# Phase 3B.10 E3A.7 — Career root-owned NPC configuration boundary

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION` — `DONE_WITH_RESIDUAL_RISK` (2026-11-13)

## 目標

Career root 接管模型後，禁止透過保留的 `StockMarketModel` 參照直接修改老王／Kevin 的四項策略設定，同時保留接管前與非 Career 的既有路徑。

## 範圍內

- `setLaoWangRuntimeMode`、`setLaoWangBeliefRuntimeMode`、`setKevinCadenceProfile`、`setKevinGoalStrategyMode`。
- 四個相應 boolean wrapper 的委派路徑。
- 共用的 root-owned Career 設定 admission helper。
- ADR、E3A owner inventory、Gap 2.93。

## 範圍外

- 新增 Career 玩家設定或 root command。
- 調整任何策略、數值、初始化預設、NPC 決策或交易行為。
- 修改 restore wire、Career continuation DTO、存讀檔或 UI。
- 封閉所有 pre-root 呼叫者或宣稱 E3A AC5 完成。

## 架構決策與依賴

- [ADR：Root-owned Career NPC configuration boundary](../architecture/adr-career-root-owned-npc-configuration.md)
- [Career E0 root lifecycle](../architecture/adr-career-day-lifecycle-e0.md)
- [Career E3A mutation/capture gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md)
- `isCareerInformationRestricted()` 是 constructor-fixed route；`sessionRootOwned` 必須在 `simulationLifecycleLock` 內檢查。

## 受影響模組、檔案與契約

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `docs/architecture/adr-career-root-owned-npc-configuration.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 文件

契約變更：root 接管後，上述直接 setter 在修改任何欄位或 runtime 前拋出 `IllegalStateException`。簽章保留；boolean wrapper 繼續委派到受保護 setter。

## 驗收條件

1. 四個 setter 在 fixed Career route 且 `sessionRootOwned` 時，於 lifecycle lock 內拒絕，並且拒絕發生在策略欄位或 runtime mutation 前。
2. 四個 boolean wrapper 沒有獨立寫入路徑，呼叫後同樣受到拒絕。
3. 接管前的 Career setter 仍通過既有 `withCareerMutationAdmission()` 與 checkpoint mutation lease。
4. General／Legacy／Sandbox 及 detached restore 仍走原 setter 路徑；沒有新增 root configuration command。
5. Production compile 與窄範圍 source/callsite scan 通過；獨立 Reviewer 無未解 P0/P1。
6. 明確記錄未執行動態 setter／相容性測試；不以 source review 宣稱動態行為已驗證。
7. E3A AC5、Career continuation、存檔/讀檔及可遊玩完整循環仍保持未完成。

## 測試與證據策略

- 本 Phase 只做 production compile、四個 setter/wrapper 呼叫鏈 source scan、diff 範圍檢查與獨立複審。
- 動態的 root-owned denial、拒絕前後狀態不變、pre-root shared lease、Legacy／Sandbox／RESTORING 相容性未執行，列為殘餘風險。

## 實作與驗收結果

- AC 1–4：**PASS（source）** — 四個 setter 都走 `withCareerActorConfigurationAdmission()`；constructor-fixed Career route 在 lifecycle lock 內檢查 `sessionRootOwned`，再進入既有 shared mutation admission。四個 boolean wrapper 繼續委派到受保護 setter。Career root claim 在同一 lifecycle lock 下寫入 `sessionRootOwned=true`。Restore service 的 Lao Wang／Kevin setter 呼叫維持 detached restore route。
- AC 5：**PASS** — `mvn -q -DskipTests compile` 通過；production setter/wrapper 與 restore callsite scan 通過；新增 ADR／Phase 沒有尾端空白；獨立 Reviewer PASS，無未解 P0–P3。
- AC 6：**PASS（記錄限制）** — 本 Phase 未新增或執行動態測試。拒絕前後 state 不變、pre-root gate 行為和 Legacy／Sandbox／RESTORING 動態相容性仍未驗證。
- AC 7：**PASS** — E3A AC5、Career continuation、存讀檔和完整可玩循環保持未完成。

Reviewer 確認 guard 與 root claim 使用同一把 lock：先取得 lock 的 pre-root setter 可完成後才會 root claim；root claim 完成後，setter 會先拒絕。此結果只涵蓋本 Phase 的 bounded source review，不代表工作區外 caller 或動態相容性已驗證。

## 風險與回復

- 工作區外直接操作 Career 模型的呼叫者可能由成功改為收到 `IllegalStateException`。
- 接管前仍可設定，故此 Phase 不代表所有可能取得模型參照的呼叫者都已驗證 root 身分。
- 回復時只移除本 Phase 的 wrapper 與四個 callsite 替換；保留原 E3A mutation lease、E0 root lifecycle 與 persistence fail-closed gate。

## Open Questions

沒有待決玩法數值。若要在 live Career 修改設定，須先新增獨立 root-private、generation-bound command 決策與 Phase。

## Implementer Boundary

只修改上述四個 setter 的 admission wrapper、共用 helper 和本 Phase 列出的文件。不得修改 actor config 類別、恢復格式、其他 NPC setter、UI、root command contract 或玩法數值。
