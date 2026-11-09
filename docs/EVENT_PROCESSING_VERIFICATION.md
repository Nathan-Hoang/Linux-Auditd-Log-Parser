# Kết quả kiểm thử mục 1.5 — 09/11/2026

## Kết quả

**BUILD SUCCESS — 60 tests, 0 failures, 0 errors, 0 skipped.**

Bộ test chạy cả module độc lập, adapter đọc log và JavaFX headless. Đây là kết quả
chạy trên mã hiện tại, không phải trích lại báo cáo UI cũ.

| Bộ kiểm thử | Số trường hợp | Kết quả |
| --- | ---: | --- |
| `EventAssemblerTest` | 6 | Pass |
| `EventClassifierTest` | 38, gồm các bộ dữ liệu tham số | Pass |
| `InMemoryEventRepositoryTest` | 3 | Pass |
| `EventProcessingIntegrationTest` | 5 | Pass |
| `PreviewAnalysisGatewayTest` | 7 | Pass |
| `UiSmokeTest` | 1 workflow với nhiều assertions | Pass |
| **Tổng** | **60** | **Không lỗi/không bỏ qua** |

## Các điều kiện hoàn thành mục 1.5

- [x] Gom đúng record xen kẽ bằng `(node, timestamp, serial)`; không gộp nhầm serial dùng lại.
- [x] Giữ thứ tự record, số dòng, raw text, độ chính xác nano giây và dòng trùng.
- [x] Event được sắp xếp timestamp → serial → node.
- [x] `EXECVE + PATH` vẫn là `ExecutionEvent`; kiểm tra mọi mức ưu tiên khác.
- [x] Loại chưa hỗ trợ được giữ; subtype generic và record lạ trong subtype chuyên biệt đều xem được.
- [x] Nhiều PATH và event thiếu record vẫn được giữ, không tự khẳng định operation/completeness.
- [x] Outcome theo ngữ cảnh; thiếu/không nhận diện dùng `UNKNOWN`; mâu thuẫn có giải thích.
- [x] Repository có đủ API, bảo vệ collection và snapshot; batch không hợp lệ không thêm dở.
- [x] Worker không làm thay đổi dataset đang dùng; chỉ commit kết quả hoàn chỉnh.
- [x] Lỗi trước/sau chuẩn bị và hủy worker giữ dữ liệu cũ; thành công thay toàn bộ; empty/malformed/Clear hoạt động.
- [x] Số event/category/outcome/record khớp fixture tham chiếu.

Ma trận yêu cầu PDF → tên test và mô tả thiết kế nằm trong
[EVENT_PROCESSING.md](EVENT_PROCESSING.md).

## Kiểm tra tích hợp và dữ liệu lớn

Fixture nhỏ: 85 dòng = 81 record hợp lệ + 3 dòng lỗi + 1 dòng trống; 32 event.
Category: 12 execution, 8 authentication, 6 file system, 3 system, 3 other.
Outcome: 23 success, 5 failure, 4 unknown.

Fixture `samples/demo-audit-large.log`: 21.760 dòng gồm 20.736 record, 768 dòng lỗi
và 256 dòng trống; **8.192 event**. Số category/outcome được kiểm tra bằng expected
counts cố định. Lần chạy cuối qua JavaFX background import đo được **0,346 giây**,
tính cả đợi callback và cập nhật giao diện trong test.

Heap JVM quan sát trước/sau import: **142,4 / 118,8 MiB**. Đây là hai mẫu đo của
toàn JVM đang chạy UI/test, không phải peak memory hoặc lượng bộ nhớ riêng của
assembler. GC có thể làm số sau nhỏ hơn số trước. Không dùng các số này làm cam kết
hiệu năng trên máy hoặc log khác.

Test dùng latch giữ worker sau khi chuẩn bị xong để kiểm tra repository/session
vẫn là bộ cũ và Open/Demo/Clear không thể khởi động thao tác chồng lấn. Sau khi mở
latch, test kiểm tra dữ liệu mới đồng nhất giữa repository, session và bảng UI.
Nhánh lỗi có kiểm tra riêng sau khi đã chuẩn bị dữ liệu, ngoài trường hợp thiếu file.

## Môi trường và cách chạy lại

- Windows 11, amd64; 8 logical processors; RAM khả dụng về phần cứng khoảng 19,73 GiB.
- CPU identifier: Intel64 Family 6 Model 140 Stepping 1, GenuineIntel.
- Eclipse Adoptium JDK **25.0.5** từ Java extension đang có trên máy.
- Apache Maven **3.9.16** từ Oracle Java extension đang có trên máy.
- JavaFX **21.0.6**, ControlsFX **11.2.2**, JUnit **5.11.4**, Monocle **21.0.2**.

Lệnh chuẩn khi JDK/Maven đã có trên PATH:

```powershell
mvn -Pui-tests test
```

Trong phiên này, `mvn` không có trên PATH và lệnh `java` mặc định trỏ tới JDK 21.
Đã chọn JDK 25 bằng biến môi trường của tiến trình và dùng Maven có sẵn, không đổi
cấu hình Java toàn máy. Dependency còn thiếu được tải vào `target/maven-cache`.
Lệnh cuối chạy offline từ thư mục gốc dự án:

```powershell
$env:JAVA_HOME='C:\Users\Admin\.vscode-insiders\extensions\redhat.java-1.59.2026110708-win32-x64\jre\25.0.5-win32-x86_64'
& 'C:\Users\Admin\.vscode-insiders\extensions\oracle.oracle-java-27.0.0\nbcode\java\maven\bin\mvn.cmd' -B -ntp -o '-Dmaven.repo.local=target/maven-cache' test -Pui-tests
```

Các đường dẫn extension có thể thay đổi khi VS Code cập nhật; ưu tiên cấu hình
toolchain chuẩn và lệnh `mvn` phía trên. Cache trong `target` là artifact cục bộ,
không phải thành phần source để commit; `mvn clean` sẽ xóa cache đó nếu còn dùng vị trí này.

Báo cáo chi tiết hiện có trong `target/surefire-reports/TEST-*.xml` và các file `.txt`.
Ảnh UI do test tạo trong `target/screenshots`. Các cảnh báo JavaFX unnamed module,
native access và Unsafe trên JDK 25 không làm test thất bại.

## Giới hạn xác minh

- Reader vẫn là tập con preview; không tuyên bố đã hoàn thành parser thuộc mục 1.4.
- Kiểm thử UI dùng Monocle headless; không thay cho nghiệm thu file chooser, clipboard,
  DPI hoặc font thực tế trên desktop. Các phần này thuộc checklist UI đã có.
- Chưa có model/parser chính thức khác hoặc file Astah của nhóm trong repository.
  Model tối thiểu và sơ đồ Mermaid bàn giao đã được bổ sung; không có việc chỉnh
  sửa một file Astah chưa được cung cấp.
