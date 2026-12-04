# Phase Specification：3B.8D.2.1 — Lao Wang Actor 記憶體續跑 Seam

## Phase Status

- Phase ID：`3B.8D.2.1`
- 狀態：Done；targeted evidence PASS；independent Reviewer Gate PASS（無未解 findings）
- Architecture Decision：[3B.8D V2 continuation ADR](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)
- Dependencies：3B.8D.1 Engineering Gate PASS；3B.8D.2.0 owner/lock audit PASS

## Goal

在不接入 snapshot schema／codec／磁碟 I/O 的前提下，為 Lao Wang 的 V2 與 V2→OFF actor-owned 狀態新增一個 immutable、版本化、精確的 capture／detached restore seam，並記錄 loaded-V1 session origin，讓 tick 0 載入場次也不能切換到 V2。

## In Scope

- 新增 actor-level continuation DTO，明確映射 D1 exact Belief engine 與 Goal coordinator DTO。
- 從 model/lifecycle boundary 以單一 actor-owned method 捕捉完整狀態；不要讓 persistence capture 多次獨立讀 child owners。
- 在 detached model 上完整驗證並還原 DTO；不得 replay tick、送單、撮合或結算。
- 保存 model latch 與 actor latch、active/requested mode/tick、last observation、兩條有序 own-execution queue、Goal-aware current/terminal/progress/history/pending CREATE/sequences/ticks/cache、RiskRecovery snapshot、shared lifecycle policy raw state、NamedAgentRuntime compatibility state 與 handoff flag。
- 對 fresh V2→OFF 不可達的 `LaoWangGoalShadowRuntime` 驗證 inactive；如果新 route 可達非空狀態，停止並重開 ADR。
- 在 model setter 與 `LaoWangRuntime.requestBeliefMode` 兩個入口加入 loaded-V1 source guard；origin flag 為 session-local metadata，不加入 schema 1。
- 收斂 `getLaoWangRuntime()`、`runtime()`、`beliefRuntime()`、`goalAwareRuntimeForVerification()`、`goalPolicy()` 等 persistence-facing raw child access：D.2.1 的新 capture/restore 路徑不得讓 consumer 直接拼接 exact state。既有 V1 projection route 可保留到 D.2.2 migration。

## Out of Scope

- 新增 snapshot schema 2 欄位、JSON codec／envelope version dispatch、checksum/fingerprint、磁碟 I/O。
- 正式 V2 save/load、解除 sticky no-save/capture gate、generation publish。
- V1 payload/fingerprint 改寫、其他 actor continuation、交易／撮合／帳務行為、UI、PLAYER identity／Attention／G-06。

## Dependencies

- [3B.8D Architecture Decision](../architecture/adr-lao-wang-depth-v2-continuation-3b8d.md)
- [D.2.0 state/lock audit](PHASE_3B_8D_2_0_LAO_WANG_STATE_LOCK_AUDIT_REPORT.md)
- [D.1 Belief/Goal memory seam](PHASE_3B_8D_1_BELIEF_GOAL_MEMORY_CONTINUATION_SPEC.md)
- Existing POST_SETTLEMENT and session root → model lifecycle → OrderBook → actor/owner lock contract

## Affected Modules／Files／Contracts

依 D.2.0 matrix 修改範圍應限於：

- `model/StockMarketModel.java`
- `model/agent/LaoWangRuntime.java`、`LaoWangBeliefRuntime.java`、`LaoWangGoalAwareRuntime.java`、`LaoWangGoalShadowRuntime.java`、`NamedAgentRuntime.java`、`RiskRecoveryPolicy.java`
- `model/agent/policy/LaoWangGoalLifecyclePolicy.java` 與其 owning adapter
- `persistence/restore/GameSessionSnapshotRestoreService.java` 的 V1 loaded-origin 設定 seam；不變更 V1 wire shape
- 新增 actor continuation DTO 及限縮的定向測試
- 本 spec、implementation report、ADR/gaps evidence

若發現其他 actor owner、非預期 mutation entry、反向鎖序或 projection authority 衝突，停止相關部分並更新 ADR，不能擴大範圍繼續做。

## Acceptance Criteria

1. Capture 包含所有 D.2.0 確認可達的 V2/V2→OFF 狀態：兩個獨立 V2 latch、active/requested mode/tick、D1 exact Belief/Goal states、有序 queues、Goal/current/terminal/progress/history/pending CREATE、獨立 sequences、evaluation/record/risk cache、RiskRecovery、shared lifecycle policy 原始時鐘/cooldowns、compatibility handoff 與會影響既有 projection 的必要欄位。
2. DTO 與巢狀集合 immutable、有界，保留 queue/window/contributor/history 的規定順序；不從 V1 aggregate projection 反推 exact state。
3. Capture 在共同 model lifecycle lock 下產生單一 immutable actor bundle；若發現 lifecycle lock 外 mutation route 或不能形成一致切面，fail closed 並重開 ADR。
4. Detached restore 僅接受 detached model；先檢查 version、actor/symbol、latches/mode、ticks、policy config、queue bounds、Goal/account/sequence 關聯、cache 與 inactive GOAL_SHADOW 條件，再套用完整 actor state。錯誤輸入不得 publish 部分狀態。
5. V1 loaded origin 在建立 detached model 時被記錄；即使 tick 為 0，model setter 與 direct actor request 都拒絕啟用 V2。新建 session 在滿足既有 tick boundary 條件時仍可請求 V2。
6. V2 既有 sticky capture/save fail-closed 行為維持；未改 snapshot schema、V1 payload shape、codec、fingerprint 或正式 load/save path。

## Test Strategy 與 Expected Evidence

- 強制重編譯並執行定向測試：actor DTO round trip、V2→OFF detached restore、有序 own-execution queues、lifecycle/risk clocks/cooldowns、detached-only 與 invalid-tick atomic restore、V1-origin tick-0 兩入口 guard、inactive shadow runtime 與 no-save/no-capture guard。
- 不執行全專案 Maven suite、long-run、V2 disk save/load、Swing UI 或原生驗收。
- 提供 AC mapping、owner/lock diff、`git diff --check`、Reviewer 對 state completeness／atomicity／lock-order 的獨立 Gate；D2.1 final review 為 PASS，無 P0/P1/P2/P3 findings。

## Risks、Rollback 與 Residuals

- 子 owner synchronized API 可能造成互鎖或 inconsistent cut；新 seam 必須遵循 root → model lifecycle → OrderBook → actor/owner，禁止 owner → lifecycle 反向鎖序。
- `V2→OFF` handoff、raw lifecycle policy clocks、同 tick cache 或 queue order 遺漏會造成續跑差異。
- Public raw child accessors 仍是 API 風險；若 D.2.1 無法把新 exact capture/restore 限定到共同 lifecycle cut，Phase 保持 Pending。
- Rollback：移除 D.2.1 DTO/seam/origin guard；保留 D.1 exact APIs、Persistence V1、V2 sticky no-save gate；不得把 V2 state 寫成 V1。

## Open Questions 與 Implementer Boundary

- D.2.0 已列出 public raw child accessor；Implementer 必須證明新增 actor bundle 不受 lifecycle lock 外 mutation 影響，或先收斂可變 accessor 的 production 使用方式。若有新的外部 mutation caller，停止並重開 ADR。
- 僅實作 actor memory seam 與 transient loaded-V1 origin guard，不進入 schema 2/wire/fingerprint/publish，也不解除 save gate。
- 未解 P0/P1、lock cut 不一致、D.2.0 清單外的狀態 owner、或可達非空 `GOAL_SHADOW` 時，不得標記本 Phase Done。
