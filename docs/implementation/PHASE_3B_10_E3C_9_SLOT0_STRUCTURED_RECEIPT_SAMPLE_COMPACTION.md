# Phase E3C.9-SLOT0-STRUCTURED-RECEIPT-SAMPLE-COMPACTION

## 狀態

`DONE_WITH_RESIDUAL_RISK`。實作、production compile 與 Terra Max 窄範圍複審完成；本 Phase 不宣稱 30 天容量已證明或啟用 Career 存讀檔。

## Goal

降低 Career slot-0 活躍 owner、detached snapshot、codec 與 restore 的重複 receipt/sample payload，同時逐位元保留已確認輸入、來源關係、樣本順序與 tick-zero replay prefix。

## In Scope

- slot-0 owner、snapshot、binary codec 與 trusted restore 使用結構化 core/sample tables 和 per-fact ordered references。
- 共用 immutable depth-source core；每筆 fact 自有 `factInputKey`、`passStamp`、有序 receipt link 與 sample position。
- Depth sample 僅依所有欄位的 raw-bit 完全相同去重；不可僅憑來源序號合併。
- K7–K11 replay/reconciliation 增量讀取 compact values；單次最多展開一筆 fact/stream，不建立全量 expanded graph。
- Restore 重新綁定唯一來源 core table，保留 UNKNOWN、重複、順序和 sample index；slot-0 pin 的 slot-9 source 仍必須是 raw source。
- Snapshot revision 9→10、slot-0 inner schema 1→2、typed envelope codec revision 1→2；外層 envelope framing 不變。
- Slot-0 使用 128 MiB encoded 上限與獨立 256 MiB compact-retained accounting budget，另限制每筆最多 64 條 prior-depth links；這些是 codec payload 計費，不是 JVM heap 保證。
- Outer typed-envelope 的既有 256 MiB decodedPayloadBudget 依所有 encoded owner payload 長度加 manifest 字串／固定 overhead 計費；它不代表全 owner 解碼物件總量或 heap 上限，且與 slot-0 內層 budget 分開計算。
- 更新 E3C.9 ADR addendum 與架構 Gap。

## Out of Scope

- Career save/load、durability、repository I/O、atomic publication、30-day capacity certification 或 Java heap 上限保證。
- slot-0 trimming/eviction/checkpoint，或改 slot-9 raw/summary eligibility。
- 其他 owner 的壓縮、交易規則、Career gameplay、UI、Legacy/Sandbox 語義。
- 測試套件、fault injection 或 dynamic continuation diagnostics；依使用者指示不過度驗證。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md` → `Reopen Addendum: E3C.9 slot-0 structured receipt and sample compaction`。
- 保留 E3B.36I/K 的已確認來源與 tick-zero replay 契約，以及 E3B.36J.2R slot-9 raw/summary pin 規則。

## Dependencies

- E3C.9 all-owner consistent cut；Career storage disabled boundary。
- E3B.36I/K slot-0 source, receipt, replay and reconciliation contracts。
- E3B.36J.2R slot-9 retention and raw-pin eligibility.

## Affected Modules / Files / Contracts

- `persistence/session/CareerPublicIntelligenceTickInputHistoryOwner.java`
- `persistence/session/CareerPublicIntelligenceTickInputHistorySnapshot.java`
- `persistence/session/CareerPublicIntelligenceTickInputHistoryBinaryCodec.java`
- `persistence/session/CareerContinuationSessionOwnerCodecBridge.java` slot-0 canonical decode entry
- `persistence/session/GameSessionRuntime.java` K7–K11 replay, pin, same-bytes and restore consumers
- `persistence/career/CareerTypedOwnerCodecRegistry.java`
- `persistence/career/CareerTypedEnvelope.java`
- `persistence/career/CareerTypedEnvelopeBinaryCodec.java` only if required for slot-0 revision dispatch
- This Phase, E3C.9 ADR addendum, and the next architecture gap entry.

## Acceptance Criteria

1. Active slot-0 owner, detached snapshot, codec and restored owner retain source/sample tables and references without retaining or creating the full expanded receipt/sample graph.
2. Every fact retains its own key/pass stamp. Its ordered receipt links retain original sample positions, source order, duplicates and UNKNOWN values. Shared source cores contain only immutable source identity.
3. Shared samples compare every field, including raw floating-point bits; restoration and codec readback preserve every field and row position.
4. K7–K11 produce the same exact receipt/sample meaning through incremental access; each slot-9 source referenced by slot 0 remains pinned raw.
5. Trusted restore rebinds compact tables and rejects invalid indices, mismatched fact stamps, missing cores, malformed table order, and incomplete source evidence.
6. Slot-0 schema/codec revisions advance as specified; canonical encoding/readback is deterministic and legacy slot-0 bytes are rejected. Outer envelope framing and its 128/256 MiB limits do not change.
7. Slot-0 budget counts unique retained core/sample values once plus fact metadata and compact references; per-fact prior links are capped at 64. The outer envelope budget is a separate encoded-payload-plus-manifest accounting check, not an aggregate decoded-object or heap bound. No 30-day fit, heap limit, storage enablement or durability claim is made.
8. `CareerStorageCapability` remains `UNSUPPORTED`; no Career save/load is enabled.
9. `mvn -q -DskipTests compile` succeeds and independent Terra Max review reports no unresolved P0/P1. No tests, fault injection or continuation diagnostics are run.

## Test Strategy / Expected Evidence

- Run `mvn -q -DskipTests compile` only; final implementation compile exited 0.
- Request focused independent review of core identity, exact sample equality, lazy iteration, K7–K11 semantics, slot-9 raw pinning, malformed refs, codec revisions, decoded/transient budgets, and Career storage boundary.
- Do not run tests, fault injection or dynamic continuation diagnostics. Record the 30-day capacity, runtime heap and persistence gates as open.

## Implementation and Review Evidence

- Implemented compact source-core/sample tables, canonical slot-0 decode through the public bridge, trusted restore rebinding once per unique source core, and incremental K7–K11 prior-link consumption.
- `mvn -q -DskipTests compile` exited 0 after the final source edits.
- Independent Terra Max review returned `PASS_WITH_RESIDUAL`; no unresolved P0/P1/P2. No tests or dynamic continuation diagnostics were run.

## Risks

- Omitting one source-core field or one raw sample bit can merge distinct evidence.
- Any eager list copy, codec round-trip graph, restore rebinding or consumer collector can recreate the expanded peak.
- Slot-0 compact accounting is independent from the outer envelope's encoded-payload-plus-manifest budget; neither is a whole-process decoded-object/heap measurement or 30-day capacity proof. All-owner capacity, dynamic same-bytes continuation, durability, repository I/O, and Career save/load remain open.

## Rollback

Disable the new slot-0 capture/restore codec path and keep Career storage `UNSUPPORTED`. Do not down-convert or truncate rows; reject the new revision after rollback. Legacy/Sandbox behavior and slot-9 retention remain unchanged.

## Open Questions

None for this child Phase. A core identity ambiguity, consumer requiring a full expanded history, or inability to bound per-fact expansion returns to Architect; implementer must stop that affected path rather than infer compatibility.

## Implementer Boundary

Only listed slot-0 owner/snapshot/codec, the slot-0 bridge canonical-readback path, K7–K11 source consumers, slot-0 typed codec dispatch, and required documentation may change. Preserve unrelated dirty/untracked work. Career storage remains disabled.
