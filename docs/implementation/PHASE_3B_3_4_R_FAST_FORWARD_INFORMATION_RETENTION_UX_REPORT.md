# PHASE 3B.3.4-R — Fast-forward Information Retention UX Implementation Report

## 1. Executive Result

本階段已完成 fast-forward information retention 的 presentation layer 實作與 automated
engineering acceptance。

```text
PHASE_3B_3_4_R = PASS_ENGINEERING
PRESENTATION_TIMELINE = PASS
FAST_FORWARD_OBSERVABILITY_GAP = RESOLVED_AT_PRESENTATION_LAYER
DOMAIN_SIGNAL_LIFETIME_CHANGED = NO
QUERY_OWNED_INTELLIGENCE_EVALUATION = NONE
SECOND_PUBLIC_INTELLIGENCE_OWNER = NONE
SECOND_SIMULATION_LOOP = NONE
SECOND_UI_TIMER = NONE
PERSISTENCE_REOPEN = NONE
FOUNDATION_REOPEN = NONE
P0 = 0
P1 = 0
P2 = 0
READY_FOR_NATIVE_ACCEPTANCE = YES
READY_FOR_PHASE_3B_4 = NO
```

本報告的 `PASS_ENGINEERING` 不等於 Windows native visual acceptance 已完成。實際 native
desktop click-through、視覺檢查與 screenshot acceptance 尚未執行；本階段完成後停止，等待
人工 native acceptance，不開始 Phase 3B.4。

## 2. Authoritative Baseline and Scope

已保留並依賴 Phase 3B.3.4A.1 的既定邊界：

- L1 `PublicMarketSignalEngine` 與 L2 `ParticipantActivityEngine` 仍由
  `SimulationOwnedPublicIntelligenceJournal` 在 authoritative completed tick 後唯一推進。
- `FormalTradingQueryFacade` 仍是 immutable projection／cursor read adapter，不評估市場情報。
- `OrderBook`、`AccountLedger`、price fill-only semantics、RNG、order sequence、Goal、Belief、
  Risk、Execution、Persistence V1 均未 reopen。
- 本階段只處理 journal 到 player-facing presentation 的 retention、acknowledgement、
  current/recent/history 分層與 rebind/viewport 行為。

Out of scope：改寫 L1/L2 定義、延長 domain signal lifetime、新增 inference、把 public
intelligence 接入 NPC decision、保存 UI cursor/unread、增加 simulation loop/timer、重做
viewport ownership、Phase 3B.4 或任何新玩法。

## 3. Implemented Classes and Files

### Production implementation

- `StockMainAction/src/main/java/StockMainAction/view/formal/MarketIntelligencePresentationTimeline.java`
  - 新增 presentation-only timeline、bounded snapshot、cursor ingestion、deduplication、
    coalescing、current reconciliation、unread/acknowledgement 與 generation reset。
- `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingQueryFacade.java`
  - workspace read 接收 `PlayerPublicTransitionCursor`，同一 runtime boundary 讀取 detached
    current projection、activity 與下一個 journal history batch。
- `StockMainAction/src/main/java/StockMainAction/application/formal/FormalTradingWorkspaceView.java`
  - workspace 增加 immutable `PlayerPublicTransitionHistoryView`，保留既有三參數相容建構子。
- `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`
  - 沿用既有 simulation-owned journal production/read/generation seam；本階段只使用既有
    public history contract，未新增 persistence 欄位。
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDesktopPanel.java`
  - 在既有單一 250ms Swing Timer refresh 中傳遞 cursor、套用 workspace history，並於 session
    generation publish 時清除 presentation state。
- `StockMainAction/src/main/java/StockMainAction/view/trading/TradingDetailPanel.java`
  - 加入 Market Intelligence tab 的 selected/acknowledgement seam 與 bounded unread badge。
- `StockMainAction/src/main/java/StockMainAction/view/trading/MarketIntelligencePanel.java`
  - 以 timeline snapshot 呈現 CURRENT、最近變化與近期歷史；保留既有 anchor transaction、
    viewport listener 與 user-navigation ownership。
  - refresh continuation 先檢查 user-navigation generation，再進行 layout validation/settle，
    避免新內容的高度變化覆寫使用者最後合法位置。

### Tests

- `StockMainAction/src/test/java/StockMainAction/view/formal/MarketIntelligencePresentationTimelineTest.java`
  - 覆蓋 journal ingestion、coalescing/intermittent、`CHANGED`、acknowledgement、incomplete
    history、generation reset，以及 normal/fast delivery fingerprint。
- `StockMainAction/src/test/java/StockMainAction/view/trading/MarketIntelligencePanelTest.java`
  - 覆蓋 timeline-bound panel 與 unread badge presentation state。
- 既有 viewport、reading position、responsive layout、runtime layout stability 測試保留並
  通過；未新增第二個 refresh timer 或 query loop。

## 4. Final Runtime Flow

```text
authoritative simulation tick
  → StockMarketModel.runSimulationTick()
  → simulation-owned public journal produce(model)
  → immutable current public projection + immutable journal history
  → FormalTradingQueryFacade.readWorkspace(cursor)
  → FormalTradingWorkspaceView
  → existing 250ms TradingDesktopPanel refresh
  → MarketIntelligencePresentationTimeline.ingest(...)
  → MarketIntelligencePanel render CURRENT / RECENT / HISTORY
