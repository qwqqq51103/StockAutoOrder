# Phase 3B.10 E3A.7：Career RNG continuation 查詢封閉

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Source acceptance 已完成：`getSeedReference()`、`captureAllRngStates()`、`getRngStreamIds()` 在固定 Career route 讀取 seed／registry／stream state 前拒絕；正式 snapshot capture 的 Career gate 與 Legacy consumer 保持原路徑。Production compile、窄 caller scan、scoped whitespace check 及獨立 review 已通過。動態 Career denial 與 Legacy／Sandbox replay 未驗收，保留為 residual risk。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_RNG_CONTINUATION_QUERY_DENIAL`

## Goal

一般呼叫端不能從 Career model 讀取 seed、RNG stream inventory 或任何 stream continuation state；Legacy／Sandbox snapshot capture 仍使用原 getters。

## In Scope

- `getSeedReference()`、`captureAllRngStates()`、`getRngStreamIds()` 在讀取 seed、registry 或 stream state 前拒絕固定 Career route。
- `StockMarketModelCareerLifecycleTest` 對 Career RNG 不變量的觀察改用 `CareerModelTestAccess` 直接讀取 test fixture registry；不新增測試案例。
- 正式 Legacy snapshot assembler 的 getter consumers、RNG restore、stream registration、RNG draw、snapshot schema 與 Career RNG policy 均保持原樣。
- 更新 ADR、owner inventory、E3A.7 parent Phase、gaps 與本 Phase evidence。

## Out of Scope

- Career exact continuation DTO、RNG capability/capture permit、save/load/restore/publish 與 strict storage。
- RNG stream 定義、演算法、seed 選取、state value、Gaussian cache、draw count、註冊／解註冊、tick 與 NPC 行為。
- test runtime execution、Legacy/Sandbox dynamic compatibility、UI 或其他 raw getter families。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` §Model/session/callback boundary：RNG continuation 不作一般 Career query。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`：Career capture、restore、publish 未有 exact continuation 時保持 fail closed。

## Dependencies

- `isCareerInformationRestricted()` 是 constructor-fixed Career route。
- `captureSnapshot()` 的 `ensureSnapshotCaptureSupported()` 在 Career 先拒絕，正式 `GameSessionSnapshotService` 才能讀取 Legacy seed/RNG state。
- 既有 `StockMarketModelCareerLifecycleTest` Career fixtures 需持續比對 RNG snapshot，但此比對不應重新開放 production query。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/test/java/StockMainAction/model/testing/CareerModelTestAccess.java`
- `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerLifecycleTest.java`
- E3A.7 ADR、parent Phase、owner inventory、`gaps.md` 與本 Phase 文件。

## Acceptance Criteria

1. 三個 public getter 在讀取 seed/registry/stream state 前拒絕固定 Career route；不得回傳空 snapshot 或空 stream list 充當安全值。
2. GENERAL／Legacy／Sandbox 仍由相同 public getters 取得相同資料；正式 snapshot assembler 的 Career gate 順序不變。
3. Career lifecycle fixture 透過 test-only helper 直接檢查 RNG state；生產 API 不新增公開繞過路徑。
4. 不改 RNG draws、stream registry、tick、NPC 行為、RNG continuation schema 或 restore 行為。
5. 本 Phase 只關閉三個 RNG query；Career exact continuation、E3A.7 Gate A/B、save/load 與 Career launch 均不宣告完成。

## Test Strategy

- 遵循使用者不要過度驗證與本回合不執行測試的限制：不新增或執行測試。
- 執行 production compile、窄 source/callsite scan、scoped whitespace check 及獨立 review；動態 Career denial 與 Legacy/Sandbox replay 不作本回合證明。

## Expected Evidence

- 三個 getter 均在讀取前拒絕 Career。
- 正式 `GameSessionSnapshotService` 唯一 production consumer 保持在 `captureSnapshot()` Career denial 之後。
- Career lifecycle RNG fixture 讀取 test-only registry helper；一般 RNG tests 保留 public API。
- Production compile、呼叫點檢查、review 與未驗證事項明確記錄。

## Risks

- Career exact continuation 尚未完成，因此一般呼叫端與 UI 不可讀 RNG 狀態。未來若需保存或恢復，須新增 trusted fixed-purpose capture/restore boundary，不得解除此 public getter guard。
- test-only helper 以反射存取 fixture registry，不是 production API 或 runtime proof。

## Rollback

移除 Career guard 會重新暴露 RNG seed、stream topology 與各 stream continuation state；回退時須同步重開 E3A.7 owner inventory，並維持 Career persistence gate。

## Open Questions

- 無待決產品語義；RNG continuation 不作一般 Career query 已由採納 ADR 確認。

## Implementer Boundary

只修改上列 model/test fixture 與文件；不得改 RNG runtime、snapshot schema、storage、Controller/View 或玩法數值。

## Acceptance Evidence（2026-11-13）

| AC | 結果 | 證據／限制 |
|---|---|---|
| 1 | Source PASS | 三個 public getter 都在讀取 seed/registry/stream state 前拒絕 Career。動態拒絕未測。 |
| 2 | Source PASS | `GameSessionSnapshotService` 原 caller 保留，正式 `captureSnapshot()` 先經 Career fail-closed gate。Legacy/Sandbox replay 未跑。 |
| 3 | Source PASS | Career lifecycle fixture 透過 test-only reflection helper，並持 model lifecycle lock 後捕捉 registry；沒有新增案例或 production bypass。未編譯測試來源。 |
| 4 | PASS | RNG algorithm/state/schema、registry mutation、draw、tick 與 actor logic 均未改。 |
| 5 | PASS | 本 Phase 明確不宣告 exact continuation、storage、E3A.7 Gate A/B 或 Career launch 完成。 |

Source-only acceptance 已逐項核對 AC1–5；獨立 Reviewer 無未解 P0–P3。此狀態不代表執行期拒絕或跨模式相容性已驗收。

## Verification and Review

- `mvn -q -DskipTests compile`：通過。
- RNG getter／production caller scan：通過；正式 snapshot caller 仍位於 Career capture gate 後。
- Scoped `git diff --check`：通過；只有既有 CRLF line-ending normalization 提示，無 whitespace error。
- 獨立 Reviewer：無未解 P0–P3；審查按限定符號及目前 source 核對，無法由乾淨基準完整歸屬廣泛既存 dirty diff。
- 未執行測試、test-source compilation、Career 動態拒絕或 Legacy／Sandbox runtime replay。
- Residual risk：Career getter 的實際例外路徑及 GENERAL／Legacy／Sandbox runtime 相容性未執行驗收；工作區既有 dirty／untracked source 也限制完整乾淨基準歸屬。
