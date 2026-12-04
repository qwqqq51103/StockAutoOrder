# Phase 3B.10 E3A.7 Gate A：Career Named Actor Identity Aliases

## 狀態

`PENDING_ACCEPTANCE`。四個 Career identity getters 已加 guard；compile/source check 完成，但未新增或執行行為測試。這是 E3A.7 局部進度，不代表 Gate A、Gate B 或 E3A 完成。

## Phase ID

`PHASE_3B_10_E3A_7_NAMED_ACTOR_IDENTITY_ALIAS_BOUNDARY`

## Goal

Career 一般呼叫端不能透過四個 `StockMarketModel` getters 取得完整重要角色 registry、真實角色與 Trader 對應、identity resolver 或 named adapter list。Career session 的 roster query 走已核准三名中性 `PublicParticipantFacts` projection；本 Phase 不宣稱消除與 session 無關的其他 public static identity factories。

## Current State Evidence

- `StockMarketModel` 公開 `getImportantActorRegistry()`、`getActorIdentityResolver()`、`getNamedActors()`、`getNamedActor(String)`；這些方法可揭露六名重要角色及 legacy identity mapping。
- `NamedAgentAdapter.getDelegate()`／`getAccount()` 已在 Career 綁定後拒絕 live Trader/account，但 public identity metadata 仍可由 adapter 讀取。
- `capturePublicParticipantFacts()` 的 Career branch 已直接回傳「林國雄、Black Shark Capital、Alpha Trading」三名中性名冊且不提供描述；它不需要呼叫上述 getters。
- `ImportantActorRegistry.defaults()` 的 sessionless factory route 不屬於本四-getter slice，改由 [registry factory boundary child Phase](PHASE_3B_10_E3A_7_IMPORTANT_ACTOR_REGISTRY_FACTORY_BOUNDARY.md) 處理；該 Phase 已有 Architect 決策並進入實作準備，但此 route 尚未封閉。
- Repository production callsites 僅在 snapshot capture／restore services。Career snapshot capture／persistence 維持 fail closed；V1/V2 restore 使用 `RESTORING` detached model，非 Career identity API 路徑。
- Career player identity resolution不得將真實成交對手當作公開事實；已採納規則要求對手 `UNKNOWN`，具名活動僅能依公開痕跡作可反駁推測。

## In Scope

- 在四個 `StockMarketModel` getters 內，Career 回傳 registry、resolver、adapter list 或 adapter 前呼叫既有 `rejectCareerNpcOwnerAlias()`。
- 保留 getter descriptors、Legacy／Sandbox／RESTORING 行為與非 Career identity mapping。
- 更新 E3A.7 owner inventory、parent Phase 與 `docs/architecture/gaps.md`，記錄這四個 identity aliases 的 Career denial 及仍開放的其他 owner aliases。

## Out of Scope

- 修改 `ImportantActorRegistry`、`ActorIdentityResolver`、`AgentIdentity`、`NamedAgentAdapter` 或角色真實身份／名稱資料。
- 限制 public static `ImportantActorRegistry.defaults()` 或其 descriptors（由獨立 child Phase 處理）；不在本四-getter slice 內。
- 改 `capturePublicParticipantFacts()` 的 Career 三人名冊或 public identity contract。
- `getTraderSnapshots()`、`getOrderBook()`、current model/session/listener/diagnostic aliases、其他 Career raw-access paths。
- Controller/View/UI、Career startup、存讀續玩、snapshot capture／restore authority、Gate B 或完整 E3A.7。
- 本次不新增或執行測試。

## Architecture Decision Reference

- [ADR：E3A.7 Career raw-information boundary](../architecture/adr-career-information-boundary-e3a7.md)：Career 只提供核准的中性三人名冊；實際成交對手為 `UNKNOWN`；先遷移可信 consumer，再拒絕 raw alias。
- [Phase 3B.10 E3A.7 parent spec](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)：本切片只完成列明的 Gate A endpoint family，不代表 Gate A／B 完成。
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)：列出身份 resolver、named adapter 與 continuation owner 邊界。

## Dependencies