```

`MarketIntelligencePresentationTimeline` 不接觸 `StockMarketModel`，也不呼叫任何 L1/L2
engine。它是 Swing presentation state 的唯一 timeline owner；simulation journal 仍是 public
transition 的唯一產生者。

## 5. Presentation Timeline Contract

### 5.1 Bounded views

```text
CURRENT = 16 items
RECENT  = 6 ended items
HISTORY = 20 older ended items
```

`CURRENT` 來自當下 immutable public projection 與仍 active 的 journal occurrences；它不是從
舊 history 推測出來的 active state。`RECENT` 與 `HISTORY` 只由 journal transition occurrence
產生，因此不會將一次晚到的 current snapshot 假裝成歷史發生過。

### 5.2 Timeline item identity and metadata

每一筆 `TimelineItem` 保留 bounded typed metadata：

- public type/layer/direction/strength/attribution/evidence；
- `firstTick`、`lastTick`、`endedTick`；
- `occurrenceCount`、`intermittent`、`currentlyActive`；
- `presentationId`、`acknowledgementState`、`startTickKnown`。

若 bounded journal cursor 已遺失起始 occurrence，timeline 會標記
`startTickKnown=false`，並將 `historyComplete=false`；不捏造一個起始 Tick。

### 5.3 Cursor and exactly-once ingestion

- cursor identity 綁定 `(generation, sequence)`。
- sequence `<= cursor` 的 journal record 被視為 duplicate，跳過且增加
  `duplicateIngestionCount`，不重複建立 occurrence 或 unread。
- history generation 與 presentation generation 不符時，使用新 generation 的 start cursor
  重新接收；stale generation 不會污染目前畫面。
- cursor、dropped count、incomplete metadata 均包含在 immutable snapshot，供測試與 debug
  evidence 使用，不進正式 private UI。

## 6. Current / Recent / History Semantics

| 情境 | Presentation 行為 |
| --- | --- |
| active public projection | 放在 CURRENT；不建立重複 RECENT |
| journal `ACTIVATED` / `REACTIVATED` | 建立或恢復 current occurrence |
| journal `EXPIRED` | current occurrence 結束並進入 RECENT/HISTORY |
| journal `CHANGED` | 舊 occurrence 結束；新 occurrence 建立為新的 current item |
| 只收到 current、找不到 journal start | 顯示 current，但 `startTickKnown=false`，不偽造 history |
| history 被 bounded retention 淘汰 | `droppedCount` 增加且 `historyComplete=false` |

`CHANGED` 的語意已由 targeted test 固定：舊 occurrence 會進 RECENT，新 occurrence 會留在
CURRENT，兩者不會被錯誤 coalesce 成同一筆。

## 7. Coalescing and Intermittent Behavior

相同 public base occurrence 在 `50 ticks` 內重新出現時，沿用 deterministic base/key 做
coalescing：

- 不增加新的 lifetime；
- 增加 `occurrenceCount`；
- 必要時標示 `intermittent=true`；
- 保留 occurrence 的 bounded evidence 與 lifecycle 語意。

跨過 coalescing window 或發生 `CHANGED` 時，會建立新的 occurrence。這是 presentation
aggregation，不會修改 simulation journal record 或 L1/L2 signal state。

## 8. Unread and Acknowledgement Policy

採用規格指定的 tab-selection acknowledgement policy：

1. Market Intelligence tab 未選取時，新 journal occurrence 進入 unread。
2. 玩家選取/開啟該 tab 時，acknowledge 當下已 ingested 的可見批次。
3. acknowledgement 之後才到達的 occurrence 再次成為 unread。
4. 不使用 focus、hover、timeout、flashing、auto-scroll 或自動切換 tab。
5. unread badge 是 compact bounded presentation indicator；不攜帶 Goal、Belief、Risk 或
   private actor truth。

unread、acknowledged count、timeline cursor 都是 `EPHEMERAL / DERIVED_REBUILDABLE`，不寫入
`GameSessionSnapshot`。

## 9. Fast-forward and Delivery-rate Independence

新增 timeline test 將相同 immutable journal/current input 以兩種 delivery cadence 餵入：

- normal：逐 tick delivery；
- fast：以較大 history batch delivery。

最終 bounded snapshot fingerprint 必須相同，且已通過。修正重點是 current reconciliation
不得覆寫 journal occurrence identity；current projection 只更新顯示必要的 latest fields，
不會因批次大小改變 coalescing key、first occurrence 或 occurrence count。

因此：

```text
DELIVERY_RATE_INDEPENDENCE = PASS
FAST_FORWARD_BATCH_RETENTION = PASS
```

這只保證 presentation delivery path 的 deterministic equivalence，不宣稱 market simulation
在不同 tick execution order 下可被重排。

## 10. Generation, New Game, Load and Rebind

- New Game／successful Load 的 `GameSessionRuntime` publish 會帶來新的 session generation；
  `TradingDesktopPanel.onPublished` 呼叫 `clearForGeneration`，timeline cursor/current/recent/
  history/unread 全部以新 generation 重建。
- failed Load 不 publish 新 session，原本 generation、workspace 與 presentation state 保留。
- late worker result 仍受既有 binding epoch/generation guard；舊 workspace 不會 render 到新
  session。
- rebind 只重新接上 immutable current/history projection，不會 replay 已消費的 cursor batch。

## 11. Viewport and Responsive Layout Boundary

本階段沒有讓 timeline item 取得 navigation authority：

```text
ordinary refresh navigation authority = NONE
timeline item navigation authority = NONE
explicit player navigation authority = existing MarketIntelligencePanel contract
```

實作過程發現新增 history section 會改變 content height；若 refresh continuation 先做
validation/reflow，可能在測試 seam 模擬使用者導覽時先把 view position 壓回新合法最大值。
已將 user-navigation generation gate 提前，並在明確玩家導覽時保留最後合法位置，只有內容
實際縮小時才 clamp。這是 presentation ownership 修正，不是新增第二個 scroll owner。

Targeted ownership、reading position、responsive 與 runtime layout stability tests 均通過。

## 12. Information Boundary and Ownership Audit

### Source owner

```text
L1/L2 evaluation owner                  = simulation-owned journal
public transition history owner         = simulation-owned journal
presentation timeline owner             = MarketIntelligencePresentationTimeline
Formal query responsibility             = detached immutable read adapter
UI rendering responsibility             = MarketIntelligencePanel
```

### Static audit result

- 新 timeline 只 import public application/intelligence projection types、immutable public
  transition records 與 presentation model types。
- 沒有讀取或 import `BeliefView`、Goal/GoalThesis、Memory、Relationship、RiskAssessment、
  ExecutionProposal、OrderIntent、private actor portfolio 或 private order owner。
- `FormalTradingQueryFacade` 讀取的是既有 formal workspace projection；它沒有 engine evaluate、
  state mutation、expiry、append history 或 timer。
- production formal/trading view path 只有既有 `TradingDesktopPanel` 的一個 250ms
  `javax.swing.Timer`；未新增 timer、polling loop、scheduler 或 second simulation loop。

```text
PRIVATE_COGNITION_LEAK = 0
QUERY_OWNED_INTELLIGENCE_EVALUATION = NONE
SECOND_PUBLIC_INTELLIGENCE_OWNER = NONE
SECOND_SIMULATION_LOOP = NONE
SECOND_UI_TIMER = NONE
```

## 13. Persistence and Frozen Foundation Audit

Presentation timeline state 明確分類為：

```text
PERSISTENCE_CLASSIFICATION = EPHEMERAL / DERIVED_REBUILDABLE
PERSISTENCE_REOPEN = NONE
FOUNDATION_REOPEN = NONE
```

沒有修改 `GameSessionSnapshot`、codec、repository、restore validator、RNG state、order
sequence、OrderBook 或 AccountLedger。presentation cursor/unread/history 在 session replacement
後由 public journal/current projection 重新建立。

## 14. Tests and Evidence

### Targeted tests

```text
MarketIntelligencePresentationTimelineTest = 6 passed
MarketIntelligencePanelTest = 2 passed
MarketIntelligenceViewportOwnershipTest = 7 passed
MarketIntelligenceReadingPositionTest = 5 passed
MarketIntelligenceResponsivePanelTest = 1 passed
TradingDesktopRuntimeLayoutStabilityTest = 2 passed
Combined targeted UI suite = 22 passed
```

其中包含：

- current/recent/history 分離；
- coalescing/intermittent；
- `CHANGED` 舊 occurrence → RECENT、新 occurrence → CURRENT；
- unread → tab acknowledge；
- incomplete history honesty；
- generation reset；
- normal/fast delivery exact snapshot；
- viewport user-navigation precedence；
- responsive/outer geometry regression。

### Required build/regression

```text
mvn -q test
  Tests run: 698
  Failures: 0
  Errors: 0
  Skipped: 4

