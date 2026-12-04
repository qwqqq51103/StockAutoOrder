# Phase E3B.24-FILL-POSITION-RECEIPT：逐筆成交持股收據

## 狀態

`DONE_WITH_RESIDUAL_RISK`。實作已完成；production compile 通過；Terra Max 獨立複審與 P1 修正複審均為 PASS，P0/P1/P2/P3 = 0。依本次工作要求，未新增或執行 tests。

## Goal

修正多筆成交先整批結算、再逐筆 callback 時，各內建角色每次讀到批次末持股而錯算平均成本、實現損益或清倉重置的問題。

## Architecture Decision Reference

- `docs/architecture/adr-career-exact-continuation-e3b.md`，Addendum `E3B.24-FILL`。
- E3B.24 PersonalAI owner 與 E3B.21 15-slot Retail owner 保持各自邊界；不改 slot/schema。

## Dependencies

- 使用 `AccountSnapshot.totalStocks()`，即 available＋frozen 持股。
- 收據由 `AccountLedger` 在持有現有 settlement locks 時，依每筆 request 前後快照產生並依 request index 配對。
- 沿用 Career authorized settlement、批次原子提交及既有 callback 發布／fail-stop 路徑。

## In Scope

- `AccountLedger`：回傳 immutable、與 request index 對齊的逐筆買賣雙方總持倉前後值。
- `UserAccount`：保留舊 settlement 入口與失敗行為，將收據沿一般及 Career 受權 settlement 路徑交回 OrderBook。
- `OrderBook`：收據附至相同 index 的 `CommittedTrade`，覆蓋單筆、多筆與 FOK；維持 buyer → seller → transaction → listener 次序及鎖外 callback。
- `PersonalAI`、`RetailInvestorAI`、`MainForceStrategyWithOrderBook`：使用 receipt 更新均價、已實現損益與實際總持倉歸零重置。
- 同帳戶成交以 settlement 中相同 `AccountLedger` identity 識別，receipt 回報帳務實際不變的前後值；保留 BUY→SELL callback，但內建角色不得改均價、已實現損益或損益驅動的風險／冷卻狀態。不得呼叫 `onRealizedPnlDelta(0)`。保留 Retail `touchTradeStep()`、日誌／label 與 MainForce BUY 的目標價重算等既有非會計副作用；自訂 Trader 保留舊 hook。
- 自訂 Trader 保留舊 callback 相容路徑。

## Out of Scope

撮合價格與成交量、FOK 原子性、transaction journal／audit schema、Career admission／存檔、RNG、角色名冊、UI、save/load、其他未維護均價的角色。

## Affected Modules / Contracts

- `model/account/AccountLedger.java`
- `model/user/UserAccount.java`
- `model/core/OrderBook.java`
- `model/PersonalAI.java`
- `model/RetailInvestorAI.java`
- `model/MainForceStrategyWithOrderBook.java`
- settlement outcome 增加只供已提交 fill 使用的 immutable receipt 列表；舊 settlement 呼叫仍保留。
- 內建位置收據 callback seam；未知／未提交結果不提供可發布 receipt。

## Acceptance Criteria

1. 每個成功 settlement request 恰有一筆同 index receipt；錯位或不完整時 fail closed，不以成交 ID、價格或批次末 account state 推算。
2. 個別買入依該 fill 的 before/after 持股更新均價；個別賣出依既有均價處理 PnL；僅實際 after total position 為零時重置。
3. FOK 仍一次原子 settlement 後再發布；`NOT_COMMITTED`／`UNKNOWN` 不發布未知 receipt；已確認提交後沿用既有失敗處理。
4. 同帳戶成交前後均價、已實現損益及損益驅動風險狀態不變；Retail 不呼叫 `onRealizedPnlDelta(0)`。仍發布 BUY→SELL、交易紀錄及 listeners，並保留指定非會計逐筆效果；與一般成交混批時仍按原 request 順序處理。
5. Career、Legacy、Sandbox 發布次序不變；沒有新 receipt 的自訂 `Trader` 繼續走舊 hooks。
6. 不改 journal/schema、存檔、RNG、Career admission、slot coverage、價格或 UI。

## Verification / Expected Evidence

- **Production compile:** `mvn -q -DskipTests compile` passed after implementation and after the self-trade P1 correction.
- **Source review:** settlement request index is validated against `CommittedTrade`; unknown/not-committed outcomes carry no receipts; FOK remains an atomic batch; callback order and lock boundary remain unchanged; built-in actor transitions consume the per-fill receipt.
- **Independent review:** Terra Max review and re-review found no unresolved P0–P3. The initial self-trade P1 was fixed by preserving callbacks but suppressing position/PnL accounting for exact same-account fills.
- **Not run:** no tests. Multi-fill, FOK, self-trade, and mixed-batch runtime paths remain dynamically unverified.

## Risks

已提交後 callback 失敗造成 actor 狀態中斷；批次外部寫入與 callback 間的競態。多 fill、FOK、自成交及混批的 runtime 行為尚未動態驗證。

## Rollback

移除逐筆 receipt 建立、傳遞與 receipt-aware dispatch，回到舊 callback；保留現有 available＋frozen 總持倉定義，不回退其他 Phase 或使用者 dirty work。

## Open Questions

無玩法參數待決。若實作發現必須改 callback 順序、鎖序或 Career admission，停止並重開 ADR。

## Implementer Boundary

只修改上述帳務 settlement、OrderBook 成交傳遞與三個內建角色回呼；不得擴及 UI、存檔或其他玩法 Phase。
