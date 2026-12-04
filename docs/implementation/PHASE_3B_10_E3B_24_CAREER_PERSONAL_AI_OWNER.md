# Phase：E3B.24 Career PersonalAI owner

## 狀態

`DONE_WITH_RESIDUAL_RISK`。Architect 已完成 writer／alias crosswalk，並由 Main 對 Career raw getters、OrderBook getter、PersonalTradeService 與 repo callsites 做 bounded 交叉確認：repo production path 沒有找到可取回 live `PersonalAI` 的 Career 路由；raw getter 在 Career 明確 fail closed，私有 `PersonalTradeService` 不提供 actor getter。正常玩家 fill callback 由 admitted Career 命令或 tick 在 model lifecycle lock 內同步執行；子類 public setters 在 repo 內沒有 Career caller，舊 restore setter 只屬舊 restore 路徑。E3B.24 DTO／root-child capture seam 已實作，`mvn -q -DskipTests compile` 通過；獨立 Reviewer source review 對 AC1–AC10 `PASS_WITH_RESIDUAL`，無未解 P0/P1。文件同步 P2 已修正並經 docs-only re-review。

此結論只涵蓋目前 repo source/call graph，不證明 out-of-repo caller 無 actor alias，也不動態證明 thread/lock interleaving。保留 `UNKNOWN_UNPROVEN`／`INCOMPLETE`，不得以此 owner 宣稱完整 Career continuation。若 implementation 發現 Career 可達的非 lifecycle writer、live alias 或無法序列化 writer，立即停止本 Phase、標記 `PENDING` 並退回 Architect；不得自行加鎖、加 receipt guard 或改 writer 契約。

## Phase ID 與 Goal

- **Phase ID：**E3B.24 — `CAREER_PERSONAL_AI/PRIMARY` revision 1。
- **Goal：**為 trusted Career 玩家 `PersonalAI` 建立 detached owner-only snapshot，保存 subclass 狀態及其 `RetailInvestorAI` base state。

## Architecture Decision Reference