mvn -q -DskipTests compile = PASS
git diff --check = PASS
```

完整 regression 同時通過既有 Core Foundation、Persistence、actor、Goal/Belief、public
intelligence、formal UI、viewport、save/load/rebind 與 trading command tests。

## 15. Characterization and Native Acceptance Status

本階段沿用既有 simulation-owned journal characterization evidence 與完整 regression；本階段
新增的核心 acceptance 是 presentation timeline 的 deterministic targeted tests。沒有因本階段
改動而新增一個 simulation run、也沒有把 UI retention fingerprint 當成 domain replay truth。

native Windows acceptance 尚未執行，因此以下項目不宣稱 PASS：

- 實際 native window 的 unread badge 可讀性；
- 實際 fast-forward 操作下玩家視覺閱讀順序；
- 實際 resize 後 CURRENT/RECENT/HISTORY 的視覺密度；
- native click-through 的 tab acknowledgement 體感。

目前狀態是：

```text
READY_FOR_NATIVE_ACCEPTANCE = YES
DESKTOP_VISUAL_ACCEPTED = NOT_CLAIMED
```

## 16. Intentional Behavior Differences

本階段故意讓玩家看到的行為與舊 current-only UI 不同：

- fast-forward 後仍可看到 bounded RECENT/HISTORY，而非只看到最後 current snapshot；
- Market Intelligence 未選取期間會顯示 unread badge；
- `CHANGED` 會同時保留舊 occurrence 的 recent trace 與新 current occurrence；
- bounded retention 被淘汰時會顯示不完整提示，不假裝擁有完整歷史；
- 新內容不會自動捲動或搶走玩家正在閱讀的 viewport。

上述都是 presentation-only behavior delta，不是 market、actor、Goal、Belief、accounting 或
matching semantics delta。

## 17. Remaining Risks

- 尚未完成 native Windows visual acceptance；需要人工確認實際字體、badge、歷史區塊密度、
  快轉閱讀順序與 resize 後的可讀性。
- timeline 的 bounded limits（16/6/20）是本階段 contract default，不是玩家行為或市場
  retention 的數值平衡結論；若未來調整，需另有 UI/UX acceptance evidence。
- history 若被 simulation journal bounded retention 淘汰，UI 只能誠實標示 incomplete；這是
  有界記憶的既定語意，不應透過 UI 重新建構缺失事件。
- 不同 session generation 的 public history 不可跨 generation 比較；這是安全隔離而非缺陷。

## 18. Final Gate

```text
PHASE_3B_3_4_R = PASS_ENGINEERING
PRESENTATION_TIMELINE = PASS
JOURNAL_INGESTION_EXACTLY_ONCE = PASS
CURRENT_PROJECTION = PASS
RECENT_RETENTION = PASS
HISTORY_RETENTION = PASS
UNREAD_ACKNOWLEDGEMENT = PASS
COALESCING = PASS
CHANGED_SEMANTICS = PASS
FAST_FORWARD_BATCH_RETENTION = PASS
DELIVERY_RATE_INDEPENDENCE = PASS
INCOMPLETE_HISTORY_HONESTY = PASS
GENERATION_ISOLATION = PASS
VIEWPORT_OWNERSHIP_REGRESSION = PASS
OUTER_GEOMETRY_REGRESSION = PASS
PRIVATE_COGNITION_LEAK = 0
QUERY_OWNED_INTELLIGENCE_EVALUATION = NONE
SECOND_PUBLIC_INTELLIGENCE_OWNER = NONE
SECOND_SIMULATION_LOOP = NONE
SECOND_UI_TIMER = NONE
PERSISTENCE_CLASSIFICATION = EPHEMERAL / DERIVED_REBUILDABLE
PERSISTENCE_REOPEN = NONE
FOUNDATION_REOPEN = NONE
P0 = 0
P1 = 0
P2 = 0
READY_FOR_NATIVE_ACCEPTANCE = YES
READY_FOR_PHASE_3B_4 = NO
```

本階段完成 engineering implementation、automated regression、boundary audit 與報告後
停止。下一步只允許進行 native Windows manual acceptance；不得自動開始 Phase 3B.4。
