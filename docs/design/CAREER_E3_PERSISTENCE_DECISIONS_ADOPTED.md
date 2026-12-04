# Career E3 持久化範圍與已採納初值

## 狀態

**產品初值已採納（2026-11-11）。** 本文件記錄 Phase 3B.10E3 的存檔容量、保留規則與儲存支援範圍。E3 仍 Pending；本決策不授權開啟 Career capture、save、load、restore 或 publish。

原生 UI 與驗收仍依使用者要求排在玩法完成後。

## 目前進度與事實

- E1 Career 日內階段／交易門控及 E2 收盤撤單／跨日恢復已完成；E2 有 29 項定向測試證據及獨立複審結果，未跑 UI 或完整 Maven。
- Career 新場次啟用 G-06；目前 `StockMarketModel` capture 與 root persistence gate 對 G-06 場次 fail closed。這是現行安全邊界，E3 完成前必須保留。
- 現有 V1／V2 snapshot、codec、detached restore 與 root publish 是一般 session 路徑，不能代表 Career exact continuation。V1 的 disk proof 是 fresh runtime、same JVM；不代表 OS process crash 或斷電恢復。
- V1 存檔預設上限為 64 MiB；目前寫入在不支援 `ATOMIC_MOVE` 時退回 best-effort replace，目錄同步可能回報 `PLATFORM_LIMITED`。寫入成功結果是在替換後才回報實際 mode，不能用事後檢查保證「拒絕時保留上一個有效存檔」。
- 舊模式 V1 size evidence 約為 2.61 MB（500 ticks）及 9.95 MB（5,000 ticks）；這不能推導 Career 30 日容量足夠。
- E0-6 要求首 30 日完整保存玩家交易、研究／證據、已送達 News、事件狀態、每日摘要與重要公開痕跡；30 日後仍須保存全生涯每日摘要、玩家交易／研究與重要語義事件。現有 bounded journal、最近交易查詢與情報保留無法回補已淘汰的全生涯資料。
- Career root permit 綁定原 model；一般 publish 會換 model／generation 並建立新的 journal／notebook。Career restore 需要獨立 trusted publish authority，在同一 commit 更新 model、permit、generation、研究、公開事實與 Career 歷史 owner。
- `UserAccount` 有 model lifecycle lock 外可呼叫的公開 freeze／unfreeze 方法。E3 需封閉或隔離 Career 的外部帳務 mutation，否則 root lock 不能單獨保證多帳戶、OrderBook 與 journal 屬於同一 capture 切面。

## 已採納的產品值

以下可調初值已由使用者整套採納；容量數字仍須以 Career 的 30 日 workload 實測。超過上限時依已採納 E0-6 規則原子拒絕新 save、保留上一有效檔，且明確回報。

| 項目 | 建議值 | 影響與邊界 |
|---|---:|---|
| Career 存檔最大編碼大小 | 128 MiB（134,217,728 bytes） | 每份存檔上限；高於現行 V1 64 MiB，但不能當作 30 日容量已足夠的證明。 |
| Career 解碼後內容上限 | 256 MiB（268,435,456 bytes） | 防止壓縮資料解開後無界增長；任何超限檔案拒讀。 |
| 詳細保留期 | 最近 30 個交易日 | 依 E0-6 保存完整指定內容及所有有研究引用／會影響決策的事實。 |
| 30 日以前的低價值報價／深度 | 每 60 logical ticks 彙整一桶 | 僅彙整未被研究引用、未供 actor 決策、也不是重要語義事件的重複展示資料；保留來源、時間區間、筆數、首末與極值，並明確標示為摘要。 |
| 全生涯不得丟棄 | 玩家委託／成交、研究假設／證據引用、重要語義事件與已採納 E0-6 要保留的事實 | 不因超過 30 日或容量壓縮而刪除；所有 fact reference 必須繼續解析到同一 Career 事實。 |
| 首發儲存支援範圍 | Windows 本機磁碟 | 僅在實際磁碟通過 strict durability capability 時開啟 Career 存檔；網路磁碟與未證實平台 fail closed。 |

