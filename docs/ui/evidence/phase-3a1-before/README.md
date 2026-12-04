# Phase 3A.1 Before Visual Evidence

## Result

`VISUAL_EVIDENCE_UNAVAILABLE`

本次確實執行了正式 Java desktop entry point，但目前工作階段沒有可供 CUA
擷取的原生 Swing 視窗，因此沒有產生或冒充任何 before screenshot。

## Audit record

- 啟動類別：`StockMainAction.StockMarketSimulation`
- 啟動設定：`java.awt.headless=false`
- classpath：`StockMainAction/target/phase3a1-classpath.txt`
- 執行結果：Java process 成功存活，市場 tick log 持續產生。
- 可視化結果：CUA `getState()` 沒有 native app/window；但 Java process 曾取得非零
  `MainWindowHandle` `4591636` 與標題 `股票市場模擬 (MVC版)`，表示視窗已建立，只是
  沒有被 CUA native app inventory 暴露。
- 第一次啟動的 stderr 發現 OHLC renderer `ClassCastException`；這是修改前的實際
  啟動證據，已在 implementation 中修正，並由 after 端的 offscreen regression 與第二次
  啟動 log 驗證。

## 未取得的畫面

以下項目全部標記為 `UNAVAILABLE`：

- whole application window
- Formal Trading tab
- chart + order book
- order entry
- lower tabs
- smaller resized window
- larger resized window
- 1280×720、1440×900、1920×1080 實際 rendered evidence

因此本階段不得將 desktop visual acceptance 宣告為 PASS；只能以 automated
UI／lifecycle evidence 支撐後續人工視覺驗收。
