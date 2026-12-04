# Phase 3B.10E3A.7 — Career candle-pattern signal query denial

## 狀態

`DONE_WITH_RESIDUAL_RISK`。定向行為驗收通過 2/2：Career 公開 getter 在 null tracker sentinel 下仍先拒絕；Retail／institutional model snapshots 保留核准的 score／label；Legacy public virtual getter dispatch 與 News Sandbox 原 getter 行為維持。獨立複核沒有未解 P0–P3。本切片不完成 E3A.7、E3A、Career 啟動或存檔。

## Phase ID 與 Goal

- **Phase ID：** `PHASE_3B_10_E3A_7_CAREER_CANDLE_PATTERN_SIGNAL_QUERY_DENIAL`
- **Goal：** 封閉 Career 一般呼叫端直接取得 `CandlePatternAnalyzer.Signal` 的路徑，同時保留 NPC 在 model-owned 決策快照中的既有 candle signal。

## In Scope

- Career 固定資訊路徑呼叫 `StockMarketModel.getCandlePatternSignal()` 時，在讀取 tracker 前拒絕。
- 將 `createMarketSnapshot()` 與 `createInstitutionalMarketSnapshot()` 轉至 private model-owned signal 讀取 helper，保留 NPC 決策輸入。
- GENERAL／Legacy／Sandbox 透過原公開 getter 的既有呼叫語義及結果維持不變。
- 更新既有 E3A.7 candle facts ADR、owner inventory、parent Phase 與 gaps 的進度證據。

## Out of Scope

- 改變蠟燭生成、Signal 分數／標籤、NPC 策略、`MarketSnapshot` 契約或任何市場／帳務行為。
- 將 pattern／score／confidence 加入 Career 公開市場 facts、formal query、research 或 UI。
- 精確 continuation DTO、存檔 wire、Career persistence/startup、原生 UI。

## Architecture Decision Reference

- [E3A.7 Career information boundary ADR](../architecture/adr-career-information-boundary-e3a7.md)，既有「Career candle facts projection and continuation query denial」決策。
- [E3A.7 Career raw-information boundary Phase](PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md)。
- [Career continuation owner inventory](../architecture/career-continuation-owner-inventory.md)。

## Dependencies

- 已採納的 Career candle facts contract 僅提供 bucket、OHLC、volume 與 closed 狀態。
- Career NPC 決策仍可消費內部 signal；一般公開 query 不得從 raw getter 取得 signal。
- Career persistence 保持 `UNSUPPORTED`；Gate A/B 仍依 parent Phase 獨立收斂。

## Affected Modules／Files／Contracts

- `StockMainAction/src/main/java/StockMainAction/model/StockMarketModel.java`
- `docs/architecture/adr-career-information-boundary-e3a7.md`
- `docs/architecture/career-continuation-owner-inventory.md`
- `docs/architecture/gaps.md`
- 本 Phase 與 `PHASE_3B_10_E3A_7_CAREER_RAW_INFORMATION_BOUNDARY.md`

## Acceptance Criteria

1. Career 呼叫公開 signal getter 於讀取 tracker 前，以固定資訊路徑拒絕；不回傳 pattern、score、confidence、label 或 actionability。
2. Career model-owned NPC snapshot producer 改走 private helper，仍保留原有 score／label 輸入；不把 private helper 暴露為 public query。
3. GENERAL／Legacy／Sandbox 保持原公開 getter 路徑；model-internal 非 Career 消費者仍呼叫原 virtual getter，保留既有相容語義。
4. Public Career candle DTO 及 formal/public query schema 不新增欄位；撮合、帳務、隨機數與 candle tracker 狀態不變。
5. Production source compile 與 caller inventory 確認公開 Career 路徑封閉、兩個 NPC producer 只使用 private helper；定向行為驗收證明 Career denial、NPC 信號保留及 Legacy／Sandbox 相容。
6. 獨立 Review 未留下未解 P0／P1；未通過時不得完成本 Phase。

## Test Strategy

- 後續定向驗收只覆蓋：Career 公開 getter 拒絕、兩個 NPC producer 在 Career 仍能取得既有 signal、Legacy／Sandbox getter 與 producer 相容。
- 使用 null tracker sentinel 證明 Career guard 在 tracker dereference 前執行；比較 Retail 與 institutional `MarketSnapshot` 的 candle score／label。
- 不執行完整 Maven suite、UI 或無關玩法測試。

## Expected Evidence

- Production compile 成功。
- `rg` caller inventory 與 source inspection 證明所有 public getter 消費點已移至 private model-owned helper。
- 後續 Career denial／NPC compatibility 定向測試與獨立 Reviewer 結果。
- 獨立 Reviewer 對本 Phase spec、source diff、相容性與資訊邊界的檢查結果。

## Risks

- 若把 NPC producer 留在公開 getter，Career tick 將因拒絕而中斷。
- 若把 pattern signal 加入 public candle projection，會擴張已採納資訊契約並需要新的產品／架構核准。
- 此切片不驗證其它 E3A.7 raw aliases，也不開啟 Career 啟動或 persistence。

## Rollback

若 NPC 行為相容無法維持，回退本切片的 getter guard 與 private helper routing；保留既有 Career public candle facts boundary，並維持 Career startup/persistence 關閉。不得以公開 raw signal getter 作為 Career fallback。

## Open Questions

- 無；未來若要在 Career 對玩家提供 candle-pattern signal，須先定義並核准獨立 typed fact/query contract。

## Implementer Boundary

只修改本 Phase 列出的 model getter/helper 與文件；不修改 actor、UI、strategy、candle aggregation、OrderBook、帳務或存檔格式。未執行的行為測試必須明確記錄，不得標為 PASS。

## Implementation Evidence (2026-11-13)

- `mvn -q -DskipTests compile`: **PASS** (`COMPILE_OK`).
- Production caller scan found the two NPC snapshot producers routed through `getCandlePatternSignalForModelDecision()`. The only remaining call to the public getter is the non-Career branch inside that private helper; no UI, formal query, research, or test directly calls the model getter.
- Scoped `git diff --check` reported no whitespace errors; Git reported only its existing LF-to-CRLF normalization notice for `docs/architecture/gaps.md`.
- `mvn -q '-Dtest=StockMarketModelCareerCandlePatternSignalAcceptanceTest' test` passed 2/2. Career direct public getter rejected with the approved fixed message while the tracker field was null, then Retail and institutional model snapshots retained the same expected candle score/label without mutating tracker state.
- Legacy's overridden public getter was invoked by both internal NPC snapshot producers, preserving virtual dispatch; News Sandbox's public getter and both NPC snapshot producers retained the tracker signal. The production source scan found only the non-Career branch inside the model-owned helper calls the public getter.
- Independent Reviewer found no P0–P3. Full Maven suite/UI and unrelated strategy/matching behavior were not retested; Career candle signal remains absent from all public DTOs and queries. Exact continuation, Career startup/persistence, and remaining E3A.7 boundaries stay open.
