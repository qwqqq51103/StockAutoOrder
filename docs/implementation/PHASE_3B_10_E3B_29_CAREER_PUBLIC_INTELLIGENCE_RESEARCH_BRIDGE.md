# Phase 3B.10 E3B.29：Career 公開情報研究歷史橋接

## 狀態

`DONE_WITH_RESIDUAL_RISK`（2026-11-17）。查詢與附證 runtime、定向驗證及獨立 Reviewer 複審均完成；測試缺口與累積 dirty worktree 的完整 diff 歸屬保留為 residual。

## Phase ID

`PHASE_3B_10_E3B_29_CAREER_PUBLIC_INTELLIGENCE_RESEARCH_BRIDGE`

## Goal

讓可信 Career 的研究查詢可分頁回看已確認的匿名 L1/L2 公開轉場，並允許玩家把來源附為假設的支持或反證。既有近期查詢和來源到期語義維持原樣。

## In Scope

- Archive page/cursor 使用 detached immutable records；每頁最多 20 筆，固定由新至舊，後續頁固定錨定首次查詢的 confirmed high-water。
- Cursor 是 immutable opaque token，只由 query producer 建立，呼叫端無 public constructor 或 setter。Token 綁定 CareerId、producer kind/instance、session generation、anchor high-water 與下一個 sequence boundary；跨 Career、跨 generation、越界或無效 boundary 時 fail closed。沿用服務簽發的 next cursor 逐頁查詢不重複、不漏頁。
- Query 只接受 exact trusted fresh Career lineage，並驗證 source confirmed high-water、source next sequence、archive high-water、active reservation/candidate/failure authority 與 sticky failure 狀態。
- Archive journal 的 page／source resolve 方法必須攜帶由 `GameSessionRuntime` private constructor 核發的 purpose-bound permit；permit 綁定 root、model、journal、Career identity、generation、day stamp 與執行緒，僅能消耗一次，操作後由 root `finally` revoke。不可由持有 journal 的其他 caller 自行讀 archive。
- Page 回報 coverage start、last completed pass tick、confirmed high-water、coverage (`UNKNOWN`/`INCOMPLETE`) 和真實 pass outcome。Confirmed prefix 可在全局 coverage 未知時讀取；不得宣稱全歷史完整或將空頁解釋為沒有市場活動。已證明 no-op `PREVENTED` 保留先前 prefix。
- 新增 Career 專用 archive-evidence attach route；attach 前重驗假設、Career、generation、固定 producer identity 與 record，並由 archive record 建立既有 detached evidence snapshot。
- 經 FormalTradingQueryFacade／FormalTradingCommandGateway 暴露專用 Career route；不改原生 UI。
- 更新 ADR、inventory、gaps、Career E1–E4 master spec、GDD 進度與本 Phase evidence。

## Out of Scope

