# StockMainAction 文件索引

本目錄是 StockMainAction 的長期玩法、架構與桌面 UI 文件入口。它把「想要的遊戲」與「現在的程式」分開，讓後續企劃、工程與測試可以對同一套語言工作。

## 閱讀順序

1. docs/gdd/01-core-positioning.md 至 docs/gdd/08-desktop-ui-ux-information-architecture.md：八章正式 GDD。
2. docs/gdd/09-next-phase-gameplay-plan.md：本分支新增的下一階段玩法實作企劃與第一個垂直切片。
3. docs/architecture/current-state.md：以現有 Java 程式為證據的系統現況。
4. docs/architecture/gaps.md：GDD 與現況的差距、風險與遷移對照。
5. docs/architecture/target-architecture.md、domain-model.md、migration-plan.md：目標邊界、領域模型與分階段遷移。
6. docs/ui/UI-SPEC.md：目前 Swing 介面與目標資訊架構。
7. skills/：日後執行玩法、NPC、桌面 UI 與回歸檢查時應遵守的工作流程。

## 目錄責任

| 路徑 | 責任 |
|---|---|
| doc/ | 使用者提供的原始企劃輸入，保留原始檔名與內容 |
| docs/gdd/ | 正式玩法與產品設計來源；本階段匯入第一至第八章，另新增第九章 |
| docs/architecture/ | 目前架構事實、目標架構、領域模型、遷移與差距 |
| docs/architecture/decisions/ | 會影響長期實作的架構決策紀錄 |
| docs/ui/ | 由程式事實與 GDD 推導的 UI/UX 規格 |
| skills/ | 供 Codex 與團隊執行變更時使用的專案工作規範 |

## 本階段界線

本分支是初始化與玩法規格分支。本階段只新增或完善文件、Agent 規範與 Skill 規範，不修改既有遊戲邏輯、Swing UI 邏輯或 Java production code。所有尚未落地的設計都必須標示為目標、Gap 或待驗證事項。
