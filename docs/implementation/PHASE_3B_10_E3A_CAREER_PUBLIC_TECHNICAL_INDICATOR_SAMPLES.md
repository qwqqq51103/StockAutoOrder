# Phase 3B.10 E3A — Career 公開技術指標樣本

## Phase ID 與狀態

`PHASE_3B_10_E3A_CAREER_PUBLIC_TECHNICAL_INDICATOR_SAMPLES` — `DONE_WITH_RESIDUAL_RISK` (2026-11-13)

## 目標

提供 Career 查詢目前 logical tick 的 MACD histogram 與模型既有簡化 K 值。兩項指標各自標示可用性與來源；不得把 NPC 保留的舊值當作新鮮公開樣本。

## 範圍內

- 在既有 admitted simulation tick 計算路徑保存各指標 freshness metadata。
- 新增不可變的 model facts 與帶 generation 的 application snapshot。
- 新增 `GameSessionRuntime` expected-generation 查詢；generation、目前 tick、狀態、值與來源 tick 必須在 root→model lifecycle 鎖順序下擷取。
- 在 `career-continuation-owner-inventory.md` 登記 metadata owner 與 tick mutation path。

## 範圍外

- UI、完整指標序列、完整 MACD 線、D/J 值或完整 KDJ 圖表語義。
- 修改 `PublicMarketIndicatorsFacts`、formal market summary、既有 snapshots 或 V1/V2 serialization。
- 不更改有效三元素輸出的 NPC 決策、last-known cache 值或更新節奏；例外僅限下方 corrective rework 定義的 Career malformed-shape guard。
- Career save/load、E3B continuation DTO、Career 啟動或宣告 E3A.7 完成。

## 架構決策

- 依據：[ADR — Career public MACD/K indicator samples](../architecture/adr-career-public-technical-indicator-samples.md)。
- 公開 MACD histogram 與簡化 K 是分開的不可變事實，附明確 availability 與計算 tick。有效三元素輸出維持既有 NPC cache 語義；Career malformed shape 依 corrective rework 保留前值並隔離該指標。
- 受信任的 Career restore 必須保留值、availability 與來源 tick；缺少可信來源時 fail closed。精確 continuation DTO 屬於 E3B。

## 依賴

- Career tick admission 與 `notifyListenersOfUpdates()` mutation guard 已存在。
- `GameSessionRuntime` 已提供 expected-generation 驗證與 root→model lifecycle 鎖順序。
- `TechnicalIndicatorsCalculator.updatePriceData()` 會靜默忽略無效價格；呼叫端必須先驗證價格，才能將結果視為新鮮樣本。

## 受影響模組、檔案與契約

- `StockMarketModel`：sample metadata、admitted-tick 更新、root-owned detached capture。
- `model/intelligence`：不可變 detached indicator facts。
- `application/formal`：帶 generation 的不可變 Career 查詢結果。
- `GameSessionRuntime`：expected-generation read route。
- `docs/architecture/career-continuation-owner-inventory.md`：E3A owner 登記與 E3B restore 邊界。

## 驗收條件

1. 指標只有在 admitted tick 的價格有限且為正、計算成功、輸出有限且符合 calculator 定義的精確三元素 shape 時才是 `AVAILABLE`。
2. 可用樣本的來源 tick 等於目前 logical calculation tick；結果同時擷取目前 tick。
3. warm-up、calculator 缺失、無效價格、計算失敗／null／形狀錯誤／非有限輸出一律回 `UNAVAILABLE`，不得帶舊值或來源 tick。
4. 查詢在同一 root→model lifecycle critical section 驗證 expected generation，並擷取所有回傳欄位。
5. admitted tick 在推進 logical tick 後、任何可能中止的工作前，先將兩項 Career sample 重設為不可用；capture 遇到與目前 tick 不符的來源也要 fail closed 成不可用。
6. 查詢不得讀取 `getLastMacdHist()`／`getLastK()`；有效三元素輸出與 warm-up/null 結果下，NPC 內部 helper 維持相同 last-known cache 值與決策輸入。Career 非 null 結果若不是精確三元素，保留該 cache 前值、只讓該 Career sample 不可用，且另一指標可獨立發布；此 malformed-shape 路徑可能改變舊錯誤／錯誤 shape 路徑下的後續 NPC 輸入。Career direct scalar getter denial 依 ADR addendum，實作由 [E3A.7 getter denial child Phase](PHASE_3B_10_E3A_7_CAREER_LAST_KNOWN_INDICATOR_GETTER_DENIAL.md) 追蹤。
7. 指標計算後在同一 tick 發生的成交，不會改變或重新標記指標來源 tick。
8. 不可從舊 restore scalars 推導新 metadata。E3B 尚未保存可信 provenance 前，Career persistence 維持 fail closed。
9. Legacy/Sandbox 行為與既有 public/formal DTO 形狀不變。

## 測試策略與預期證據

- 聚焦案例：warm-up、有限有效值、MACD/K 獨立可用性、先前有樣本後遇到無結果、stale generation。
- `mvn -q '-Dtest=StockMarketModelCareerIndicatorSamplesAcceptanceTest' test`：3/3 通過。
- Maven 定向測試完成 production 與 test source compilation；另以 source inspection 核對價格有效性、tick-entry reset、capture fail-closed、generation/lifecycle lock route 與 persistence boundary。

## 目前結果

