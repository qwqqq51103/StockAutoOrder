# ADR：E3B owner capture 編譯修復與跨 package permit bridge

## 狀態

已採納（2026-11-14，Architect source review）。此 ADR 僅規範既有 E3B owner capture 編譯修復，不新增 owner 或 persistence capability。

## Context 與 Current State Evidence

定向 Maven compile 被 E3B.5、E3B.6、E3B.7、E3B.13、E3B.14 共用 source 中的型別／可見度錯誤阻擋。已定位：`MatchingMode` 是 `model.core` 的 top-level enum；`StockMarketModel` 缺少 `Map` 型別引用；`SimulationOwnedPublicIntelligenceJournal.CareerOwnerState` 呼叫 enum map/set defensive-copy helpers 但 helper 不存在；E3B.6 `OrderBook` 需要呼叫 permit 的 engine-lock capture；E3B.14 `OrderBook` 另外呼叫 package-private `revoke()`，而 permit 所屬 `StockMarketModel` 已有 revoke 的 `finally`。

這些錯誤不代表撮合、DTO、owner state、sequence 或 Career persistence 需要改變。E3B.3 另有的 nested reservation／`HashSet` 符號錯誤已在其自己的 follow-up 修正，不屬於本 ADR。

## Constraints

- 保留 E3B.5–E3B.14 已採納 DTO、owner、lock order、trusted root 與 one-use permit boundary。
- 不改交易結果、撮合順序、history/sequence、nullable value、coverage 或 retention semantics。
- 不公開可自行建構的 permit，不增加任意 callback、一般 query 或裸 revoke API。
- 不接 all-owner frame、restore、Career save/load/publish、E3C 或 UI。

## Decision

1. E3B.5 owner DTO 使用既有 top-level `StockMainAction.model.core.MatchingMode`；不新增或複製 enum。
2. `StockMarketModel` 的缺失 `Map` 型別使用明確 import 或 fully qualified type；不得改變 map contract。
3. `SimulationOwnedPublicIntelligenceJournal.CareerOwnerState` 以 private static helper 建立 `EnumMap`／`EnumSet` 防禦性副本，並以 `Collections.unmodifiableMap/Set` 封裝。保留 enum natural iteration order、稀疏 key、空集合與 Map 可容許 null value 的語義；不使用 `Map.copyOf`。
4. E3B.6 僅將 `CareerPublicMarketActivityCapturePermit.captureUnderEngineLock(OrderBook)` 作為受限 public bridge。permit constructor 保持非 public；capture 必須保留原有 issuing-thread、exact book、engine-lock、model lifecycle、`orderBookLock`、root permit、stamp、active/one-use checks。OrderBook 仍在原路徑持有 engine lock；StockMarketModel 仍於 finally revoke。
5. E3B.14 不公開 `CareerTransactionHistoryCapturePermit.revoke()`。移除 OrderBook 跨 package 呼叫，由既有 `StockMarketModel` owner finally 負責 revoke 並釋放 `orderBookLock`。

## Alternatives 與 Trade-offs

- 不新增第二個 MatchingMode、替代 mapping type 或調整 DTO 欄位；這些會擴大既有契約。
- 不用 `Map.copyOf` 或 HashMap；可能改變 null value 語義或 enum iteration order。
- 不公開整個 permit 或其 revoke 操作，也不放寬 thread／book／lock／stamp／one-use 驗證。
- 不搬移 `model` 與 `model.core` packages；避免大型 package migration。
- 受限 public bridge 增加 Java 可見度，但呼叫仍要求不可自行建立的有效 permit 並通過完整 capture boundary；它不提供玩家資訊 query。

## Migration 與 Compatibility

無 wire format、schema、DTO revision、migration 或 data rewrite。僅修正型別解析、collection defensive-copy helper 與既有跨 package capture seam；Legacy/Sandbox 撮合行為、Career owner payload、public player projection 與 storage capability 不變。

## Rollback

回退此 ADR 對應的 compile-only 修正及受限 bridge，保留其他 owner 的 dirty/untracked work。回退會恢復目前 compile failure，不能作為 Career save 或交易資料回退。

## Reopen Trigger

若需放寬 root/model/book identity、thread、stamp、lock、active/one-use validation；讓外部 caller 建立 permit 或 revoke 其他 owner permit；改變 enum/map null/order semantics；變更 DTO/data contract；或將 bridge 用於一般 Career query，停止並重新交 Architect。

## 後續 Phase 限制

Compile recovery 通過不代表 E3B 完成、Career 可存讀或遊戲可跨日續玩。後續 owner Phase 必須沿用此處受限 permit route，不得因 public Java visibility 推論其為玩家可用 API。
