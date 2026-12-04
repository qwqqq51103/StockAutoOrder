# Phase 3B.10 E3C.1：Career 零 I/O capability preflight

**狀態：** `DONE_WITH_RESIDUAL_RISK`。實作與窄幅獨立 review 完成；不提供 strict backend，也不打開 Career save/read/load/restore/publish。

## Goal

活動中的 Career 必須在呼叫任何外部 `GameSaveRepository` method 前，由 root 判定 persistence 不支援。Repository 回傳的公開 `STRICT_DURABLE` enum 不能替 Career 授權。

## In Scope

- `GameSessionPersistenceService` 的 Career/root preflight 順序。
- 使用假造 `STRICT_DURABLE` 的 repository 驗證所有 Career persistence entrypoints 都在 capability callback 前拒絕。
- 保持已關閉 runtime 的全域 save-slot 管理行為，以及 Legacy／Sandbox 的既有 capability 流程。

## Out of Scope

- Windows strict byte backend、實際 volume／reparse probe、native dependency 或 durability claim。
- Career envelope、all-owner frame、save/load/restore/publish、durable close checkpoint、E4、UI。
- 改變 `FileGameSaveRepository` 的 V1 replacement/fallback semantics。

## Architecture Decision Reference

- [E3A capture/durability ADR](../architecture/adr-career-persistence-e3a.md)：Career strict storage 未證明前保持 `UNSUPPORTED`，不得以外部旗標授權，不可呼叫 V1/fallback。
- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：E3C backend 與完整 continuation gate 通過前 Career persistence 保持關閉。

## Dependencies

- E1/E2 runtime root 與 Career persistence rejection 已存在。
- E3B.30 `DONE_WITH_RESIDUAL_RISK`；本 Phase 不依賴 Career owner DTO 組合。

## Affected Modules / Contracts

- `GameSessionPersistenceService.assertCareerStorageCapability()`：root Career 判定先於外部 capability callback。
- `GameSessionRuntime.assertCurrentCareerPersistenceUnsupported()`：沿用既有 root-owned no-I/O gate。
- `GameSessionPersistenceCareerGateTest`：以外部 repository 回傳 `STRICT_DURABLE` 並追蹤 callback 次數。

## Acceptance Criteria

1. 活動中的 Career save/read/load/list/delete 在任何 repository callback 與檔案 I/O 前 fail closed。
2. 外部 repository 即使回傳 `STRICT_DURABLE` 也不能授權 Career；其 capability method 本身不被呼叫。
3. Legacy／Sandbox capability 流程與 closed-runtime global slot inventory/deletion 相容。
4. `CareerStorageCapability` 對 Career 不被本 Phase 提升；沒有 Career bytes 被讀寫。

## Test Strategy / Expected Evidence

- 僅執行 `GameSessionPersistenceCareerGateTest`；覆蓋偽造 `STRICT_DURABLE`、lazy repository、Legacy/closed-runtime 相容及 repository callback 次數。
- 不跑 full Maven、UI、durability 或 unrelated stress suites。

## Risks

- 若日後允許已存在 root publish 為 Career，preflight 與外部 callback 間需重新審查 generation/TOCTOU；目前 Career restore/publish 尚未提供。
- Strict backend 的實際目標身分與 crash durability 仍未證明。

## Rollback

回退只會恢復舊 callback 順序；不得因此開啟 Career persistence。`CareerStorageCapability` 與 model capture/read/publish gates 保持既有 unsupported 狀態。

## Open Questions

- 無產品值待定。Windows strict backend 後續仍須獨立 E3C Phase、E3A no-I/O／目標身分契約裁定與平台 durability evidence。

## Implementer Boundary

只修改上述 root preflight 順序與 focused test。不得呼叫外部 repository 作 Career preflight，不得修改 V1 wire/replacement，也不得讓 `STRICT_DURABLE` enum 成為可偽造授權。

## 結果與 Residual Risk

- AC1–AC4：PASS。活動 Career 在 repository capability callback 前 fail closed；fake repository 回傳 `STRICT_DURABLE` 仍不能授權；Legacy/Sandbox 與 closed-runtime 相容測試保留。
- `GameSessionPersistenceCareerGateTest`：4/4 通過。
- 獨立窄幅 review：`PASS`，無 P0–P3；Reviewer 未重跑測試。
- 未執行 full Maven、UI、Windows durability 或 OS syscall trace。Career storage capability 仍 `UNSUPPORTED`；strict backend 與 E3 all-owner/restore/publish gate 未完成。
