# Triển khai mục 1.5 — tái dựng, phân loại và lưu trữ event

## Integration update - 15 November 2026

The running application now selects IntegratedAnalysisGateway with Member 2's real
parser and Member 5's search/statistics. Preview-reader descriptions below record
the original Member 3 implementation; that reader is now kept only for comparison
tests. Java 21 is the current runtime and compiler target. See INTEGRATION.md and
MERGE_LOG.md for current contracts, outcome safeguards and combined validation.

Nguồn yêu cầu: `Auditd_Log_Analyzer.pdf`, mục 1.5 (trang 2), các hợp đồng liên quan
ở mục 2.1, 3.1–3.2, 3.8, 4.1, 4.4–4.6, 5.1–5.4 và tiêu chí AT-01/02/03/07
ở mục 8. Tài liệu này mô tả module đã triển khai, các quyết định cần bàn giao cho
thành viên 1–2 và kiểm thử trong repository.

## Phạm vi và vị trí mã

| Package | Thành phần | Vai trò |
| --- | --- | --- |
| `com.auditlens.service` | `EventAssembler` | Gom nhóm, giữ record, sắp xếp event, gọi classifier |
| `com.auditlens.service` | `EventClassifier` | Chọn subtype, trích xuất trường được hỗ trợ, chuẩn hóa outcome |
| `com.auditlens.repository` | `EventRepository` | Hợp đồng lưu trữ đúng mục 5.3 |
| `com.auditlens.repository` | `InMemoryEventRepository` | Danh sách private, snapshot chỉ đọc |
| `com.auditlens.model` | `AuditRecord`, `EventKey`, `AuditEvent`, năm subtype, enums | Model tối thiểu để module chạy độc lập, cần thống nhất với thành viên 1 |
| `com.auditlens.api` | `EventRowMapper`, `ImportSession` | Chuyển domain sang giao diện và mang kết quả import hoàn chỉnh |
| `com.auditlens.demo` | `PreviewAnalysisGateway` | Reader hiện có được nối vào assembler/classifier thật |
| `com.auditlens.controller` | `MainController` | Chủ sở hữu repository; commit thành công hoặc Clear trên UI thread |

Không triển khai parser đầy đủ của thành viên 2, search/statistics mới của thành viên 5,
database, correlation giữa các file, live collection hoặc kết luận an ninh.

## Hợp đồng model và service

```java
var assembler = new EventAssembler(new EventClassifier());
List<AuditEvent> events = assembler.assemble(records);
EventRepository repository = new InMemoryEventRepository();
// Sau khi toàn bộ import hoàn tất, trên thread sở hữu repository:
repository.clear();
repository.addAll(events);
```

- `AuditRecord(recordType, key, fields, rawLine, lineNumber)` là record bất biến;
  map được copy, số dòng bắt đầu từ 1. `getField()` trả `null` nếu thiếu trường.
- `EventKey(node, timestamp, serial)` so sánh theo giá trị; timestamp là `Instant`.
  Node thiếu được chuẩn hóa thành `""`. Hai host không có node đáng tin cậy trong
  cùng một file có thể vẫn trùng khóa; đây là giới hạn dữ liệu, không suy đoán host.
- `AuditEvent` là lớp abstract. Năm lớp con final kế thừa trực tiếp, trả category
  và summary đa hình; record/details được copy và không cho sửa từ bên ngoài.
- Các trường chuỗi tùy chọn của event dùng `""` khi thiếu; UI hiển thị `Unknown`.
  `EventOutcome` luôn có giá trị, không dùng `null`.
- `assemble(List<AuditRecord>)` trả `List<AuditEvent>` chỉ đọc. Đầu vào rỗng trả
  danh sách rỗng. Không thay đổi đầu vào hoặc đọc file trong assembler.
- `classify(List<AuditRecord>)` cần nhóm không rỗng, có đúng một khóa. Nhóm rỗng
  hoặc lẫn khóa ném `IllegalArgumentException`; collection/phần tử `null` bị từ chối.
- Services/model/repository chỉ dùng Java chuẩn và các lớp domain; không import JavaFX.

## Gom nhóm và bảo toàn bằng chứng

