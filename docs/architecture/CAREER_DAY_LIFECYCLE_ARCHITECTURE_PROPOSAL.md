# Career 交易日與跨日續存架構前置提案（已由 ADR 取代）

## 狀態

**SUPERSEDED BY [Career lifecycle ADR](adr-career-day-lifecycle-e0.md)（2026-11-06）。** 本文件保留前置分析脈絡，不再是正式 Architecture Decision 或 runtime 授權來源。E0-1～E0-9 已採納；E1–E4 仍須依正式 ADR 完成 Phase Gate。Black Shark News Phase 3B.9D.3 是平行的 Slice D 工作，不作為 Career 架構的隱含依賴。

## Context

GDD 09 §4／§10／§12 要求一段 20–30 個交易日的 Career：盤前、開盤、盤中、收盤、盤後，收盤清理 DAY 委託並保留持倉、角色、事件、研究與歷史，再載入下一日。現有市場主要以 logical tick 持續運行，沒有交易日狀態機或日界命令。

跨日 Career 不能只在現有 V1/V2 snapshot 上加 `day` 數字。研究冊、G-06 玩家觀察、News delivery／actor interpretation、交易日與日結狀態目前各由不同 owner 管理；少一個 continuation 都可能讓 restore 後決策與原場次分歧。

## Current State Evidence

- [GDD 09](../gdd/09-next-phase-gameplay-plan.md) §4、§10、§12–14 定義盤前／盤中／盤後、多日 Career 與待決產品問題。§4 的隔夜委託敘述與 §12 的 DAY 清理規則需先釐清。
- [Gaps](gaps.md) G-12、G-13 為缺少，G-19 為後續內容；§2.40 註記正式 Schema 2 persistence gate 仍 Pending。
- `GameSessionSnapshot` 目前以 schema 1 為預設；schema 2 只增加 Lao Wang depth V2 continuation，未包含交易日、研究 root、G-06 continuation、News 或完整 Career envelope。
- `Persistence V1 Freeze Manifest` 凍結的是既有 session state adapter／codec／repository 合約，不代表 Career Save/Load 已完成，也不准許默默解除 G-06／News latch。
- `PlayerResearchNotebook` 與公開情報 journal 綁定 session generation；現行 publish 會建立新的 notebook／journal，故直接沿用會丟失研究與公開歷史。
- G-06 與 D2 News 各有獨立 session latch，分別封鎖不完整狀態的 capture／save／read-load／restore／publish。現行 publish authority 亦要求特定 restored-origin／G-06-off 條件；新 Career restore 不能繞過或借用此 gate。
- `OrderBook.cancelOrder` 一次處理單筆撤單及凍結資金／持股釋放；多筆 DAY 清理沒有既有全批原子交易。單筆撤單也可能失敗，因此不能直接把逐筆呼叫描述成原子日結。
- `GameSessionSnapshot`、`AccountLedger`、`OrderBook`、RNG、Goal／Belief／Risk 有既有 owner 和 exact continuation contract；Career 不能建立第二份可寫帳本、市價、持倉或 actor portfolio。

## Constraints

1. 所有 Career snapshot 必須在正式 quiescent／POST_SETTLEMENT 邊界取得；detached validation 成功後，沿既有 lifecycle lock order 原子 publish。
2. Session root 是跨 domain 的協調 owner；市場／OrderBook／Account／actor／研究／公共資訊仍由各自既有 owner 提供不可變 continuation DTO。
3. Restore 不得重播 tick、撮合、結算、撤單或 RNG；logical clock 不得依停機 wall-clock 前進。
4. 未完成 exact continuation 前，G-06 與 News latch 保持 fail-closed；不得降寫至 V1/V2、清除 latch 或以 UI 隱藏代替 state safety。
5. Career query 只可顯示玩家自己的帳務、公開市場事實、已送達 News 與玩家研究；NPC 私有 Belief／Goal／Portfolio 及 WorldEvent truth 只授權 Sandbox/Debug。
6. GDD 已採納的 G-06 規則與 D2 的 Sandbox-only News 規則維持原範圍，不得由 Career 架構提案自動擴張。
7. 舊 V1/V2 save 若缺少 Career／研究／G-06／News／日界資料，不得補造缺失 state 後宣稱可轉成完整 Career。

## Proposed Decision Direction（待 Architecture Decision 與產品確認）

