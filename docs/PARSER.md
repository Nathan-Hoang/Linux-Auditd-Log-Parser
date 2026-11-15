# Đầu việc 2 - Auditd parser

## Integrated application update - 15 November 2026

The local merge connects this parser to the GUI through IntegratedAnalysisGateway,
the real assembler/classifier and Member 5's services. Java 21 is required; Maven
supplies JavaFX, so a Full JDK is optional. Earlier standalone setup examples below
describe Member 2's original environment.

Production parsing calls `AuditFieldParser.parseRecord(recordType, body)`. General
fields retain the first-value convenience convention, but repeated result fields,
overlapping authentication result scopes and unsupported nested outcomes are
omitted. Authentication may use one msg envelope; SYSCALL success and system res
must be top-level. `parse(body)` retains its original generic behavior. Raw evidence
is unchanged. See INTEGRATION.md and MERGE_LOG.md for the current contract.

Phần bàn giao của Member 2 theo mục 1.4, 4.4-4.5 và 5.1 trong kế hoạch nhóm.
Mục tiêu: `Path -> ParseResult`, không phụ thuộc JavaFX, repository hay assembler.

## Môi trường và cách chạy

1. Tải [Liberica JDK](https://bell-sw.com/pages/downloads/), chọn **JDK 21 LTS**,
   **Full JDK**, đúng hệ điều hành/kiến trúc. Bản Full có LibericaFX/JavaFX;
   xem [hướng dẫn BellSoft](https://docs.bell-sw.com/liberica-jdk/21.0.10b10/general/install-guide/).
2. Đặt `JAVA_HOME` tới thư mục JDK, không phải thư mục `bin`.
3. Chạy Maven Wrapper từ thư mục có `pom.xml`; wrapper tải Maven 3.9.9 khi chạy
   lần đầu. Có thể dùng `mvn` đã cài (tối thiểu 3.8.5). Lần đầu cần mạng để tải
   Maven và dependencies. Không cần cài JavaFX SDK hay ControlsFX riêng.

Ví dụ PowerShell (thay đường dẫn JDK bằng đường dẫn thực tế của bạn):

```powershell
$env:JAVA_HOME = 'C:\Program Files\BellSoft\LibericaJDK-21-Full'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
java -version
java --list-modules | Select-String javafx
.\mvnw.cmd -version
.\mvnw.cmd clean verify
java -cp target/classes com.auditlens.parser.AuditdParserCli samples/demo-audit.log
```

Kiểm tra Maven báo Java 21, vendor BellSoft và đúng Java home. Build kiểm tra
Java trong khoảng `[21,22)`; phiên bản vá JDK 21 có thể cập nhật. Dependencies
JavaFX của giao diện vẫn được Maven quản lý để thống nhất phiên bản giữa các máy.
Parser và CLI chỉ dùng thư viện chuẩn Java; lệnh CLI không khởi động JavaFX.

Kết quả demo nhỏ:

```text
Lines: 85 | Valid records: 81 | Malformed: 3 | Blank: 1
```

Thông tin tổng hợp ra stdout; lỗi từng dòng ra stderr kèm dòng gốc. Exit code:
`0` = đã đọc xong (có thể có lỗi từng dòng), `1` = lỗi file/encoding,
`2` = sai số lượng tham số. Đường dẫn có khoảng trắng cần được đặt trong dấu nháy.

Chạy riêng phần Member 2:

```powershell
.\mvnw.cmd '-Dtest=AuditdLogParserTest,AuditFieldParserTest,AuditTimestampParserTest,AuditdParserCliTest' test
```

## Các lớp bàn giao

| Package | Lớp | Trách nhiệm |
| --- | --- | --- |
| `com.auditlens.parser` | `LogParser` | Hợp đồng `ParseResult parse(Path path) throws IOException` |
| `com.auditlens.parser` | `AuditdLogParser` | Đọc UTF-8 theo dòng, kiểm tra header, gọi helpers, thu diagnostics |
| `com.auditlens.parser` | `ParseResult` | Records, errors, totalLines, ignoredBlankLines; `hasErrors()` |
| `com.auditlens.model` | `ParseError` | Số dòng, raw line và lý do lỗi |
| `com.auditlens.util` | `AuditTimestampParser` | Epoch seconds/fraction thành `Instant`, không qua `double` |
| `com.auditlens.util` | `AuditFieldParser` | Giá trị không nháy/có nháy, escape được hỗ trợ và một lớp `msg` |
| `com.auditlens.model` | `AuditRecord`, `EventKey` | Hợp đồng domain tối thiểu để parser biên dịch và bàn giao cho Member 1/3 |
| `com.auditlens.parser` | `AuditdParserCli` | Demo parser độc lập, phân biệt lỗi file và diagnostics |

Các kiểu dữ liệu là immutable record, có cả accessor dạng `records()` và getter
dạng `getRecords()` để nhóm dễ tích hợp. Collections được copy phòng vệ và không
cho sửa qua getter. `getField(name)` trả `null` nếu thiếu trường; `""` là giá trị
rỗng đã được khai báo tường minh trong log. Không gán UID thiếu thành `0` hay tự
đoán username theo máy đang chạy chương trình.

## Hợp đồng tích hợp

```java
LogParser parser = new AuditdLogParser();
try {
    ParseResult result = parser.parse(path);
    // Chuyển result.records() cho EventAssembler của Member 3.
    // Chuyển result.errors() và metadata cho diagnostics của Member 4.
    // Chỉ thay dataset đang hiển thị khi cả parse và assemble đã thành công.
} catch (IOException failure) {
    // Báo lỗi file và giữ dataset trước đó.
}
```

Đoạn trên cần import `com.auditlens.parser.*` và `java.io.IOException`.
Parser không gộp, phân loại, sắp xếp hay bỏ trùng record. Nó giữ thứ tự nguồn;
assembler sử dụng `EventKey(node, timestamp, serial)` để gộp. Node thiếu là `""`.
Hai nguồn không có node nhưng trùng timestamp/serial có thể mơ hồ khi ghép log.

`com.auditlens.model.EventKey` là khóa domain; `com.auditlens.api.EventKey` đã có
trong repository là DTO giao diện. Adapter chuyển đổi tường minh giữa chúng.
Không dùng khóa DTO làm phụ thuộc của model. Member 1 có thể nhận ba kiểu model
tối thiểu này vào module chung thay vì tạo thêm phiên bản khác.

UI dùng `IntegratedAnalysisGateway` để nối parser với assembler và domain services;
hướng dẫn ở [INTEGRATION.md](INTEGRATION.md). Các controller không chứa logic tách
trường. Pipeline import chạy trên worker thread.

## Định dạng và quy tắc hỗ trợ

```text
[node=host ]type=TYPE msg=audit(seconds[.fraction]:serial): key=value ...
```

- Header bắt đầu ngay đầu dòng; khoảng cách/tab giữa các thành phần được hỗ trợ.
  `TYPE` gồm chữ hoa ASCII, số hoặc `_`; tên mới và type dạng số vẫn hợp lệ.
- Timestamp là epoch seconds không âm, phần thập phân tùy chọn 1-9 chữ số;
  chuyển chính xác tới nano giây bằng số nguyên. Quá độ chính xác hay quá giới
  hạn `Instant` sinh diagnostic, không làm tròn. Serial trong `[0, Long.MAX_VALUE]`.
- Field key: `[A-Za-z_][A-Za-z0-9_\[\]]*`. Nhận giá trị không nháy,
  nháy đơn, nháy kép, khoảng trắng trong nháy và giá trị rỗng `key=""`.
  Trong giá trị có nháy, chỉ giải escape của dấu nháy đang bao và `\\`;
  escape khác giữ nguyên. Giá trị hex, `(null)` và số giữ nguyên dạng chuỗi.
- Trích thêm một lớp trường trong `msg`, ví dụ
  `msg='op=PAM:authentication acct="alice smith" res=failed'`. Giữ cả nội dung
  envelope dưới key `msg`. Không đệ quy nhiều lớp.
- Trong cùng scope, field xuất hiện đầu tiên thắng. Field trực tiếp được ưu tiên
  hơn field trong `msg`, kể cả khi `msg` xuất hiện trước. Map là convenience view:
  các giá trị trùng và cấu trúc scope đầy đủ vẫn phải xem trong raw line; consumer
  không được coi field kết quả lồng bất kỳ là bằng chứng outcome có thẩm quyền.
- Token tự do không nhận dạng vẫn còn nguyên trong raw line; không bịa field.
  Thiếu giá trị sau `=`, nháy không đóng hoặc ký tự sát sau nháy đóng là lỗi dòng.
  Record có field sai cú pháp không được tính là valid.
- Raw line giữ nguyên nội dung Unicode, dấu nháy, khoảng trắng và BOM đầu file
  nếu có; bỏ ký tự kết thúc dòng LF/CRLF theo `BufferedReader.readLine()`.
  BOM UTF-8 chỉ được bỏ khỏi bản dùng phân tích ở dòng đầu. Số dòng bắt đầu từ 1.
- Dòng trắng được đếm riêng. Dấu xuống dòng cuối file không sinh thêm dòng rỗng.
  Tổng dòng luôn bằng `records.size() + errors.size() + ignoredBlankLines`.
- Đọc UTF-8 nghiêm ngặt. Thiếu file, không đọc được, đường dẫn thư mục, lỗi đọc
  giữa chừng hay UTF-8 sai đều ném `IOException`; không trả snapshot dở dang.
  Ngắt thread ném `InterruptedIOException` và giữ interrupt flag.

Không hỗ trợ mọi biến thể Auditd: syslog/journal wrapper tùy ý, output đã diễn
giải bởi `ausearch -i`, decode hex, ghép EXECVE chia khúc, tên syscall theo kiến
trúc, tra username, xác nhận đủ event hay nhận định bảo mật. Timestamp âm cũng
nằm ngoài subset này. Parser đọc tuần tự nhưng giữ kết quả và raw evidence trong
RAM, không phải kho lưu trữ streaming cho file vô hạn.

## Kiểm thử và trình bày

Fixture `src/test/resources/parser/mixed.audit`: **8 dòng = 5 record hợp lệ +
2 dòng lỗi + 1 dòng trắng**. Gồm SYSCALL, USER_AUTH có `msg` lồng, PATH có giá
trị trùng, EOE không field và FUTURE_RECORD chưa biết. Các test còn tạo file
tạm cho BOM, CRLF, Unicode, lỗi UTF-8, thiếu file, overflow và ngắt thread.

Hai fixture tích hợp sẵn được kiểm tra độc lập:

| Fixture | Dòng | Valid records | Malformed | Blank |
| --- | ---: | ---: | ---: | ---: |
| `samples/demo-audit.log` | 85 | 81 | 3 | 1 |
| `samples/demo-audit-clean.log` | 82 | 81 | 0 | 1 |
| `samples/demo-audit-large.log` | 21,760 | 20,736 | 768 | 256 |

Bản `demo-audit-clean.log` loại ba dòng cố ý sai ở vị trí 14, 50 và 84 của
fixture gốc. Không khôi phục hay đoán timestamp cho dữ liệu hỏng. Dùng bản sạch
để demo import không có lỗi; giữ bản gốc để kiểm tra diagnostics.

```powershell
java -cp target/classes com.auditlens.parser.AuditdParserCli samples/demo-audit-clean.log
```

Kịch bản demo:

1. Chạy test riêng Member 2, sau đó CLI với fixture nhỏ.
2. Mở `mixed.audit`, giải thích vì sao nháy không đóng ở dòng 6 được báo lỗi
   nhưng record dòng 7-8 vẫn tồn tại; FUTURE_RECORD không bị loại.
3. Chỉ ra `123456789` nano giây, khóa gồm node/time/serial, trường `acct` chứa
   khoảng trắng và raw line không bị mất thông tin dù map chỉ giữ field đầu.
4. Demo đường dẫn thiếu: lỗi file khác diagnostics, không nhận kết quả nửa chừng.
5. Bàn giao `result.records()` cho Member 3 và `result.errors()` cho Member 4.

Bằng chứng OOP: lập trình theo interface `LogParser`, đóng gói trách nhiệm trong
parser/helpers, immutable value objects, ranh giới model/parser không phụ thuộc
giao diện và xử lý exception theo hai cấp file/dòng.

## Kết quả xác minh ngày 11/11/2026

- Windows 11 x64, BellSoft Liberica JDK **21.0.13+11 Full**, Maven Wrapper **3.9.9**.
- Đã xác nhận các module `javafx.base`, `javafx.controls`, `javafx.fxml` và
  `javafx.graphics` có trong JDK Full. Archive JDK tải từ release chính thức của
  BellSoft, đã đối chiếu checksum với metadata của BellSoft.
- `mvnw.cmd -Pui-tests verify`: **44 tests, 0 failures, 0 errors, 0 skipped**.
  Trong đó 36 trường hợp thuộc parser/helpers/CLI, 7 preview và 1 UI smoke test.
- CLI với fixture nhỏ: **85 dòng, 81 records, 3 malformed, 1 blank**.
- Profile `ui-tests` giới hạn system modules trong test JVM để Monocle dùng
  JavaFX trên Maven classpath. Điều này tránh xung đột class loader với JavaFX
  có sẵn trong Liberica Full; không thay đổi JVM chạy ứng dụng thông thường.

JDK portable đã chuẩn bị trên máy hiện tại ở
`C:\Users\admin\.cache\auditlens-toolchains\jdk-21.0.13-full`.
Không thay đổi `JAVA_HOME` toàn máy. Để dùng ngay trong PowerShell ở repository:

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.cache\auditlens-toolchains\jdk-21.0.13-full"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd clean verify
java -cp target/classes com.auditlens.parser.AuditdParserCli samples/demo-audit.log
```
