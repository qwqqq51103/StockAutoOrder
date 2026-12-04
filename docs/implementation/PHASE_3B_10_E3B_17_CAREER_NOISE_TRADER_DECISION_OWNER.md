# Phase 3B.10E3B.17：Career NoiseTrader 決策狀態 Owner

## 狀態

`DONE_WITH_RESIDUAL_RISK` — NoiseTrader owner-only capture 與 E3B.3 owner-key compile repair 已完成來源實作與 Terra Max 獨立複審，無未解 P0/P1。原定向 Maven 命令曾在其他 E3B owner 編譯錯誤處停止；後續 shared compile recovery 已通過 production compile，NoiseTrader capture 與 AccountLedger key guard 測試通過 2/2（均納入五類別 22/22）。Career persistence 未開啟。

**後續共用編譯證據（2026-11-14）：**E3B shared compile recovery 修復其他 owner 的型別、helper 與受限 permit bridge 後，`mvn -q -DskipTests compile` 通過；本 Phase 直接涵蓋的兩個測試類別合計 2/2。Terra Max 來源複審無未解 P0/P1。raw cooldown-vs-clamp、permit replay/malformed roster、執行期鎖序及 Legacy/Sandbox parity 仍未動態驗證。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3B_17_CAREER_NOISE_TRADER_DECISION_OWNER`
- **Goal：** 為新 trusted Career 的八個 NoiseTrader 建立 revision 1 immutable snapshot，保存會影響後續決策的 model 與 actor 狀態，供後續 all-owner continuation phase 使用。

## In Scope

- 沿用 root → model lifecycle/quiescent boundary 與既有 trusted one-use capture permit 模式。
- 保存 model 自身的 `noiseSignalQuality`、`noiseAdaptiveConfig`、`noiseTradingConfig`。
- 保存八個固定 NoiseTrader slots 各自的原始 `traderId`、`cooldownTicks`、`adaptiveEnabled`、`noiseQuality`、`adaptiveConfig` 與 `tradingConfig`。
- 將設定物件複製為 scalar/value DTO，保留 null presence；不從 model、預設值或另一 actor 推導 actor 狀態。
- 修正 E3B.3 typed limit-order account seam 的編譯阻塞：跨 package 四個 `AccountLedger` Career reservation/release methods 使用 owner-key guard；`UserAccount` 仍先驗證 OrderBook authority，再於既有 account mutation lease 內傳入 private key。
- 更新 owner inventory、gaps、E3 master spec 與 GDD 進度。

## Out of Scope

- 修改 NoiseTrader 決策、撤單、下單、風險、帳務或 RNG 行為。
- 重複保存 E3B.4 account、E3B.R1 RNG、E3B.5 OrderBook 或其他 owner 狀態。
- all-owner frame、restore、save/load/publish、Career query、E3C、E4 與任何 UI。
- 改變 `CareerStorageCapability`；它繼續為 `UNSUPPORTED`。

## Architecture Decision Reference

- [E3B exact continuation ADR](../architecture/adr-career-exact-continuation-e3b.md)：trusted origin、stable identity、固定 participant slots、immutable owner DTO、capture permit 與 fail-closed。
- [E0 Career lifecycle ADR](../architecture/adr-career-day-lifecycle-e0.md)：Career mutation/capture lifecycle 與不可推定的未知結果邊界。
- E3A.10 NoiseTrader source/mutation inventory：NoiseTrader decision/config mutations 僅經既有 model TICK receipt 或 restore guard。

沿用既有架構決策，不新增 ADR。若發現未盤點的 writer、capture 需要新增鎖序，或必須在 close/in-flight state 擷取，停止並依 E3B ADR reopen trigger 返回 Architect。

### E3B.3 編譯阻塞修正的 Architecture Decision

- **Context/Evidence：**`UserAccount` 與 `AccountLedger` 分屬不同 package；四個 typed Career reservation/release methods 為 package-private，阻止現有受控 wrapper 編譯。`UserAccount.ledger` 與 owner key 為 private；wrapper 已驗證 `CareerOrderBookTradePublicationAuthority` 並取得既有 account mutation lease。
- **Decision：**四個方法改為 `public synchronized`，增加 opaque owner-key 參數；在任何 account snapshot、audit 或 mutation 前要求 key 非 null 且與該 ledger 的 private `careerOwnerCaptureKey` 為同一物件。`UserAccount` 傳入自己的 private key，並保留 authority check 與 lease。
- **Alternatives/Trade-off：**不採裸 public；不搬移 package、不建第二套帳本、不新增 callback。四個 key-guarded internal public signatures 換取編譯與 owner-key 防護。
- **Compatibility/Rollback/Reopen：**舊 constructors、legacy APIs、E0 typed outcomes、authority 與鎖序不變。回退需連同 E3B.3 typed route 一起回退，未知結果不可轉成安全重試。若 key/ledger 外洩、authority/lease 可繞過或 owner/鎖序改變，重開 Architect。

## Dependencies

- E3B.1 trusted Career identity/origin。
- E3B.4 `NOISE_TRADER:1..8` participant/account slots。
- E3B.5 active OrderBook、E3B.R1 RNG 與 E3B.11 trading-day identity owners；本 Phase 不重複捕捉其 state。
- E3A.10 NoiseTrader mutation/admission crosswalk。

## Affected Modules／Files／Contracts

- 新增 `StockMainAction/src/main/java/StockMainAction/model/CareerNoiseTraderDecisionOwnerSnapshot.java`。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/NoiseTraderAI.java`、`StockMarketModel.java` 與 `StockMainAction/src/main/java/StockMainAction/persistence/session/GameSessionRuntime.java`。
- 修改 `StockMainAction/src/main/java/StockMainAction/model/account/AccountLedger.java` 與 `model/user/UserAccount.java`，僅加入上述 key-guarded E3B.3 compile seam。
- 新增定向 owner/capture 測試，不擴展既有撮合或 UI 測試。
- 更新本 Phase、`docs/architecture/career-continuation-owner-inventory.md`、`docs/architecture/gaps.md`、E1–E4 master spec 與 `docs/gdd/09-next-phase-gameplay-plan.md`。

