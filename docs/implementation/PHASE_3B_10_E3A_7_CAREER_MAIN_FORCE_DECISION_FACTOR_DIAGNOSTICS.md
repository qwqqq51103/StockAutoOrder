# Phase 3B.10 E3A.7 Gate A：Career Main Force decision-factor diagnostics

## 狀態

`PENDING_ACCEPTANCE`。Career 主力的兩個 decision-factor producer 已改接 model-owned bounded diagnostic route；production compile、來源檢查與 scoped diff check 通過。未新增或執行測試，行為相容驗收尚未完成；不得據此宣稱 E3A.7 Gate A／B 或 Career launch 完成。

## Phase ID

`PHASE_3B_10_E3A_7_CAREER_MAIN_FORCE_DECISION_FACTOR_DIAGNOSTICS`

## Goal

Career 主力的 LIFT／SELL 決策因子留在該 `StockMarketModel` 壽命內、容量受限的可信診斷儲存，不寫入桌面 CSV、一般 logger、console 或 listener。Legacy／Sandbox 維持原有 CSV 路徑、欄位與呼叫頻率。

## In Scope

- 在 `StockMarketModel` 私有建構流程捕捉依初始 `SessionOrigin` 決定的獨立 final 診斷路由；不得在執行期讀取可能轉態的 `sessionOrigin` 來決定輸出目的地。
- 建立只由 model 持有、與 model 同壽命、不可由一般 query 讀取的 Career Main Force decision-factor 診斷儲存。
- 診斷值必須是 immutable scalar／bounded text；不可保存 actor、account、Order、model、callback、listener 或外部 mutable reference。
- 儲存容量固定為 256 筆。滿載時拒收新筆並記錄內部 incomplete/drop count；不截字、不改走一般輸出。容量、無效值及非致命 append 失敗不改變撮合或交易結果；致命錯誤仍依執行環境慣例傳遞，不保證後續 tick 繼續。
- 將 `MainForceStrategyWithOrderBook` 既有 LIFT 與 SELL 兩個 `DecisionFactorLogger.log` 呼叫改接 model-owned 路由。Career 只寫入內部儲存；Legacy／Sandbox 呼叫既有 static CSV logger，欄位內容及呼叫頻率不變。
- 更新 E3A.7 ADR、owner inventory 與 Gaps，明列本 slice 範圍和其餘未封閉出口。

## Out of Scope

- `MarketLogger`、`LogicAudit`、其他 MainForce logger、`MarketBehavior`／其他 actor 建構日誌、OrderBook 非同步 logger。
- `ModelListener`／任意 `sendInfoMessage` 的 Career dispatch 隔離。
- 新增 Career 診斷的一般 read/query、UI、檔案／CSV 持久化、下載或跨場次續存。
- Career launch、session publish、Career persistence、E3B/E3C、玩法 tick／RNG／下單／撮合／帳務行為。
- 清除或改寫任何既有桌面日誌檔案。

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)：七項已採納規則與本次 diagnostics／ModelListener addendum。
- [E3A.7 parent Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)：Gate A consumer migration 與後續 raw-access boundary；本 slice 僅關閉一個敏感輸出來源。

## Dependencies

- `StockMarketModel` private constructor 已持有可信初始 session origin，且在 actor initialization 前執行；MainForce 已持有建立它的 model reference。
- 診斷路由依初始 origin 決定，restore 時不得重新推算或切換；目前沒有 Career restore，未來若新增必須重開路由所有權決策。
- 不以 UI mode、global mode、`ThreadLocal`、logger category 或 mutable `sessionOrigin` 作 session 判斷。
- 診斷記錄不參與任何模型決策或交易 command。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`：final diagnostics route、model-owned bounded sink、僅供同 package trusted producer 寫入的固定用途方法。
- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`：LIFT／SELL 的兩個 decision-factor producer 呼叫 model route；沒有 model 時保留既有 legacy logger fallback。
- `docs/architecture/adr-career-information-boundary-e3a7.md`、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E3A.7 parent Phase 與本 Phase。

## Acceptance Criteria

1. Career route 在 private constructor 的初始 origin 階段固定建立，restore/session-origin 轉態不會把 Career 診斷導向一般輸出。
2. Career LIFT 與 SELL 兩個 producer 都不呼叫 `DecisionFactorLogger`，其 detached 因子值只寫入 model-owned bounded sink。
3. Legacy／Sandbox 兩個 producer 仍呼叫既有 CSV logger，輸入欄位與次數未變。
4. Sink 不提供 public getter、query、listener、檔案或序列化 route；記錄只含 immutable bounded values，不保留 live object。
5. 容量滿、輸入無效或非致命 sink failure 時拒收／記錄 incomplete，不回退其他輸出，也不改變下單或已提交交易；`VirtualMachineError` 與 `ThreadDeath` 仍向上傳遞，本 Phase 不保證 fatal error 後的 tick 會繼續。
6. 本切片不更動 MainForce strategy、signals、RNG、orders、matching、accounting、MarketLogger、LogicAudit、ModelListener 或 UI。
7. 文件清楚記錄其他一般日誌、audit 與 ModelListener 仍未隔離；不宣稱 E3A.7 Gate A／B 完成。

