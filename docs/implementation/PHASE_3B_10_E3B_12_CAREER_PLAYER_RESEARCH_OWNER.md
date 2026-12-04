# Phase 3B.10 E3B.12 — Career PlayerResearch Owner

## Phase ID 與狀態

`PHASE_3B_10_E3B_12_CAREER_PLAYER_RESEARCH_OWNER` — `DONE_WITH_RESIDUAL_RISK` (2026-11-14)

## Goal

新增 Career-only revision 1 immutable owner DTO，精確複製玩家研究 notebook、已附加公開／成交證據、local hypothesis allocator 與 stable Career research identity sequence。這是 owner-only capture，不代表 restore 或 Career 存檔已完成。

## Architecture Decision References

- 沿用 `docs/architecture/adr-career-exact-continuation-e3b.md`：owner DTO、stable identity、bounded state 與可信 root capture boundary。
- E3B.1 trusted Career identity/origin、E3B.2 player trade history、E3B.7 root intelligence、E3B.11 identity/day owner 已完成 source review。
- 本 Phase 不新增或修改 ADR。Career storage 維持 `UNSUPPORTED`。

## Dependencies

- E3B.11 完成的 root→model lifecycle capture pattern；本 Phase 只複製另一個 root-owned owner。
- `PlayerResearchNotebook` mutations 經 `GameSessionRuntime` lifecycle route 序列化；Career notebook 必須綁定同一 trusted `CareerResearchIdentitySequence`。
- Existing public and trade evidence snapshots are detached immutable values; capture 不重查 retention。

## In Scope

- Owner `CAREER_PLAYER_RESEARCH`／instance `PRIMARY`／revision 1；metadata `PRESENT`、continuity `UNKNOWN_UNPROVEN`、history coverage `INCOMPLETE`。
- Capture stamp：CareerId、generation、day、phase、simulation tick、symbol。
- Notebook 原值：generation、signed `long` revision、`nextId` 與 insertion order hypothesis list。
- 每個 hypothesis：local `PlayerHypothesisId`、stable `CareerResearchHypothesisId`、target、thesis、notes、confidence、status、invalidation reason、created/updated ticks。
- 兩種 attached evidence 的完整 snapshot、role、note 與各自原順序。
- Stable identity sequence 的 CareerId 與 `nextSequence` 原值。
- 保持既有上限 64 hypotheses、每個 hypothesis 合計最多 32 筆 evidence；不改現有驗證、操作或 revision writer。

## Out of Scope

- UI/projection 與可用證據清單、目前來源 retention 判定。
- E3B.7 intelligence journal/depth cache、E3B.2 trade history、OrderBook、quote、NPC owners 或其他 Phase DTO。
- Stable fact ID 規則、cross-owner source-history reconciliation、research ID generation rebind。
- All-owner frame、Career save/load/restore/publish、E3C 或 native UI acceptance。
- 新增或執行 tests/build/compile/Maven/UI；依使用者要求不做過度驗證。

## Affected Files / Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/application/research/CareerPlayerResearchOwnerSnapshot.java`。
- `PlayerResearchNotebook.java`：新增只有可信 one-use root permit 可使用的 exact detached copy seam。
- `CareerResearchIdentitySequence.java`：新增 monitor-protected immutable raw-state copy，不改 ID 配發。
- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：提供 root owner capture 共用 quiescent boundary check。
- `GameSessionRuntime.java`：新增 Career root-issued capture permit 與固定 owner route，沿用 root→model lifecycle locks。
- 更新本 Phase、owner inventory 與 `docs/architecture/gaps.md` §2.114；不改 ADR。

## Capture Boundary

- Capture 只允許 active `TRUSTED_FACTORY` Career；permit 綁定 exact root、model、notebook、notebook 內固定 identity-sequence、CareerId、generation、thread 與 day/phase/tick/symbol stamp，one-use 並於 `finally` revoke。
- Notebook copy 直接複製 private authoritative fields，不呼叫 `snapshot()`、source providers、journal、retention logic、callback 或 I/O。
- 依 root→model lifecycle lock 驗證共用 quiescent gate，再取得 identity sequence 自身 monitor；不取得其他 owner lock。
- 缺少 Career identity sequence、generation/ID/CareerId 矛盾、來源場次不符、容量越界、錯誤 stamp、wrong thread、permit reuse 或不安全 root 均 fail closed。
- 保留 local `nextId` 與 stable `nextSequence`，不得由現有最大 ID 推算；保留 evidence snapshots 的原值與順序，不重新判定 `sourceCurrentlyRetained`。

## Acceptance Criteria

