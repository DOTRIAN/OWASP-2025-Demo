# OWASP 2025 – Demo nghiệp vụ JSON với IntelliJ + Postman

**Lab cục bộ, không triển khai public.** Repository có thể public nhưng ứng dụng chỉ bind 127.0.0.1, có header lab cố định, dữ liệu giả lập. Không dùng mật khẩu, số dư hoặc tài khoản thật. V0 cố ý minh họa điểm yếu; V1 không phải hệ thống production hoàn chỉnh. Không có frontend.

## 1. Chuẩn bị

1. Clone repository / mở thư mục chứa `pom.xml` trong IntelliJ IDEA (File > Open).
2. Project SDK: JDK 17 hoặc 21. Reload Maven, để IntelliJ tải dependency lần đầu. Giữ nguyên Spring Boot và dependency như bản cũ.
3. Mở `src/main/java/vn/owasplab/LabApplication.java`, Run main. Chờ console báo Started LabApplication và Tomcat port 8080. Không chạy song song bản cũ.
4. Postman Desktop > Import file `postman/OWASP_V0_V1.postman_collection.json`. Collection mới có 5 folder theo phân công và 27 request. Nếu còn collection cũ, dùng đúng collection **OWASP 2025 - JSON business demo V0/V1**.
5. Kiểm tra `baseUrl=http://127.0.0.1:8080`, tất cả `expected_Axx=V0` trong Collection > Variables. Send **00 - Kiểm tra V0/V1** (6/6).
6. Send **Reset all** với Body JSON `{"scope":"all"}`. Khi nhập JSON trong mỗi POST: chọn Body > raw > JSON, nhập đúng dữ liệu bên dưới. Các GET không cần body. Header X-Lab-Demo: fixed-fixture đã cài sẵn.

## 2. Database và cách quan sát

H2 JDBC embedded dùng file `data/owasp-lab.mv.db` trong working directory của project, không tạo DB riêng mỗi request. LabDatabase giữ một kết nối neo trong thời gian backend chạy; Stop backend đóng DB. Các request vẫn lấy connection riêng và đóng sau khi dùng. Dữ liệu tài khoản/số dư giữ qua các request và qua restart bình thường; reset rõ ràng theo phạm vi. Không commit file DB.

| Bảng | Trường | Dữ liệu mẫu |
|---|---|---|
| lab_users | username, password_hash, user_role | resident01, admin01; user01/02 đăng ký từ Postman |
| report_demo | invoice_id, resident_ref, amount | 101 LAB-A 350; 102 LAB-B 720 |
| fees | id, name | 202 O'Brien service; 203 Parking service |
| account_demo | id, balance | 1: 1000; 2: 500 |
| ledger_demo | id, from_id, to_id, amount | sổ giao dịch giả lập, ca lỗi không ghi ledger |

Để xem DB nhanh: A04 request **Compare stored hashes** đọc hai bản ghi thật và trả tỷ lệ bằng/khác (không trả giá trị hash); A01 report đọc dòng dữ liệu; A05 search đọc bản ghi; A10 GET account đọc số dư thật.

Để xem trực tiếp hash trong H2 cục bộ, **Stop LabApplication**, mở `LabDbInspect.java` > Run main, cùng working directory là thư mục project. Inspector kết nối read-only vào file H2, chỉ SELECT 2 user01/user02; console in username, thuật toán, hash và sameSampleEqual. Không chạy inspector khi app còn giữ file DB. Sau khi xem, đổi cờ rồi Run LabApplication. Nếu muốn dùng IntelliJ Database tool, chỉ kết nối H2 Embedded khi backend đã dừng: URL `jdbc:h2:file:./data/owasp-lab;IFEXISTS=TRUE;ACCESS_MODE_DATA=r`, user sa, mật khẩu trống; dùng đúng working directory/đường dẫn tuyệt đối. Không mở H2 trên mạng.

## 3. Chuyển V0/V1 và reset

Giữ nguyên cơ chế trong `DemoMode.java`. Ví dụ A04:

```java
public static final boolean A04 = pick(false); // V0
// public static final boolean A04 = pick(true); // V1
```

Stop LabApplication, comment dòng false, uncomment dòng true:

```java
// public static final boolean A04 = pick(false); // V0
public static final boolean A04 = pick(true); // V1
```

Run LabApplication. Postman > Collection > Variables đổi expected_A04 sang V1 (đổi đúng biến của các cờ vừa sửa); Send 00. Không chuyển phiên bản qua HTTP.

`POST /api/demo/reset` với body:
- `{"scope":"all"}`: reset user và số dư; dùng trước cả buổi demo.
- `{"scope":"auth"}`: xóa registration demo, tái tạo resident01/admin01, hủy session hiện tại và vô hiệu hóa các session cũ. Dùng trước A04 V0 và V1.
- `{"scope":"accounts"}`: reset tài khoản 1=1000, 2=500 và ledger rỗng. Dùng trước A10 V0 và V1.

Reset không thay đổi cờ V0/V1. Không bấm Reset all giữa các thành viên nếu không cần.

## 4. A04 – Cryptographic Failures (Demo 1)

Show code: `LabController.crypto()` (nhận DTO, INSERT lab_users); `LabDatabase.hash()`, `sha256()`, `matches()` và cấu hình ARGON2. V0 SHA-256 không salt; V1 Argon2id có salt ngẫu nhiên cho từng lần băm.

1. Reset auth. Send Register user01 với JSON:
```json
{"username":"user01","password":"Example123"}
```
2. Register user02:
```json
{"username":"user02","password":"Example123"}
```
3. Response 201, stored=true, role=RESIDENT. Send Compare stored hashes (GET). V0 algorithm SHA-256, salt=false, sameSampleEqual=true. V1 Argon2id, salt=true, sameSampleEqual=false. Dữ liệu là 2 hàng thật trong lab_users.
4. Verify correct password (POST login với user01, Example123): 200, verified=true. Reject wrong password (user01, WrongExample123): 401. Đây là các ca thử, không đăng nhập tài khoản thật.
5. Trong lần Stop sau khi demo V0: Run LabDbInspect để chỉ hai hash giống nhau. Đổi A04/A07 cùng lúc như phần A07. Run backend, reset auth, dùng đúng 2 JSON ở trên. Sau V1 có thể xem lại hash bằng inspector khi backend dừng ở lần đổi cờ tiếp theo.
6. Console `[A04 V0/V1] ... algorithm=... stored=true`, so sánh sameSampleEqual. Không log mật khẩu, không trả hash qua API.

## 5. A07 – Authentication Failures (Demo 1)

Show code `LabController.session()`, `login()`: SELECT password_hash, xác minh bằng LabDatabase.matches, lấy ID trước/sau tại backend, V1 gọi `request.changeSessionId()`, lưu username vào session. Dùng cookie session của chính Postman, không tự nhập session ID.

1. Sau A04 đã có user01, Send Start pre-login session (GET /api/auth/session), tạo phiên chưa xác thực S0. Giữ cookie jar của Postman.
2. Login user01 (POST /api/auth/login), JSON:
```json
{"username":"user01","password":"Example123"}
```
3. V0: 200, verified=true, hadPreLoginSession=true, before=S0, after=S0, rotated=false. V1: 200, before=S0, after=S1, rotated=true. Backend thực sự so sánh hai ID; API chỉ trả nhãn/boolean. Có thể quan sát giá trị cookie JSESSIONID của chính phiên lab trong Postman Cookies trước/sau (không chụp hoặc chia sẻ giá trị đang hoạt động).
4. Current account (GET /api/auth/me) trả username/role; Logout (POST /api/auth/logout) invalidated=true; Current account after logout trả 401.
5. Stop, chuyển cả A04 và A07, thay expected tương ứng, Run, Reset auth, register lại 2 user, lặp A07 cùng JSON.

## 6. A01 – Broken Access Control (Demo 2)

Show `LabController.access()`, `identity()`. V0 kiểm tra đăng nhập, V1 kiểm tra thêm ADMIN trước khi truy vấn report_demo. Role không lấy từ JSON.