**以上容量、留存粒度與平台範圍已採納。** Windows 本機磁碟只有在 strict durability capability 通過後才支援；目前 production backend 為 `UNSUPPORTED`。

## 架構建議（屬工程 gate，不需由實作者猜）

1. 先完成 continuation owner／version inventory：逐項列出 owner、revision、可變狀態、全部 mutation 路徑、capture boundary、restore authority、跨域驗證，以及未支援時的 fail-closed 條件。inventory 必須覆蓋 Career 執行中實際可切換的 actor／玩法能力。
2. Career 使用獨立版本化 envelope、trusted coordinator、私有 source bytes、opaque single-consume token 與安全 receipt。V1／V2 wire、fingerprint、低階 read／decode 與既有 latch 語義維持不變。
3. 可逐項重用 D2.3 已驗證的純 DTO adapter、帳戶／委託／RNG 驗證與 restore mutation guard 原則；不直接重用其整體 envelope／公開 publish 路徑，也不外洩 token-owned DTO／model alias。
4. Career restore 的單一 commit 必須同時切換 model、model 專屬 Career permit、Career ID、generation、intelligence journal、notebook 與全生涯歷史 owner；新 generation 使舊命令失效，穩定 research／fact ID 則跨 restore 保持不變。
5. 建立明確的 Career checkpoint pending boundary，凍結影響該 checkpoint 的 mutation；I/O 在 gameplay lock 外完成後重新核對 generation、day 與 checkpoint step。寫入失敗停止後續收盤撤單與日界推進；可能已替換但結果未知時 latch 並停止，不盲目重送。
6. 儲存能力須在任何 Career checkpoint/write 前完成 preflight，且使用獨立 strict write path；不可呼叫現有 repository 覆蓋存檔後才查看 `directorySync`。任何平台若不能證明 crash-safe durability，該場次持續 fail closed。
7. Career News 在 E3 尚未啟用；保存其明確 disabled capability state。E4 之後若啟用，必須新增完整 continuation 並通過相應 gate，不能借用 Sandbox latch。

## E3 Phase 拆分

E3A–E3C 已納入正式 Phase Spec。各前置 gate 未通過前，Career 存讀維持關閉。

### E3A：Owner Inventory 與 Strict Durability Gate

- **Goal：**封閉會影響 Career 下一步決策的 owner／version 清冊、帳務一致寫入邊界與 strict checkpoint storage 前置條件；不開啟 Career persistence。
- **In Scope：**owner／revision／mutation inventory；Career account mutation admission 或等價 snapshot barrier；儲存 capability preflight、無 fallback 寫入契約及未知結果分類。
- **Out of Scope：**Career envelope、restore/publish、逐單收盤 checkpoint、V1／V2 wire 修改、UI。
- **Dependencies：**E1／E2 Done；使用者確認首發平台範圍；ADR 補充帳務寫入邊界與 durability contract。
- **Acceptance Criteria：**inventory 涵蓋所有實際啟用狀態；capture 可序列化或凍結相關 Career mutation；strict durability 不足時寫入前拒絕且原 save 不變；無法判定 commit 結果時回報未知並 latch；Career save/load 仍 fail closed；V1／V2 行為不變。
- **Test Strategy／Evidence：**僅針對 Career admission、storage preflight／failure cutpoints；證明 unsupported capability 在任何寫入前拒絕、既有 save 保留、並行 mutation 不混入 capture。same-JVM 測試不能代替 crash-safe platform evidence。
- **Risks／Rollback：**account admission 或 durable backend 未閉合時保持 Pending；rollback 即維持 Career 存讀關閉，舊 V1／V2 不變。
- **Implementer Boundary：**不解除 G-06／News latch，不以既有 fallback 宣稱 durable。

### E3B：Career History Owner、Stable Identity 與 Envelope DTO