Assembler dùng `LinkedHashMap<EventKey,List<AuditRecord>>`, thêm record theo thứ tự
đầu vào từ parser. Record xen kẽ được đưa về đúng nhóm; cùng serial nhưng khác node
hoặc timestamp vẫn là các event riêng. Record gốc được tham chiếu lại, không bị tạo
mới hoặc loại trùng. Kết quả sắp xếp theo timestamp, serial, node (thứ tự chuỗi tự nhiên).

Event chỉ có một phần record vẫn được giữ. Không có cờ ngụ ý event đã đầy đủ.
Raw text, số dòng, record lạ và mọi PATH trong nhóm được bảo toàn. Hai lần import
không chia sẻ bảng gom nhóm. Vòng lặp gom nhóm/phân loại kiểm tra interruption và
hủy bằng `CancellationException`, không sửa repository đang hoạt động.

## Phân loại và dữ liệu chuyên biệt

| Ưu tiên | Record xuất hiện trong nhóm | Kết quả |
| --- | --- | --- |
| 1 | `EXECVE` | `ExecutionEvent` |
| 2 | `USER_AUTH`, `USER_ACCT`, `USER_LOGIN`, `LOGIN` | `AuthenticationEvent` |
| 3 | `SYSTEM_BOOT`, `SYSTEM_SHUTDOWN`, `SERVICE_START`, `SERVICE_STOP` | `SystemEvent` |
| 4 | `PATH` nếu chưa thuộc nhóm trên | `FileSystemEvent` |
| 5 | Còn lại, gồm `CONFIG_CHANGE` không được hỗ trợ | `GenericAuditEvent` / `OTHER` |

Classifier áp dụng ưu tiên độc lập với thứ tự xuất hiện của các loại record.
`EXECVE + PATH` luôn là execution; record lạ đi cùng execution vẫn được giữ trong event.

- Execution: executable/UID/AUID/PID từ SYSCALL; `a0`, `a1`, ... từ EXECVE theo chỉ
  số, kể cả khi trải trên nhiều record. Dừng trước chỉ số bị thiếu. Giá trị đầu tiên
  của một chỉ số được dùng nếu trùng; raw evidence vẫn giữ đủ. Command là best effort,
  không khôi phục shell quoting, không giải mã hex hay ghép argument dạng chunk.
  Summary dùng “Execution activity”, không khẳng định lệnh đã thực thi thành công.
- Authentication: account, terminal, source address từ các record xác thực hỗ trợ;
  action giữ tên record và `op` để phân biệt `USER_ACCT` với `USER_LOGIN`.
- File system: giữ danh sách nhiều PATH, kể cả đường dẫn lặp. Operation chưa biết
  trả chuỗi rỗng; không suy diễn từ PATH hoặc syscall number.
- System: action theo record và service từ `unit`.
- Generic: summary có loại record hiện có; các trường chưa hiểu vẫn xem được trong raw.
- Trường chung không được lấy từ record lạ để ghi đè giá trị của record chuyên biệt.
  Không tra UID bằng cơ sở tài khoản của máy đang chạy ứng dụng.

## Outcome và ranh giới với parser

Đây là bảng ánh xạ hiện thực, cần bàn giao cho thành viên 2:

| Record | Trường đã parse | Thành công | Thất bại |
| --- | --- | --- | --- |
| `SYSCALL` | `success` | `yes` | `no` |
| Bốn loại authentication ở trên | `res` | `success` | `failed`, `failure` |
| Bốn loại system ở trên | `res` | `success` | `failed`, `failure` |

Giá trị so sánh không phân biệt hoa/thường. Mọi giá trị khác hoặc thiếu trường đều
không tạo bằng chứng outcome. Nếu cả nhóm không có kết quả dùng được, outcome là
`UNKNOWN`. Một kết quả rõ ràng đi cùng record không có kết quả vẫn được giữ; nếu có
cả success và failure thì dùng `UNKNOWN` và thêm `Outcome note` giải thích xung đột.
Category và outcome là hai quyết định độc lập.

Classifier chỉ đọc trường đã parse trong đúng loại record, không tìm `res`/`success`
trong raw text hoặc trường `msg` tùy ý. Parser chính thức phải chỉ đưa kết quả đã
xác định đúng ngữ cảnh vào map; không ép nhiều scope mâu thuẫn thành một giá trị.

