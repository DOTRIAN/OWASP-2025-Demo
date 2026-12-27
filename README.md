# OWASP 2025 – Demo trực tiếp với IntelliJ + Postman (5 nhóm)

**Không frontend, không chạy JUnit khi demo.** Đây là backend Spring Boot độc lập, localhost, fixture cố định. Mỗi request chạy Java logic thật và log console. Không nhận role, SQL, mật khẩu, mã session, số tiền hoặc lỗi tùy ý từ client. Không dùng tài khoản hoặc dữ liệu thật. Không triển khai public.

## 1. Chuẩn bị
1. Giải nén, IntelliJ > File > Open, chọn pom.xml > Open as Project. Chọn JDK 17 hoặc 21; Reload Maven. Lần đầu cần internet để tải dependencies.
2. Mở LabApplication.java > Run main. Tomcat port 8080. Không cần cấu hình DB, mật khẩu hoặc trình duyệt. Không khởi động đồng thời các bản demo cũ. Dữ liệu H2 tự khởi tạo riêng cho mỗi request.
3. Postman Desktop > Import > postman/OWASP_V0_V1.postman_collection.json.
4. Send request 00 - Kiểm tra V0/V1. Ban đầu tất cả V0. Header X-Lab-Demo đã có sẵn; không cần body hay đăng nhập.

## 2. Cách sửa code khi demo
Trong IntelliJ mở **DemoMode.java** (cùng package với LabController).
Ví dụ A01:
```java
public static final boolean A01 = pick(false); // V0
// public static final boolean A01 = pick(true); // V1
```
Sau khi demo V0, Stop app. Comment dòng false, bỏ comment dòng true:
```java
// public static final boolean A01 = pick(false); // V0
public static final boolean A01 = pick(true); // V1
```
Run main lại (IntelliJ tự biên dịch). Trong Postman, mở collection > Variables, đổi giá trị expected_A01 từ V0 thành V1 (giữ các nhóm khác như cũ), Save. Send request 00 để kiểm tra phiên bản rồi Send đúng request A01 một lần nữa. Lặp tương tự với A04, A05, A07, A10. Các cờ trước đó có thể giữ V1. Không chuyển bằng HTTP.

## 3. Kịch bản 10–15 phút
Xem `SCRIPT_DEMO_3_NGUOI.md` để phân vai A04+A07, A01+A05, A10; có lời thoại và thao tác cụ thể.

| Nhóm | Request | V0 quan sát | V1 quan sát | Chỗ code khắc phục trong LabController.java |
|---|---|---|---|---|
| A01 | POST /lab/a01 | 200, ALLOW, 2 bản ghi giả | 403, DENY, 0 bản ghi | access(): đối chiếu fixtureRole với ADMIN |
| A04 | POST /lab/a04 | 200, SHA-256, hash1 = hash2 | 200, Argon2id, hash1 ≠ hash2 | crypto(): Argon2PasswordEncoder, salt riêng |
| A05 | POST /lab/a05 | 500, câu SQL cố định, SQLState 42000 | 200, SQL template, parameter và row id=202 | query(): PreparedStatement, bind fixture |
| A07 | POST /lab/a07 | 200, sessionIdBefore = sessionIdAfter | 200, sessionIdBefore ≠ sessionIdAfter | session(): request.changeSessionId() |
| A10 | POST /lab/a10 | 503, A=900/B=500, total=1400, rolledBack=false | 503, A=1000/B=500, total=1500, rolledBack=true | rollback(): setAutoCommit(false), rollback() |

Mỗi nhóm: V0 Send -> chỉ log -> chỉ đoạn code 2 nhánh -> Stop -> đổi cờ -> Run -> Send lại.

Nếu HTTP 403 ở tất cả request, kiểm tra header X-Lab-Demo: fixed-fixture và URL localhost. Nếu cổng 8080 bị chiếm, dừng app cũ trước khi chạy. Nếu không thấy thay đổi version, Stop và Build > Rebuild Project, rồi Run lại.