## Test Strategy

- 不新增或執行測試；依使用者「不要過度驗證」要求，只執行可行且相稱的 production compile、scoped source checks 與 `git diff --check`。
- Source checks 確認 route 在初始 origin 固定、兩個 Career producer 不落一般 CSV、Legacy／Sandbox 保留舊呼叫、buffer 有界且不暴露 read route。
- 沒有動態輸出／Legacy 相容驗收時，Phase 維持 `PENDING_ACCEPTANCE`，不得以 compile 代替行為證據。

## Expected Evidence

- route/sink 欄位與初始 constructor assignment 定位。
- LIFT／SELL 兩個 producer 的 Career／Legacy 分流 source evidence。
- 256 筆容量、溢位狀態及無公開讀取面的 source evidence。
- `mvn -q -DskipTests compile` 與 scoped `git diff --check` 結果。
- 獨立 Reviewer 對 scope、fallback、sink visibility 和無玩法副作用的審查；未執行的動態驗收明列。

## Implementation Evidence

- `StockMarketModel` 於 private constructor 依初始 origin 固定選擇 `GENERAL`／`CAREER_INTERNAL` route；後續 restore 改變 `sessionOrigin` 不會改變 route。
- Career buffer 是 model-owned private nested sink，容量 256；記錄只含有長度上限的字串與 scalar，滿載／無效值／append 失敗記錄內部 dropped/incomplete，不提供 public 或一般 package read route，也不寫回任何一般 sink。Sink 寫入捕捉非致命 `Throwable` 並標記 incomplete；`VirtualMachineError` 與 `ThreadDeath` 仍向上傳遞。交易流程不受容量、無效值與非致命診斷失敗影響；fatal error 仍可能中斷後續 tick。
- MainForce LIFT／SELL producer 在 model 存在時走固定用途的 model writer；Career 只 append 到內部 buffer，其他初始 origin 仍進原 `DecisionFactorLogger`。MainForce 沒有 model 時保留原 CSV fallback。DecisionFactorLogger 本身未修改。
- 最後一次非致命錯誤隔離修正後，`mvn -q -DskipTests compile` 通過；source check 確認 MainForce 兩個 producer 的分流、constructor 固定 route 與 fatal error 傳遞；`git diff --check` 通過（只出現 MainForce 檔案原 CRLF 將保留的提示）。
- 未新增或執行測試；Legacy/Sandbox 實際 CSV parity、Career buffer runtime append/overflow 與交易路徑無副作用仍未動態驗證，故 Phase 維持 `PENDING_ACCEPTANCE`。
- `StockMarketModel.java` 與 `MainForceStrategyWithOrderBook.java` 均含大量既有 dirty changes；Git HEAD 無法單獨重建完整 pre-slice 狀態或獨立證明 CSV parity，範圍依當前 source inventory、compile 與本 Phase 具體記錄。

## Risks

- 若 route 使用可轉態 `sessionOrigin` 或 mutable global mode，Legacy restore 可能錯誤改變記錄輸出；必須使用 constructor 捕捉的 final route。
- 若 sink 有一般 getter、listener 或錯誤 fallback，會重新暴露 Career 決策真值。
- 256 筆滿載會丟棄新診斷，只能由內部 drop/incomplete 狀態辨識；不得解讀為無診斷事件。
- 主力其他 MarketLogger／LogicAudit 輸出與敏感 ModelListener 仍開放；本 slice 不保護它們。
- workspace 的 `StockMarketModel.java` 有大量既有 dirty changes，Git HEAD 無法重建完整前置基線；必須維持窄修改與具體 source evidence。

## Rollback

可回退此 model sink 與兩個 producer 接線，但回退後必須將兩個 CSV 出口重新標記為 Career 未封閉，Career launch/persistence 維持 gated；不得讓 Career 主力因子回到桌面 CSV 後仍宣稱此出口安全。

## Open Questions

- 無新增產品選擇。256 筆是內部診斷的實作容量，不改玩法或續存語義；若要持久化、擴大到跨 session 或提供讀取者，須重開 ADR。

## Implementer Boundary

- 僅修改上述兩個 production 類別及列明架構／進度文件。
- 不新增或執行測試、不動其他輸出來源、UI、Career 啟動／存讀／publish 或交易玩法。
- 若 Career sink 必須成為 public query、寫入一般檔案／console/listener、改變既有 order 行為，立即停止並回到 Architect。