Reader preview vẫn giới hạn raw Auditd UTF-8, 64 MiB/200.000 dòng và tập cú pháp cũ.
Điều chỉnh tối thiểu để bảo vệ hợp đồng mục 1.5:

- Chỉ đưa nested fields từ `msg` của loại authentication được hỗ trợ vào map.
- Bỏ qua `success`/`res` bị lặp, kể cả trùng giữa outer và nested scope; raw vẫn còn.
- Không mở rộng envelope `msg` bị lặp.
- BOM đầu file được bỏ qua để nhận diện header nhưng vẫn giữ trong raw record.

Đây không phải bộ kiểm chứng đầy đủ ngữ pháp Auditd. Trường lặp không phải outcome
vẫn dùng quy ước lấy giá trị đầu tiên của preview; dữ liệu mã hóa chưa hỗ trợ được giữ nguyên.

## Repository và vòng đời import

API giữ đúng PDF: `add`, `addAll(Collection<AuditEvent>)`, `findAll`, `clear`, `size`.
Danh sách nội bộ là private; giữ thứ tự thêm và các event trùng. `addAll` kiểm tra/copy
toàn bộ collection trước khi sửa dữ liệu, vì vậy một batch chứa `null` không bị thêm dở.
`findAll` trả snapshot chỉ đọc; snapshot cũ không đổi khi repository được cập nhật.

`MainController` sở hữu repository qua interface. Worker tạo một `ImportSession`
hoàn chỉnh với domain events, diagnostics và metadata. Session copy domain list và
tạo DTO bằng `EventRowMapper` một lần; không cho bên gọi truyền bộ DTO độc lập.
Repository sau commit chứa đúng các domain object của session hiện hành.

Luồng thành công trên UI thread: `clear → addAll(domainEvents) → đổi session → refresh
views → mở lại Open/Demo/Clear`. Worker không giữ reference repository. Khi import
lỗi/hủy, giữ nguyên repository và session cũ. File rỗng thành công thay dataset bằng
rỗng; file chỉ có lỗi thay dataset bằng rỗng và giữ diagnostics. Clear khi không import
xóa repository cùng trạng thái UI; Clear/Open/Demo bị chặn khi đang import.

Repository là single-owner, không phải cấu trúc thread-safe. `clear/addAll` là commit
được điều phối theo mục 5.4, không phải transaction có rollback cho lỗi VM/OOM.
Search và statistics đọc projection bất biến của cùng session, không có repository thứ hai.

## Đối chiếu kiểm thử với PDF

| Yêu cầu | Bằng chứng tự động |
| --- | --- |
| 1.5, 5.1, AT-02: xen kẽ, composite key, serial dùng lại | `EventAssemblerTest.interleavedRecordsAndReusedSerialsRemainSeparateWithOriginalOrder` |
| 3.2, 5.1: thứ tự timestamp → serial → node | `EventAssemblerTest.eventOrderUsesTimestampThenSerialThenNodeRatherThanEncounterOrder` |
| 5.1: node rỗng, không loại trùng | `EventAssemblerTest.missingNodeHasValueIdentityAndDuplicateEvidenceIsNotRemoved` |
| 5.1: input rỗng, event thiếu vẫn xem được | `EventAssemblerTest.emptyAndTruncatedInputRemainInspectable` |
| 5.2, AT-03: năm subtype và mọi mức ưu tiên | Các test tham số `classifiesEverySupportedTypeAndKeepsUnknownEvidence`, `precedenceIsIndependentOfRecordOrder` |
| 5.2: outcome theo loại record, thiếu và xung đột | `outcomeUsesOnlySupportedRecordSpecificFields`, `missingOrUnknownResultsDoNotOverrideExplicitEvidenceButConflictDoes` |
| 4.4, AT-07: nhiều PATH, raw, dữ liệu chuyên biệt | `executionExtractsScopedFieldsAndAllPathsWithoutGuessingAccountsOrHex`, test defensive copy và integration projection |
| 5.2: nested/repeated result không được tin tùy tiện | `EventProcessingIntegrationTest.previewReaderDoesNotPromoteRepeatedResultsOrUnsupportedNestedScopes` |
| 1.5, 5.3: repository operations, snapshot, batch hợp lệ | Toàn bộ `InMemoryEventRepositoryTest` |
| 5.4: không đưa dữ liệu import dở vào active repository | `UiSmokeTest`: chặn worker bằng latch, kiểm tra repository/session cũ trong khi busy |
| 3.1, 3.8, 5.4: thay thế, lỗi, hủy, empty, Clear | `UiSmokeTest`: import thất bại sau chuẩn bị; thiếu file; hủy worker; empty/malformed; clear/reload |
| AT-01: counts chính xác xuyên qua pipeline thật | `PreviewAnalysisGatewayTest`, `EventProcessingIntegrationTest` |
| AT-07: raw, số dòng và timestamp không mất độ chính xác | `readerAndAssemblerRetainRawBomDuplicateLinesAndNanoseconds` |

