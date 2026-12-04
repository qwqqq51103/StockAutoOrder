# Phase 3B.10 E3A.7 — Root-owned NPC configuration acceptance

## Phase ID 與狀態

`PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP_ACCEPTANCE` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

以單一窄範圍行為測試，確認 live Career root 接管後，既有八個直接 NPC 設定入口拒絕寫入且模型設定／決策狀態不變；並確認至少一個設定入口在 root 接管前仍沿用既有 admission。

## In Scope

- 測試 `setNoiseTradingConfig`、`setNoiseAdaptiveConfig`、`setNoiseSignalQuality`、`setRetailStrategyConfig`、`configureEliteBots`、Black Shark runtime mode、Black Shark Belief mode 與 Yongsheng mode 八個底層 mutator。
- 測試 Black Shark／Yongsheng boolean wrapper 與 Black Shark shared Belief enum overload 沒有繞過底層 guard。
- 以 test-only reflection 快照比對設定引用、belief requested/active mode、Elite topology/provider 與 RNG registry；不得增加 production accessor。
- 測試一個 pre-root Career 設定呼叫仍可通過既有共享 mutation admission。
- 更新既有 root-owned NPC configuration Phase、ADR、owner inventory 與 Gap 2.95 的驗收證據。

## Out of Scope

- production code、設定值、NPC 演算法或新的 Career 設定 command。
- Career noise-quality producer、Career save/load/restore/publish、startup、E3B/E3C、E4 或 UI。
- Legacy／Sandbox／detached restore 的完整動態相容矩陣；沿用既有 source evidence 並保留為 residual risk。
- 完整 Maven suite、UI 驗收或 OS/filesystem 驗證。

## Architecture Decision Reference

- [Root-owned Career NPC configuration ADR](../architecture/adr-career-root-owned-npc-configuration.md) 及 2026-11-14 addendum。
- [E3A Career capture and durability gate](PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md)。
- 沿用既有決策，不需重開 ADR。

## Dependencies

- `GameSessionRuntime` 以既有 `CareerRootClaimPermit` 接管 Career model。
- root claim 與 setter admission 共用 `simulationLifecycleLock`；測試中的 Career speed 預先設為 `PAUSED`，避免 root scheduler 造成非目標 tick。
- 原 root-owned configuration implementation Phase 已完成 source inspection、compile 與 independent review。

## Affected Modules／Files／Contracts

- 新增 `StockMainAction/src/test/java/StockMainAction/model/StockMarketModelCareerRootOwnedNpcConfigurationAcceptanceTest.java`。
- 更新 `docs/implementation/PHASE_3B_10_E3A_7_CAREER_ROOT_OWNED_NPC_CONFIGURATION_FOLLOWUP.md`。
- 更新 `docs/architecture/adr-career-root-owned-npc-configuration.md`、`docs/architecture/career-continuation-owner-inventory.md` 與 `docs/architecture/gaps.md`。
- 不改 production API 或既有 Career command contract。

## Acceptance Criteria

1. Career root claim 後，八個有效底層 setter 都以既有固定 root-owned `IllegalStateException` 拒絕。
2. 每次拒絕前後，相關 config identity／value、belief active/requested state、Elite topology/provider 與 RNG stream state 均不變。
3. Black Shark／Yongsheng boolean wrappers 與 shared Belief enum overload 皆經相同拒絕邊界。
4. Root claim 前至少一個有效設定 setter仍通過既有 Career shared mutation admission 並更新該設定。
5. 只執行此 acceptance JUnit class 與 scoped `git diff --check`；不執行完整 Maven suite 或 UI。
6. Independent Reviewer 確認測試只覆蓋核准邊界、未改 production behavior，且沒有未解 P0／P1。

## Acceptance Results

1. **PASS** — 建立 live `GameSessionRuntime` root 後，八個有效底層 setter 均以固定 root-owned `IllegalStateException` 拒絕。
2. **PASS** — 每次拒絕後比對 noise／retail config 與 quality identity、Elite count/list/provider、RNG snapshot、Black Shark mode 及 Belief active/requested mode；均未改變。
3. **PASS** — Black Shark／Yongsheng boolean wrappers 與 shared `BeliefRuntimeMode` overload 同樣以固定 root-owned 錯誤拒絕。
4. **PASS** — root claim 前 `setBlackSharkRuntimeMode(CANDIDATE)` 成功並更新設定。
5. **PASS** — `mvn -q '-Dtest=StockMarketModelCareerRootOwnedNpcConfigurationAcceptanceTest' test` 通過 **2/2**。Tracked-file `git diff --check` exit 0；untracked 新增檔以 `git diff --no-index --check` 檢查無 whitespace diagnostics（僅有既有 LF/CRLF 提示）。未執行完整 Maven suite 或 UI。
6. **PASS** — 獨立 Reviewer PASS，無可行動發現、未解 P0／P1。

## Test Strategy

- `mvn -q '-Dtest=StockMarketModelCareerRootOwnedNpcConfigurationAcceptanceTest' test`。
- 對新增與更新的精確檔案執行 `git diff --check`。
- 若測試揭露任何 setter 在 root claim 後未以指定拒絕語義結束，停止並回到 Planner／Architect；本 Phase 不預先授權 production 邊界擴大。

## Expected Evidence

- JUnit 證明八個 setter 與 wrapper 均在 root-owned guard 被拒絕，且拒絕前後設定與相關決策狀態不變。
- Pre-root setter 成功更新其設定。
- Scoped whitespace check 與 independent review 結果。
- 明確保留其他 owner inventory、Legacy/Sandbox 動態 parity、E3A.7 Gate A/B、E3B/E3C、E4 與 UI 未完成狀態。

## Risks

- 單一設定 slice 的行為測試不能證明其他 actor owner 或 mutation route 已完成 E3A AC5。
- Root scheduler 必須保持 paused，避免測試把正常 tick 的設定／RNG 變化誤認成 setter 副作用。
- 非 Career 與 detached restore 的 runtime parity 仍只有既有 source evidence。
- 本 Phase 不驗證任意 pre-root caller 的 root authority；只證明原有 pre-root shared admission 仍可通過。

## Rollback

移除本 Phase 新增的 acceptance 測試與驗收紀錄；保留已完成的 production guard。不得因測試或文件回退而重新開放 root-owned Career 設定。

## Open Questions

無。拒絕語義由既有 ADR 核定。

## Implementer Boundary

只新增指定 acceptance 測試與 linked evidence。除非測試證實本 Phase 指定 setter 有旁路，否則不得修改 production code、其他 Career owner、參數、演算法、持久化或 UI。
