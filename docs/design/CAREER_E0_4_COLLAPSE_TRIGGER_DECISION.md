# Career E0-4 Collapse 觸發方式決策

## 狀態

`ADOPTED_OPTION_A`（2026-11-24）。使用者選定收盤後由玩家自願結束；此產品決定授權建立 lifecycle ADR addendum 與 E4.12 implementation，不授權啟用 Career save/load 或原生 UI。

## 已採納規則

- Career 淨資產嚴格低於 NT$100,000 是 Collapse 初值；等於 NT$100,000 不符合。
- Collapse 後保留舊 Career 的結算與研究資料，允許另建獨立 Career；新場次初始資金 NT$10,000,000、零持股，不繼承資產或永久加成。
- 20–30 個交易日是原型驗收里程碑，不是強制結束日。
- `CareerStorageCapability` 目前為 `UNSUPPORTED`；首版 in-memory Collapse 不代表跨程序保存。

## 已採納的觸發規則

Career 淨資產低於 NT$100,000 時，不會自動結束；玩家可在 `AFTER_MARKET` 呼叫結束命令。若玩家選擇繼續，既有 Career 可進入下一個交易日。`AFTER_MARKET` 只會在既有 E2 收盤流程完成後到達，因此沿用收盤撤銷當日 DAY 委託的結果，不另做提前撤單或第二次資產釋放。

觸發命令須在同一 root-owned admission 讀取完成收盤後的玩家帳戶與正式行情，僅在估值嚴格低於門檻時接受；等於門檻或資料無效時拒絕且不 latch Collapse。

其他候選方式保留作為被否決的方案：

| 選項 | 觸發方式 | 結果與代價 |
|---|---|---|
| A. 收盤後自願結束 | `AFTER_MARKET` 且玩家呼叫結束命令時，淨資產低於門檻才接受 | **已採納。**沿用 E2 已完成的 DAY 撤單與結算；跌破門檻後仍可繼續 Career。 |
| B. 收盤後自動判定 | 每次完成收盤後檢查淨資產；低於門檻自動結束 | 否決：不符合玩家自願選擇結束的決定。 |
| C. 盤中自動判定 | 每個已確認 tick（或成交後）檢查；低於門檻立即結束 | 否決：不符合收盤後觸發，且需定義盤中未成交委託收尾。 |

## 建議共通技術邊界

- 淨資產沿用正式玩家帳戶估值：`totalCash + totalStocks * currentPrice`，包含可用與凍結資產各一次；價格使用同一 root-owned command snapshot 的正式行情且必須為正、有限值。現有計算位於 `PlayerAccountSnapshot.toView(double)`。
- Collapse 是 Career gameplay 狀態，必須與 root 的 `ACTIVE/RETIRED/CLOSED` 技術生命週期分開。Collapsed root 保留同場次的唯讀結算、研究、歷史查詢，不可用 `close()` 取代。
- Collapse 後拒絕新 tick、委託、交易及進入下一日；新 Career 使用新的 `CareerId` 與 root，沿用既有初始資金與零持股建立路徑。
- 不新增 UI，不開啟 save/load；舊 Career 資料只在目前記憶體 root 存續期間可查。

## 建議首版

採用 **A. 收盤後自願結束**。正式 implementation 仍須先落實 ADR addendum，再實作 root-owned terminal gameplay latch 和獨立新 Career 建立路徑。
