# ADR Addendum：Schema 2 公開 DTO 與 Restore Alias（D2.3）

## 狀態

**ACCEPTED — API ownership clarification（2026-11-06）。** 此 addendum 釐清 D2.3 AC3／AC4 的範圍，不開啟正式 V2 save/load/publish gate，也不改變 Schema 1 契約、G-06 或 News latch。

## Context 與 Current State Evidence

D2.3 AC3 要求公開 codec 可 decode 合法 Schema 2；AC4 原文「公開 caller 不可取得 schema 2 model／DTO alias」若被解讀為禁止任何 public caller 取得任何 Schema 2 DTO，會與 AC3 衝突。

- `GameSessionPersistenceService.read()` 公開回傳 decoded DTO；它本身不是已建立 restore token 的 source alias。公開 codec／低階 read 可讀出與存檔相同內容，不是保密邊界，也不賦予 restore authority。
- 現有 `loadAndPublish()` 會把同一 `decoded.snapshot()` 送進 restore，成功時又把同一 `decoded` 放入 `LoadResult`。若直接打開 Schema 2 restore／publish，成功結果會洩漏 token 所持 source DTO。現有 V2 公開 restore／publish 仍拒絕，因此這是開 gate 前要修正的潛在問題，不是已發生的 V2 publish 行為。
- D2.2 ADR 對 detached model、source DTO 與 permit 明定 commit 前獨占；`GameSessionRuntime.currentModel()` 保持既有 publish 後 model 存取契約。
- `SaveResult` 含 snapshot 與 encoded bytes；若玩家正式 gateway 直接回傳 V2 result，會洩漏不適合玩家 API 的原始狀態。

## Constraints

1. 保留 D2.3 AC3：公開 codec 及既有低階 `read()` 可 decode 獨立 Schema 2 DTO。
2. DTO 不構成 restore authority，亦不宣稱阻擋任意同 JVM 程式或可讀原始 save bytes 的呼叫者。
3. Commit 前不得讓一般 caller 取得 token-owned source DTO、detached model／child alias、fingerprint 或 permit。
4. 保留既有 `read()` descriptor 與行為、`loadAndPublish()`／`LoadResult` record 契約及 Schema 1 語義；正式 Schema 2 仍須遵守 D2.3 release gate。

## Decision

1. 正式 Schema 2 restore 使用固定用途的可信 coordinator 從其私有 bytes 解碼、驗證並建立 opaque single-consume token；不得接受 caller 提供的 `DecodedSave`／snapshot 作為可信 source。必要時 coordinator 複製並隔離巢狀可變物件。
2. Commit 前 token source DTO、detached model／child alias、fingerprint 與 permit 不得外逸。Publish 前保留既有鎖序、generation／research revision／clock lease 檢查，以及 source、fingerprint、projection、actor/account/order graph 和必要 raw ID exact recheck。
3. 新增具獨立名稱的正式 V2 load API，只回安全 receipt，例如 SaveId、已發布 generation 與明確核准的 metadata；不得回 token、source DTO、model 或 raw bytes。Player-facing V2 save 同樣只回安全 receipt。
4. 舊 `read()` 保持 low-level DTO semantics。舊 `loadAndPublish()`、`LoadResult` record components 及 V1 行為維持相容；舊 load 對 V2 持續 fail closed。正式玩家 V2 操作須走新的安全 API。
5. Career 玩家查詢是另一個有資訊權限的 projection；安全 receipt 不取代 query/data access policy。

## Alternatives 與 Trade-offs

- **把舊 `LoadResult.decoded` 對 V2 改成 null／例外：不採用。** 會改變既有公開結果語義。
- **把 `LoadResult` record 改 class：不採用作首選。** 可能影響 record reflection、binary 與 caller 預期。
- **新增安全 receipt API：採用。** 增加一條正式路徑，但保留舊低階／V1 契約並封住 token source alias。
- 保留公開 decoder 表示資料內容不是對同 JVM caller 的機密；本決策只劃分 restore ownership 與正式玩家 API 的回傳資料。

## Migration、Compatibility 與 Rollback

先依本 addendum 更新 D2.3 Phase AC，再實作 safe receipt／trusted coordinator；完成定向驗證與獨立 Review 後才評估正式 V2 gate。D2.3 AC7／AC9／AC11 及整體 release review 未完成前，V2 仍 fail closed；G-06／News latch 不變。

Rollback 關閉新 V2 public load／save route 並維持 V2 fail closed，保留既有檔案，不降寫。若目標改為防止能讀原始 bytes 或執行任意同 JVM 程式的 caller 看見 Schema 2 內容、需變更舊 record／wire contract，或可信 source 仍可能被 caller 改寫，重開本決策。

## Acceptance 對 D2.3 的補充

- 獨立 public decode DTO 不能作為可信 V2 restore source。
- 正式 V2 safe load 成功時 receipt 不含 DTO／model／token／bytes；正式玩家 save result 不含原始 V2 state。
- 舊 V1 路徑保持契約；stale generation／research、clock lease、失敗清理及 G-06／News repository zero-I/O gates 不退化。
- Public codec／low-level read 可回傳獨立 Schema 2 DTO，但不構成正式 V2 publish 的成功證據。

## Reopen Trigger

改變 public codec／低階 read 契約、record／wire 格式、trusted coordinator ownership、token alias 邊界，或將本 API 擴張為對任意 JVM caller 的保密承諾時，重開本 addendum。
