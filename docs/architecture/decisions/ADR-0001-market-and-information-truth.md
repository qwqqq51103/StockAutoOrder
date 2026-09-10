# ADR-0001：市場真相、有限資訊與漸進遷移

## 狀態

已採用，作為 GDD 初始化階段的架構基準。

## 背景

現有專案已經有可執行的 Java Swing 市場、OrderBook、帳務、AI 和事件，但 GDD 要求更長期的 Career 世界、具名角色、有限資訊、玩家假設與湧現故事。若直接重寫，會破壞已存在的撮合與帳務測試；若直接在現有類別上堆欄位，則會把 NPC 真值、UI 情報與舊競賽邏輯混在一起。

## 決定

1. OrderBook 的實際成交是正式市場價格變化的唯一來源。
2. UserAccount/AccountLedger 是資金與持股的唯一可寫來源。
3. Event 只描述世界條件；News 描述角色收到的訊息；兩者都不能直接設定價格。
4. Career 使用有限資訊 projection；Sandbox/Debug 使用獨立 true-state projection。
5. 新的 MarketAgent、Goal、Belief、Memory、Relationship、Influence、Attention、Career 等概念採 adapter／facade／snapshot 漸進導入。
6. 每個階段先驗證一個可玩的垂直切片，再擴大人口、事件、跨日與 UI。

## 不採用的替代方案

- 用腳本直接把價格改成事件結果：會摧毀玩家推理與市場因果。
- 讓所有 NPC 讀取相同的全局真值：會失去角色誤判與資訊差。
- 一次性重寫 OrderBook、帳務與所有 AI：回歸風險高，且無法定位設計問題。
- 以排行榜或永久技能作為長期成長主體：偏離 GDD 的資產、研究與影響力成長。

## 後果

正面：

- 既有撮合與帳務可以持續作為可靠核心。
- 新玩法可以逐步驗證，且 Career/Sandbox 的資訊邊界可測試。
- 企劃可以先定義角色、證據、事件和世界規則，再由工程接入。

成本：

- 一段時間內會同時存在 legacy AI、legacy event effect 和新的 domain projection。
- 必須維護 adapter 與明確的 single source of truth。
- 新 UI 需要額外 ViewModel，不能直接把既有 AI 欄位顯示出去。

## 驗證要求

- OrderBook/AccountLedger 的撮合、凍結、結算、部分成交與不可裸空測試持續通過。
- Event/News 測試證明沒有直接價格旁路，且角色可有不同解讀。
- Career projection 不包含 NPC 真值；Sandbox projection 可用固定 seed 檢查真值。
- save/load、歷史與玩家假設能在跨日後保留且可追溯。
