# Phase 3B.8E.0：匿名公開市場痕跡接縫 — Implementation Report

## 結果

Phase 3B.8E.0 AC1–6 全數 PASS。此 Phase 建立 G-06 的匿名資料來源，不包含玩家歸因、Attention 或會改變 NPC 決策的狀態。

## Acceptance Criteria

| AC | 結果 | 證據 |
|---|---|---|
| AC1 成功活動才記錄 | PASS | 限價接受、取消及已結算成交在 OrderBook 轉移成功後記錄；失敗 FOK／零成交不產生 trace。`PublicMarketActivityJournalTest` 覆蓋拒單、撤單失敗、FOK 與市價案例。 |
| AC2 tick 與順序 | PASS | 順序由 engine lock 下的 OrderBook-local sequence 決定；sequence slot 在 commit 前準備，logical tick 在狀態轉移成功後取樣。FOK batch 測試確認 commit 時 tick 4、5 會分別保留。 |
| AC3 匿名欄位 | PASS | 公開 event/frame 僅含 tick、sequence、enum、price、quantity 與 completeness metadata；反射測試確認 event 不含 `Order`、`Trader`、`UserAccount` 或 `String` 欄位。 |
| AC4 不完整歷史可辨識 | PASS | 256 筆 ring overflow 有 drop metadata；restore history lower bound 讓 tick 49 回報 incomplete、tick 50 回報 complete。失效 event／sequence 也 fail closed。 |
| AC5 actor-local observation | PASS | Frame 僅接入老王既有決策前 observation；舊 constructors 預設空 frame，copy methods 保留 frame；既有 extractor 不消費新欄位。 |
| AC6 不改交易／續存語義 | PASS | 定向 OrderBook accounting/in-out 測試通過；未修改 persistence DTO、schema 或 fingerprint，既有 public V2 fail-closed gate 保留。 |

## 修改範圍

- 新增 `PublicMarketActivityEvent`、`PublicMarketActivityFrame`、`PublicMarketActivityJournal` 與 `PublicMarketActivityJournalTest`。
- 在 `OrderBook` 成功接受、取消、一般成交與 FOK 成交路徑準備／提交匿名 journal entries；frame snapshot 轉出 immutable public event。
- 在 `ActorObservation` 保留匿名 frame，並由 `StockMarketModel` 僅傳入老王既有 observation；detached restore 設定 journal 的 earliest complete tick。
- 新增本報告，並更新 G-06 ADR、Phase spec 與 `gaps.md` §2.38。

工作樹在本 Phase 前已包含大量 dirty/untracked 變更；此清單只歸屬本 Phase 追加的局部功能，不代表其他變更已審查或驗收。

## 驗證

執行於 `StockMainAction/`：

```text
mvn -q "-Dtest=PublicMarketActivityJournalTest,ObservationBoundaryTest,OrderBookAccountingTest,OrderBookInOutTest" test
```

結果：`25/25` tests passed，0 failures、0 errors、0 skipped。定向 `git diff --check` 通過；Git 顯示既有 `OrderBook.java` 的 CRLF 轉換提醒，工作樹原行尾已保留。

Terra Max Reviewer 首輪發現 2 項 P2（restore completeness 下界、settlement 後配置風險）；修正後複審發現並協助關閉 prepare-time tick race。最終 Reviewer Gate：**PASS，無未解 P0／P1／P2**。Reviewer 未重跑測試，依本報告所列 evidence 審查。

## 尚未驗證與 Residual Risk

- 未跑完整 Maven suite、long-run soak、正式 V2 disk save/load、Swing UI 或 native UI 驗收。
- OrderBook journal sequence 達 `Long.MAX_VALUE` 的耗盡分支沒有直接測試。
- 目前只做定向測試，沒有壓測 direct OrderBook mutation 與 model tick 並行；commit-time tick 由局部 batch 測試及 source review 證明。
- frame snapshot 需建立 detached immutable projection；若 observation snapshot 的記憶體配置失敗，只會使該次觀察失敗，不會改變已提交交易。
- G-06 attribution、candidate window、Attention 數值／衰減、決策效果、continuation/save gate 仍未完成。正式 V2 save/load/publish 仍須等待 D2.3。
- 原生 UI 驗收依使用者指示保留到玩法階段完成後。

## Rollback

移除新增 event/frame/journal、OrderBook 記錄點、ActorObservation 欄位與老王 observation wiring、restore history lower-bound 呼叫及對應定向測試／文件即可。不得移除既有 persistence fail-closed gate 或回退本 Phase 以外的 dirty work。