1. 僅 active trusted Career root 可捕捉；Legacy/Sandbox、錯誤 generation/owner/stamp/thread、過期或重用 permit 均拒絕。
2. DTO 保存 notebook generation、signed revision、`nextId`、ordered hypotheses、兩種 evidence collections，以及 identity sequence CareerId/`nextSequence` 原值。
3. Hypothesis/evidence records 為深度 detached immutable copies，維持來源順序與既有容量上限。
4. 每筆 attached source snapshot、role 與 note 完整保留；不套用 available-source projection、retention filter 或重新查詢來源。
5. Local ID 綁定 notebook generation；stable hypothesis ID 與 identity sequence 綁定同一 capture CareerId；任何缺失或矛盾都拒絕。
6. `nextId` 與 `nextSequence` 直接複製 authoritative raw values，不從最高現存 ID 推導。
7. Signed `long` revision 原樣保存，即使已溢位為負值也不 clamp/reset；不更動現有 writer 語義。
8. DTO 不成為一般 Career query，不接 all-owner frame 或 persistence；Career storage 持續 `UNSUPPORTED`。

## Verification Strategy / Expected Evidence

按使用者指示，本 Phase 不新增或執行測試/建置。完成證據採 source-level AC 對照、獨立 Reviewer source review、scoped diff/whitespace 檢查。可信 permit 動態拒絕、跨 mode parity 與未來 E3C generation rebind 留為 residual，不宣稱已驗證。

## Implementation / Review Evidence

| AC | 結果 | 證據 |
|---|---|---|
| AC1 | PASS（source-only） | Root private-constructor permit 綁定 active trusted root/model/notebook/sequence/CareerId/generation/thread/stamp；root route 在 `finally` revoke。 |
| AC2 | PASS | DTO 保存 notebook generation、signed revision、raw `nextId`、ordered hypotheses、兩類 evidence 與 stable sequence 原值。 |
| AC3 | PASS | Hypothesis/evidence 使用 immutable records 與 `List.copyOf`；從 `LinkedHashMap` 和原 evidence list 保留順序，並驗證既有容量界線。 |
| AC4 | PASS | 直接保留已附加的 public/trade evidence snapshots、role、note；不重查 journal、provider 或 source retention。 |
| AC5 | PASS | Local IDs、stable hypothesis IDs、sequence CareerId 與 trusted capture stamp 一致性均 fail closed。 |
| AC6 | PASS | `nextId` 和 `nextSequence` 均保存來源原值，不從最高現存 ID 推算。 |
| AC7 | PASS | signed `long` notebook revision 原樣保存，不 clamp/reset；既有 revision writer 未修改。 |
| AC8 | PASS | 無 UI、all-owner frame、save/load/restore/publish 接線；Career storage 仍 `UNSUPPORTED`。 |

Independent source Reviewer passed AC1–AC8 with no P0–P3 findings. Architect confirmed the permit-bound typed model bridge is covered by the adopted E3B ADR; no new ADR was needed. Scoped whitespace scan found no trailing whitespace in the new DTO/Phase and edited source ranges. Tests, build, compile, Maven and UI were not run, following the user's request to avoid over-validation.

### Residual Risk

Dynamic permit/lock behavior and Legacy/Sandbox parity remain unverified. E3C generation rebind and cross-owner source-history reconciliation are not included. Career persistence remains unsupported; this DTO is not integrated into an all-owner frame.

## Risks / Rollback

- 使用 `PlayerResearchWorkspaceView` 會遺失 stable hypothesis ID 與 `nextId`，且會混入 retention 投影；不得用於 exact owner。
- 重查來源會刪除已附加但已過 retention 的 evidence；owner copy 必須保留附加 snapshot 本身。
- Rollback 僅移除 E3B.12 DTO、capture permit/seams 與本 Phase/inventory/gap 變更；保留既有 research gameplay/runtime。Career persistence 繼續 fail closed。

## Open Questions / Implementer Boundary

- 無待決產品決策。
- 只實作本 Phase 的 owner DTO、notebook/sequence copy seams、trusted root capture route 與文件；不得增加 restore、cross-owner reconciliation、all-owner frame、UI 或 persistence。
- 若現有 Career root 無法證明 exact notebook 與 identity sequence 同源，停止並回報，不得以 `null`、UI projection 或重新配發 ID 補值。

## Follow-up: E3B.36K.6 receipt-bearing owner revision

The original owner was revision 1. [E3B.36K.6](PHASE_3B_10_E3B_36K_6_E411_TRADE_EVIDENCE_SOURCE_RECEIPT.md) advances `CareerPlayerResearchOwnerSnapshot` to revision 2 so newly attached trusted-Career E4.11 trade evidence carries its private 36A source receipt in the same detached evidence item. This does not change generic attachments or enable persistence.
