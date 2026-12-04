# Phase 3B.10 E3B.36B：Career Lao Wang support owner capture

## Phase ID 與狀態

`PHASE_3B_10_E3B_36B_CAREER_LAO_WANG_SUPPORT_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-17)

## Goal

為老王獨立的 `LaoWangRuntimeSupport` 建立 trusted Career revision-1 owner-only detached capture，保存精確原值；不啟用遊戲行為、all-owner frame 或 Career 存讀。

## In Scope

- 新增固定 owner `CAREER_LAO_WANG_SUPPORT / PRIMARY` revision 1 與不可變 detached DTO。
- 沿用 E3B.32 trusted root/model 閘門與 Career `LEGACY`／`BELIEF_OFF`、V1/V2 latch、Event/News isolation 約束。
- 以 root → model lifecycle → `LaoWangRuntime` monitor → 現有 support monitor 順序擷取完整 `ContinuationState`。
- 增加固定用途、單次、同執行緒 root/model/support capture authority。
- 更新 E3B ADR、owner inventory、gaps、E1–E4 Phase index 與 GDD 進度。

## Out of Scope

- Tactical adapter cache、Goal-aware/lifecycle、其他老王 owner、shared capture cut、E3B.36 all-owner frame。
- Career codec、repository、save/load、restore、publish、generation rebind；`CareerStorageCapability` 維持 `UNSUPPORTED`。
- 改動 support writer、策略、交易、Legacy/Sandbox、News、UI 或任何遊戲行為。

## Architecture Decision Reference

- [E3B exact-continuation ADR：E3B.36B addendum](../architecture/adr-career-exact-continuation-e3b.md)
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)
- E3B Architect 裁定：本切片只擷取 support owner；E3B.36 all-owner frame 仍保持 `BLOCKED`。

## Dependencies

- E3A trusted Career root/model quiescent capture boundary。
- E3B.20 固定 Lao Wang `NamedAgentRuntime` slot 與 actor identity。
- E3B.32 固定 Career Lao Wang Belief capture 的 trusted mode、origin、Event/News 與 lifecycle gates。

## Affected Modules / Files / Contracts

- 新增 `CareerLaoWangSupportOwnerSnapshot` 與其固定用途 owner capture permits。
- `GameSessionRuntime` root capture route。
- `StockMarketModel` model capture route。
- `LaoWangRuntime` / `LaoWangRuntimeSupport` synchronized raw-copy seam；`LaoWangBeliefRuntime` package-private mode/latch admission check。
- 本 Phase、E3B ADR、owner inventory、`docs/architecture/gaps.md`、E1–E4 Phase 規格與 GDD 09。

## Acceptance Criteria

1. **Trusted identity and modes：**僅 active trusted `NEW_CAREER` root 及 exact model/runtime 可擷取 `actor.lao_wang` → `RetailInvestor3` → `RETAIL_INVESTOR:3` 的 owner；沿用 E3B.32 Event/News isolation、model/wrapper `LEGACY`、model/active/requested `BELIEF_OFF`、V1/V2 latch=false、handoff=false、paired strategy binding 與既有 quiescent/history/close gates。不符合、空 owner、錯綁或 stale state 一律拒絕，不建構預設空狀態。
2. **One-use authority：**root/model/support authority 綁定 exact root、model、runtime、CareerId、generation、day、phase、phase epoch、tick、symbol 與 issuing thread；錯誤執行緒、錯綁、過期或重放 fail closed，所有 authority 於 `finally` 撤銷。只提供 package-private root capture route 及必要 permit-bound bridge，不新增 public query 或裸 support getter。
3. **Exact detached state：**只在 root lifecycle → model lifecycle → `LaoWangRuntime` monitor → support monitor 依序複製現有 `captureContinuationState()`；完整保留 revision、actor id、aggressive opportunity、全部 counters、nullable decision/execution/account/open-order/goal-progress values 與 `lastSourceEvaluationTick`，並以可信 capture tick 呼叫既有 `validateContinuationState` 拒絕不合法未來 tick，不正規化、重建、截斷或吞掉 invalid raw state；snapshot continuation 為 `UNKNOWN_UNPROVEN`、coverage 為 `INCOMPLETE`。
4. **No side effects：**擷取不取得 account/OrderBook lock、不呼叫 callback、策略、RNG、I/O，不修改 support 或遊戲狀態，也不宣稱 support 診斷資料本身驅動玩法。
5. **Compatibility boundary：**Legacy、Sandbox、現行 Career 行為、save bytes 與 `CareerStorageCapability` 不變；不做 restore、保存、載入、all-owner composition、tactical cache 或 UI。
6. **Evidence and review：**production compile 通過；獨立 source review 對照 ADR、Phase、diff、欄位映射、鎖序、authority/stamp、fail-closed 與相容性。依使用者「不要過度驗證」要求不新增或執行測試；非空狀態、動態 interleaving、錯執行緒/permit misuse 留 residual。

## Test Strategy / Expected Evidence

- 執行一次 `mvn -q -DskipTests compile`。
- 以 source crosswalk 確認所有 support 欄位與 writer owner；獨立窄幅 source review。
- 不執行測試、服務、full suite 或 UI 驗收。

## Risks

- support writer 若能繞過 wrapper/support monitor，capture 可能非同一 owner cut。
- 將 diagnostics snapshot 誤稱為 gameplay state 或完整 Lao Wang continuation 會造成錯誤續玩聲明。
- dirty/untracked workspace 限制完整歷史 diff attribution。

## Rollback

移除本 Phase 新增的 DTO、permits、capture route 與文件索引；保留既有 support、Belief、NamedAgentRuntime 和 live state，不重設或修復任何 owner。

## Open Questions

無新增產品決策。若 source crosswalk 發現另有 writer、raw state 非不可變、需要反向鎖序或必須修改 writer 才能 capture，停止該部分並重開 ADR。

## Implementer Boundary

只實作 `CAREER_LAO_WANG_SUPPORT / PRIMARY` owner-only capture 與直接文件；不可擴至 tactical cache、其他 owner、all-owner frame、E3C 存讀、E4 行為或 UI。

## Implementation Evidence and Acceptance Results

| AC | Result | Evidence |
|---|---|---|
| 1 | PASS_WITH_RESIDUAL | Root requires the exact active trusted Career with no re-entry/history pass and passing history/close admission; model requires a completed quiescent tick, isolated Event/News, exact Lao Wang participant/runtime identity and paired strategy; wrapper and Belief monitors require LEGACY/BELIEF_OFF with V1/V2 latches and handoff clear. Dynamic wrong-mode and race cases were not run. |
| 2 | PASS_WITH_RESIDUAL | Fixed-purpose root/model/support permits bind the exact root/model/runtime, Career identity and stamp/thread; local child checks avoid external locks, full stamp is rechecked outside wrapper/support monitors, and every permit is revoked in `finally`. Replay/wrong-thread matrix was not run. |
| 3 | PASS | Revision-1 DTO copies the complete immutable continuation state, preserving all counters, nullable values and `lastSourceEvaluationTick`; the existing support continuation validator rejects malformed or future-tick state using the trusted capture tick. Coverage remains `UNKNOWN_UNPROVEN` / `INCOMPLETE`. |
| 4 | PASS_WITH_RESIDUAL | Capture only reads under wrapper/support monitors; it does not invoke strategy/callbacks, draw RNG, perform I/O, or touch account/OrderBook locks. Full symbol stamp checks occur outside the wrapper/support monitors and may read Stock identity. No dynamic lock interleaving was run. |
| 5 | PASS | No writer, gameplay, Legacy/Sandbox, save bytes, persistence capability, restore, all-owner frame, tactical cache, E3C or UI behavior changed. `CareerStorageCapability` remains `UNSUPPORTED`. |
| 6 | PASS_WITH_RESIDUAL | Final `mvn -q -DskipTests compile` passed (exit 0). Independent Terra Max review returned `PASS_WITH_RESIDUAL`, no unresolved P0/P1. No tests were added or run per the user's direction. |

## Residual Risk

Non-empty live capture, dynamic lock interleavings, wrong-thread/permit replay, runtime mode parity across Career/Legacy/Sandbox, and complete dirty-tree attribution remain unverified. The full symbol stamp reads Stock identity outside child monitors. This owner-only capture does not close the Lao Wang owner family, E3B.36 all-owner frame, E3C durability/restore, or Career save/load; native UI remains last.