1. 以現有 session root 作唯一 continuation transaction owner；引入明確版本的 Career envelope 和完整 domain snapshot 清單，不另造 account/order/world owner。
2. 將每日生命周期建模為受控 state machine（PRE_MARKET、OPEN、INTRADAY、CLOSE_PENDING、AFTER_MARKET 等名稱僅為候選）；階段轉換只能由 model-owned command 在 tick／settlement 邊界提交。階段名稱、時間比例、可下單條件屬產品規則，待決定後才凍結 contract。
3. 把 stable Career research／hypothesis identity 與短命 session generation 分離。Restore 時在驗證 transaction 內重綁 Career identity、建立新 generation，舊非同步 request／command 一律失效；來源歷史由其 owner 以有界、可續存 DTO 保存，不能只保存 UI projection。
4. 把收盤建模為可恢復的受控流程，而非宣稱全批 atomic cancel：先停止新下單與新 tick decision，再以穩定 order identity 逐筆撤銷 DAY orders、釋放 reservation 並記錄結果；任何撤單／釋放未完成時不得宣告 CLOSE 完成或進入下一日。中斷 checkpoint、重試 idempotency、失敗中間態能否保存，須由日結 ADR 明訂；在此之前不允許 capture 未被支援的中間狀態。
5. Career release gate 只有在所有實際啟用的狀態都納入 exact continuation，包含市場／帳務／OrderBook／RNG／交易日／研究／G-06／News／actor decision state，並通過 detached restore 與 atomic publish 後才開啟。News/G-06 個別 capability 依其真實 continuation 完成度單獨評估。

## Alternatives 與 Trade-offs

- **只新增日界、不提供跨日存檔：** 可先建立日內狀態機，但無法達成 GDD 的跨日 Career；可作早期 E1 工程切片，不得標記 Slice E 完成。
- **沿用 V1/V2 snapshot，之後補資料：** 不採用作為 Career release；會丟研究、G-06、News 或 day state，造成未被發現的 continuation divergence。
- **停用 G-06／News 以開啟保存：** 不採用；會改變已採納的產品玩法並讓使用者既有場次失去狀態一致性。
- **日結時直接一次清除整本 OrderBook：** 不採用；會繞過單筆取消／凍結資產釋放與 journal semantics。
- **每個 subsystem 自行寫檔：** 不採用；會失去跨 root／generation 的一致 snapshot 與原子 publish。

## Product Decisions Required

以下不得由 Architect／Planner／Implementer 猜值：

1. 每一交易日的實際遊玩時長、各階段 tick／時間比例、暫停與快轉規則。
2. 是否允許 overnight／非 DAY 委託；GDD §4 與 §12 的 DAY 規則不一致，且現有 `Order` 尚無正式 time-in-force contract。
3. 收盤價格／結算、持倉成本、股息／公司行動、隔夜風險、下一日初始資訊與事件處理。
4. Career 何時終止、破產／崩潰後繼續或重開、20–30 日完成條件與存檔命名／分支方式。
5. Career 可查詢的事件／News／研究歷史粒度；區分玩家可見公開資訊與 Sandbox truth。
6. 多日公開市場 journal、事件與 News history 的保留容量，以及容量滿時的產品語義。
7. 收盤失敗或程式中止後，玩家是否可載入上一日 checkpoint、是否有明確 `CLOSE_PENDING` 恢復流程。

## Migration 與 Compatibility

- 不修改既有 V1/V2 欄位語義、fingerprint 或 legacy restore 路徑。
- 新 Career envelope 使用明確 schema/version；不支援版本 fail closed 並保留原始檔案，不進行靜默 migration。
- 必須建立獨立、可信的 Career origin／restore authority，支援完整 detached validation 與 generation-checked atomic publish；不能放寬既有 restored-origin/G-06 guard。
- 新場次只有在完整 Career capture／restore/publish gate 可證明後才能開啟可保存 Career capability；舊 SANDBOX／BEGINNER／PRO 與新 Career 的權限、資料和 UI projection 分離。

## Rollback

回滾只關閉新建 Career capability，恢復連續市場或既有 Sandbox 建立路徑；不降版覆寫 Career save、不移除原 save。已開始的日結若無法安全重播或恢復，必須保留 `CLOSE_PENDING`／失敗結果且禁止推進下一日，不得假裝日結成功。舊 V1/V2 session 依既有 restore gate 處理。

## Reopen Triggers

- 變更 snapshot quiescent boundary、domain owner／鎖序、generation／publish semantics。
- 引入新的 actor／research／news state owner，或擴張 Career 資訊可見權限。
- 變更 V1/V2 相容／migration、G-06 或 News latch 的開啟條件。
- 允許新的委託生命週期、DAY/GTC semantics、overnight 或日結帳務規則。
- 收盤中間態仍可能被存檔／載入，或部分 DAY order cancellation 失敗可被略過。

## Candidate Phase Sequence（待 Planner 拆分）

- **E0：** 正式 Career ADR、產品規則、狀態 owner／continuation inventory 與 cross-domain AC。
- **E1：** 交易日狀態機與 phase command gate，保留既有連續市場相容；不開 Career save。
- **E2：** CLOSE_PENDING／DAY order 逐筆撤銷、reservation release、日結 journal 與失敗恢復語義；不宣稱全批 atomic。
- **E3：** 版本化 Career envelope、研究穩定 identity／generation split、G-06／News／actor exact continuation 與 restore/publish capability。
- **E4：** 盤前／盤後公開 query、隔日啟動與可重現多日 vertical loop。原生 UI 與 acceptance 仍排在玩法完成後。

每一 Phase 在 E0 ADR／產品規則定案後另立完整 Phase Specification；本文件不授權從 E1 直接跳到跨日保存或 Career UI。
