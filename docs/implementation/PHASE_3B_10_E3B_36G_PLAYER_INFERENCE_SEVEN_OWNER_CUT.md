# Phase 3B.10 E3B.36G：玩家推測狀態七-owner 同切面

**Phase ID：** `PHASE_3B_10_E3B_36G_PLAYER_INFERENCE_SEVEN_OWNER_CUT`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`；架構決策為 `ACCEPTED_WITH_GATES`

## Goal

在一次可信 Career root/model lifecycle admission 中，將 E3B.35 玩家 E0-8 inference candidate owner 與 E3B.36F 六-owner cut 組成不可由呼叫端建構的 immutable 七-owner envelope。保留各 owner 原始資料語義，不宣稱已完成 all-owner continuation。

## In Scope

- 新增固定用途的 root-owned 七-owner capture route 與 private-constructor envelope。
- 依序擷取：**E3B.35 candidate → E3B.36F PlayerResearch → E3B.36E journal → E3B.36D trade/book/account/LIMIT 四-owner cut**。
- 必要時從既有 E3B.35、E3B.36F root wrappers 萃取 private already-admitted helpers；保留既有檢查與 API 行為。
- 逐 stamp 核對 candidate owner 與六-owner cut，保留 E3B.36E producer-transition completeness 原語義。
- 更新本 Phase、owner inventory、`gaps.md` 中直接相關狀態。

## Out of Scope

- 新 owner、all-owner frame、restore/rebind、Career save/load/publish、E3C backend 或儲存格式。
- 新增 inference API、公開 query、source-history join、archive replay、來源鍵或證據刪除。
- 30 日 quote/depth 或完整公開輸入歷史保證。
- E4.6/E4.8 推測行為、Kevin、News、撮合、UI 或其他玩法變更。

## Architecture Decision Reference

- [E3B exact-continuation ADR：E3B.36G addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36g-player-inference-and-seven-owner-common-cut)，狀態 `ACCEPTED_WITH_GATES`。
- [E3B.35 candidate owner Phase](PHASE_3B_10_E3B_35_CAREER_PLAYER_E0_8_CANDIDATE_OWNER.md)。
- [E3B.36F six-owner Phase](PHASE_3B_10_E3B_36F_CAREER_PLAYER_RESEARCH_SIX_OWNER_CUT.md)。

## Dependencies

- E3B.35 raw candidate owner、one-use permit 與 root/model boundary checks。
- E3B.36F six-owner route；其下游 E3B.36E journal capture 與 E3B.36D four-owner route。
- E3A trusted-root、history-pass、close、failure 與 quiescent admission gates。
- 若任一 helper 無法在同一 admission 內驗證共用 stamps，或只能透過巢狀 wrapper 取得 state，停止，不改寫 owner contract。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`：七-owner envelope、固定用途 root route、candidate already-admitted capture helper，以及既有 36F route 的必要 helper 抽取。
- `model/StockMarketModel.java`：沿用既有 E3B.35 candidate model boundary；若現有介面足夠，不需修改。
- `CareerNamedActorInferenceRuntime`、`CareerNamedActorInferenceAccumulator` 與 immutable snapshot：沿用既有 raw-copy contract，不改 owner writer 或 DTO 語義。
- E3B.35、36F、36E、36D standalone routes 與 envelopes：保持可用且行為不變。
- 本 Phase、owner inventory、`docs/architecture/gaps.md`。

## Acceptance Criteria