## Acceptance Criteria

1. 只有 active trusted Career root 可擷取；one-use permit 綁定 exact root/model、CareerId、generation、day、phase、tick、phase epoch、symbol 與 issuing thread，錯誤或重用一律拒絕。
2. 只接受有序且完整的八個 `NOISE_TRADER:1..8` slots；缺漏、重複、錯序、actor 型別或 model binding 不符時 fail closed。
3. model-level 與 actor-level quality/config 分別保存。Nullable quality/config 保留 null presence，不可改用預設值或 model cache；所有非 null config 轉成 detached scalar/value records。
4. 每個 slot 保存原始 `traderId` 並驗證固定身分 `NoiseTrader1` 至 `NoiseTrader8`。`traderId` 由 `getTraderType()` 回傳並參與 OrderBook 撤單篩選，不得當成純顯示文字。
5. 保存原始 `cooldownTicks`；不得使用會執行 `Math.max(0, cooldownTicks)` 的 `getCooldownTicksForSnapshot()` 代替。
6. Snapshot 不含 live actor/model/account/OrderBook/Stock/RNG/config object alias；actor slots 使用不可變 copied list。
7. Capture 不執行 tick、callback、decision、RNG draw 或任何 state mutation；General/Legacy/Sandbox 的行為不變。
8. 不重複捕捉 account、RNG、OrderBook、Stock 等既有 owners；不接 all-owner frame/restore/storage，Career storage 保持 `UNSUPPORTED`。
9. Phase、owner inventory、gaps 與 master progress 狀態同步；獨立 Reviewer 無未解 P0/P1。
10. 四個 `AccountLedger` typed order mutation methods 在 private owner-key 不符或為 null 時，於讀取／變更 account state 或 audit 前拒絕；合法 `UserAccount` wrapper 仍先驗證 exact authority、持有既有 account mutation lease，且不暴露 ledger/key。

