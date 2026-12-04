# Phase Specification：3B.8D.2.0 — Lao Wang 狀態與鎖序盤點

## Phase Status

- Phase ID：`3B.8D.2.0`
- 狀態：PASS；D.2.1 必須收斂 actor capture 並補來源 guard
- Architecture Decision：[3B.8D V2 continuation ADR](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)
- Dependencies：3B.8D.1 Engineering Gate PASS；3B.8D.2 schema 2 方向採條件式決策

## Goal

唯讀完成 Lao Wang V2 與 V2→OFF continuation 的 state-owner、mutation-entry、capture/restore、lock-order matrix。確認能否在既有 session/model lifecycle 邊界取得同一個 immutable continuation 切面，供 D.2.1 建立 actor seam。

## In Scope

- 盤點 model 與 actor 的 V2-ever latch、active/requested mode、tick、Belief exact state、own-execution queues、Goal coordinator、Goal-aware 與 compatibility Goal state、risk/lifecycle policy、handoff、cache、diagnostics 與 shadow runtime。
- 追蹤所有相關 mutation、capture、restore、public accessors 及其現有 callers。
- 核對 session root → model lifecycle → OrderBook → actor/owner 鎖序，以及 V1 載入來源如何影響兩個 V2 request 入口。
- 只新增盤點文件與本 Phase evidence；不修改 production code。

## Out of Scope

- Actor continuation DTO 或 capture/restore seam 實作。
- Snapshot schema、codec、fingerprint、磁碟 I/O、正式 V2 load/save 或解除 V2 禁存。
- Gameplay、交易、撮合、結算、UI、Attention／G-06 或其他 actor。

## Affected Modules／Files／Contracts

唯讀檢查 `StockMarketModel`、`LaoWangRuntime`、`LaoWangBeliefRuntime`、`LaoWangGoalAwareRuntime`、`LaoWangGoalShadowRuntime`、`NamedAgentRuntime`、`RiskRecoveryPolicy`、`LaoWangGoalLifecyclePolicy`，以及 `GameSessionRuntime`、snapshot capture／restore、validator 與 codec。唯一可修改檔案是本 evidence 文件與對應 architecture gap 記錄。

## Acceptance Criteria

1. Matrix 對每個會影響後續決策、既有 V1 projection 或 recapture 的狀態記錄唯一 owner、現有精確/衍生來源、capture/restore seam、mutation entry 與上限／順序要求。
2. 所有目前 production V2 與 V2→OFF mutation 路徑均能映射至 lifecycle lock cut；公開 raw child accessor 已列出，D.2.1 必須改用單次 actor-owned immutable capture seam，且不得讓 capture 在鎖內呼叫 codec/I/O。
3. 確認 fresh V2→OFF 是否可達非空 `GOAL_SHADOW` runtime；若可達且 ADR 未涵蓋，停止並重開 Architecture Decision。
4. 確認 V1 loaded-origin 是否可由 model setter 與 actor direct request 兩入口辨識；tick=0 不得作為唯一來源證據。
5. 若發現未盤點的 gameplay-relevant state、反向鎖序或無法取得同一一致切面，D.2.1 保持 Pending，不得以 V1 projection 推回 exact state 或丟棄 state。

## Test Strategy 與 Expected Evidence

- 唯讀 source/call-site/lock audit；不執行 Maven 測試、不啟動服務、不修改 production code。
- 產出 owner × state × mutation × lock matrix、V1 projection cross-check matrix、source-origin guard evidence、stop-gate 結論與可定位來源行號。
- 用 scoped `git diff --check` 檢查新增 evidence 文件。

實際結果見 [D.2.0 Audit Report](PHASE_3B_8D_2_0_LAO_WANG_STATE_LOCK_AUDIT_REPORT.md)。目前 production route 未發現反向鎖序；public raw accessor 是 D.2.1 的實作者限制，不阻擋本唯讀盤點 PASS。

## Risks、Rollback 與 Residuals

- `getLaoWangRuntime()` 與 `LaoWangRuntime.runtime()` 等 persistence-facing accessor 可能暴露子 owner；若 caller 可在 lifecycle lock 外 mutation，單靠外層 model lock 不足以保證 capture 一致。
- `GOAL_AWARE_DEPTH_V2` 與 `V2→OFF` 會保留不同的 handoff/cache 狀態；不能只按 mode 或彙總 projection 重建。
- Rollback：移除此 Phase 新增的 evidence 文件與 gap 記錄；不涉及程式或存檔格式。

## Open Questions 與 Implementer Boundary

- 公開 raw runtime access 是否只限既有 capture/restore call sites，或存在 lifecycle lock 外的可達 mutation？
- 是否能在同一 lifecycle cut 下取得全部 actor owner state，並確認 V2→OFF 時 shadow runtime 為合法 inactive？
- Implementer 僅可做唯讀盤點與文件記錄；在上述 stop gate 明確 PASS 前，不得開始 D.2.1 production code。
