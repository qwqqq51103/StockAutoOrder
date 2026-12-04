# Phase 3B.10 E3A.7 Gate A：Career Controller NPC 真值 consumer 隔離

## 狀態

`PENDING_ACCEPTANCE`。Career route accessor、排行 consumer guard、NPC 指標區段 guard 與靜態名冊 route 已完成；production compile/source checks 完成。未執行測試或動態 callback 驗收，且 Career Controller 仍不能啟動。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_CONTROLLER_NPC_TRUTH_CONSUMER_ISOLATION`

## Goal

Career 下 Controller 不讀取或顯示競賽排名、參與者資產、散戶損益與主力狀態等 NPC 真值；保留公開價格／技術指標及玩家帳戶 callback。價格 callback 必須繼續執行玩家風控訂單評估。

## In Scope

- 在 `StockMarketModel` 新增 `public final boolean isCareerInformationRestricted()`，只比較建構時固定的 `mainForceDiagnosticRoute == CAREER_INTERNAL`。
- `capturePublicParticipantFacts()` 依相同固定 route 選擇 Career 靜態三人名冊，不依賴可變的 `sessionOrigin`。
- `StockMarketController.updateCompetition()` Career route 在任何排名、Elite NPC 資料或 View 更新前正常返回。
- `onTechnicalIndicatorsUpdated()` Career route 仍刷新正式交易畫面與公開技術指標，之後於 NPC 損益、散戶、參與者及主力狀態區段前返回。
- 每段 consumer 先固定同一個 `StockMarketModel` reference，再以該 reference 做 route 判斷與一般場次讀取。
- Legacy／Sandbox 保留一般 route 的資料與更新路徑。

## Out of Scope

- Career Controller 建構、Career launch、UI 視覺／互動驗收。
- `getTraderSnapshots()` 的 Model 層 Career deny；須在本 Phase 遷移 consumer 後另立 Phase。
- `onOrderBookChanged()`、`sendInfoMessage()`、其他 ModelListener callback、公開 listener 清單及其他 raw aliases。
- 風控訂單規則、交易、撮合、DAY／close／tick 時序或 RiskOrder 狀態。

## Architecture Decision Reference

- `docs/architecture/adr-career-information-boundary-e3a7.md` 的 2026-11-12 七項公開資訊規則，尤其具名活動僅能由可反駁公開痕跡推論、靜態角色名冊只提供三個中性名稱。
- 同 ADR 的 ModelListener NPC aggregate 子決策：使用 immutable constructor-selected route，保留玩家 callback、價格／指標處理及既有時序。
- 本 Phase 的 Controller 資訊路由增補：使用 `isCareerInformationRestricted()`；不得改用 mutable `isCareerSession()`、`sessionGamePolicy`、UI 狀態或 event getter。

## Dependencies

- `mainForceDiagnosticRoute` 是 `StockMarketModel` private final，建構時依 initial session origin 選定。
- Career 靜態參與者 facts 已存在；此 Phase 只確保其選擇固定於 immutable route。
- NPC aggregate callback isolation source 已實作，但其 Phase 為 `PENDING_ACCEPTANCE`；本 Phase 不代表其動態相容驗收完成。

## Affected Modules / Files / Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
  - 固定用途 route query 與靜態名冊分支。
- `StockMainAction/src/main/java/StockMainAction/controller/StockMarketController.java`
  - 隔離 `updateCompetition()` 和 `onTechnicalIndicatorsUpdated()` 的 NPC 真值 consumers。
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- `docs/implementation/PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`
- 本 Phase 文件。

## Acceptance Criteria

1. `isCareerInformationRestricted()` 為 `public final`，唯一條件是 `mainForceDiagnosticRoute == CAREER_INTERNAL`；不委派 mutable `isCareerSession()`，不檢查 UI mode、event 或 `sessionGamePolicy`。
2. `capturePublicParticipantFacts()` 在 Career 固定回傳三個 STATIC_WORLD_ROSTER 名稱，Legacy／Sandbox 保留既有 roster 來源；不把靜態名冊轉為活躍狀態、資產、PnL 或競賽排名。
3. `updateCompetition()` 以單一固定 model reference 判定 route 與讀取一般場次資料。Career 在讀取 `getTraderSnapshots()`、Elite NPC 資料或更新競賽 View 前正常返回。
4. `onTechnicalIndicatorsUpdated()` 以單一固定 model reference 判定 route。Career 仍刷新正式交易畫面及公開技術指標，並在任何 NPC 資料讀取前返回；Career 不讀取零售平均帳務、MainForce、零售角色清單、Trader snapshots 或主力 phase。
5. `onPriceChanged()` 順序不變：仍呼叫 `updateCompetition()`，Career return 後繼續 `evaluateRiskOrders(price)` 及既有後續處理。
6. Legacy／Sandbox 排名、散戶／參與者表格與主力狀態讀取路徑保留。
7. 不宣稱 Career Controller 可啟動、Career 動態排名已支援或 E3A.7 Gate A 已完成。

## Test Strategy

- 遵循使用者「不要過度驗證」要求，不新增或執行測試。
- 執行 production compile、targeted source checks 及 scoped diff 檢查。
- 靜態確認 Career guards 位於所有 NPC 真值 getter／View 更新之前，固定 route 使用同一 model reference，`onPriceChanged()` 的風控呼叫仍在原順序。
- 不做原生 UI、callback runtime 或跨 generation 驗收。

## Expected Evidence

- Production compile 成功。
- Source evidence 顯示固定 route、Career NPC consumer guard、Career 靜態名冊來源及風控呼叫順序。
- Legacy／Sandbox 的非 Career 分支保留。
- 未執行測試與動態 callback 驗收事項明確記錄。

## Risks

- 若在整個 `onPriceChanged()` 提早返回，會跳過 `evaluateRiskOrders()`；只可隔離 `updateCompetition()` 內的排名 consumer。
- 若在公開指標刷新前返回，會一併停掉 Career 可用的價格／指標畫面。
- ModelListener callbacks 不帶來源 model／generation；固定單次 callback 使用的 model reference 不能證明跨 generation callback 安全。Career publish 仍關閉。
- `getTraderSnapshots()` 本身仍是可取得 NPC 真值的 Model getter，需由下一 Phase 在消費端完成遷移後 fail closed。
- Controller constructor 仍讀 `getAverageRetailCash()` 與受限的 `getMainForce()`；`onOrderBookChanged()` 仍讀 live `getOrderBook()`。Career Controller 尚不可啟動。

## Rollback

一併回退 accessor、名冊 route 與兩個 Controller guards，並保持 Career launch gated。後續若加入 `getTraderSnapshots()` deny，不可只回退 consumer guard；須保留 deny 或成對回退。

## Open Questions / Follow-up

- 動態 Career 排名若要呈現，需另定明確公開 projection；目前只核准靜態三人名冊，沒有角色活躍狀態或資產排名。
- `getTraderSnapshots()` 的 Model deny 為下一個相依 Phase。
- Controller 建構、`onOrderBookChanged()`、`sendInfoMessage`、其他 listener/raw aliases、風控 session ownership 與跨日續存仍須後續處理。

## Implementer Boundary

只新增指定 accessor、固定 `capturePublicParticipantFacts()` 的 Career route，並隔離 `updateCompetition()`／`onTechnicalIndicatorsUpdated()` 的 NPC 真值區段及更新列明文件。不得擴至 Controller 建構、raw snapshot denial、交易規則或 UI 視覺修改。

## Implementation Evidence

- `StockMarketModel.isCareerInformationRestricted()` 直接讀 private final `mainForceDiagnosticRoute`；Career 參與者名冊使用同一固定 route。
- Controller 的兩段 consumer 都以區域 model reference 執行 route 判斷與一般場次資料讀取；Career 路徑在 NPC 真值 getter 前返回。
- `onPriceChanged()` 的 `updateCompetition()`、`evaluateRiskOrders(price)` 與後續呼叫順序未修改。
- `mvn -q -DskipTests compile` 成功；定點 source checks 與 scoped `git diff --check` 完成。未新增或執行測試；動態 callback、Legacy／Sandbox runtime parity 及 UI 驗收未做。
- 獨立 Reviewer 未發現 P0–P3。Career callback、Legacy／Sandbox 行為、跨 generation 安全及 UI 仍未動態驗收，因此 Phase 保持 `PENDING_ACCEPTANCE`。
