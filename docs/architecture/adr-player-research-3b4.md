# ADR：Phase 3B.4 玩家研究資料所有權與場次邊界

狀態：採用於 Phase 3B.4 session-scoped vertical slice  
日期：2026-10-29

## Context

Phase 3B.4 要讓玩家建立自己的 hypothesis、notes、evidence links 與狀態；玩家判斷可以錯、被反證或誤導。Phase 3B.5 才把公開情報與玩家研究接回玩家主動發起的交易決策。使用者已指示暫緩原生 UI 驗收，先推進這兩個玩法階段。

Phase 3B.4 設計要求先檢視 persistence schema、明確分離 PlayerInference 與 NPC Belief，並定義 save/load/version/restore/rollback 語意。

## Current State Evidence

- `docs/gdd/04-player-information-and-inference.md:192` 定義玩家手動建立與修改假設、信心及研究筆記；系統不判斷玩家是否正確。
- `docs/design/PHASE_3B_PLAYER_MARKET_INTELLIGENCE.md:672` 將玩家推理列為 Phase 3B.4，並要求 persistence schema review；Phase 3B.5 才整合至研究、觀察與決策回饋。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java:27` 是 session/generation owner；`publish` 在新 session 成功發布時重建公開情報 journal（同檔約第 452 行）。
- `StockMainAction/src/main/java/StockMainAction/application/intelligence/SimulationPublicIntelligenceRetentionPolicy.java:13` 預設 public transition journal 最多保留 512 筆、600 ticks；`PlayerPublicTransitionRecord.java:7` 的來源識別包含 generation 與 sequence。只存 journal ID 會因淘汰或 session publish 而失效。
- `FormalTradingQueryFacade` 提供 detached read projection；`FormalTradingCommandGateway` 是正式 UI mutation boundary，並以 generation 防止舊畫面修改新 session。參考 `docs/architecture/formal-trading-ui-v1-contract.md:36`。
- `GameSessionSnapshot.java:16` 的 snapshot schema 是 V1；`GameSessionSaveCodec.java:39` 的 envelope/schema 是 1/1，codec 忽略未知欄位但拒絕不支援的 schema version。Persistence V1 在 `docs/architecture/persistence-v1-freeze-manifest.md` 凍結。
- 目前 production source 未定義 `PlayerHypothesis` 或 `PlayerInference`；NPC Belief runtime 是另一條角色私有認知路徑。

## Constraints

- 玩家研究資料屬於玩家，不得存入或讀取 NPC Belief、Goal、Strategy、Portfolio、Memory 或 debug truth。
- 信心、SUPPORTED／CONFIRMED／REFUTED／MISLEADING 等狀態是玩家手動判斷，不由 NPC 真值或系統自動校正。
- 證據只能來自玩家可見的 public projection；不得保存 live model、NPC 物件或未送出的委託。
- 研究操作不得建立委託、改價、改變 NPC 行為或繞過 `FormalTradingCommandGateway`。
- 不可把研究欄位加入 V1 schema 1；舊版讀取器可能忽略未知欄位而靜默遺失研究資料。

## Decision

1. Phase 3B.4 第一版建立與 NPC Belief 分離的有界玩家研究冊，綁定 `GameSessionRuntime` 的 session generation。建立、編輯、附加證據與變更狀態均由正式 command gateway 送入 runtime，並在 lifecycle boundary 再驗 generation。
2. Query facade 回傳 immutable、detached 玩家研究 projection；Swing 不持有可變研究 owner，也不新增 refresh loop。
3. 附加公開情報時，先在同一 generation 驗證 public source，再複製有界、不可變、玩家可見的證據摘要，記錄 symbol、source tick、generation、sequence 及來源完整性。不能只留下可能淘汰的 journal reference。
4. PlayerResearch notebook、假設數量、notes 長度與每個假設的 evidence 數量均須有明確上限；來源無法取得時顯示過期／不完整，不得補造證據。
5. 研究冊分類為 `EPHEMERAL_RESET`，不進 Persistence V1。Save 不會保存研究；同一 session 的 save 不清空記憶體研究。成功 New Game／Load publish 或關閉 session 時清空；失敗 Load 和 stale generation 保留原研究。UI 必須在可能丟失研究前清楚提示，讓玩家決定是否繼續。
6. Phase 3B.4 不修改 order ticket、order payload 或成交 persistence。Phase 3B.5 可在交易決策區顯示玩家主動選取的研究，但方向、數量、價格與送單仍由玩家輸入並通過既有 command gateway。

## Alternatives

- 立即把研究納入新 Persistence V2：可跨 session 保存，但同時擴大 capture、codec、detached restore 與 atomic publish 範圍；不屬於第一個可驗證切片。
- 以 sidecar 單獨存研究：拒絕。world save 與研究沒有共同 atomic commit，讀取舊 save 時也可能帶入較新的研究。
- 僅把筆記存在 Swing panel：拒絕。refresh、rebind、session publish 與 load 缺少可靠 ownership/generation boundary。
- 將欄位加進 schema V1：拒絕。舊 reader 可能忽略新增欄位，造成無提示資料遺失。

## Trade-offs

- 優點：可在不重開 Persistence V1 的情況下先交付玩家假設與證據循環，且可沿用現有 generation、query 與 command boundaries。
- 代價：研究冊只在目前 session 有效；玩家存檔後重新載入會清空研究，必須明確告知且防止意外丟棄。
- 此決策只完成 session-scoped Phase 3B.4，不宣稱已完成跨存檔研究或 Phase 3B.5 交易決策回饋。

## Migration

未來若要跨 session 保留研究，另開 Persistence V2 phase：V1 checksum 驗證成功後才可遷移為空研究冊；V2 必須與 world snapshot 一起 capture、validate、restore 並於同一 generation atomic publish。不得用 sidecar 或 V1 unknown field 代替 migration。

## Compatibility

- 現有 V1 saves 與 Persistence V1 contract 不變。
- 成功 load 建立新 generation 並清空舊場次研究；讀取失敗時目前世界與研究冊均保持不變。
- `OrderBook`、`AccountLedger`、settlement、price、RNG 與 NPC cognition semantics 均不變。

## Rollback

- 3B.4 若 rollback，移除玩家研究 facade/command/UI seam 並回到既有 public intelligence；由於沒有 snapshot/schema 變更，不需轉換既有存檔。
- 未儲存的 session-scoped 筆記會隨功能 rollback 或 session close 丟棄；若日後已上 V2，需保留原 V1 saves 和明確的 V2 rollback/migration path。

## Reopen Trigger

- 要求跨 save/load/new game 保存或跨 slot 分享研究。
- 研究自動影響下單、NPC 行為、價格或自動評分。
- 證據需包含 named actor attribution、私有 cognition 或需跨 generation 保留 identity。
- 研究筆記需與 order/trade receipt 長期關聯。

## 後續 Phase 限制

- Phase 3B.4 僅處理玩家手動研究冊與可見 evidence links；不做 Persistence V2、NPC cognition、Career progression、named attribution 或自動判斷。
- Phase 3B.5 必須保持玩家主動送單、現有 `FormalTradingCommandGateway`、`OrderBook` 與 settlement invariants；研究可被忽略或誤讀，不可變成交易答案。
- 使用者已要求暫緩 UI 原生驗收；此決策不把 Phase 3B.3.4-R 的原生驗收標記為通過。
