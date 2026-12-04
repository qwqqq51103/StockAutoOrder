# Phase 3B.10 E3C.5：Trusted Capture and Byte Seal

## Phase ID 與狀態

`E3C.5-TRUSTED-CAPTURE-AND-BYTE-SEAL` — `DONE_WITH_RESIDUAL_RISK`；依據 E3B ADR E3C.5 addendum `ADOPTED_WITH_GATES`。

## Goal

由唯一 trusted active root capture 對同一 canonical 37-slot envelope 發行 private、one-use origin-byte seal。因 `CareerRawContinuationCandidateFrame.coverage()` 仍為 `UNKNOWN_UNPROVEN`，結果固定是 `ORIGIN_BOUND_BUT_INCOMPLETE`，不授權保存、repository access 或 publication。

## In Scope

- 在 `GameSessionRuntime` 的可信 Career capture / 現有 `runCareerContinuationDiagnostic()` 受控路徑接入 private seal issuer、consumer 與 close/revoke。
- Canonical envelope 只 encode 一次；seal privately owns exact bytes，綁定 CareerId、source generation N、完整 cut stamps、outer revision、固定 37-slot manifest、slot/terminal schema revisions、coverage、root/issuer identity、thread、nonce 與 one-use lifecycle。
- 維持 bytes candidate 的 no-I/O、no-publish、no-execution 邊界；無 caller-supplied DTO/bytes/boolean 可鑄造 seal。
- 更新本 Phase、E3B ADR closeout、`gaps.md` 與 E1–E4 進度索引。

## Out of Scope

不核發 `EXACT_CHECKPOINT`，不證明 all-owner source completeness，不接 repository/service/storage slot，不做任何 I/O，不發布或執行 candidate，不改 `CareerStorageCapability=UNSUPPORTED`、E3C.1 preflight、envelope/schema、Legacy/Sandbox、UI 或 News。不實作 DPAPI、HMAC、key management，也不聲稱抵抗同一 Windows 使用者下的惡意程式。

## Architecture Decision Reference

- [E3C.5 Trusted Capture and Byte Seal](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3c5-trusted-capture-and-byte-seal)，`ADOPTED_WITH_GATES`。
- 沿用 E3A/E3B trusted root capture 與 E3C.1 no-I/O gate；不以 E3C.4 source-free target 或 source-bound diagnostic seal 代替本切片的 exact origin-to-bytes binding。

## Dependencies

- 唯一 trusted active Career root capture 與 canonical 37-slot typed envelope。
- AFTER_MARKET、1,200 trading ticks、CareerId、source generation 與 capture stamps 完全一致。
- 128 MiB encoded / 256 MiB decoded limits、30-day detailed retention、60-logical-tick eligible quote/depth summary 與 Windows-local strict durability 初值維持已採納值。
- `CareerRawContinuationCandidateFrame.coverage()` 現固定 `UNKNOWN_UNPROVEN`，seal 必須保留此 assertion。

## Affected Modules / Contracts

- **Runtime：** `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`；trusted capture、envelope encode、private seal issuer/consumer、diagnostic cleanup。
- **Envelope / codec：** 重用 `CareerTypedEnvelope` 與 `CareerTypedEnvelopeBinaryCodec`，不修改 manifest、owner schema 或 public API。
- **Persistence service / repository：** 不修改，不呼叫，不觸發 I/O。
- **Documents：** E3C.5 Phase、E3B ADR、`gaps.md`、E1–E4 progress index。

## Acceptance Criteria

