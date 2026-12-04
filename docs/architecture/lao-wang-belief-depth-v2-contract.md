# Lao Wang Depth Belief Policy V2 Contract

## 狀態與適用範圍

- 狀態：Phase 3B.8C 實作合約，驗證與獨立 Review 完成前不得視為 Done。
- Architecture Decision：[ADR Lao Wang depth Belief policy V2](adr-lao-wang-depth-belief-policy-v2-3b8c.md)。
- 適用 actor：`actor.lao_wang`。
- 本合約只定義匿名公開五檔深度的 Belief 輸入；不識別玩家、不推估玩家注意力，也不改變市場價格、帳務、委託或撮合規則。

## Policy

- `GOAL_AWARE_DEPTH_V2` 是明確 opt-in 的 mode；`BELIEF_OFF`、既有 V1 mode 與一般新局預設維持原樣。
- 五檔 bid 與 ask 都必須標記 `AVAILABLE` 且各至少有一檔。否則本 tick 不產生深度方向 evidence。
- 對雙側有效深度加總後計算 `q = (bidVolume - askVolume) / (bidVolume + askVolume)`。總量非正、非有限或 `q == 0` 時不產生方向 evidence。
- `q > 0` 只產生 `market.bid_depth_dominant.v2`；`q < 0` 只產生 `market.ask_depth_dominant.v2`。Evidence strength 為 `abs(q)`，來源為匿名 `PUBLIC_ORDER_BOOK`，provenance 使用 `order_book.depth5.bid_dominant.v2` 或 `order_book.depth5.ask_dominant.v2`。
- V2 不產生既有 V1 `buying_pressure_strengthening`／`selling_pressure_strengthening` evidence；趨勢、價格行為與流動性 evidence 仍沿用 V1 extractor 規則。
- Goal interpreter 只在 V2 policy 下讀取 V2 深度 propositions，並維持既有 Goal evidence role、Goal lifecycle、risk 與 execution envelope。V1 policy 不讀取 V2 propositions。

## Session 與 continuation

- V2 只能在第一個 simulation tick 前，經 model／owned runtime 的 session tick-guarded entry point 選取；低階 `LaoWangBeliefRuntime.requestMode` 不接受 V2。
- V2 request 一旦發生，同場只允許再次維持 V2 或 rollback 到 `BELIEF_OFF`；model setter 與 owned runtime request 都強制此規則。
- V2 request 一旦發生，該 session 的快照／保存永久回報 `UNSUPPORTED_CONTINUATION`；切回 `BELIEF_OFF` 不解除限制。模型入口與直接 `GameSessionSnapshotService.captureAtQuiescentBoundary()` 都在同一 model lifecycle lock 下檢查 sticky guard，與 V2 request 線性化：request 先取得鎖則 capture 拒絕，capture 先取得鎖則先完成 V1 snapshot、request 隨後生效。
- Direct service capture 經 model facade 取得 quiescence，保持既有 POST_SETTLEMENT boundary 和 `lifecycle → OrderBook` 鎖序；另一執行緒會等候目前 model route 完成。Supplier bridge 僅供純讀取與 detached DTO 組裝 callback，不做 I/O 或改變 gameplay/session state。
- Restore pre-validator 拒絕 active 或 requested mode 為 V2 的 snapshot。Runtime continuation restore 同樣拒絕 V2 state。
- V2 不加入 Persistence V1 schema；建立完整可續玩保存前，必須新增能保存認知引擎、evidence queue、Goal state 與政策版本的 continuation contract。

## 不在本合約內

- 玩家身份歸因、注意力窗口與衰減、玩家 Belief、玩家研究到市場行為的完整 G-06 循環。
- 深度比率的額外門檻、飽和、滯後或校準值；本版直接使用有號正規化失衡值。
- Swing／原生 UI rollout 或驗收。
- V2 session 的 save/load、跨日 continuation、schema migration。
