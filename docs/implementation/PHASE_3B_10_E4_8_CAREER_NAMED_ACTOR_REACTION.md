# Phase 3B.10 E4.8：Career 具名角色推測反應

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-17）

## Goal

以固定 seed 的正式 Career root tick，驗證 Kevin 會根據前一個已確認、匿名的公開證據形成獨立誤判，並在同一決策 tick 走既有 Goal/Risk/Tactical execution 路徑。

## In Scope

- 使用已採納 E0-8 Balanced 初值、trusted Career root 與既有 root tick。
- 從內部 detached owner capture 驗證 Kevin 消費的來源 tick 早於決策 tick，以及誤判門檻與上升趨勢條件。
- 以 Kevin 的 tactical cache capture 證明誤判啟用的同一 tick 進入既有 Goal-aware 決策路徑。
- 以正式 Career candidate query 確認玩家面仍是獨立 detached projection；匿名 participant activity attribution 必須為 `UNKNOWN`。
- 只新增固定 seed 的窄幅整合測試及本 Phase 文件。

## Out of Scope

- 新 production API、NPC 真實身份／Goal／Portfolio／未送出委託查詢、原生 UI、存檔／續存、News、新價格／撮合規則、其他 NPC 或 Legacy/Sandbox 調校。
- 保證 Kevin 必定送出委託、成交或獲利；測試不注入訂單、價格、證據或勝負。

## Architecture Decision Reference

- [Career E0-8 named-actor inference ADR](../architecture/adr-career-e0-8-named-actor-inference.md)，`ADOPTED`。
- [E0-8 Balanced tuning decision](../design/CAREER_E0_8_NAMED_ACTOR_INFERENCE_PROPOSAL_NOT_ADOPTED.md)，`ADOPTED_BALANCED`。
- [Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)。

## Dependencies

- E4.1–E4.7 trusted Career command/query/root tick。
- E4.6 anonymous root-to-model inference delivery and Kevin-only per-decision route。
- E3B.34 Kevin private misread owner capture and E3B.27 tactical cache owner capture; captures are test-only evidence and remain unavailable to player-facing query.

## Affected Modules / Files / Contracts

- Add `GameSessionRuntimeCareerNamedActorInferenceLoopTest` under the persistence-session test package.
- Add this Phase specification.
- No production contract or runtime change is authorized by this Phase.

## Acceptance Criteria

1. A fixed-seed trusted Career opens through the existing command gateway and advances only through the existing root tick.
2. Kevin's captured evaluation is available, meets the adopted score/distinct-tick threshold, confirms rising price, and consumes a confirmed source tick strictly earlier than its eligible decision tick.
3. On that same tick, Kevin's detached tactical cache records an actual decision; the candidate path restores coordinator strategy mode to `LEGACY` after the tick and leaves the global migration flag disabled.
4. The player's formal candidate query remains detached and generation-bound; the public participant projection reports `UNKNOWN` attribution. The test does not read actor-private data through a player query.
5. No order, fill, price, identity, save/load, or UI outcome is forced or claimed. `CareerStorageCapability` remains `UNSUPPORTED`.

## Test Strategy / Expected Evidence

- Run only `mvn -q -Dtest=GameSessionRuntimeCareerNamedActorInferenceLoopTest test`.
- Use seed `9361`, stop the host scheduler, open Career Day 1, and advance at most one trading day. Stop immediately when the coupled misread/decision evidence is captured.
- Capture Career owner snapshots only from the existing package-private root-authorized test seam. Do not add a player-facing diagnostic route.

## Execution Result

- `mvn -q -Dtest=GameSessionRuntimeCareerNamedActorInferenceLoopTest test`: **1/1 passed** after review fixes; Surefire test time 1.499 seconds. The fixed seed reached Kevin's active misread within Day 1 and observed non-empty anonymous activity.
- The captured evaluation met the adopted score **5** and distinct-tick **2** thresholds, confirmed rising price, contained evidence, and had `sourceTick < eligibleDecisionTick`.
- Kevin's tactical cache recorded a decision on that same eligible tick. Immediately afterward, coordinator mode was `LEGACY` and global migration remained disabled.
- The formal player candidate query returned an available generation-bound projection; the public participant projection retained `UNKNOWN` attribution.
- No production source or public contract changed. Independent review and re-review returned `PASS`; all initial P2 findings were closed, with no unresolved P0–P3.

## Risks / Rollback

- Public signals and Kevin's decision are market-dependent; if the adopted fixed-seed path never reaches the threshold, record the observed source gap and fix only the existing runtime wiring if it is wrong. Do not lower adopted values or inject favorable activity.
- Rollback removes the focused test and this Phase file; production behavior and storage boundaries are unchanged.

## Open Questions

No product tuning remains open. The exact accepted order, fill and resulting player-visible market response remain unverified contingent outcomes; Career 20–30 day retention, persistence and native UI are also open under E4.

## Implementer Boundary

Only add the focused integration evidence and update this Phase's actual results. Do not change adopted inference values, Career persistence, public information contracts, or UI.