1. Logout rồi Reports as NONE: 401 ở cả hai version.
2. Login resident: `{"username":"resident01","password":"Example123"}`.
3. GET /api/admin/reports (Reports as RESIDENT). V0 200, ALLOW, rowsReturned=2; V1 403, DENY, rowsReturned=0.
4. Logout, Login admin: `{"username":"admin01","password":"Example123"}`. Reports as ADMIN: 200, 2 dòng ở cả hai version. Logout.
5. Show log [A01] role, decision và row count. Stop, đổi A01 và A05, Run, login lại (session bị mất khi restart). Giữ A04/A07 V1 nếu đã demo.

## 7. A05 – Injection (Demo 2)

Show `LabController.query()`: V0 chọn sẵn câu SQL đối chứng theo tên mẫu, không ghép input tùy ý. V1 dùng PreparedStatement và p.setString(1,name).

POST /api/fees/search, Body:
```json
{"name":"O'Brien service"}
```

V0: 500, FIXED_QUERY_ERROR, SQLState 42000, query cố định có dấu nháy sai cú pháp, parameters=[].
V1: 200, EXACT_MATCH, query có ?, parameters chứa tên nhập, row id=202/name=O'Brien service.
Request Normal name control với `{"name":"Parking service"}` tìm đúng id 203 ở cả hai mode.
Không tuyên bố khai thác SQL injection; đây là đối chứng ranh giới dữ liệu/cú pháp. V0 chỉ chấp nhận hai tên đối chứng, V1 bind các tên hợp lệ khác và trả 404 khi không tìm thấy.

## 8. A10 – Mishandling of Exceptional Conditions (Demo 3)

Show `LabController.rollback()`, `snapshot()`, `controlledFailure()`.

1. Reset accounts, Account A before (GET /api/accounts/1): balance=1000, snapshot tổng=1500.
2. Transfer 100 (POST /api/transfers):
```json
{"fromAccountId":1,"toAccountId":2,"amount":100}
```
3. Cả V0/V1 trừ 100 thật rồi phát sinh lỗi cố định trước credit; HTTP 503 có chủ đích. V0 autoCommitAtDebit=true, rolledBack=false, afterFailure a=900, b=500, total=1400. V1 autoCommitAtDebit=false, rolledBack=true, afterFailure a=1000, b=500, total=1500. afterDebit đọc thật trong transaction.
4. Account A after (GET /api/accounts/1) đọc lại số dư thật sau request. Đối chiếu console.
5. Stop, chuyển A10, Run, đổi expected_A10, Send 00. Reset accounts rồi gửi lại cùng JSON. Không sửa dữ liệu để làm đẹp kết quả, phải reset cùng baseline.

## 9. Xử lý lỗi / kết thúc

- 403 toàn bộ API: dùng localhost và header X-Lab-Demo. Không đổi server.address.
- 401 login: kiểm tra account đã đăng ký, Body raw JSON và password mẫu; sau restart login lại. Postman cookie jar phải bật để giữ session; không nhập cookie bằng JSON.
- 409 register: Reset auth trước khi đăng ký lại. Đừng dùng tài khoản thật.
- Test Results fail nhưng status đúng: kiểm tra expected_Axx và request 00; PASS ở V0 nghĩa là quan sát đúng đối chứng, không phải an toàn.
- Port 8080 bận: Stop backend cũ. Nếu Maven cần internet, để IntelliJ Reload Maven. Nếu vẫn dùng code cũ: Stop, Build > Rebuild Project, Run.
- File H2 lock: đóng inspector/Database tool trước khi Run backend, không chạy hai backend cùng file. Working directory phải là thư mục project.
- Kết thúc lần tập: Stop, chuyển các cờ false; Run; expected_Axx=V0; Send 00 rồi Reset all.

Xem `SCRIPT_DEMO_3_NGUOI.md` để tập đúng 11 phút + 4 phút dự phòng. Xem `evidence/AUDIT.md` để biết kết quả kiểm thử thực tế và giới hạn.
