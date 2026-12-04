# GameSession Persistence Codec V1 Contract

狀態：`PHASE_2F.2D_IMPLEMENTED`

本文件定義 `GameSessionSnapshot` 的 durable JSON codec 邊界。它不把 snapshot
變成第二個 runtime，也不讓 persisted bytes 直接修改 live model。

## 1. 唯一責任

```text
GameSessionSnapshot
        ↓ validate + canonical encode
Versioned JSON envelope
        ↓ strict parse + digest + schema validate
GameSessionSnapshot
```

codec 只負責：

- 將 immutable snapshot 編碼為 UTF-8 JSON；
- 將 envelope version 與 snapshot schema version 分開驗證；
- 對 payload 做 deterministic canonical bytes 與 SHA-256；
- 在 decode 時 fail closed，不執行 live model mutation。

codec 不負責：

- `StockMarketModel`、`OrderBook`、`UserAccount`、Goal、Belief 或 Risk；
- detached restore 或 atomic publish；
- Save UI、slot UI、autosave、Career 或 cloud storage。

## 2. V1 envelope

目前固定值：

| 欄位 | 值／語意 |
| --- | --- |
| `formatMagic` | `STOCK_GAME_SAVE` |
| `envelopeVersion` | `1` |
| `snapshotSchemaVersion` | `1` |
| `gameBuildVersion` | `UNKNOWN`（目前沒有可作為 runtime contract 的 build version） |
| `saveId` | bounded `SaveId` token |
| `displayName` | optional bounded player-facing label；只在 envelope metadata，空白值省略 |
| `createdAt` | snapshot capture time 的 ISO-8601 `Instant` |
| `savedAt` | codec/write metadata 的 ISO-8601 `Instant` |
| `logicalTick` | 直接取自 `snapshot.session().tick()` |
| `payloadBytes` | canonical payload UTF-8 byte count |
| `payload` | `GameSessionSnapshot` JSON object |
| `integrity.algorithm` | `SHA-256` |
| `integrity.digest` | payload bytes 的 lower-case hexadecimal digest |

`logicalTick` 的 authority 是 snapshot，不是檔案寫入完成時間。`savedAt`、build、
saveId、displayName、payload size 與 digest metadata 不得被 simulation decision 當作
gameplay truth。`displayName` 不在 canonical payload 內，因此不會改變 semantic
fingerprint。

## 3. JSON 與 deterministic policy

- encoding 固定 UTF-8，並以 strict decoder 拒絕 malformed byte sequence；
- property ordering 使用 Jackson sort properties，map entry 使用 key ordering；
- unknown envelope、payload 與 nested fields 採 `IGNORE_UNKNOWN`，以保留未來診斷欄位空間；
- V1 required fields 由 codec 明確檢查，缺少 authoritative root/metadata/integrity
  欄位直接拒絕；
- unknown／unsupported enum 由 typed Jackson enum 或既有 snapshot validator 拒絕；
- `NaN`／非有限值不得以 bare JSON number 寫出，Jackson 以 quoted non-numeric
  representation 保存既有 technical-indicator NaN sentinel；
- `Infinity`、overflow、負數或不可能的 domain 值在 DTO constructor、codec 或
  `GameSessionSnapshotValidator` 任一層 fail closed；
- timestamp 使用 ISO-8601 `Instant`，不依賴 locale 或 timezone default。

## 4. Integrity 與版本拒絕

digest 只覆蓋 canonical `payload` bytes，不覆蓋自己，也不把 envelope metadata
混入 gameplay snapshot。decode 順序為：

```text
strict UTF-8 / JSON
  → required envelope fields
  → magic / envelope version / snapshot schema version
  → payload canonical bytes / declared size
  → SHA-256 algorithm / digest
  → snapshot record decode
  → GameSessionSnapshotValidator
```

V1 只支援 envelope 1、snapshot schema 1。未來版本與不支援的舊格式均拒絕，沒有
silent migration。corrupt、truncated、wrong magic、missing digest、unknown digest
algorithm、digest mismatch、invalid JSON 與 oversized save 都回傳 typed
`SaveCodecException`。

## 5. 大小與 API

`GameSessionSaveCodec.DEFAULT_MAX_SAVE_BYTES = 64 MiB`。encode 與 decode 都限制
envelope／persisted bytes，並另檢查 payload size；repository 也有獨立同值上限。

主要 implementation：

- `StockMainAction.persistence.codec.GameSessionSaveCodec`
- `StockMainAction.persistence.codec.SaveCodecException`
- `GameSessionSaveCodec.EncodedSave`
- `GameSessionSaveCodec.DecodedSave`

Save Manager 使用 `inspect(byte[])` 讀取 bounded envelope 與有限的 payload metadata，
不建立 `GameSessionSnapshot`，也不執行 restore 或 publish；因此列出多個 slot 不會以
完整 session restore 作為 inventory 操作。真正 Load 仍只使用 `decode(byte[])`。

codec 依賴既有 `jackson-databind:2.17.2`，沒有新增 Maven dependency。

## 6. 邊界驗收

- encode→decode 保持 snapshot semantic fingerprint；
- 相同 snapshot、saveId、savedAt 的 payload 與 envelope bytes deterministic；
- UTF-8 actor／text、特殊字元與 technical NaN 有測試證據；
- codec 直接引用 `StockMarketModel` 的數量為 0；
- codec 不執行 tick、RNG draw、sequence allocation、matching、settlement、Goal、
  Belief、Risk 或 price mutation。
