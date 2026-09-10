# Game Design Implementation Skill

## 用途

當需求來自 GDD，或會改變交易日、事件、資產、影響力、角色互動、Career、生涯或核心玩家循環時使用。

## 必讀資料

1. 對應的 docs/gdd/ 章節與 docs/gdd/09-next-phase-gameplay-plan.md。
2. docs/architecture/current-state.md、gaps.md、target-architecture.md。
3. 受影響類別、呼叫鏈、設定與測試。
4. docs/ui/UI-SPEC.md（若有 UI 變更）。

## 執行流程

### 1. 把設計變成可驗證規則

先寫出：

- 玩家要做的行為與看到的回饋。
- 系統狀態、生命週期、數值來源與失效條件。
- Career 與 Sandbox 的可見差異。
- 哪些是市場事實、哪些是推測、哪些是 Debug 真值。

### 2. 做現況與 Gap 對照

列出：

- 現有 owner、入口、呼叫鏈、資料來源和測試。
- GDD 與現況的差距 ID。
- 最小可重用核心與不可破壞的不變量。
- 不需要在本次變更處理的相鄰 Gap。

### 3. 先切垂直 slice

優先選擇能完整走完「觀察 → 判斷 → 意圖 → 風控 → OrderBook → 成交／未成交 → 歷史」的最小 slice。避免只加 UI 欄位、只加一個 enum 或只加未連線的資料類別。

### 4. 實作限制

- 價格只能由 OrderBook 實際成交更新。
- 玩家與 NPC 使用同一撮合、帳務、流動性、部分成交和滑價規則。
- 事件不直接設價；角色不直接改資金或持股。
- 企劃效果不能以永久 RPG buff 取代資產與市場反應。
- 新概念優先使用 adapter／facade／snapshot 接入，避免一次性重寫。

### 5. 驗證

至少驗證：

- 正常流程、拒絕、部分完成、取消、過期和錯誤分支。
- 固定 seed 或固定 Clock 的可重現性。
- 不變量與相關既有測試。
- Career/Sandbox projection 是否洩漏。
- 若改變架構責任，更新 architecture 與 Gap 文件。

## 交付格式

變更回報必須列出：

- 使用的 GDD 章節與 Gap ID。
- 受影響的類別與狀態 owner。
- 新增／修改的垂直 slice。
- 測試與實際結果。
- 尚未實作的目標、未驗證事項與剩餘風險。