- **Goal：**建立 Career-specific immutable continuation DTO／envelope，含穩定 Career／research／fact ID、日界狀態、研究與實際啟用的決策狀態。
- **In Scope：**E0-6 全生涯歷史 owner；PlayerResearch／公開事實；G-06 exact DTO；OrderBook／Account／RNG／交易記錄／active actor state；核准容量、保留與確定性彙整。
- **Out of Scope：**正式 slot 寫入、Career publish、close checkpoint、UI、V1／V2 schema 改動。
- **Dependencies：**E3A Done；使用者採納 bytes／retention 值。
- **Acceptance Criteria：**每個影響後續決策的 owner 都有明確 DTO/version；stable fact reference 在新 generation 仍指向同一 Career 事實；彙整不刪玩家交易、研究引用或重要事實；未知 schema fail closed；V1／V2 wire／fingerprint 不變。
- **Test Strategy／Evidence：**定向 DTO round-trip／fingerprint、保留期限邊界與容量拒絕；此階段不開 Career 存讀入口。
- **Risks／Rollback：**漏存狀態會造成續玩分歧；rollback 關閉新 DTO 路徑，不覆寫舊存檔。
- **Implementer Boundary：**不得把 bounded cache 當全生涯歷史，不新增第二本帳或 matcher。

### E3C：Trusted Restore／Publish 與 Durable Close Checkpoints

- **Goal：**原子發布完整 Career root，並在收盤起點與每筆撤單後保存 durable checkpoint。
- **In Scope：**Career restored origin、opaque single-use restore token、model／permit／Career ID／journal／notebook／generation 同一 commit；generation-checked publish；`CLOSE_PENDING_START` 與逐單 checkpoint。
- **Out of Scope：**branch saves、解除舊場次 latch、降寫 V1／V2、UI。
- **Dependencies：**E3A／E3B Done；strict durability capability 與容量／retention 界線已核准並有證據。
- **Acceptance Criteria：**detached／stale generation 失敗時 current root 不變；publish 僅 commit 一次，舊 generation command 失效；restore 不重播 tick、撮合、撤單、結算或 RNG；每個 close step 必須先有 durable checkpoint 才進下一步；容量不足拒絕新 save 並保留上一有效存檔；未知 commit 不盲目重送。
- **Test Strategy／Evidence：**定向覆蓋 envelope、detached restore、single publish、stale generation、舊 latch、容量拒絕、close checkpoint failure points 與 order／account／journal 一致性。
- **Risks／Rollback：**publish bundle 部分切換、漏存 close 狀態或 fact reference 失效；rollback 停用 Career persistence，保留有效存檔及舊 V1／V2 路徑。
- **Implementer Boundary：**交易資產／持久化範圍的 Worker 與獨立 Reviewer 使用 `gpt-6.1-terra/max`。

## 儲存語義參考

Java 17 `Files.move(ATOMIC_MOVE)` 定義原子檔案移動，但沒有自行承諾斷電後目錄項目的耐久；`FileChannel.force(true)` 對本機裝置保證該 channel 的檔案內容與 metadata 寫入裝置。Windows `ReplaceFileW` 文件將 `REPLACEFILE_WRITE_THROUGH` 列為不支援；`MoveFileExW` 的 `MOVEFILE_WRITE_THROUGH` 有其指定語義，仍須由實作證據證明實際替換路徑符合 E3 checkpoint 契約。單靠方法名稱、原子可見性或 same-JVM 測試不足以開啟 Career 存讀。

- [Java 17 Files.move](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/file/Files.html)
- [Java 17 FileChannel.force](https://docs.oracle.com/en/java/javase/17/docs/api/java.base/java/nio/channels/FileChannel.html)
- [Windows ReplaceFileW](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-replacefilew)
- [Windows MoveFileExW](https://learn.microsoft.com/en-us/windows/win32/api/winbase/nf-winbase-movefileexw)

## 已完成的決策與下一步

- 已採納上表整套容量、30 日後摘要粒度及 Windows 本機磁碟支援範圍。
- E3A 正式規格及架構決策見 [E3A Phase Specification](../implementation/PHASE_3B_10_E3A_CAREER_CAPTURE_DURABILITY_GATE.md)、[E3A ADR](../architecture/adr-career-persistence-e3a.md) 與 [owner inventory](../architecture/career-continuation-owner-inventory.md)。
- Career 存讀仍關閉；owner／帳務 mutation 邊界和 strict durability backend 尚未閉合。