- 使用者已採納 E3A.7 七項公開資訊規則。
- Career 靜態 roster projection 已存在且不使用四個 getter。
- Career capture、restore／publish 與正式啟動仍受既有 gate 控制，本切片不改 gate。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：四個 getter 對 Career fail closed；方法簽名不變。
- `docs/architecture/career-continuation-owner-inventory.md`：更新 identity alias 狀態及歷史進度 reconciliation。
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`、本 Phase 與 `docs/architecture/gaps.md`：記錄局部遷移、caller inventory、驗收與仍開放 aliases。

## Acceptance Criteria

1. Career 呼叫四個 identity getters 均在回傳 registry、resolver、list 或 adapter 前以 `IllegalStateException` 拒絕。
2. Career session 的 `capturePublicParticipantFacts()` 仍只提供核准的三名中性角色、沒有描述，且其實作不依賴這些 getters。此 AC 不聲稱限制 public static `ImportantActorRegistry.defaults()`。
3. Legacy／Sandbox 維持既有 getters 與 identity mapping；detached V1/V2 restore 保持 `RESTORING` 行為。
4. Repository production consumers 只在 gated Career capture 或 detached restore；此切片沒有移動 snapshot/persistence boundaries。
5. 不宣稱其他 aliases、Gate A／B、E3A 或 Career persistence 完成。

## Acceptance Status

- AC 1–3：source 結構與 compile-only 已檢查；未執行 Career rejection、Legacy／Sandbox identity mapping 或 detached restore 行為測試。
- AC 4–5：production caller search 與進度文件已記錄；不代表其他 Gate 通過。
- Terra Max 獨立複審確認四個 getter guard 順序、Career static roster path 與 restore source path，切片範圍無未解 P0／P1／P2／P3；未重跑 compile 或測試。行為相容 evidence 未完成，Phase 維持 `PENDING_ACCEPTANCE`。
- Evidence limit：`StockMarketModel.java` 含大量既存 dirty changes，相關 Phase／inventory 在目前工作樹為 untracked；無法只依 Git HEAD 獨立重建本 slice 的完整 pre-slice diff。Source review、compile 和 caller search 不提供行為相容證據。

## Test Strategy

只做 source caller check、compile 和靜態複審；依使用者避免過度驗證的指示，本次不新增或執行測試。後續若需行為 acceptance，使用現有 `StockMarketModelCareerAliasGuardTest` 加四個 denial assertions，並以一個 Legacy／Sandbox fixture 確認既有 identity access；不跑完整 Maven suite或 UI。

## Expected Evidence

- 四個 getter guard 位於回傳值／resolver invocation 之前。
- Career roster branch 不呼叫 identity getters；Legacy/restore callsites 仍保留。
- `mvn -q -DskipTests compile`、`git diff --check`、source callsite search 與獨立 Reviewer 結果。
- 未驗收行為與 workspace 外 caller unknown 限制明確記錄。

## Risks

- Workspace 外 caller 可能直接依賴 Career identity getters；Career denial 是刻意封閉的行為變更，外部相容性未知。
- `ImportantActorRegistry.defaults()` 在獨立 factory-boundary Phase 完成前仍可由任何 caller 獨立呼叫；其 fail-closed 相容性決策已記錄於 E3A.7 ADR addendum，不能以本四-getter slice 宣稱該 route 已關閉。
- 四個 guards 沿用 `rejectCareerNpcOwnerAlias()`，該 helper 使用可覆寫 `isCareerSession()`；repo 無 override，standard Career factory 建立 base model，但 workspace 外 Legacy subclass 若回報 Career 會被拒絕，外部相容性未知。
- 只封 model getter，不代表 `getOrderBook()`、`getTraderSnapshots()`、listener 或其他 alias 不再暴露資訊。
- 若後續 continuation 需要角色 identity，應由 trusted persistence DTO／restore boundary處理，不得重新公開一般 Career resolver。

## Rollback

若發現已核准 Career consumer 依賴這些 getters，維持該 consumer gated，改走已核准的 typed projection／trusted owner seam；不得為相容性重新公開 raw registry、resolver 或 adapters。

## Open Questions

- 無產品規則待決。Workspace 外 direct caller 與二進位相容性未知。

## Implementer Boundary

- 只改列出的四個 getter guards 與本 Phase 的進度文件。
- 不改 identity data、actor behaviour、交易／帳務、snapshot wire、Career startup／persistence、UI、其他 aliases 或 Gate B。
- 若需更改 Career 名冊、身份公開方式、restore owner 或 lock/authority boundary，停止並重新進行 Architect／Planner review。