## Test Strategy

- 執行一個定向測試範圍，覆蓋八 slot roster、raw cooldown/traderId、model/actor cache 分離、nullable config、detached immutable DTO、trusted root capture，以及 null/wrong owner key 不改變帳務/audit。
- 不跑完整 Maven suite、UI 或廣泛 runtime/相容性測試。未涵蓋的 thread/lock 時序、Legacy/Sandbox parity 與 workspace-external callers 列為 residual，不宣稱已驗證。

## Expected Evidence

- 欄位 writer/admission crosswalk 與 exact capture call chain。
- E3B.17 定向測試結果及 scoped whitespace check。
- AC 對照、source review、獨立 Reviewer 結論與 Git dirty-scope 限制。

## Risks

- 用 model config 覆蓋 actor cache 會丟失尚未下一 tick 注入的值。
- clamp cooldown getter 會改變 raw continuation state。
- 錯配 traderId 會改變依 trader type 撤單的對象。
- DTO 留下 config 或 actor alias 會保留可變 live graph。
- 寬泛 `StockMarketModel`／`NoiseTraderAI` dirty diff 限制以 Git HEAD 做完整 Phase 歸屬。

## Rollback

移除 E3B.17 DTO、capture permits/seams、定向測試與本 Phase 文件；不回滾 gameplay/accounting/RNG，也不變更舊 Career、Legacy、Sandbox 或其他既有 dirty work。Career persistence 繼續關閉。

## Open Questions

- 無待使用者決定的產品值。若 source crosswalk 發現 slot identity 不穩、未列出的 decision writer 或現有 lifecycle lock 不足，停止受影響實作並回 Planner/Architect。

## Implementer Boundary

只修改上述 NoiseTrader actor/model/root owner-only capture seam、AC10 指定的 key-guarded E3B.3 compile fix、定向測試與必要進度文件；不得擴及 all-owner frame、restore、storage、E3C/E4、公開 query 或 UI。不得新增無 key 的 public ledger mutation。

## Implementation Evidence（2026-11-14）

- E3B.17 新增 revision 1 immutable snapshot、model/actor scalar config copies、八個固定 actor slots、raw `traderId`／`cooldownTicks` 與 trusted root → model → actor one-use permit capture。
- E3B.3 compile follow-up 依 Architect 判定，四個 `AccountLedger` order reservation/release methods 增加 private owner-key identity gate；`UserAccount` 保留 exact authority check 與既有 mutation lease，僅傳入私有 key。未加入裸 public mutation route。
- 新增 E3B.17 trusted capture test 與 AccountLedger null/wrong-key no-mutation test。
- 獨立 Terra Max source review：AC1–AC8、AC10 有來源證據，無未解 P0/P1。當時 AC9 進度文件已同步至 inventory、gaps、E3 master spec、GDD；本 Phase 為 `DONE_WITH_RESIDUAL_RISK`。
- 本 Phase 最初的定向 Maven 命令在 shared recovery 前因 E3B.5 `CareerOrderBookOwnerSnapshot` 的 `OrderBook.MatchingMode`、E3B.13 `StockMarketModel` 缺 `Map`、E3B.6/E3B.14 capture permit 跨 package visibility、E3B.7 journal enum-copy helper 而停止，未執行測試。後續 shared compile recovery 已修復這些 blocker，production compile 通過，五個定向測試類別 22/22；NoiseTrader capture 與 AccountLedger owner-key 兩類別 2/2。工作樹含大量 dirty changes，無法只由 Git HEAD 歸屬所有來源。執行期 cooldown 邊界、permit replay/lock、Legacy/Sandbox parity 仍未驗證。
- Residual P2／未驗證：測試目前只驗 cooldown 初值為 0，未動態區分 raw cooldown 與負值 clamp；source 直接複製 raw 欄位。Permit 重用／異常名冊、合法 owner-key mutation、執行期鎖、Legacy/Sandbox parity、完整 Maven suite 與 UI 均未執行。
