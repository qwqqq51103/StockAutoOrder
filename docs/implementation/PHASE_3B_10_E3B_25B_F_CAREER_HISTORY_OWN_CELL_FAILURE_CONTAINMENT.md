# Phase：E3B.25B-F Career History Own-Cell Failure Containment

## 狀態

`DONE_WITH_RESIDUAL_RISK`。獨立 Reviewer 對 F AC1–AC9、B AC2/3/4/8/9、D AC8–12 與 parent AC1/2/3/5/10/11 的 targeted re-review 均為 `PASS_WITH_RESIDUAL`，無未解 P0–P3。Production compile 通過，failure-gate focused class 15/15。未執行 full Maven suite、UI 或 stress；runtime residual 見下節。E3B.25B parent 已完成 acceptance，仍不代表 Career storage 或完整可玩循環完成。

## Phase ID 與 Goal

- **Phase ID：**E3B.25B-F
- **Goal：**可信 Career root 的內部 failure route 即使遇到不可信的 pass identity/stamp，也先拒絕自己的預綁 cell；之後只依原始 root/model binding 排空 account aliases 並 logical-stop scheduler。failure progress 不得依賴已損壞的 pass/stamp。

## In Scope

- 將 `careerHistoryFailureBinding` 改為 `private final`：在 constructor claim callback 內先寫入 `InitialRootState`，claim/attach 完成後、scheduler 啟動前賦值；非 trusted origin 保持 null，建構失敗沿用原 cleanup。
- 將可信 root-private preparation/pass failure route 與一般錯誤、wrong/stale/replayed/cross-root permit route 分開。只有 root 自己的 private dispatcher 在原 root/model lifecycle lock cut 內可啟動 own-cell containment。
- 健康的 normal one-use permit 仍先走既有 validation／consume；若 trusted dispatcher 的 authority validation／consume 回報 mismatch 或拋錯，dispatcher 隨即寫入 `this.careerHistoryFailureCell` 的 volatile rejection bit，不再做 stamp-dependent 分類或 archive 操作。
- 使用預配置 private primitive progress state 記錄 `IN_DOUBT`、account drain completion、logical scheduler stop completion；freeze completion 不依 damaged stamp/pass identity。
- 僅以 immutable original binding/root permit 對原 model 執行 account alias drain。若無法證明 binding/lock，保持 own cell rejected、`IN_DOUBT` 與 Pending；不得猜 model、假稱完成或 timeout 釋鎖。
- `finally` 對本次 local permit 做 idempotent revoke，依 permit 的 private root identity 判斷是否屬於本 root，不依 damaged stamp；不撤銷 foreign permit。
- 使用既有 test-only reflection/helper 修改 failure-gate focused test；不得新增 production seam。
- 更新 B Phase、D Phase 與 E3B.25B parent 的 affected-AC/evidence crosswalk。

## Out of Scope

- 不新增 public API、一般 domain bridge、任意 callback、可由 caller 設定的 trusted flag 或 production test seam。
- 不改 B 現有 bridge 簽章、account gate contract、transition producer/archive/prefix、coverage-start、Career storage、UI、撮合、帳務或 gameplay tuning。
- 不回滾已完成 tick／成交、不重播 producer、不開啟 all-owner frame、save/load/restore 或 E3C。
- 不跑 full Maven suite、UI、stress 或與此 failure route 無關的驗證。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：failure authority、sticky freeze、preflight admission 與 lock/trust contract。
- 同一 ADR 的 **E3B.25B Trusted Internal Failure Containment** addendum：trusted internal entry、own-cell-first、immutable original binding、preallocated progress、exact drain、external permit 相容性與 rollback/reopen rules。

## Dependencies

- E3B.25B-A/B/C/D/E 原有 source、runtime 與獨立 review evidence 作為基線。
- E3B.25B targeted architecture addendum 已採納；不需產品決策。
- E3B.25B parent AC1、2、3、5、10、11 已在此 follow-up 完成 targeted re-review，結果為 `PASS_WITH_RESIDUAL`；parent AC1–AC12 均已記錄結果並完成 acceptance。
- 本 Phase 完成後，獨立 Reviewer 必須重新審查 B AC3/4/8、D failure/lock/authority-finally AC，以及 parent AC1/2/3/5/10/11。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
  - `InitialRootState`／constructor claim 與 `careerHistoryFailureBinding` final assignment。
  - root-owned tick preparation/pass dispatcher、`failCareerHistoryPassClosed()`、`emergencyCareerHistoryFailureFallback()`、freeze completion 與 local permit `finally` revoke。
- `StockMainAction/src/test/java/StockMainAction/persistence/session/GameSessionRuntimeCareerHistoryFailureGateTest.java`
  - 只用既有 test-only reflection/helper 驗證 mismatch containment、local revoke guard 與 wrong-root permit 隔離。
