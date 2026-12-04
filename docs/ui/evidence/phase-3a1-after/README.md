# Phase 3A.1 After Visual Evidence

## Result

`VISUAL_EVIDENCE_UNAVAILABLE`

本次執行環境仍無法把原生 Swing 視窗交給 CUA 擷取，所以沒有產生或冒充
after screenshot。產品化修改已通過 automated compile、targeted UI tests 與
full Maven regression，但 rendered desktop acceptance 必須由能擷取原生桌面視窗
的環境完成。

## Automated evidence completed

- OHLC／volume dataset 由 immutable `CandleView` 投影建立。
- 正式畫面使用 chart／order book／order entry／bottom tabs 的產品化 layout。
- formatter、OHLC projection、private cognition exclusion、generation command
  guard 與 repeated rebind 有自動化證據。
- OHLC detached dataset 實際繪製到 `BufferedImage` 的 renderer regression：`2 tests,
  0 failures, 0 errors, 0 skipped`。
- 第二次 Java desktop launch 取得 `MainWindowHandle=18090466`、標題
  `股票市場模擬 (MVC版)`，啟動 log `UI_RENDER_EXCEPTIONS=0`。
- full Maven regression：`580 tests, 0 failures, 0 errors, 2 skipped`。

## 未取得的畫面

`whole window`、`Formal Trading tab`、`chart/order book`、`order entry`、`lower tabs`、
`1280×720`、`1440×900` 與 `1920×1080` 均為 `UNAVAILABLE`。本 README 是環境限制
紀錄，不是視覺 PASS 證據；Computer Use 可以觀察啟動 metadata，但目前不能操作／擷取
原生 Swing 視窗。
