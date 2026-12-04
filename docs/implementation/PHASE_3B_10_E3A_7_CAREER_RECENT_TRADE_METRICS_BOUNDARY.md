# Phase 3B.10E3A.7：Career recent trade metrics query boundary

## 狀態

`DONE_WITH_RESIDUAL_RISK`。程式變更、production compile、窄 caller/source check 與獨立 Reviewer 已完成；dynamic Career denial、NPC 決策 parity 與非 Career virtual-dispatch parity 未驗證。Career persistence、正式啟動、typed player metrics 與 UI 均維持未開放。

## Goal

讓一般 Career 呼叫端不能直接讀取缺少 availability／coverage 語義的 TPS、VPS 與成交方向 scalar，同時保留可信 NPC 原有計算與決策輸入。

## In Scope

- `StockMarketModel.getRecentTPS(int)`、`getRecentVPS(int)`、`getRecentTickImbalance(int)` 在任何 journal／clock 讀取及既有 `try/catch` 前拒絕固定 Career information route。
- 為可信決策來源新增 package-private、model-owned helper；Career 走私有計算，其他 session origin 委派原 public virtual getter。
- 遷移 MainForce 四處、RetailInvestorAI 四處與 StockMarketModel 內 Black Shark pre-decision Belief observation 一處呼叫。
- 更新 E3A.7 ADR、owner／mutation inventory、Gap 與本 Phase evidence。

## Out of Scope

- 新增玩家可見 Career 指標 DTO，或決定公開 TPS／VPS／imbalance 的時間基準、窗口、coverage／availability 語義。
- 把所有 aggregate 窗口限制為 64 筆、靜默截斷 `n`，或合併原本分開的 journal reads。
- 修改 MainView、原生 UI、撮合、RNG、Career persistence／restore／publish 或 E4。

## Architecture Decision Reference

- [ADR：E3A.7 Career raw-information boundary](../architecture/adr-career-information-boundary-e3a7.md)
- [Career continuation owner／mutation inventory](../architecture/career-continuation-owner-inventory.md)
- Architect 2026-11-14 子決策：公開成交與方向統計仍屬已核准資料類別；primitive getter 目前沒有可用狀態／涵蓋範圍，且現有 typed trade facts 不含 TPS／VPS 所需時間資料，因此暫時拒絕一般 Career 底層呼叫。這不把 tape 的 64 筆限制擴大到所有 aggregate。

## Dependencies

- E1、E2 與既有 E3A mutation admission。
- 已採納 E3A.7 資訊規則與 `PublicMarketTradeFacts`／`PublicMarketFactFrame`。
- 不需要新的產品數值決策。未來玩家可見指標須另定 generation-bound typed contract。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `StockMainAction/src/main/java/StockMainAction/model/MainForceStrategyWithOrderBook.java`
- `StockMainAction/src/main/java/StockMainAction/model/RetailInvestorAI.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`

## Acceptance Criteria

1. 三個 public getter 的 Career guard 位於 journal／clock 讀取及 `try/catch` 前，來源拒絕不會被轉為 `0`。
2. MainForce、RetailInvestorAI、Black Shark pre-decision 三類可信使用者均改走 model-internal helper；原 sample count、分開讀取時點、clock 與 catch 邊界未改。
3. GENERAL／Legacy／Sandbox／detached RESTORING internal helper 委派既有 public virtual getter；非 Career API 與計算保持原路徑。
4. MainView、Career UI 與 public fact schema 均未修改；本 Phase 不宣稱 Career player metrics 已可查詢。
5. Career save／load／restore／publish 保持 fail closed；本 Phase 不代表 E3A AC5 或 E3A.7 Gate A/B 完成。

## Test Strategy

- 窄 source／callsite scan 確認三個 guard 的順序與九個可信 caller 全部遷移，且沒有合併指標讀取。
- 執行 Maven production compile 與 `git diff --check`。
- 依「不要過度驗證」限制，不新增或執行測試；dynamic Career rejection、NPC 行為 parity 與非 Career override parity 保留為 residual risk。

## Expected Evidence

- 三個 public guard 在任何 `TransactionJournal`／clock access 和 `try/catch` 前。
- 兩個內部 helper 只由核准 model/NPC caller 使用，其他 origin 呼叫原 virtual getter。
- 生產呼叫點掃描與 compile／diff-check 結果。
- 獨立 Reviewer 對 diff、資訊邊界、呼叫次序及 Legacy／Sandbox 風險完成審查。

## Risks

- 不明 Career caller 對 public getters 的既有呼叫會改為明確拒絕；Career 尚無正式 UI consumer。
- 未來 Career player query 仍需決定速率 clock、樣本窗口、空樣本／來源失敗與 coverage。
- 不能把 64 筆 tape 上限解讀為所有 public aggregate 的上限。

## Rollback

同時回退三個 public guard、兩個內部 helper 與九個可信 caller 遷移；Career persistence 繼續 fail closed，並將此 query family 標回 pending。

## Open Questions

- 無阻擋本 Phase 的問題。
- Career player-facing TPS／VPS／imbalance typed query 留待未來產品與架構決策。

## Implementer Boundary

- 僅修改上述三個 Java 檔與本 Phase 所列文件。
- 不改公開 fact schema、journal retention、交易撮合、tick/RNG、persistence 或 UI。
- 不以 `recentTradeFlowMetricsForStrategy()` 取代逐項 getter，以免改變讀取時點、時鐘呼叫及交易決策輸入。

## Implementation Evidence

- AC1：三個 public getter 的 Career guard 位於 calculation helper 前；helper 內的 journal／clock 讀取及既有 exception-to-zero catch 因此不會吞掉 Career 拒絕。
- AC2：source scan 確認 MainForce 4 次、RetailInvestorAI 4 次、Black Shark pre-decision 1 次均改用 actor helper；每次 `n=40`／`n=20`、分開讀取、原有 clock 與 catch 未改。
- AC3：Actor helper 在固定 Career route 呼叫 model-private calculation；其他 origin 委派原 public getter，保留原 virtual dispatch source path。
- AC4／AC5：MainView、public fact DTO/schema、Career persistence／restore／publish gate 未修改。
- `mvn -q -DskipTests compile` 通過；production source callsite scan 符合預期；`git diff --check` exit code 0，無 whitespace error（Git 對既有混合 CRLF/LF 檔案輸出 autocrlf 提示）。
- Independent Reviewer PASS，未發現 P0–P3。後續核對確認本 Phase 沒有 Terra Max 模型要求；專案規範中的 Terra Max 限於 E2 訂單／資產及 E3 帳務／持久化 scope。
- 未新增或執行測試。直接 Career 拒絕、NPC 決策相等性與 General／Legacy／Sandbox／RESTORING runtime override parity 為 residual risk。
