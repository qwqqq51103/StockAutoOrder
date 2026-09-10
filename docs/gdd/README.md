# 正式 GDD 來源

本目錄是 StockMainAction 的玩法與產品設計正式來源。

第一至第八章由 C:\Users\chiat\Desktop\自動掛單版本\doc\ 的八個企劃文件匯入，原始文件仍完整保留在 doc/。匯入時只重新命名為穩定的英文檔名，沒有在本分支改寫章節內容。

## 章節

| 章節 | 文件 | 主要問題 |
|---|---|---|
| 01 | 01-core-positioning.md | 核心幻想、遊戲定位與核心循環 |
| 02 | 02-world-and-trading-day.md | 持續世界、交易日階段與跨日狀態 |
| 03 | 03-npc-market-roles.md | NPC 身分、個性、目標、信念、記憶與關係 |
| 04 | 04-player-information-and-inference.md | 有限資訊、情報層級、玩家假設與研究 |
| 05 | 05-player-trading-assets-and-influence.md | 真實撮合、資產成長、影響力與被觀察程度 |
| 06 | 06-events-news-and-market-stories.md | 事件、新聞、預期差與湧現式市場故事 |
| 07 | 07-career-long-term-world.md | Career、生涯、世界演化與跨日保存 |
| 08 | 08-desktop-ui-ux-information-architecture.md | 桌面交易終端式 UI 與資訊架構 |
| 09 | 09-next-phase-gameplay-plan.md | 本分支新增的下一階段玩法垂直切片 |

## 使用規則

- 玩法需求先引用章節與段落，再轉成工程任務。
- GDD 描述的是目標設計，不代表現有程式已經完成。
- 與程式現況不一致的內容要記到 docs/architecture/gaps.md。
- 第九章是整合與執行順序提案，不能取代第一至第八章的原始設計意圖。