- `docs/implementation/PHASE_3B_10_E3B_25B_B_CAREER_HISTORY_FAILURE_GATE.md`
  - B AC3/4/8 evidence 與後續 re-review 結果。
- `docs/implementation/PHASE_3B_10_E3B_25B_D_CAREER_PUBLIC_INTELLIGENCE_PRODUCER_WIRING.md`
  - D failure/lock/authority-finally evidence 與 residual。
- `docs/implementation/PHASE_3B_10_E3B_25B_CAREER_PUBLIC_INTELLIGENCE_HISTORY_OWNER.md`
  - parent AC1/2/3/5/10/11 結果及 overall review status。

沿用 `StockMarketModel` 現有 root/model lock boundary 與 account-alias drain bridge，以及 `CareerAccountMutationGate` 現有 reject/read gate 和 write `tryLock` drain lease；本 Phase 不修改其 public contract。

## Acceptance Criteria

1. **Original root binding：**trusted Career binding 在 claim/attach 成功後、scheduler 啟動前固定為 private final；非 trusted origin 為 null。partial claim/attach 不會發布可運作 root 或啟動 scheduler。
2. **Trusted internal entry：**own-cell containment 只由此 root 持有已驗證的原 root/model lifecycle lock cut 時執行的 private tick failure、cancellation 或 pre-tick cleanup route 進入；一般 handler 的 wrong/stale/replayed/cross-root permit 只拒絕呼叫，不會憑 permit 身分觸發 containment。
3. **Own-cell first：**健康的 one-use permit 仍走既有 normal validation／consume，保留 B AC2。當 trusted lexical dispatcher 的 authority validation／consume 回報 identity mismatch 或拋錯後，dispatcher 必須立即 latch 自己預綁的 cell；handler 不得再用 pass/stamp 二次分類、檢查 `isCurrent...` 或做 archive／diagnostic 操作來延後 latch。外部錯誤／重播／跨 root handler 呼叫只拒絕，不取得 internal containment 權限。
4. **Preallocated progress：**IN_DOUBT、drain completion 與 logical scheduler-stop completion 由 root 建構時配置的 private primitive state 表示；不以 damaged pass/stamp 作為 containment 開始或完成條件。
5. **Exact drain：**account drain 只作用於 immutable original binding/root permit。無法證明 binding 或 lock 時，保持 own cell rejected、IN_DOUBT、locks/Pending；不猜 model、不宣稱 drain 完成、不 timeout 後正常釋鎖。
6. **Order／stop：**可證明 exact binding 時，順序為 reject → 成功 drain → logical scheduler stop，全部發生於 root/model locks 釋放前。只有 `running == false` 且 scheduled future/service references 清空才可標示 logical stop 完成；不移除 sticky stop。
7. **Local permit finalization：**本次 local permit 只在其 private `root == this` 時由 `finally` 冪等撤銷，不依賴 pass holder stamp/sequence；foreign permit 不撤銷，archive completion 前的既有 early revoke 保留。
8. **Wrong-root isolation：**錯誤、過期、重播或跨 root permit 不會 latch source 或 target root，不會變更其 scheduler/account admission。
9. **Compatibility／scope：**不回滾 tick/成交、不重播、不改既有 committed-trade publication exception semantics、Legacy/Sandbox、Career save capability、public API 或 production surface。

## Test Strategy／Expected Evidence

- 只新增/調整 `GameSessionRuntimeCareerHistoryFailureGateTest` 的 focused cases，沿用既有 reflection/private-path helper：
  - trusted internal pass journal/stamp mismatch 在 normal validation 失敗後立即走 own-cell fallback，進入 IN_DOUBT；drain 只對 original binding，成功後才 logical-stop scheduler。
  - damaged holder stamp fallback 後由測試明確呼叫 local revoke helper 驗證 private root guard；production outer finally 的呼叫由 source review 確認。早期撤銷不得撤銷 foreign root permit。
  - wrong-root permit 與同一 current pass 的 replayed/inactive permit 只拒絕；來源／目標 root 的 cell、running scheduler identity 與 account mutation admission 均不變。
- 若無法在不新增 production seam 的條件下證明核心 mismatch path，對應 AC 保持 Pending，停止相關部分。
- 只執行 production compile 與 failure-gate focused test class；若 scheduler admission 有改動，再加 `GameSessionRuntimeCareerMutationAdmissionTest`。不跑 full Maven suite、UI 或 stress。
- Reviewer 檢查 Phase spec/AC、ADR、diff、build/test evidence、lock cut、external permit isolation、constructor cleanup 與 residual；不得將 targeted test 描述成一般動態 deadlock 證明。

## Expected Evidence