`UiSmokeTest` vẫn kiểm tra hồi quy search/filter/details của UI có sẵn. Đây là kiểm
tra điểm tích hợp, không mở rộng phạm vi triển khai sang module thành viên 4–5.

## Chạy kiểm thử

Yêu cầu Maven dùng JDK 21. JavaFX 21.0.6 và ControlsFX 11.2.2 do Maven cung cấp.

```powershell
# Chỉ module 1.5 và adapter tích hợp, không cần khởi động JavaFX
mvn '-Dtest=EventAssemblerTest,EventClassifierTest,InMemoryEventRepositoryTest,EventProcessingIntegrationTest,PreviewAnalysisGatewayTest' test

# Toàn bộ kiểm thử, gồm JavaFX headless và commit repository trên UI thread
mvn -Pui-tests test
```

Báo cáo nằm trong `target/surefire-reports`; ảnh từ kiểm thử UI nằm trong
`target/screenshots`. Fixture nhỏ có 81 record/32 event; fixture lớn có
20.736 record/8.192 event. Expected counts cố định nằm trong test, không suy ra từ
output của classifier. Kết quả chạy thực tế được ghi trong `EVENT_PROCESSING_VERIFICATION.md`.

## UML bàn giao cho thành viên 1

Sơ đồ dưới đây mô tả phần cần nhập vào Astah chung. Không tạo/sửa file Astah nhị phân
vì repository chưa có file đó. Record được chia sẻ qua association, không có hai composition owner.

```mermaid
classDiagram
    class AuditEvent {
        <<abstract>>
        +getKey() EventKey
        +getRecords() List~AuditRecord~
        +getOutcome() EventOutcome
        +getEventType() EventType
        +getSummary() String
    }
    AuditEvent <|-- ExecutionEvent
    AuditEvent <|-- AuthenticationEvent
    AuditEvent <|-- SystemEvent
    AuditEvent <|-- FileSystemEvent
    AuditEvent <|-- GenericAuditEvent
    AuditEvent "0..1" --> "1..*" AuditRecord : within one import
    class EventAssembler {
        -EventClassifier classifier
        +assemble(List~AuditRecord~) List~AuditEvent~
    }
    class EventClassifier {
        +classify(List~AuditRecord~) AuditEvent
    }
    EventAssembler --> EventClassifier
    EventClassifier ..> AuditEvent
    class EventRepository {
        <<interface>>
        +add(AuditEvent) void
        +addAll(Collection~AuditEvent~) void
        +findAll() List~AuditEvent~
        +clear() void
        +size() int
    }
    EventRepository <|.. InMemoryEventRepository
    InMemoryEventRepository --> "0..*" AuditEvent
    MainController --> EventRepository
```

```mermaid
sequenceDiagram
    participant UI as MainController / UI thread
    participant Worker as Import worker
    participant Reader as Preview reader (replaceable)
    participant Assembler as EventAssembler
    participant Classifier as EventClassifier
    participant Repo as EventRepository
    UI->>Worker: Disable Open/Demo/Clear, start import
    Worker->>Reader: Read valid AuditRecords + diagnostics
    Worker->>Assembler: assemble(records)
    loop Each composite key
        Assembler->>Classifier: classify(nonempty group)
        Classifier-->>Assembler: AuditEvent subtype
    end
    alt Success, including recoverable malformed lines
        Worker-->>UI: Completed ImportSession
        UI->>Repo: clear(), addAll(domainEvents)
        UI->>UI: Replace session, refresh views, enable actions
    else File/worker failure or cancellation
        Worker-->>UI: Failure/cancellation
        UI->>UI: Keep prior repository/session, enable actions
    end
```
