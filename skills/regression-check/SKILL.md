# Regression Check Skill

## 用途

當完成市場核心、帳務、NPC、事件、Career、持久化、玩家影響力、UI 資訊架構或其他跨模組變更後使用。它用來判斷「改動是否仍符合玩法和技術不變量」，不是只看編譯是否成功。

## 檢查順序

### 1. 差異與範圍

- 檢查 Git diff，確認沒有修改未授權的 Java、target、logs 或 lib。
- 對照 GDD 章節、Gap ID、architecture 文件與本次實作範圍。
- 確認 legacy adapter、single source of truth 和向後相容策略。

### 2. 市場與帳務

- 限價、價格時間優先、FOK、市價、部分成交與取消。
- 買方現金、賣方持股、凍結／釋放／結算。
- 不可裸空、不可負庫存、不可負資金。
- 市價單滑價上限、深度消耗、成交價與交易紀錄。
- 任何價格改變都可追溯至 OrderBook 實際成交。

### 3. NPC 與資訊

- Goal、Strategy、OrderIntent 沒有混成單一方向按鈕。
- NPC 受資源、流動性、風險與自身觀察限制。
- NPC 不知道另一角色私有 Goal、Portfolio、Memory、未送出 Order 或未來 Event。
- 不同角色可以誤判、虧損、反應不同、改變或撤回策略。
- 玩家假設是可反駁研究，不被系統偷偷判成正確答案。

### 4. 事件與世界

- Event 與 News 分離。
- Event 只改變環境／資訊／角色決策，不直接設價。
- 新聞可延遲、失真、被忽略或被證偽。
- Pump、Dump、Shakeout、Bull Trap、Panic 是結果／故事標籤，不是固定價格腳本。
- 跨日事件、持倉、角色記憶和歷史沒有被意外重置。

### 5. Career／Sandbox

- Career 不含 true Goal、Strategy、Belief、Memory、Relationship、Portfolio 或 Debug 控制。
- Sandbox 的手動事件、Phase、真值與 replay 不污染 Career save。
- save/load 後版本、seed、日期、玩家、NPC、市場、事件、新聞、研究和假設一致。

### 6. UI 與效能

- P0：價格／K 線、五檔、Tape、玩家部位／下單、角色與 Intelligence 可用。
- Career/Sandbox projection 不越權。
- EDT、更新節流、SplitPane、最小尺寸、滾動、空值／過期狀態正常。
- 長時間執行不讓 history、pending queue、log 或 UI component 無限成長。

## 驗證方式

依風險執行最小但足夠的證據：

- 相關 JUnit／Surefire 測試。
- 固定 seed 的 deterministic／soak／concurrency 測試。
- Maven compile/test（若本次改動涉及 Java）。
- Swing 變更的手動啟動與尺寸檢查。
- 文件或資料模型變更的 schema／save-load round trip。

如果某項無法驗證，要明確列出原因、替代證據與剩餘風險；不能以「編譯成功」代替玩法驗收。

## 交付格式

最後回報：

- 通過／未通過的檢查項。
- 實際執行的測試與結果。
- 未驗證事項。
- 需要後續處理的 Gap、回歸風險和建議下一步。