1. 只有可信、active Career root 可取得七-owner envelope；envelope 使用 private constructor，拒絕不可信、stale、inactive、re-entry、active history pass、close/failure/in-doubt、非 quiescent 或 owner 缺失狀態。
2. 在**單一不中斷的 root lifecycle → model lifecycle admission**內，擷取順序固定為 candidate capture/revoke → research capture/revoke → journal capture/revoke → four-owner cut。不得呼叫要求 root `holdCount == 1` 的既有 wrapper；不得釋放或重新取得 root/model admission。
3. E3B.35 candidate capture 使用既有 one-use permit、model-before/model-after assertions、root-consumed assertion，並在所有成功與失敗路徑於 `finally` revoke。runtime 與 accumulator monitor 必須在進入 journal、OrderBook、engine 或 account locks 前釋放。保留 E3B.36E 窄幅 root-created permit-issuer callback；不得加入呼叫端 callback 或 I/O。
4. Candidate owner kind、`PRIMARY`、revision、capability、origin、CareerId、generation、day、phase、`tradingTicksCompleted`、`phaseEpoch`、`simulationTick`，逐欄與六-owner cut 的可信 stamp 相符。Candidate symbol 須與 model、journal、research、trade、LIMIT 的 symbol 相符；candidate `journalGeneration`、runtime generation、accumulator generation 須與 journal stamp 及共同 generation 相符。
5. Account 與 OrderBook DTO 沒有 symbol 欄位；沿用 E3B.36C 的 model-symbol/reference binding。不得宣稱直接比對這兩個 DTO 的 symbol。
6. Candidate 保留 E3B.35 完整 raw points 順序、實際存在的 watermark entries、設定、來源／支持／上升 ticks、availability 與完整 latest evaluation。合法的 initial/unavailable、sentinel 或 lag 狀態均可捕捉；不要求當前 confirmed frame，不截成 public 64-item projection，不以 archive 對照或 replay。
7. E3B.36F research attachments 與 E3B.36E producer-transition evidence 原樣保留；不推導 source lifetime uniqueness，不做 evidence/source-history join。E3B.36E 的 post-install coverage 不得描述成完整 public input history 或 30 日歷史。
8. E3B.35、36F、36E、36D standalone API 與 owner 語義不變。Aggregate 維持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`；`CareerStorageCapability` 維持 `UNSUPPORTED`。不新增 public query、persisted schema、save/load/restore/publish 或 UI。
9. Production compile 通過，並由獨立 Reviewer 完成 narrow source review；不得有未解 P0/P1。

## Test Strategy

- 僅執行 `mvn -q -DskipTests compile`。
- 獨立窄幅 source review 核對固定擷取順序、single-admission lock lifetime、兩次 model boundary assertions、permit finally/revocation、所有 stamps、symbol 欄位界線、既有 APIs 不變及無 E4/storage 行為變更。
- 不新增或執行 tests。

## Expected Evidence

- Production compile 結果。
- 從 root route 到 candidate runtime/accumulator permit，再到 research → journal → four-owner route 的 source-located 呼叫鏈。
- Candidate 欄位對應及逐欄 stamp crosswalk；明確標示 account/book 無 symbol 欄位。
- Permit cleanup、fail-closed gate、lock 釋放順序與既有 API 相容性的獨立 review 結果。
- 未動態驗證項目：non-empty/unavailable candidate variants、stamp mismatch、permit reuse、動態 lock interleavings 與 failure injection。

## Risks

- Raw candidate points 不受 public projection 的 64 筆上限約束；複製成本可能延長 root/model admission 時間。
- Nested wrapper、permit 提前 revoke 或 monitor 尚未釋放即進入 journal/book/account route，可能造成拒絕、混合切面或死鎖。
- Symbol crosswalk 若誤將無 symbol 欄位的 account/book DTO 當成直接核對，會形成錯誤完整性宣稱。
- Compile 與 source review 不會動態證明 permit misuse、鎖交錯或錯配失敗路徑。
- 七-owner envelope 仍不證明 restore 演算法或完整 continuation。

## Rollback

只移除七-owner envelope、固定用途 route、already-admitted helper 與本 Phase 文件索引。保留 E3B.35、36F、36E、36D standalone APIs、live owners 及資料；不得重設或重建 inference accumulator、journal、research、accounts 或 trades。

## Open Questions／Stop Conditions

目前無待使用者產品數值決策。若實作需要新增 candidate policy/fields、改變 writer 或 journal binding、改變 permit/lock 順序、補 source-history join、宣稱直接核對 account/book symbol，或擴大到 restore/storage/all-owner frame，立即停止並重開 Architecture Decision。

## Implementer Boundary

只實作七-owner composition、所需 private already-admitted helper 與直接 Phase/inventory/gap 文件更新。不得重入 `holdCount == 1` wrappers，不改任何既有 owner writer、DTO/API 或 gameplay。

## Implementation Evidence and Acceptance Results

- **AC1：PASS（source review）** — 七-owner envelope 只有 root route 以 private constructor 建立；active trusted Career、generation、root re-entry、history pass、close、failure 與 owner gates 沿用既有 root/model boundaries。
- **AC2：PASS（source review）** — 單一 `withRootOwnedSession` admission 內依序 candidate → research → journal → four-owner；未呼叫需重新 root admission 的既有 wrapper。
- **AC3：PASS（source review）** — E3B.35 permit 保留 model-before/model-after assertions、runtime copy、consumed assertion 與 `finally` revoke；runtime／accumulator monitors 在 candidate helper 返回後已釋放。E3B.36E journal permit 仍於既有 root-created issuer callback 收回並在 `finally` 保底撤銷。
- **AC4–AC5：PASS（source review）** — Candidate identity、generation、journalGeneration、runtime/accumulator generation 與 research/journal/trade/LIMIT stamps 逐項對帳；candidate symbol 比對 model、journal、research、trade、LIMIT。Account/book 沒有 symbol 欄位，沿用 E3B.36C model-symbol/reference binding。
- **AC6–AC7：PASS（source review）** — E3B.35 原始 ordered points、實際 watermark、設定與 latest evaluation 完整保留；initial/unavailable/sentinel/lag 狀態不因新增條件被拒絕。E3B.36F research attachments 與 E3B.36E post-install transition evidence 原樣保留，未加入 archive replay 或 source-history join。
- **AC8：PASS（source review）** — E3B.35/36F/36E/36D standalone routes 未改變；aggregate 仍為 `UNKNOWN_UNPROVEN`／`INCOMPLETE`，Career storage 仍 `UNSUPPORTED`。沒有新增外部 query、storage、restore、E4、matching 或 UI 行為。
- **AC9：PASS** — `mvn -q -DskipTests compile` 通過（exit code 0）；獨立 Reviewer source review `PASS_WITH_RESIDUAL`，無未解 P0–P3。
- 未新增或執行 tests，依本 Phase 驗證策略。

### Residual Risk and Follow-up

Candidate non-empty/unavailable/sentinel variants、stamp mismatch、permit reuse、dynamic lock interleavings 與 failure injection 尚未動態驗證。Raw candidate points 完整複製可能延長 root/model admission；Git workspace 有大量既存 untracked/dirty 狀態，未宣稱本 Phase 完整 diff 歸屬。此七-owner cut 不代表完成 all-owner frame、restore、Career persistence 或跨程序可玩。

### Rollback Evidence

移除七-owner envelope、固定用途 route、already-admitted helper refactor 與直接 Phase/inventory/gap progress 即可回退。E3B.35、36F、36E、36D standalone APIs 與 live owner state 均保留；不重設或重建 inference accumulator、journal、research、accounts 或 trades。
