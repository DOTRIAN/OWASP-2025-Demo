# Kịch bản demo 3 thành viên – 11 phút + 4 phút dự phòng
## Chuẩn bị trước khi bắt đầu
- Chạy LabApplication.java từ IntelliJ, mở LabController.java và DemoMode.java.
- Import collection, các expected_Axx đều V0. Request 00 xác nhận mode.
- Một laptop, cửa sổ IntelliJ (code + console) và Postman. Mọi request chỉ gửi localhost, header có sẵn. Không dùng dữ liệu thật.
- Mỗi người gửi các request V0 của mình, chỉ ra phần code cần sửa, Stop, đổi cờ, Run lại, đổi biến expected tương ứng sang V1, kiểm tra request 00 rồi gửi lại đúng các request. Ba lần restart thay vì năm.

## Người 1 – A04 và A07 (4 phút)
### A04 – Cryptographic Failures
Nói: “Nếu lưu password bằng SHA-256 không salt, những tài khoản dùng cùng mật khẩu sẽ có cùng hash. Khi database lộ, người khác có thể nhận ra mật khẩu trùng nhau; SHA-256 nhanh nên ít tốn tài nguyên khi thử đoán. Hashing cho mật khẩu cần salt riêng và chi phí tính toán thích hợp.”

Postman: Send A04 (V0). Chỉ vào sample, hash1, hash2 và sameSampleEqual=true. Đây là hai giá trị được băm thật của **chuỗi mẫu giả lập cố định**, không phải hash của người dùng.
Nói: “Hai giá trị trên cùng một chuỗi giống nhau hoàn toàn. Đó chính là điều em vừa giải thích.”

IntelliJ: mở crypto(), chỉ encoder Argon2PasswordEncoder(16,32,1,19456,2). Giải thích 16 byte salt, 32 byte hash, p=1, 19 MiB bộ nhớ, t=2. Salt riêng tạo hash khác nhau; chi phí bộ nhớ và thời gian tăng trở ngại khi đoán mật khẩu. Không trả hash trong API đăng nhập thật.

### A07 – Authentication Failures
Nói: “Session ID đại diện cho phiên làm việc. Nếu định danh phiên trước khi đăng nhập được giữ đến lúc xác thực, khi định danh đó đã bị lộ thì có nguy cơ mạo danh. Cần thay đổi định danh phiên khi qua ranh giới xác thực.”

Postman: Send A07 (V0), chỉ trực tiếp sessionIdBefore và sessionIdAfter có cùng ID thật; rotated=false.
Nói: “Ở ca đối chứng, phiên servlet được tạo thật và không đổi định danh. Chúng em minh họa cơ chế này trên phiên chưa xác thực, không tạo tài khoản hay phiên đăng nhập thật.”
IntelliJ: mở session(), chỉ request.changeSessionId().

**Chuyển cả A04 và A07:** Stop -> DemoMode.java comment pick(false), bỏ comment pick(true) cho A04/A07 -> Run -> Postman Variables expected_A04, expected_A07 = V1 -> Send 00. Các cờ khác vẫn V0.
- Send A04: hai hash Argon2id khác nhau, verified=true, wrongSampleRejected=true. Chỉ phần salt nằm sau thông số m,t,p trong chuỗi mã hóa (dữ liệu giả lập). Nói: “Hash khác nhưng xác minh mẫu đúng vẫn thành công; mẫu sai bị từ chối.”
- Send A07: S0→S1, rotated=true. Nói: “Hai ID thật trên sessionIdBefore và sessionIdAfter đã khác nhau. Session chưa xác thực này được hủy và xác nhận hủy trước khi trả ID, nên đây không phải cookie phiên còn hiệu lực.”
Chuyển người: “Hai bước trên bảo vệ thông tin xác thực và phiên. Tiếp theo là quyền truy cập và xử lý đầu vào.”

