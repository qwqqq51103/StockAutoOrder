# Phase 3B.10 E3B.36J.2：Career OrderBook Quote/Depth History Owner

**Phase ID：** `PHASE_3B_10_E3B_36J_2_CAREER_ORDERBOOK_QUOTE_DEPTH_HISTORY_OWNER`  
**狀態：** `DONE_WITH_RESIDUAL_RISK`（2026-11-23）。  
**Architecture Decision：** [E3B exact-continuation ADR — E3B.36J.2 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b36j2-career-orderbook-quote-depth-history-owner)

## Goal

在 trusted fresh Career 中，保存每次已確認外層 OrderBook mutation 完成後的匿名 quote/depth 狀態，使 tick 間變化可重建；失敗或提交結果不明時，凍結後續 Career 狀態變更。

## In Scope

- 由 36J.1 trusted root 安裝後，建立 quote/depth baseline 與 append-only owner。
- 在同一外層 engine-lock mutation 完成後保存該次最終公開五檔，不保留內部撮合中間態。
- 覆蓋接受、取消、一般撮合、市價成交、FOK 整批與 DAY-close 撤單。
- 記錄穩定 owner identity、單調 owner sequence、lifecycle stamp、操作種類、實際相關 36J.1 activity sequence 範圍及匿名 quote/depth facts。
- 提供同 root/model/book admission 下的 detached snapshot；失敗併入既有 36J.1 root first-side-effect gate。

## Out of Scope

- 玩家或 NPC 實際觀察、G-06 consumed-frame links、研究引用、60-logical-tick summary、bootstrap no-gap、all-owner reconciliation、save/load/restore、Career storage、玩法數值或 UI。
- Legacy、Sandbox 與一般模式的新增歷史或既有行為改變。

## Dependencies

- E3B.36I trusted root/model lifecycle admission 與 capture permit。
- E3B.36J.1 activity owner、lifecycle stamp、source sequence、root failure gate。
- 已採納最近 30 個交易日詳細保留、較早合資格 quote/depth 每 60 logical ticks 摘要及全檔 128 MiB／256 MiB 上限。此切片不執行摘要或 eviction，也不設定每 owner 配額。

## Affected Modules／Files／Contracts

- `model/core/OrderBook.java`：外層鎖完成邊界、預留／提交、capture 與 failure latch。
- `model/core/CareerOrderBookPublicActivityHistoryOwner.java` 與 detached snapshot：共用 activity sequence/failure admission。
- 新增 quote/depth owner、snapshot DTO 與 model-scoped quote/depth projector route。
- `model/StockMarketModel.java`、`persistence/session/GameSessionRuntime.java`：trusted install/capture route 共用 36J.1 admission。
- 本 Phase、E3B ADR、`gaps.md`、owner inventory、GDD 09 與 E1–E4 index。

## Acceptance Criteria

1. **Trusted baseline and identity**
   - 僅 fresh trusted Career 可安裝；baseline 與 36J.1 activity high-water 在 root → model → OrderBook admission 下同時取得。
   - Coverage 為 install-after prefix，不回填 bootstrap；producer identity 為 CareerId、generation、`CAREER_PUBLIC_MARKET_QUOTE_DEPTH`、`ORDER_BOOK:PRIMARY`。
2. **Post-mutation facts**
   - 每一個已確認外層 book mutation 產生一筆 owner event，保存匿名雙邊最多五檔、可用性、價格／剩餘量／筆數及 tick size。
   - 同一 engine lock 內逐筆成交、FOK 中間步驟、配對單邊改動、預備／回滾不形成獨立快照；FOK 在全部簿更新後只記最終狀態。
   - 不因 facts 相同而去重；同 tick 多筆保留；不聲稱任何角色已觀察該狀態。