Nếu thời gian quá ngắn, gửi 5 request V0 lần lượt, đổi cả 5 cờ cùng lúc, restart một lần, gửi lại 5 request V1 theo đúng thứ tự. Đổi cả 5 biến expected_Axx sang V1 tương ứng trong Collection > Variables. Postman Tests kiểm tra cả phiên bản dự kiến và kết quả; PASS ở V0 nghĩa là hiện tượng đối chứng đúng dự kiến, **không phải V0 đã an toàn**.

### Giới hạn, nói rõ khi trình bày
- A01 là **mô hình chính sách chạy thật**, không phải tài khoản quản trị thật. V0 đọc hai dòng hóa đơn giả lập từ H2 tạm, V1 chặn trước khi đọc báo cáo và trả danh sách rỗng.
- A04 băm thật trên chuỗi mẫu cố định không phải mật khẩu người dùng; JSON Postman trả hash1/hash2 đầy đủ để đối chiếu trực quan. Console backend chỉ ghi metadata. Không áp dụng trả hash trong API xác thực thật.
- A05 thực hiện SQL cố định có lỗi cú pháp trên H2 tạm, minh họa ranh giới dữ liệu/cú pháp; không nhận payload hay truy vấn tùy ý và không chứng minh khai thác SQL injection.
- A07 dùng session servlet thật, không đăng nhập/khôi phục phiên xác thực. Mỗi request tạo một session mới, lấy hai ID thực tế của session đó, hủy và xác nhận hủy xong mới trả chúng trong response/log. Không được log hoặc trả ID phiên xác thực còn hoạt động trong hệ thống thật.
- A10 thực hiện transaction JDBC thật trên H2 tạm (không dùng @Transactional trong phiên bản rút gọn); HTTP 503 đúng ở cả hai phiên bản vì lỗi cố định luôn xảy ra. Khác biệt là rollback và bất biến tổng số dư. Các trường before, afterDebit, afterFailure là ba snapshot đọc thật từ DB. Dữ liệu luôn được hủy khi request kết thúc.
- Đây là 5 bài minh họa rút gọn, không thay thế toàn bộ 55 ca của báo cáo gốc.

## Các trường cần chỉ trực tiếp trong Postman
- A01: role, requiredRole, roleChecked, rowsReturned, reportRows. V0 có hai dòng 101/102 giả lập; V1 không trả dòng nào.
- A04: sample, hash1, hash2, verified, wrongSampleRejected. Salt trong chuỗi Argon2id sau phần tham số. Không dùng giá trị thật.
- A05: fixture, query, parameters, sqlState hoặc row. Đối chiếu dòng trong H2 trước/sau, không chỉ nhìn HTTP status.
- A07: sessionIdBefore, sessionIdAfter, invalidated. Đây là ID thật của session lab không xác thực đã bị hủy trước response; mỗi lần gửi có giá trị mới.
- A10: autoCommitAtDebit, before, afterDebit, afterFailure, rolledBack. V1 vẫn 503 vì lỗi cố định; nhìn số dư khôi phục.

## 4. Minh chứng đã kiểm tra
evidence/V0.json, V1.json và MIXED.json là HTTP response thật đã kiểm tra tự động sau khi biên dịch lại; các file -console.txt là log thật. Kiểm tra trên Linux Java 21, source/target 17 và classpath dependency gốc đã có, chạy cổng 8080 đúng collection. Trạng thái MIXED chỉ đổi A01 và A10 sang V1, các nhóm khác ở V0; chỉ biên dịch lại DemoMode để xác nhận không cần biên dịch lại controller. Xem evidence/AUDIT.md. Chưa chạy IntelliJ, Maven hoặc Postman Desktop trên Windows.

## 5. Checklist bàn giao member
- [ ] Import project và chọn SDK.
- [ ] Run backend, request 00: tất cả mode V0.
- [ ] Gửi 5 request V0, lưu status/response và log.
- [ ] Stop, chuyển các cờ cần sửa và đổi biến expected_Axx trong Postman.
- [ ] Run lại; request 00: version đúng.
- [ ] Gửi lại các request tương ứng, so sánh kết quả.
- [ ] Reset code và variables về V0 trước lần bảo vệ.
- [ ] Không sửa URL ra ngoài localhost, không sử dụng dữ liệu thật.