## Người 2 – A01 và A05 (4 phút)
### A01 – Broken Access Control
Nói: “Đã xác thực không có nghĩa được cấp mọi quyền. Giả sử cư dân yêu cầu báo cáo quản trị. Nếu thiếu kiểm tra vai trò, mô hình có thể cho phép vượt quá quyền, dẫn tới rủi ro lộ hoặc thay đổi dữ liệu.”
Postman: Send A01 (V0) → HTTP 200, ALLOW, roleChecked=false, rowsReturned=2. Chỉ reportRows: hóa đơn 101 của LAB-A và 102 của LAB-B, đọc thật từ H2 giả lập.
Nói: “Đây là kết quả của mô hình chính sách với dữ liệu cố định, không phải trang quản trị thật.”
IntelliJ: mở access(), đối chiếu V0 allow=authenticated, V1 allow=authenticated && ADMIN.equals(fixtureRole).

### A05 – Injection
Nói: “Khi trộn dữ liệu với cú pháp SQL, một tên hợp lệ có dấu nháy có thể khiến database hiểu sai cấu trúc. Nếu triển khai không đúng trong hệ thống thực, lỗi còn có thể gây truy cập hoặc thay đổi dữ liệu ngoài dự kiến.”
Postman: Send A05 (V0) → HTTP 500, SQLState 42000. Chỉ query (literal cố định) và fixture, đối chiếu log.
IntelliJ: mở query(), chỉ PreparedStatement và bind tên O’Brien service. V0 chạy câu SQL malformed cố định, không nhận SQL từ request, không phải khai thác injection.

**Chuyển cả A01 và A05:** Stop -> chuyển hai cờ pick(true) -> Run -> expected_A01, expected_A05 = V1 -> Send 00.
- Send A01: HTTP 403, DENY, roleChecked=true, rowsReturned=0, reportRows=[]. “Mô hình chặn trước khi đọc báo cáo và không trả bản ghi.”
- Send A05: HTTP 200, EXACT_MATCH, ID 202. Chỉ query có dấu ?, parameters chứa tên mẫu, rồi row có ID 202, tên O’Brien service. “Cùng tên giả lập được xử lý như tham số, trả đúng cả bản ghi.”
Chuyển người: “Tiếp theo là tình huống xảy ra lỗi bên trong nghiệp vụ.”

## Người 3 – A10 (3 phút)
Nói: “Giả sử chuyển 100 từ A có 1.000 sang B có 500. Nếu trừ A rồi hệ thống lỗi trước bước cộng B, tổng tiền không còn 1.500. Đây là vấn đề nhất quán dữ liệu.”
Postman: Send A10 (V0) → HTTP 503, a=900, b=500, total=1400, ledger=0, rolledBack=false. Chỉ ba snapshot thật before, afterDebit, afterFailure; autoCommitAtDebit=true. Đối chiếu log.
Nói: “Thao tác debit đã được lưu vì auto-commit, trong khi bước sau không thực hiện. Để sửa, cần gom các thao tác thành transaction.”
IntelliJ: mở rollback(), chỉ setAutoCommit(false), c.rollback(). Đây là JDBC transaction trên H2 tạm, không phải giao dịch tiền thật.
Stop -> chuyển A10 pick(true) -> Run -> expected_A10=V1 -> Send 00 -> Send A10.
Nói: “Lỗi vẫn xảy ra, status vẫn 503, nhưng rolledBack=true và afterDebit có tổng 1.400 trong giao dịch, nhưng afterFailure khôi phục 1.000/500, tổng 1.500; autoCommitAtDebit=false. Đây là bằng chứng transaction đảm bảo all-or-nothing trong ca thử nghiệm.”

Kết thúc: “Chúng em đã đối chiếu cùng điều kiện trước và sau thay đổi. Mỗi nhóm giải quyết một rủi ro cụ thể; phạm vi là lab với dữ liệu cố định, không tuyên bố ứng dụng thật hoàn toàn an toàn.”