3. **Exact activity linkage**
   - 每筆事件關聯同一外層操作內確定提交的連續 36J.1 activity sequence 範圍與 event kinds。不得事後掃描 bounded journal 或猜測來源。
   - source/book 未提交不記錄；source/book 已提交但 snapshot 結果不明時 owner 進入 sticky `IN_DOUBT`。
4. **Failure and capture**
   - 在 source mutation 前預留 quote/depth append 容量及 checked sequence；無法預留則在 source/book side effect 前拒絕。
   - owner failure 在 engine lock 釋放前接到既有 exact-book/model failure authority，設定 36J.1 shared gate。既有已提交交易 publication 與 close outcome 語義保持不變，不回滾帳務或簿。
   - detached capture 驗證 generation、baseline、owner/source high-water、pending、frozen 與 `IN_DOUBT`，前後一致才成功；不得宣稱此 owner 已進入 36I all-owner cut。
5. **Compatibility**
   - 只為 fresh trusted Career 安裝；bounded public activity frame、Legacy、Sandbox、V1/V2 persistence wire 與 UI 不變。
6. **Verification**
   - 依使用者要求只做 production compile 及獨立窄幅 source review；不新增或執行測試。Review 檢查所有 source mutation branches、外層 engine-lock boundary、FOK、多筆撮合、隱私、鎖序與 fail-closed。

## Expected Evidence

- source mutation branches 與 outermost lock-finalization crosswalk。
- trusted baseline/install/capture routes、immutable detached snapshot、exact 36J.1 sequence linkage。
- production compile 與獨立窄幅 source review 結果。

## Risks

- append-only 記憶體、30 日容量與全檔存檔預算尚未由此 Phase 動態量測。
- allocation/failure injection、執行時鎖交錯與多日 runtime 仍未驗證。
- Book quote/depth snapshot 是 engine operation 最終可公開投影，不表示 player/NPC 已觀察。

## Rollback

停止建立新的 trusted Career；既有 root 結束後移除 owner/hook。不得回滾已提交帳務、委託簿或 36J.1 activity。Rollback 後不宣稱 tick-between quote/depth 完整。

## Open Questions／Stop Conditions

無待使用者產品決策。若無法界定 outermost committed mutation、source sequence 範圍、projector 等價、安裝 baseline 或 publication/failure 順序，停止受影響分支並重開 ADR；不得以事後 bounded scan 或最後一筆快照補缺口。

## Implementer Boundary

僅實作 fresh trusted Career 的 quote/depth history owner、source link、外層操作完成 hook、failure gate 與 detached capture；不進入 36J.3、36K、storage 或 UI。

## Implementation Result（2026-11-23）

- **AC1–2：PASS。** Trusted install 建立 baseline quote price 與匿名五檔；outermost engine-lock hook 每個已確認操作保存最終狀態，同 tick 重複值保留。FOK／一般多筆撮合逐筆核對已提交 trade events 與完成簿更新，只有全批完成才 append。
- **AC3–4：PASS。** Snapshot 記錄連續 36J.1 activity sequence 範圍與 kinds；append capacity/sequence 在 source mutation 前預留。部分簿改動、source/book 不明、投影或 append 失敗會在 engine unlock 前標記 shared `IN_DOUBT`／frozen；fatal Error 延至已提交交易 publication 後重拋，且不被 cleanup 例外遮蔽。Detached capture 透過 trusted root/model/book permit 並 fail closed。
- **AC5：PASS（來源複審）。** Owner 只在 trusted fresh Career 安裝；projector 與既有 public five-level 語義共用，Legacy／Sandbox 路徑無新增 writer。
- **驗證：** `mvn -q -DskipTests compile` 通過。獨立 Terra Max source review `PASS_WITH_RESIDUAL`，無未解 P0/P1；依使用者要求未新增或執行測試。
- **Residual：** 30 日容量、全存檔預算、故障注入、執行時鎖交錯、長期記憶體／效能與模式 parity 未動態驗證。這不代表 36I all-owner cut、Career save/load/restore 或 UI 已完成。