- [E3B exact-continuation ADR：E3B.24 addendum](../architecture/adr-career-exact-continuation-e3b.md#addendum-e3b24-career-personalai-owner)
- 沿用 trusted root → model lifecycle/quiescent cut；不重用或擴大 E3B.21 retail actor permit。

## Dependencies

E3A capture/admission boundary、E3B.1 trusted Career identity、E3B.4 participant/account owner、E3B.2/.3 玩家交易與限價委託歷史 owner、E3B.12 PlayerResearch、E3B.13 actor OrderAge、E3B.R1 RNG owner、E3B.21 RetailInvestorAI raw `ActorState`。

## In Scope

- 建立 player 專用 revision 1 owner snapshot，固定綁定 `PLAYER:1` 與 `ACCOUNT:PLAYER:1`。
- 保存 `PersonalAI` subclass 的 `personalAverageCost` 原始值與 `personalTakeProfitPrice` null/present 及原值。
- 保存 E3B.21 `RetailInvestorAI.ActorState` 的 26 個 raw 欄位；父類 `averageCostPrice`、`takeProfitPrice` 與子類欄位分開。
- 新增 player-specific root／child one-use permit 與 owner-only capture seam。
- 驗證 exact player actor、父子類各自的 model/book/stock context、Career account gate 與身份綁定。
- 更新 owner inventory、gaps、GDD progress 與本 Phase 結果。

## Out of Scope

- 不修改或擴大 E3B.21 固定 15 個 RetailInvestor 槽及其 permit。
- 不重複保存帳戶、working orders、玩家成交／限價委託歷史、研究、OrderAge 或 RNG。
- 不變更 actor setter／override、交易、撮合或決策行為。
- 不接 all-owner frame、restore、save/load、publish、Career UI 或原生 UI。

## Affected Modules／Files／Contracts

- `PersonalAI.java`：兩個 subclass state values 與 exact class/context binding、player-only raw capture seam。
- `RetailInvestorAI.java`／`CareerRetailCoreOwnerSnapshot.java`：26-field base-state raw copy；不得重用或放寬 E3B.21 capture permit。
- `StockMarketModel.java`：玩家身份、exact account、account gate、父子 context、quiescent lifecycle capture 驗證。
- `GameSessionRuntime.java`：player root permit issuance、消耗與撤銷。
- 新增 `CAREER_PERSONAL_AI/PRIMARY` revision 1 DTO 與 player-specific child permit。
- `docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、`docs/gdd/` 對應進度段落與本 Phase。

## Acceptance Criteria

1. 只接受 active、root-owned、bootstrap 完成且 quiescent 的 trusted `NEW_CAREER`；驗證 exact `PersonalAI` class、`Personal`／`PERSONAL` identity、model、diagnostic owner、exact player account 及 Career account gate membership。
2. 驗證 `PersonalAI` 子類的 model/orderBook/stock context，並分開驗證父類同名 context；clock 遵守 E3B.13 玩家 `SYSTEM_UTC` 契約，不要求符合 15 槽散戶 logical-clock roster。
3. 穩定綁定 `PLAYER:1`／`ACCOUNT:PLAYER:1`；玩家不進入或改變 E3B.21 的 15-slot retail roster。
4. 原樣保存 subclass `personalAverageCost`、nullable `personalTakeProfitPrice`，並逐欄保存父類 26-field `ActorState`；父子欄位分離，不用舊 getter、account/trade/config projection 重算，不 clamp 或正規化。
5. 保留父類 stop/take nullable、retail config cache presence、raw cached values、`botOrderTicks` stale entries；map 必須 detached。
6. 使用 private-constructor、single-use root permit 與 player-specific child permit，綁 exact root/model/player、thread、CareerId、generation、day、phase/epoch、tick、symbol；capture 前後驗證 stamp，並在 `finally` revoke。
7. Bootstrap 未完成、身份/context/account gate 不符、in-flight receipt、freeze/failure、permit 錯誤或重播、unknown/incomplete 狀態一律 fail closed。
8. Capture 不執行決策、callback、RNG draw、I/O 或狀態修正，不新增鎖序，也不回傳 live actor/config/map alias。
9. Owner metadata 標示 `UNKNOWN_UNPROVEN`／`INCOMPLETE`；Career storage 維持 `UNSUPPORTED`，不提供一般 Career query、restore 或存檔入口。
10. Legacy、Sandbox、V1/V2 bytes／語義、E3B.21 15-slot manifest、既有 RNG／OrderAge 與玩家交易行為不變。

## Test Strategy／Expected Evidence

依使用者「不要過度驗證」要求，不新增或執行測試。交付 bounded source crosswalk、窄範圍 source/call-chain review、`mvn -q -DskipTests compile` production compile 結果，以及獨立 Reviewer 結果。動態 lock／alias／mode parity 行為明確列為 residual，不宣稱已驗證。

## Implementation Result（2026-11-14）

- 新增 `CareerPersonalAIOwnerSnapshot` revision 1，固定 `PLAYER:1`／`ACCOUNT:PLAYER:1`，保存 `PersonalAI` 的 raw average cost／nullable take-profit，以及 detached `CareerRetailCoreOwnerSnapshot.ActorState` parent copy；metadata 保持 `UNKNOWN_UNPROVEN`／`INCOMPLETE`。
- 新增專用 root permit、model child permit、quiescent capture seam 與 exact player/account/context validation；PersonalAI parent/child 的同名 model/book/stock refs 分開驗證。玩家 base clock 必須維持 SYSTEM_UTC，父類 book/stock 必須保持 constructor state null。
- `mvn -q -DskipTests compile`：PASS。未新增或執行測試；獨立 Reviewer 對 AC1–AC10 `PASS_WITH_RESIDUAL`，無未解 P0/P1；文件同步的 P2 已由 docs-only re-review 確認修正。
- Repo-level crosswalk 未發現 Career live `PersonalAI` alias route；仍不證明 repo 外 caller 或動態 thread/lock interleaving。

## Reviewer Result

Source review 確認 root → model lifecycle/quiescent 鎖序、receipt/account gate、one-use stamp/revoke、父子 context 分離、26 欄 raw base copy、detached map、nullable player target 與無 repo-level live actor alias 均符合本 Phase；無未解 P0/P1。Reviewer 指出的進度文件不同步 P2 已補 owner inventory、Gap 與 GDD，並經 docs-only re-review 確認修正。未執行測試；dynamic alias、thread/lock interleaving、Legacy/Sandbox parity 與跨 owner atomicity 保留為 residual。

## Risks

- Public setter 與 override 本身未必取得 lifecycle receipt；若出現可達的旁路 writer，capture 可能與之競態，必須停 Phase。
- 子類與父類各自保存同名 context；誤合併會使後續 restore 綁到錯誤 model/order book/stock。
- ActorState map 或 nullable 值若經舊 getter／restore 正規化，會失去 raw continuation 差異。
- Source search 無法證明 repo 外程式碼沒有取得 actor alias；此 owner-only DTO 也不保證與其他 owner 同一 atomic frame或 Career 已可跨程序續玩。

## Rollback

移除此 Phase 的 DTO、player-specific permits／capture seam 與文件更新；不回填或升格舊 Career，不改動既有交易或 owner。缺少此 owner 的未來完整 frame 必須 fail closed，不得從帳戶、成交、研究或預設值推算替代。

## Open Questions／Stop Conditions

目前沒有待決產品值。若 bounded source crosswalk 顯示任何 active Career writer 不受現有 lifecycle/quiescent cut 序列化、發現 live actor alias，或父子 context 無法精確驗證，停止並退回 Architect 重開 admission／locking 決策。

## Implementer Boundary

只實作此玩家 owner 的 detached DTO、player-specific capture permits/seam 與 Phase 文件。不得修改 setter／override，不得擴大 E3B.21 retail roster 或 permit，不得接 restore、persistence、all-owner frame 或 UI。
