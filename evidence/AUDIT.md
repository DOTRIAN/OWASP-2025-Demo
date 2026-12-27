# Minh chứng kiểm thử – bản JSON nghiệp vụ

Ngày kiểm thử: 28/12/2026 trên Windows, Java 21.0.2, javac --release 17, Spring Boot 3.5.16 và H2 2.3.232 (dùng các jar đúng version đã có trong Maven cache). Kiểm thử HTTP bằng Java HttpClient với cookie jar thật; khởi động Spring Boot/Tomcat trên 127.0.0.1 và cổng động trong cùng JVM.

## Kết quả thực tế

| Chế độ | Kiểm tra | Kết quả |
|---|---:|---|
| V0 tất cả | 30 | PASS 30 |
| V1 tất cả | 30 | PASS 30 |
| MIXED A04/A07 V1, A01/A05/A10 V0 | 30 | PASS 30 |

Mỗi biến thể biên dịch cờ DemoMode bằng cách comment/uncomment đúng khai báo, giữ nguyên controller. Sau kiểm thử đã biên dịch lại DemoMode V0 và giữ source mặc định tất cả V0.

| Nhóm | V0 thực tế | V1 thực tế |
|---|---|---|
| A04 | Hai tài khoản lưu SHA-256, sameSampleEqual=true | Argon2id, sameSampleEqual=false; đúng password login 200, sai 401 |
| A07 | S0→S0, rotated=false; login/me/logout hoạt động | S0→S1, rotated=true; logout rồi GET me 401 |
| A01 | Resident 200, 2 dòng | Resident 403, 0 dòng; admin 200, 2 dòng cả hai mode |
| A05 | 500, SQLState 42000 | 200, bản ghi id 202 qua tham số; tên bình thường id 203 ở cả hai |
| A10 | 503, sau lỗi A=900, B=500, tổng=1400 | 503, rollback A=1000, B=500, tổng=1500; GET sau request xác nhận |

Đã kiểm thử thêm header lab, đăng ký bất hợp lệ và trùng username, truy cập report khi chưa login, tìm tên không nằm trong ca đối chứng, chuyển cùng tài khoản / thiếu số dư và reset baseline.

`*-responses.json`: dữ liệu body lấy trực tiếp từ request HTTP trong lần chạy, chọn các response chính.
`*-console.txt`: dòng console nghiệp vụ và kết quả PASS trích từ log thực (không chứa đường dẫn máy, mật khẩu hay session ID).
`*-db.txt`: kết quả chạy LabDbInspect trực tiếp trên H2 file đã đóng sau khi test; full hash demo được ẩn trong minh chứng public, equality giữ nguyên.

## Giới hạn kiểm chứng

- Maven offline thiếu một số artifact của maven-compiler-plugin. Đã biên dịch toàn bộ bằng javac và runtime dependencies đã cache thay vì thay đổi pom/dependency gốc.
- Chưa kiểm thử giao diện IntelliJ/Postman Desktop; collection JSON đã parse, cấu hình request và assertions được rà soát. Harness HTTP bao phủ các luồng tương ứng; không tuyên bố Postman Runner đã PASS.
- H2 đọc/ghi thực tế qua nhiều request đã được kiểm chứng. Inspector đọc file thành công sau khi dừng backend. Trong sandbox Windows, mở lại file để ghi từng gặp báo read-only; do đó chưa xác nhận restart ghi tiếp cùng một file trong IntelliJ ngoài sandbox. LabDatabase giữ kết nối neo khi backend chạy. Nên chạy thử một lần Stop/Run + reset trên IntelliJ trước buổi demo.
- A05 chỉ là ca lỗi cú pháp đối chứng chuẩn bị trước, không hỗ trợ thực thi SQL tùy ý. A10 lỗi được kích hoạt cố định ở cả hai mode, chỉ dùng số dư giả lập.
- Không deploy ra ngoài localhost, không chứa dữ liệu production.

Mã kiểm thử tự động: `scripts/VerifyLab.java` (main độc lập; chạy với classpath project, working directory trong thư mục test riêng). Không phải JUnit.
