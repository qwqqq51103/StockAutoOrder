# Phase 3B.10 E3B.36F：PlayerResearch 六-owner 同切面

**Phase ID：** `PHASE_3B_10_E3B_36F_CAREER_PLAYER_RESEARCH_SIX_OWNER_CUT`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`（2026-11-17）；ADR 為 `ACCEPTED_WITH_GATES`。Production compile 通過，獨立窄幅 review `PASS_WITH_RESIDUAL`，無未解 P0／P1。

## Goal

將 E3B.12 PlayerResearch 與 E3B.36E 五-owner cut 組成六-owner detached envelope，證明它們來自同一可信 Career capture cut。保留各 owner 既有資料語義；不宣稱研究證據與來源歷史已完成 join。

## In Scope

- 新增固定用途 trusted root route 與 immutable 六-owner envelope。
- 在同一 root lifecycle → model lifecycle admission 中，先以 E3B.12 既有 one-use root permit 擷取 PlayerResearch；owner copy 返回後 revoke 此 permit，並確認 stable identity sequence 的短暫同步 state copy 已結束。
- root/model lifecycle locks 保持期間，接續 E3B.36E journal capture／permit revoke，再簽發 E3B.36D permits，直接進入既有四-owner model route。可抽出 private already-admitted helper；不得呼叫要求新 root admission 的 wrapper。
- 只對照六個 owner 的共同可信 Career stamps，不解析或重建附件的來源關係。
- 更新本 Phase、owner inventory、`docs/architecture/gaps.md` 與 E1–E4 進度索引。

## Out of Scope

新增 research/source keys、依來源歷史重新驗證或 join evidence、過濾或刪除已附加證據、其他 owner、all-owner continuation、restore、Career persistence、UI 或玩法變更。

## Architecture Decision Reference

[E3B exact-continuation ADR：E3B.36F addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36f-player-research-and-six-owner-common-cut)、E3B.36E Phase、E3B.12 PlayerResearch Owner Phase。

## Dependencies

- E3B.12 PlayerResearch owner／permit 與 E3B.36E 五-owner route 均已完成。
- Notebook mutations 經 trusted root/model lifecycle route 序列化；既有 owner stamps、active-pass、close、failure 與 permit gates 均可沿用。
- 若研究 writer 可繞過 lifecycle，或六 owners 的 stamp 無法一致驗證，停止並維持 `PENDING`。

## Affected Modules／Files／Contracts

- `persistence/session/GameSessionRuntime.java`：六-owner root route、既有 permit 發行／撤銷及必要的 private already-admitted helper。
- `model/StockMarketModel.java`：沿用既有 lifecycle-locked owner-copy boundary 與五-owner model route；若無新增 model 行為，可不修改。
- `application/research/PlayerResearchNotebook.java`、`CareerResearchIdentitySequence.java`、`CareerPlayerResearchOwnerSnapshot.java`：沿用 E3B.12 exact detached capture，不改 owner writer。
- E3B.36E journal capture 與五-owner envelope、E3B.36D 四-owner route，以及新增六-owner envelope。
- 本 Phase、owner inventory、gaps 與 E1–E4 進度索引。

## Acceptance Criteria

1. 僅可信 active Career root 可取得六-owner envelope；各 owner 共享 CareerId、generation、day、phase、trading ticks、phase epoch、simulation tick 與 symbol。任何 root/model/owner/permit/stamp mismatch 或既有 failure gate 均拒絕整個 cut。
2. 擷取順序固定為：PlayerResearch capture → owner copy 返回並結束 stable identity sequence 同步複製 → revoke research root permit → E3B.36E journal capture／revoke → E3B.36D 四-owner capture。整段持續 root/model lifecycle admission；不得重入 root wrapper。
3. Research 保留 raw signed revision、local `nextId`、hypotheses 順序、兩類 evidence 的順序與完整 detached source snapshot、role、note，以及 stable identity sequence high-water 原值；不得因 source 不在 bounded retention 中而過濾或刪除附件。
4. 六-owner envelope 只證明同一 capture point。不得以現有 source generation／sequence 或 transaction ID 推導 Career-lifetime uniqueness，不得聲稱 attached evidence 已與完整來源歷史 cross-joined。
5. E3B.36E producer-transition completeness evidence 保持原語義；aggregate continuation 仍為 `UNKNOWN_UNPROVEN`／`INCOMPLETE`，`CareerStorageCapability` 維持 `UNSUPPORTED`。
6. E3B.12 standalone API 與 E3B.36E five-owner API 維持不變；不新增 public query、persisted schema、save/load/restore/publish 或 UI 行為。

## Acceptance Criteria 結果

1. **PASS_WITH_RESIDUAL。** E3B.12 root permit、E3B.36E trusted journal snapshot 與四-owner identity 的 CareerId、generation、day、phase、ticks、epoch、simulation tick、symbol stamps 逐欄對齊；既有 root/model/failure gates 保持 fail closed。
2. **PASS_WITH_RESIDUAL。** 呼叫順序為 PlayerResearch capture／root permit revoke，再沿用 E3B.36E journal capture／permit revoke，最後簽發四-owner permits 並執行既有 model route；root/model lifecycle admission 連續，沒有重入 root wrapper。
3. **PASS_WITH_RESIDUAL。** 六-owner envelope 引用 E3B.12 immutable snapshot，保留 revision、`nextId`、hypothesis／evidence 原順序、兩類完整 detached source snapshot／role／note 與 stable identity sequence；未依 bounded source retention 過濾附件。
4. **PASS_WITH_RESIDUAL。** Envelope 只證明共同 capture point；沒有建立新的 source key、推導 lifetime uniqueness 或宣稱附件與完整來源歷史 join。
5. **PASS_WITH_RESIDUAL。** E3B.36E 的 post-install archive evidence 原樣保留；aggregate 為 `UNKNOWN_UNPROVEN`／`INCOMPLETE`，Career storage 維持 `UNSUPPORTED`。
6. **PASS_WITH_RESIDUAL。** E3B.12 standalone 與 E3B.36E five-owner route 保留；沒有 query、schema、存讀、restore、publish 或 UI 改動。

Production `mvn -q -DskipTests compile` 通過。獨立 Reviewer 關閉六-owner envelope 不可跨 package 建構的 compile issue及一項不存在的 notebook monitor／child permit 文件描述；最終 AC1–AC6 review `PASS_WITH_RESIDUAL`，無未解 P0／P1。沒有新增或執行 tests。

## Test Strategy

只執行 production compile 與獨立窄幅 source review；不新增或執行 tests。Review 核對 capture 順序、root permit revoke、stable identity sequence 同步複製結束、root/model locks 延續、六-owner stamp 對帳、既有 gates 及不進行 source-history join。

## Expected Evidence

Production compile 結果；PlayerResearch → journal → 四-owner route 的 source-located 呼叫鏈；六-owner stamp 對帳及 detached 欄位證據；獨立窄幅 review 結果。

## Risks

目前 source key 不足以證明 Career-lifetime source uniqueness；attached evidence 是 notebook 保存的 snapshot，可能在 source 離開 bounded retention 後仍有效。Non-empty attachment/source 組合、source eviction、permit misuse、動態 lock interleavings、stamp mismatch 與 failure injection不會由本 Phase 動態驗證。

## Rollback

只移除六-owner composition、helper、envelope 與直接文件索引；保留 E3B.12 standalone capture、E3B.36E five-owner API、所有 live owner 與資料。不修復或重新判定 notebook evidence。

## Open Questions／Stop Conditions

無待使用者決策。若需要推導新的 stable source key、重新驗證或刪除附件、取得 journal monitor 後再取 OrderBook lock、重入 root wrapper，或改變既有 owner／permit／lock contract，停止並重開 Architecture Decision。

## Implementer Boundary

只實作六-owner composition 與直接文件更新。此工作觸及交易／帳戶同切面與 lifecycle locks；只執行 production compile 與獨立 source review，不加測試、不跑測試。不得擴至來源歷史 reconciliation、storage、restore、其他 owner、玩法或 UI。