1. 只有 trusted active root 對其同一 capture cut 可發行 seal；驗證 active root/model identity、trusted Career origin、CareerId、generation、thread 及 AFTER_MARKET/1,200-tick stamps。
2. Source canonical 37-slot envelope outer encode 恰一次以產生 seal-owned bytes；seal 不得重新 encode source 來鑄造/替換 bytes。後續 source-bound diagnostic round-trip 重用同一 byte content；既有 decoder-side re-encode 僅可用於 canonicality/readback 比對。缺 slot、schema/cut mismatch、非 canonical envelope 或超過 encoded limit 一律 fail closed。
3. Seal privately owns exact encoded bytes，並綁定 outer revision、manifest、slot/terminal revisions、source N、完整 stamps、`UNKNOWN_UNPROVEN` coverage、root/issuer identity、thread、nonce 及 `ISSUED → CONSUMED/REVOKED` 狀態。
4. 不向外暴露 mutable byte array；只允許既有受控 diagnostic caller 消耗一次。消耗、失敗或 close 後撤銷 seal 並清除 owned bytes。
5. 狀態固定 `ORIGIN_BOUND_BUT_INCOMPLETE`；不得宣稱 `EXACT_CHECKPOINT`、all-owner complete、trusted persisted provenance 或可存檔。
6. 不觸發檔案、網路、repository 或其他 I/O；Career storage 維持 `UNSUPPORTED`，News、save/load 與 publication 維持關閉。
7. 失敗撤銷權限與清除 bytes；保留 primary exception 與 suppressed cleanup error 語義。source-bound diagnostic path 及其 AC4/AC6 gates 順序不變。

## Test Strategy / Expected Evidence

依目前要求不新增或執行測試，不執行診斷入口。實作後只在 `StockMainAction/` 執行一次 `mvn -q -DskipTests compile`，並完成一次獨立窄幅 review。

- Compile exit code 與 AC 對照。
- Review 確認 issuer 唯一性、same-cut/exact-bytes binding、one-use state、byte clearing、cleanup 與 no-I/O；不得有未解 P0/P1。
- 明確保留 `ORIGIN_BOUND_BUT_INCOMPLETE`、`CareerStorageCapability=UNSUPPORTED` 及後續硬 gate。

## Risks

- `UNKNOWN_UNPROVEN` coverage 代表來源 bytes 雖與 root cut 綁定，但尚非完整可恢復 checkpoint。
- In-process seal 不抵抗受信 app/OS 範圍外的同帳號惡意修改；DPAPI/HMAC 與跨帳號/設備政策不在本 Phase。
- 若 seal 被擴用成 repository authorization 或 publication token，會越過已採納信任邊界。

## Rollback

移除 private seal、issuer/consumer 與受控 diagnostic 接線，恢復既有 capture/bytes diagnostic flow；不觸碰存檔、repository、Career capability、V1/V2 或 Legacy/Sandbox。

## Open Questions / Stop Conditions

本 Phase 無新的玩法數值決策，已採納的 storage/retention 初值可直接沿用。若實作需要將 coverage 提升、核發 `EXACT_CHECKPOINT`、接 repository/I/O、發布或執行 candidate，停止並重開 ADR。

正式存讀與 Career News 仍需完成：source all-owner completeness、同一 bytes candidate 的 AC4/AC6、strict Windows durable commit 與 `COMMIT_UNKNOWN` restart recovery、source N→live M+1 crosswalk、stale command rejection、slot 0/8/9 producer admission 及 atomic root publish。跨 Windows 帳號/設備攜帶存檔或 key-loss recovery 屬需另定產品政策的後續需求。

## Implementer Boundary

只實作 root-only private origin-byte seal 與受控 diagnostic 接線；不改 persistence service/repository、storage、publish、candidate execution、News、UI 或其他 owner。委派時 Worker 與獨立 Reviewer 使用架構與交易狀態適用的專業角色。

## Implementation Closeout

- `GameSessionRuntime.runCareerContinuationDiagnostic()` 對同一 trusted capture cut 建立 canonical envelope 並只做一次 source outer encode；bytes-only 與 source-bound diagnostic round-trip 重用同一 sealed bytes。
- Seal 為 private、one-use，綁定 root/capture identity、CareerId、generation、stamps、37-slot manifest/schema、terminal revision、thread 與 nonce；consume/close 會 revoke 並清除 owned bytes。
- Production `mvn -q -DskipTests compile` exit 0。獨立窄幅 review 為 `PASS_WITH_RESIDUAL`，無未解 P0–P3。
- 未新增或執行測試，也未執行 diagnostic；round-trip、併發與失敗清理仍未動態驗證。
- Coverage 仍為 `UNKNOWN_UNPROVEN`，結果仍是 `ORIGIN_BOUND_BUT_INCOMPLETE`；`CareerStorageCapability=UNSUPPORTED`。本切片不提供存讀、發布或可玩續接。