- 新增 `StockMarketModelCareerIndicatorSamplesAcceptanceTest`，三個窄範圍案例全數通過。
- 初始 Phase 實作只修改 acceptance test、owner inventory 與文件，沒有 production runtime、NPC、indicator algorithm、wire、save/load 或 UI 修改；其後 2026-11-13 corrective rework 的 runtime 變更見下節。
- 獨立 Reviewer：PASS，無未解 P0/P1；並指出 ADR 原先對相鄰 getter Phase 的狀態文字過期。已同步 ADR tracking 並完成文件 re-review。

## 驗收結果

1. **PASS** — 受控有限 MACD/K 結果在 admitted tick 後分別以 `AVAILABLE` 回傳；值與 shape guard 由測試和來源核對。
2. **PASS** — current tick、兩個 source tick 與 generation 相符；舊 generation 以 `STALE_SESSION_GENERATION` 拒絕。未執行並行 generation race 測試。
3. **PASS（有限動態證據）** — 真實 calculator warm-up 與成功後 MACD 回傳 null 均不帶值／source tick；同 tick 的 K 仍獨立可用。invalid price、計算例外、錯誤 shape、非有限輸出未動態注入；source guard 已核對。
4. **PASS（source + stale-generation 測試）** — Runtime 先驗 generation，再透過 root→model lifecycle route 一次擷取所有欄位。未另做並行鎖競態測試。
5. **PASS（source review）** — Career tick 推進後立即清除 sample；capture 對舊 source tick fail closed。沒有注入「指標計算前 tick 中止」的動態故障。
6. **PASS** — null 後 NPC helper 仍保留 last-known MACD 值；查詢 capture 讀 sample metadata，不呼叫 scalar getter。
7. **PASS（source/契約）** — `sourceTick` 定義為 indicator calculation tick；成交不改寫它。本次未製造同 tick 成交案例。
8. **PASS（source/架構邊界）** — 舊 restore scalars 不會生成 metadata；Career persistence 仍 fail closed，E3B continuation 尚未開啟。
9. **PASS（source + adjacent compatibility evidence）** — Legacy/Sandbox getter 與 DTO 路徑未修改；相鄰 getter Phase 有 Legacy/Sandbox 定向測試。本次未新增 sample-query 的 Legacy/Sandbox 動態測試。

## 風險

- NPC 內部 helper 有意保留 last-known 值，不得誤作新的 freshness contract；有效結果保持既有決策輸入。Malformed Career shape 不再更新該 cache，故舊有 throw／錯誤 shape 行為下的後續 NPC 輸入可能不同；Career public scalar getter 依 ADR addendum 拒絕。
- source tick 是指標計算 tick，不是成交 tick；同 tick 之後仍可能有成交。
- Invalid-price、indicator exception/invalid-shape/non-finite、tick-before-indicator abort、same-tick trade 與並行 generation race 尚未動態注入；相關 fail-closed 路徑由 source inspection 支持。Malformed Career shape 下的 NPC cache 保留及後續 NPC 輸入差異也只有 source 證據。
- 樣本尚未納入精確 Career continuation，存檔仍關閉。

## 回復方式

若完整回復本 Phase，移除 query/sample metadata、Career malformed-shape guard、facts、application snapshot、runtime route 與 owner inventory 登記，恢復原先 malformed-array 路徑；有效輸出的計算與 NPC last-known 行為應相同。保留獨立 ADR addendum 的 public-getter denial/helper migration；不得以舊 cache 取代新查詢。

## 未決問題

沒有阻擋實作的問題。本切片依採納的 GDD 衍生 ADR，不新增玩法數值或顯示決策。

## Corrective rework — Career malformed indicator shape isolation (2026-11-13)

- **Trigger:** source review found the non-null MACD/KDJ result was indexed for the NPC last-known cache before the Career sample shape checks. A malformed result could throw before the other Career indicator sample was published, even when that other result was valid.
- **Change:** the calculator contract returns exactly three values for both MACD (`[line, signal, histogram]`) and KDJ (`[K, D, J]`). On the Career route, update the NPC cache and publish a Career sample only when that indicator result has exactly three elements; malformed shape keeps its previous NPC last-known cache and publishes `UNAVAILABLE`, without preventing the other indicator from publishing independently. General/Legacy/Sandbox retain the original cache assignment path.
- **Scope:** no indicator algorithm or valid three-element result behavior changes. For malformed Career shapes, the previous cache is preserved and the other indicator can proceed; this may change subsequent NPC input compared with the earlier exception or wrong-shape path. General/Legacy/Sandbox, public DTO, UI, and persistence are unchanged. A three-element result with a non-finite target keeps its prior NPC cache handling.
- **Evidence:** production compile and focused source/diff checks passed. No malformed-array injection or tests were run; the Phase retains `DONE_WITH_RESIDUAL_RISK`.

## Implementer 邊界

只修改 sample metadata、不可變投影、expected-generation runtime route 與 owner inventory。2026-11-13 corrective rework 另允許只在 Career route 為既有 MACD/K last-known cache read 加上精確三元素 shape guard，並用相同精確 shape 規則決定 Career sample 可用性；有效三元素輸出下的 cache 值、cadence 與 NPC 決策保持不變。malformed Career shape 會保留先前 cache，故後續 NPC 輸入可能不同於舊錯誤／錯誤 shape 路徑；三元素但 target 非有限仍沿用既有 NPC cache 處理。不得改指標 cadence／演算法、其他 NPC 輸入、既有 record 形狀、Legacy／Sandbox 行為、UI、save schema 或 Career restore。若無法保留 current-tick freshness 或同鎖擷取，停止並重新開啟 ADR。