- OrderBook raw `PublicMarketActivityEvent` 歷史、逐筆委託/撤單/成交、角色歸因或林國雄／Main Force 真實身分。
- Bootstrap 前事實回補、全 Career/30 日完整性宣稱、保留期限或壓縮變更。
- 修改既有 bounded workspace/attach API、`sourceCurrentlyRetained` 語義、Legacy/Sandbox、E3B archive writer/failure authority、G-06/News、Career save/load/restore/publish、all-owner frame、E3C、E4 完整循環或任何 UI。
- 為現有 evidence snapshot 增加逐筆 stable fact key；此 phase 的穩定身份可由 CareerId、固定 producer tuple 與 source sequence 導出。E3C 另負責跨 owner 內容核對與 generation rebind。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`：E3B.29 限定性公開研究橋接 addendum。
- `docs/architecture/adr-career-day-lifecycle-e0.md`：root/model lifecycle 與鎖序。
- E3B.25A/25B：source history、confirmed prefix、coverage 與 failure/latch 邊界。
- `docs/architecture/adr-player-research-3b4.md`：玩家手動假設、證據與交易決策邊界。

## Dependencies

- E3A trusted Career root/generation and Career mutation admission。
- E3B.1 stable Career identity；E3B.12 PlayerResearch owner；E3B.25A/25B confirmed root transition archive。
- No new product tuning value is required for this phase. Event source/frequency, PRE_MARKET contract, Lin inference and Kevin misjudgment values remain later E4 decisions.

## Affected Modules / Files / Contracts

- `application/intelligence/CareerPublicIntelligenceTransitionArchive` and `SimulationOwnedPublicIntelligenceJournal` read-only page/confirmed-source seams.
- `persistence/session/GameSessionRuntime` trusted Career query and attach routes.
- `application/research` page/cursor/evidence projections as needed, without changing existing snapshot meaning.
- `application/formal/FormalTradingQueryFacade` and `FormalTradingCommandGateway` dedicated Career methods.
- Focused tests for archive paging, source confirmation, cursor binding, attach, duplicate handling, and old bounded behavior.
- ADR, owner inventory, `gaps.md`, E1–E4 spec, GDD §12 and this Phase.

## Acceptance Criteria

1. Only a trusted fresh Career root can read the new API; journal access requires an unforgeable root-issued purpose-bound one-use permit. Legacy, Sandbox, preview, unknown lineage and stale generation fail closed.
2. Each page contains at most 20 detached L1/L2 records from the source-confirmed prefix, in descending sequence order. The caller cannot construct or mutate a cursor; following each service-issued next cursor neither repeats nor skips records and remains fixed to its original high-water if later records are appended.
3. A cursor from another Career/generation, with a mismatched producer, invalid range/boundary, or high-water beyond the current confirmed prefix is rejected before records are returned.
4. Active reservation/candidate/failure authority, `IN_DOUBT`, sticky history failure, source/archive high-water mismatch, or unconfirmed tail returns unavailable. A proven no-op `PREVENTED` can read only the preceding confirmed prefix.
5. Page metadata reports observed coverage start, last completed archive-pass tick, confirmed high-water, coverage and `lastArchivePassOutcome`. A root preflight refused before archive reservation does not change archive-owned pass metadata or the confirmed prefix. `UNKNOWN`/`INCOMPLETE` is not upgraded; empty page is not evidence that the market had no activity.
6. Archive attach re-resolves the supplied producer identity/sequence from the same confirmed Career prefix before notebook mutation. It derives evidence only from that record, preserves player-selected role/note, immutable snapshot and duplicate/evidence-limit behavior, and refuses expired/unknown/mismatched records.
7. Existing bounded workspace/attach APIs, retention/expiry, `sourceCurrentlyRetained`, Legacy/Sandbox, archive writer, matching, accounts, and Career storage capability are unchanged.
8. No NPC identity/private data, raw OrderBook event, future fact, or callback/live owner escapes through the new query; no I/O or callbacks occur under the established monitor order.
9. Production compile, focused tests, scoped diff, and independent review pass with no unresolved P0/P1. This phase does not claim all-owner continuation, E3C, E4 completion, 30-day history, or playable UI.

## Test Strategy

- Focused archive/journal tests: empty and non-empty pages, descending order, anchor/high-water pagination, no duplicates/skips, `PREVENTED`, active/unknown/in-doubt failure states, source/archive mismatch, and generation/identity rejection.
- Focused runtime/gateway tests: trusted Career query and attach, stale cursor/source, hypothesis identity, detached source snapshot, dedupe/limit behavior, and fail-closed non-Career modes.
- Run `mvn -q -DskipTests compile` and only the new/affected focused test classes. Do not run the full Maven suite, UI, or stress tests.

## Expected Evidence

- Source crosswalk for exact trusted lineage, archive/source prefix, cursor/page, and attach contract.
- Focused test and compile results; old bounded APIs verified unchanged by relevant focused tests/source review.
- Independent Reviewer AC matrix and updated owner/Gaps/phase status. Full dirty-tree attribution is a residual because this checkout already contains extensive cumulative dirty work.

## Risks

- Treating overall `UNKNOWN`/`INCOMPLETE` as proof that a confirmed record is unusable, or treating it as complete history.
- Confusing bounded deque availability with archive availability.
- Accepting an unconfirmed sequence or cross-generation cursor; returning a partial page during `IN_DOUBT`.
- Claiming an archive record identifies the actor or represents raw order activity.
- Assuming current evidence snapshot proves cross-generation identity; E3C must validate it.

## Rollback

Disable/remove only the new Career page and attach adapters. Do not modify archive writer, prior research, old APIs, history latch, matching, or persisted state. Retire the live root before removing an active query capability.

## Open Questions

- None for this slice. Page limit reuses the current 20-option bound. E4 product values remain out of scope.

## Implementer Boundary

Implement only the files/contracts above. Do not change producer vocabulary, writer, retention, lock order, actor attribution, UI, persistence, or old-mode behavior. If source confirmation or root ownership cannot be established, keep the route unavailable and stop the affected part.

## Implementation Evidence

- Runtime page and evidence-attach routes are connected through `FormalTradingQueryFacade`／`FormalTradingCommandGateway` and `GameSessionRuntime`; journal page/resolve methods consume root-issued, one-use, thread-bound, purpose-bound permits. Query is read-only; attach remains under Career mutation admission and derives its detached evidence from the re-resolved archive record.
- `CareerPublicIntelligenceResearchCursor` is now an immutable opaque token with no public constructor; generated continuations retain the confirmed anchor and descending sequence boundary. Page metadata names the archive-owned pass outcome explicitly; a root preflight refusal before archive reservation leaves archive metadata unchanged.
- `CareerPublicIntelligenceTransitionArchiveTest` passed 9/9, covering page bounds, anchor pinning, opaque cursor construction and stale-generation rejection. `GameSessionRuntimeCareerPublicResearchArchiveTest` passed 3/3, covering trusted Career, unknown-origin, Legacy and preview boundaries; total 12/12.
- `mvn -q -DskipTests compile` passed. Scoped `git diff --check` passed after the permit and cursor follow-ups. Independent Reviewer returned `PASS_WITH_RESIDUAL` with no unresolved P0/P1: AC1–AC3, AC5 and AC8 PASS; AC4, AC6, AC7 and AC9 PASS_WITH_RESIDUAL.
- Residual tests: the runtime suite does not directly exercise query refusal for active reservation, `IN_DOUBT`, sticky failure or source/archive mismatch, nor archive-attach duplicate/evidence-limit behavior. Source review confirmed the gates and existing notebook semantics; no full Maven suite, UI or stress run was performed.
- Git attribution: this checkout already contains extensive cumulative dirty/untracked work, and the Phase scope files are untracked, so a complete baseline diff attribution is unavailable. Scoped whitespace check passed; preserve this attribution limit as residual.
