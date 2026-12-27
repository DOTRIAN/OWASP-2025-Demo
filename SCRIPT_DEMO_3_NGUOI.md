# Kịch bản demo 3 thành viên – 11 phút + 4 phút dự phòng

## Chuẩn bị trước giờ

- Một máy IntelliJ + Postman Desktop, mở LabController, LabDatabase, DemoMode, LabDbInspect.
- Backend chạy (127.0.0.1:8080), import collection JSON mới; 00 tất cả V0, Reset all.
- Các JSON mẫu đã chuẩn bị trong Body raw JSON; khi trình bày gõ/dán từng mẫu để cho thấy dữ liệu đầu vào thật.
- Show code trước, Send, chỉ response và log, giải thích, Stop/sửa cờ/Run, gửi lại cùng JSON. Mỗi người chỉ restart một lần; người 1 có thể chạy inspector ở khoảng dừng.
- Cookies của Postman giữ tự động. Không log/chụp session ID hoạt động, không dùng mật khẩu thật.

## 0:00–4:00 — Demo 1: A04 + A07 (An)

**0:00–1:10 A04 V0.** Show LabController.crypto() và LabDatabase.hash(): “Backend nhận username/password từ JSON, dùng SHA-256 không salt và INSERT hash vào database. Em đăng ký hai user có cùng mật khẩu mẫu.”

Send Reset auth nếu chưa reset. Register user01 và Register user02 với Body `{"username":"user01","password":"Example123"}` và tương tự user02. Chỉ 201, SHA-256, stored=true. Send Compare stored hashes: sameSampleEqual=true. Chỉ log: “Hai hash bằng nhau dù là hai tài khoản khác nhau; khi dữ liệu bị lộ sẽ nhận ra mật khẩu trùng, thuật toán nhanh cũng làm tăng rủi ro đoán mật khẩu.”

**1:10–2:00 A07 V0.** Show login() xác minh hash từ DB và vị trí changeSessionId. Send Start pre-login session, nhập `{"username":"user01","password":"Example123"}` tại Login user01 rồi Send. Chỉ before=S0/after=S0, rotated=false, authenticated=true. “Nếu ID phiên được giữ qua ranh giới xác thực, có rủi ro Session Fixation; cần đổi ID khi login thành công.” Send Current account, Logout, Current account after logout 401 nếu đủ thời gian.

**2:00–2:35 chuyển V1.** Stop app. Run LabDbInspect để chỉ 2 hash SHA-256 giống nhau, rồi mở DemoMode.java chuyển đúng A04/A07 false -> true bằng comment/uncomment. Run LabApplication; đổi expected_A04/A07=V1 trong Collection Variables. Send 00. Reset auth.

**2:35–3:25 A04 V1.** Register lại 2 user bằng đúng JSON, Send Compare stored hashes: Argon2id, salt=true, sameSampleEqual=false. “Salt riêng khiến cùng mật khẩu cho hai hash khác nhau; Argon2id được thiết kế để tăng chi phí băm mật khẩu. Backend vẫn xác minh được mật khẩu đúng.” Send Verify correct password (200) / Reject wrong password (401). Full hash V1 xem bằng inspector khi dừng backend lần tiếp theo; không trả hash qua API.

**3:25–4:00 A07 V1.** Start pre-login session, Login user01 với cùng JSON. Chỉ rotated=true, S0 -> S1; Current account/Logout/Current account after logout nếu đủ thời gian. “Đổi ID tại lúc xác thực; hai ID được so sánh nội bộ, không lộ qua API. Logout hủy phiên.” Chuyển sang người 2.

## 4:00–8:00 — Demo 2: A01 + A05

**4:00–5:10 A01 V0.** Show access()/identity(): role từ database, V0 chỉ cần đã login. Logout; Login resident với `{"username":"resident01","password":"Example123"}`. Reports as RESIDENT: 200, hai dòng, ALLOW. “Đã đăng nhập không đồng nghĩa có quyền xem báo cáo admin.” Logout, Login admin với `{"username":"admin01","password":"Example123"}`, Reports as ADMIN: 200; Logout.

**5:10–6:00 A05 V0.** Show query(): V0 chọn ca SQL cố định. Search fee name với `{"name":"O'Brien service"}`: 500 SQLState 42000. Chỉ query và log. “Dấu nháy trong dữ liệu có thể bị hiểu thành cú pháp; đây là ca lỗi đối chứng được viết sẵn, không ghép đầu vào tùy ý, không chứng minh khai thác injection.”

**6:00–6:30 chuyển V1.** Stop. Nếu cần, Run LabDbInspect lúc này để xem hai hash Argon2id khác nhau của Demo 1. DemoMode đổi A01/A05, giữ A04/A07 true. Run; expected_A01/A05=V1, Send 00.

**6:30–7:15 A01 V1.** Login resident lại, Reports as RESIDENT: 403, 0 dòng. Logout, Login admin, Reports as ADMIN: 200, 2 dòng. “Backend kiểm tra ADMIN trước query, không tin role từ client.” Logout.

**7:15–8:00 A05 V1.** Cùng JSON, Send Search fee name: 200, query có ?, parameters chứa tên, row id 202. “PreparedStatement tách cú pháp khỏi dữ liệu, nên tên có dấu nháy được xử lý đúng.” Chuyển người 3.

## 8:00–11:00 — Demo 3: A10

**8:00–9:00 V0.** Show rollback(), autoCommit và controlledFailure(). Reset accounts, Account A before. Gõ JSON `{"fromAccountId":1,"toAccountId":2,"amount":100}`, Send Transfer 100. Status 503, before tổng 1500, afterDebit tổng 1400, afterFailure tổng 1400. GET Account A after: 900. “Sự cố giữa debit và credit đã để lại dữ liệu không nhất quán do autoCommit.”

**9:00–9:30 chuyển V1.** Stop, đổi A10, Run; expected_A10=V1; Send 00. Reset accounts, GET A=1000 (bắt buộc cùng baseline).

**9:30–10:30 V1.** Gửi lại JSON. Status 503 vẫn đúng nhưng autoCommit=false, rolledBack=true, afterFailure tổng 1500. Account A after: 1000. “Transaction đảm bảo khôi phục debit khi xảy ra lỗi trước credit.”

**10:30–11:00 kết luận.** “Cùng dữ liệu đầu vào, mỗi thay đổi giúp xử lý một điểm yếu; kết quả lấy từ Spring Boot/H2 thật trong localhost, không phải chứng nhận bảo mật một hệ thống thực.”

## 11:00–15:00 — Dự phòng

Dùng cho inspector, restart chậm, cookies, nhầm version hoặc network Maven. Không thêm ca demo mới. Sau buổi tập: đưa tất cả cờ và expected variables về V0, Run, Send 00 và Reset all.
