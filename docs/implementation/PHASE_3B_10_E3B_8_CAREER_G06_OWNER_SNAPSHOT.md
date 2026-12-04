# Phase 3B.10 E3B.8：Career G-06 Owner Snapshot

## Phase 狀態

**DONE_WITH_RESIDUAL_RISK**（2026-11-14，source-only review）。E3B.7 已完成 source-only review；本 Phase 沿用已採納的 E3B exact-continuation ADR，不新增玩法參數、restore 行為或 persistence capability。

## Phase ID

`PHASE_3B_10_E3B_8_CAREER_G06_OWNER_SNAPSHOT`

## Goal

為 active trusted `NEW_CAREER` root 的老王 G-06 runtime 建立 revision 1 immutable owner snapshot，精確複製下一次 G-06 決策所需的目前狀態，供日後 E3B all-owner frame 組裝使用。

此切片只代表一個 bounded owner 可被複製，不是完整 Career checkpoint，不開放 capture、save、load、restore 或 publish。

**後續：**Restore remains out of scope for this capture Phase. The separately adopted [E3B.8-R ADR](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b8-r-detached-g-06-owner-restore) and [36L-R.8-R subslice](PHASE_3B_10_E3B_36L_R_CAREER_DETACHED_RESTORE_SEAM.md#e3b36l-r8-r-subslice--detached-g-06-owner-restore) now define the detached target restore boundary; Career storage and target activation remain gated.

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：trusted owner capture、immutable DTO、owner manifest 與 E3C persistence boundary。
- [Career owner inventory](../architecture/career-continuation-owner-inventory.md)：G-06 欄位、mutation owner 與 caller 路徑。
- [GDD §09 G-06 決策](../gdd/09-next-phase-gameplay-plan.md)：玩法規則、匿名假設、Attention 與 session-latched persistence gate。
- [Phase 3B.8E.1](PHASE_3B_8E_1_PLAYER_ACTIVITY_ATTRIBUTION_SPEC.md)：G-06 runtime、匿名活動來源與已採納 session 行為。

本 Phase 沿用上述決策；若新增 G-06 writer、改變 mutation／鎖序、加入 restore 或開放正式存讀，必須另立 Phase／Architecture Decision。

## Dependencies

- E3B.1 trusted Career identity/origin 與 E3A model/root lifecycle admission。
- E3B.6 `PublicMarketActivityJournal` owner。
- E3B.7 Career root public-intelligence bounded owner slice，已完成 source-only review。
- G-06 規則、參數、Career／Sandbox 預設啟用與 session latch 均已由使用者採納；無待決產品決策。

## In Scope

- 新增 `CareerAnonymousPlayerActivityOwnerSnapshot` revision 1 與其 capture identity。
- DTO 明列 owner kind `G06_ANONYMOUS_PLAYER_ACTIVITY` 與 stable instance ID `actor.lao_wang`，並標示 revision、capability 與 coverage。
- 只允許 active trusted `NEW_CAREER` root 經 root → model lifecycle/quiescent → G-06 owner monitor 的固定 route 擷取。
- Snapshot 包含：
  - Career ID、generation、交易日、phase、已完成交易 tick、phase epoch、simulation tick、symbol。
  - G-06 啟用狀態與完整 immutable `AnonymousPlayerActivityConfig`。
  - `sequenceHighWater`、`lastObservedTick`、`lastCompletedLogicalTickProcessed`。
  - 每個 side 的候選原始順序，以及每個 candidate 的 `side`、`createdSequence`、`lastMatchedTick`。
  - Evidence 原始順序與每筆 `logicalTick`、`sequence`、`kind`、`side`、`price`、`quantity`。
  - `score`、`evidenceTicks`、`evidenceKinds`、`hypothesis`、`attention`、`idleCompleteTicks`、`appliedDecaySteps`、`hypothesisSinceObservationTick`、`pendingEffect`。
  - 完整 `appliedAttentionWeightsByTick` key/value，並保留來源 iteration order。
- DTO 內的所有巢狀集合均為 detached immutable copy；sentinel 與來源數值原樣保存。
- 更新本 Phase、G-06 owner inventory 與 `gaps.md`。

## Out of Scope

- 變更匿名活動來源、候選分群、去重、信心、反證、Attention、衰減、tie-break、pending effect 或 OrderIntent 行為。
- 修改 OrderBook、公眾活動 journal、root public-intelligence owner 或其他 actor owner。
- 重新計算 hypothesis/attention/evidence、消耗 pending effect、推進 tick、使用 gameplay RNG 或做 owner 間 reconciliation。
- G-06 restore、save、load、publish、all-owner frame、E3C 或一般 Career query。
- 改變 `CareerStorageCapability.UNSUPPORTED` 與 G-06 session-latched fail-closed policy。
- 改變 Legacy／Sandbox 的 G-06 行為。
- 原生 UI 與 UI 驗收。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：私有 `laoWangAnonymousPlayerActivity`、session latch、root-bound model capture seam。
- `StockMainAction/src/main/java/StockMainAction/model/intelligence/player/AnonymousPlayerActivityRuntime.java`：完整 candidate/raw evidence copy seam；不可使用 test-only `CandidateSnapshot`。
- `StockMainAction/src/main/java/StockMainAction/model/intelligence/player/AnonymousPlayerActivityConfig.java`：14 個不可變設定欄位。
- 新增 `StockMainAction/src/main/java/StockMainAction/model/intelligence/player/CareerAnonymousPlayerActivityOwnerSnapshot.java` 與 model capture identity。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：root-owned Career owner capture route 與不可偽造、一次消耗 permit。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`：記錄 bounded owner snapshot 與剩餘 exact-continuation 缺口。

## Source Evidence／狀態所有權

- `StockMarketModel` 以 private final 欄位持有唯一 production `AnonymousPlayerActivityRuntime`，並有 private session latch；沒有 production runtime getter。新 Career 建場時以採納的 config 建立 runtime 並啟用 latch。
- 正常 G-06 mutation 僅由 model tick 內觀察與 intent-effect 路徑進入；兩者均受 Career TICK admission 保護。owner inventory §G-06 記錄完整呼叫鏈。
- Runtime 的 private candidate 狀態由 runtime 自己持有並以 synchronized methods 保護；capture 僅從 model 在 lifecycle lock 內呼叫，鎖序為 root lifecycle → model lifecycle/quiescent → G-06 runtime monitor。
- `CandidateSnapshot` 是 test-only projection，缺 evidence、last-match、idle/decay clocks、hypothesis-since tick 與 per-tick weights，不得作為 owner DTO。
- `GameSessionRuntime` 既有 E3B root capture routes 為 trusted root → model permit 模式參照；本 Phase 不取得 OrderBook、account、ledger 或 public-activity-journal lock。
- GDD §09 明定 G-06 狀態影響未來決策，故正式 capture/save/load/restore/publish 必須繼續被 session latch 拒絕，直到 exact continuation 完成。

## Acceptance Criteria

1. 只接受 active trusted `NEW_CAREER` root；permit 綁定 exact root/model、Career ID、generation、thread、交易日 stamp 與 simulation tick，並只可消耗一次。舊／外部 Career、Legacy、Sandbox、stale 或 replayed permit fail closed。
2. Capture 只在 root → model lifecycle/quiescent → G-06 owner monitor 鎖序進行；model 必須沒有 tick、freeze、close、failure 或 in-flight admission。G-06 latch 必須為啟用。
3. DTO 保存本 Phase 欄位 crosswalk 中全部狀態與原始順序；不呼叫 observe、recalculate、pending-effect consumption、tick、RNG 或其他 mutation。
4. DTO 的 evidence、candidate lists、side lists、attention-weight map 均為 detached immutable copy；不保留 runtime、candidate、mutable collection 或 callback alias。
5. Capture 不取得或呼叫 OrderBook engine lock、account exclusive、ledger monitor、activity journal、market evaluator 或 UI callback。
6. DTO 明列 owner kind `G06_ANONYMOUS_PLAYER_ACTIVITY`、stable instance ID `actor.lao_wang`、revision、capability 與 coverage；owner ID 符合現行老王穩定 actor identity。
7. Owner snapshot 僅證明 bounded G-06 狀態可複製；不宣稱全場 continuation 或活動歷史完整。Career 正式 persistence 仍拒絕，`CareerStorageCapability` 仍為 `UNSUPPORTED`。
8. Legacy／Sandbox 的 G-06 runtime、設定與 OrderIntent 行為不變。

## Test Strategy／Expected Evidence

- 依使用者要求避免過度驗證；只作 scoped source crosswalk、permit／鎖序／latch source review、`git diff --check` 與獨立 Reviewer 審查，不執行全 Maven、UI 或廣泛測試。
- 不新增或執行測試；動態 permit、thread、snapshot immutability 與 mode parity 留作明確 residual。
- 逐項記錄 AC 結果、source evidence、scoped diff 與未驗證項目。

## Risks

- 遺漏 evidence、候選分數/假設、decay clocks、per-tick weights 或 pending effect，將使未來 restore 後的 NPC 決策改變。
- capture 重算/清除狀態可能直接改變現行遊戲。
- 可變 alias 可能使已建立 DTO 隨 runtime 後續 tick 改變。
- 鎖序錯誤可能與 model tick 的 model → runtime 呼叫形成死鎖。
- bounded G-06 owner 不等同完整市場活動歷史或全場 continuation；正式 persistence 不可因本 Phase 而開啟。
- 本次不作動態測試，permit reuse/thread rejection 與 runtime alias 保護仍有執行期風險。

## Rollback

移除本 Phase 新增 DTO、capture identity/permit、model/runtime capture seam 及本 Phase 文件狀態更新；保留既有 G-06 runtime、採納的玩法設定與 session persistence latch。保留 E3B.1–E3B.7 與其他 dirty work；不得清除或回退非本 Phase 變更。

## Open Questions

無待決產品規則或 ADR。若 source review 發現額外 G-06 writer、可達 runtime alias、需跨 owner lock、或 latch 與 trusted-root lifecycle 不一致，停止該部分並回到 Planner／Architect，不由 Implementer 猜測。

## Implementer Boundary

只實作 G-06 revision 1 owner DTO、root/model one-use capture permit、runtime raw-copy seam 與本 Phase 文件／inventory 更新。不得改 G-06 行為、任何 public Career query、正式 persistence、其他 owner、all-owner frame、E3C 或 UI。

## Rollback 與後續順序

本 Phase 完成後，先處理 model analytical owner（calculator exact state、Career MACD/K fresh-sample metadata、NPC last-known caches），再處理 `CandlePatternTracker.State`。之後將 `OrderAgeTracker` 納入其所屬 NPC actor DTO；必要 owner 全完成前不建立 all-owner frame。正式 Career persistence 直到 E3C gate 通過前維持關閉。

## Acceptance Results

1. **PASS** — trusted root/model、Career ID、generation、thread、日/phase/tick/symbol stamp 綁定；root/model permit 均一次消耗並在 `finally` 撤銷。
2. **PASS** — root → model lifecycle/quiescent → runtime monitor；沿用 Career owner readiness gate 並要求 G-06 latch 啟用。
3. **PASS** — config、high-water/ticks、candidate/evidence、cached hypothesis/score/attention、idle/decay、pending effect 與 per-tick weights 均原樣複製，沒有 capture-side mutation。
4. **PASS** — nested lists detached；weights map 以 `LinkedHashMap` 保留來源 iterator order 後封裝為不可修改 map。
5. **PASS** — source route 不讀 OrderBook、account、activity journal，不呼叫 evaluator、UI callback 或 RNG。
6. **PASS** — DTO 明列 owner kind `G06_ANONYMOUS_PLAYER_ACTIVITY`、stable instance `actor.lao_wang`、revision 1、`PRESENT` capability 與 `UNKNOWN`/`UNKNOWN_UNPROVEN` coverage。
7. **PASS** — DTO 未接一般 Career query/persistence；G-06/Career 正式存讀仍 fail closed，storage capability 仍 `UNSUPPORTED`。
8. **PASS_WITH_RESIDUAL** — source review 未發現本 capture seam 改變 Legacy／Sandbox 路徑；執行期 parity 未驗證。

Independent Reviewer source-only review：**No findings，無 P0–P3**。未執行 compile、tests、Maven、UI 或動態 permit/lock 檢查；工作樹中部分來源檔為 untracked，before/after baseline diff 不完整。`git diff --check` 對本 Phase tracked 修改通過；`gaps.md` 有 line-ending warning，無 whitespace error。

## Implementation Evidence（2026-11-14）

- 新增 root-owned Career G-06 capture route。Root private-constructor permit 綁 exact active trusted root/model、Career ID、generation、thread、交易日 stamp、tick 與 symbol；model private-constructor child permit 綁定 runtime identity、同一 stamp 與 active-permit slot。
- Model capture 使用既有 Career quiescent/failure gate，另要求 G-06 latch 與 private runtime 存在；Runtime 在其 monitor 下直接複製 raw fields。Permit 成功或失敗均由 nested `finally` 撤銷。
- DTO 明列 owner manifest kind/stable instance/revision/capability；保留 config、原始順序、evidence 與所有 clocks、attention、pending effect。History coverage 為 `UNKNOWN`，production continuity 為 `UNKNOWN_UNPROVEN`。
- Scoped `git diff --check` 通過（`gaps.md` 顯示 line-ending warning）；新 DTO 與 Phase 文件 trailing-whitespace scan 無命中。
- 獨立 Reviewer source-only review：**No findings，AC1–AC6/AC8 PASS，AC7 PASS_WITH_RESIDUAL，無 P0–P3**。
- 依使用者要求未跑 compile、tests、Maven 或 UI。permit/thread 執行期行為、真實 immutable-copy assertion 與 Legacy/Sandbox parity 保留為 residual。
