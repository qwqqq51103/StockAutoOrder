# Phase 3B.7B — 玩家五檔掛單曝露實作紀錄

## Phase 狀態

- Phase ID：`3B.7B`
- 狀態：後端實作完成，定向測試通過；獨立 Reviewer 通過，無未解 P0／P1。
- Architecture Decision：[ADR：玩家五檔掛單曝露](../architecture/adr-player-orderbook-exposure-3b7b.md)
- UI：沒有修改 Swing；正式畫面操作及原生驗收依使用者要求留到最後。

## 實作結果

- `FormalTradingQueryFacade.playerOrderBookExposure(expectedGeneration)` 在既有 runtime/model lifecycle boundary 內取得目前場次的買賣單快照及玩家身份；舊 generation 依既有 stale-session contract 拒絕。
- `PlayerOrderBookExposureProjector` 依每側的精確價格分檔，買盤降序、賣盤升序，各回傳最多五個不同價位。每檔以 `long`／`Math.addExact` 計算全市場及目前 `PersonalAI` 的剩餘量；部分成交僅計剩餘量。
- `PlayerOrderBookExposureSnapshot` 只包含 generation、tick、價位、剩餘數量及由兩個數量衍生的比例；清單 immutable，不帶 live model、order、trader 或 account reference。空側回傳空清單。
- 曝露是玩家私有的即時掛單資料，不代表市場已辨識玩家、訂單必然成交、實際價格衝擊或 NPC Attention。沒有新增歷史狀態、Persistence、研究證據、NPC input 或 UI。
- 買賣兩側分別呼叫 OrderBook snapshot；沒有宣稱跨側原子一致性。preview-only facade 沒有 live OrderBook，呼叫此 query 會明確拒絕。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| 1. expected generation 與 stale 拒絕 | PASS | `PlayerOrderBookExposureQueryTest` 驗證目前 generation 可查、舊 generation 回傳 `STALE_SESSION_GENERATION`。 |
| 2. 前五個不同價位、合併與排序 | PASS | `PlayerOrderBookExposureProjectorTest` 驗證同價合併、買賣排序及只保留前五個不同價格。 |
| 3. remaining volume 與部分成交 | PASS | query 測試透過 OrderBook FOK 成交部分沖掉玩家掛單，核對剩餘玩家量 `4`、該檔總量 `9` 及比例 `4/9`。 |
| 4. 玩家只按 object identity 歸屬 | PASS | projector 測試同價加入另一位 Trader 的委託，驗證僅目前玩家委託計入分子。 |
| 5. 五檔外及空側 | PASS | projector 測試第六個買價位遭排除，另驗證空側回傳空清單。 |
| 6. 無效來源及溢位 fail closed | PASS（source） | projector 對側別、狀態、型別、價格、剩餘量及 owner 作 fail-closed 驗證；數量以 `Math.addExact` 累加。自然 Order 建構器不允許建立部分無效欄位，本次未注入偽造 live order 或不可實際配置的 long 溢位 fixture。 |
| 7. DTO detached／immutable | PASS | DTO 僅含 primitive、enum 與 immutable level lists；測試檢查 projection 欄位未包含 live core reference，並嘗試清空 query 回傳清單確認拒絕。 |
| 8. 無副作用 | PASS | query 測試比較前後 tick、玩家 AccountSnapshot、成交筆數與委託簿簽章。 |
| 9. 不宣稱跨側原子快照或 NPC attribution | PASS | facade Javadoc、ADR 與本報告明列限制；未修改 ActorObservation／NPC call path。 |
| 10. UI／Persistence 不變 | PASS | 本 Phase 修改清單只有 application/formal、定向測試與文件；未修改 Swing、snapshot、codec 或 repository。 |

## 驗證

只執行直接受影響的兩個測試類別：

```text
mvn -q "-Dtest=PlayerOrderBookExposureProjectorTest,PlayerOrderBookExposureQueryTest" test
Tests run: 6, Failures: 0, Errors: 0, Skipped: 0
```

第一次整合測試使用一般 limit sell，錯誤假設其送入後會立即撮合；該 API 只接受並掛入委託簿。測試夾具改用既有 FOK sell 撮合路徑後通過。DTO 欄位檢查也以完整 core 類別名稱避免將安全的 `OrderSide` enum 誤判為 live `Order`。沒有因測試夾具問題修改交易 production code。

沒有執行全專案 Maven suite、長跑、replay、UI 測試或原生視窗驗收。

## 殘餘風險與 Rollback

- 買賣側 snapshot 各自取得 engine lock；若有直接繞過 model lifecycle 的外部 OrderBook 呼叫，兩側不保證同一瞬間。
- 此後端 query 尚無正式畫面入口，玩家目前不能透過 Swing 操作檢視；UI 留到最後處理。
- Rollback：移除 `PlayerOrderBookExposureSnapshot`、`PlayerOrderBookExposureProjector`、facade query method、兩個測試類別與本 Phase 文件／Gap 段落；沒有資料遷移。

## Reviewer Gate

獨立 Reviewer 完成 Phase scope、ADR、generation／lifecycle、order ownership、aggregation、DTO 邊界與測試 evidence 審查，未發現 P0／P1；Engineering Gate **PASS**。Reviewer 指出的 P3 文件測試清單／審查狀態不一致已修正並完成文件範圍 re-review，未重跑程式測試。