- AC-by-AC 結果、source/diff crosswalk 與 focused test/build output。
- 對 own-cell-first → original-model drain → logical stop 的 lock-boundary source evidence。
- wrong-root permit 保持只拒絕的 regression evidence。
- 獨立 Reviewer 對此 Phase 與指定 B/D/parent AC 的 re-review 結果。

## Runtime 實作與驗證現況（2026-11-16）

| AC | 結果 | Evidence／限制 |
|---|---|---|
| 1 Original root binding | `PASS_WITH_RESIDUAL` | `careerHistoryFailureBinding` 為 private final，在 root claim 後、scheduler 啟動前賦值；source review 通過。 |
| 2 Trusted internal entry | `PASS_WITH_RESIDUAL` | trusted 入口限 root-owned private failure／cancellation／pre-tick cleanup routes，包含 lexical dispatcher；normal handler 的 invalid permit 僅拒絕。wrong-root/replayed focused cases 通過。 |
| 3 Own-cell failure handling | `PASS_WITH_RESIDUAL` | pass journal、preparation stamp、sequence 損壞後，normal permit validation 回拒絕，trusted dispatcher 立即 fallback；測試確認 own cell、original-model drain 與 logical stop。First-action 順序由 source review 確認。 |
| 4 Preallocated progress | `PASS_WITH_RESIDUAL` | `IN_DOUBT`、drain、logical-stop completion 由 root primitive fields 判斷；mismatch case 驗證三個 root fields；測試未注入 VM/OOM 或任意 memory corruption。 |
| 5 Exact drain | `PASS_WITH_RESIDUAL` | root 的 private final binding 指向 original model/root permit；mismatch case 確認原 model binding 未變並完成 drain；動態 reader interleaving 與 drain OOM 未驗證。 |
| 6 Order／stop | `PASS_WITH_RESIDUAL` | source 為 latch → exact account drain → logical scheduler stop；mismatch test 驗證 drain／stop completion，未證明 executor 實體 shutdown 一定成功。 |
| 7 Local permit finalization | `PASS_WITH_RESIDUAL` | source 確認 outer finally 及 early revoke 均按 `permit.root == this` 判定；focused test 在 mismatch dispatcher 後直接驗 local revoke helper，並另驗 foreign early permit不會被撤銷。這不是在同一個 damaged-stamp run 中動態觸發 outer finally 的證據。 |
| 8 Wrong-root isolation | `PASS_WITH_RESIDUAL` | wrong-root 與 same-current-pass replayed permit 測試確認 cell、running scheduler identity、account mutation admission 不變。 |
| 9 Compatibility／scope | `PASS_WITH_RESIDUAL` | 未新增 production API/seam，未改 tick、trade、storage、Legacy/Sandbox 或 UI；完整 dirty-tree phase attribution 仍未驗證。 |

Production compile：`mvn -q -DskipTests compile` 通過。Failure-gate focused class：15 tests、0 failures/errors/skips。獨立 Reviewer 對上述 Phase 與 affected AC 的 targeted re-review 為 `PASS_WITH_RESIDUAL`，無未解 P0–P3。沒有執行 full Maven suite、UI、stress 或其他 unrelated tests。

## Risks／Residual

- 若一般 authority rejection 被誤認為 trusted internal dispatch，可能錯誤凍結 root；入口必須依 private call path，而非 permit 自述。
- Drain reader 不退出時仍可能無限保留 root/model locks；不以 timeout 換取假成功。
- VM/process crash、JDK lock 內部 OOM、repo 外 alias/callback、實體 executor shutdown 與任意 interleaving 不在本 Phase 證明範圍。
- 若 binding 或 lock cut 無法證明，只能維持 rejected＋Pending，不能宣稱可復原。

## Rollback

停用應用並退役受影響 live roots 後才回退本 Phase 的 runtime、test 與 evidence 變更。不得熱清 latch、重啟已 freeze root、回滾已成交資產或重播 producer。任何已進入 IN_DOUBT 的 root 維持 rejected，關閉後重建場次。

## Open Questions／Stop Conditions

- 沒有待決產品數值。
- 若 source 無法證明 private dispatcher、original binding 或 root/model lock cut，停止相關路徑並維持 Pending。
- 若不能在無 production seam 下驗收 mismatch 和 cross-root isolation，不得降低 AC 或以 source assertion 冒充 runtime evidence。
- 若發現必須改 public bridge、account gate contract、failure order 或 authority boundary，停止實作並重新送 Architect；不得由 Implementer 猜補。

## Implementer Boundary

只修改本 Phase 列出的 `GameSessionRuntime`、其 failure-gate focused test 及 B/D/parent evidence sections。不得新增 public API、production seam 或改動其他 owner/archive/storage/UI/撮合/帳務。任何超出此範圍的修正需先更新本 Phase/ADR 並重新 review。
