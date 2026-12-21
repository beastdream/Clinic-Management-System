# Triển khai bằng Docker và Render

Một image Docker (`Dockerfile` ở thư mục gốc) chứa cả giao diện React và máy chủ Spring Boot, dùng chung một địa chỉ nên không cần cấu hình CORS riêng. Database là MySQL 8 ở ngoài image. Flyway tự tạo bảng khi khởi động lần đầu.

## 1. Chạy trên máy bằng Docker

1. Tạo file `.env` ở thư mục gốc, có ít nhất `JWT_SECRET` (cách tạo xem `.env.example`). Nếu `backend/pom.xml` ở máy bạn dùng Java 25 thì thêm `JAVA_VERSION=25`.
2. Chạy:
   ```
   docker compose -f docker-compose.yml -f docker-compose.app.yml up -d --build
   ```
3. Mở http://localhost:8080 (đổi cổng bằng `APP_PORT`).

Dừng riêng ứng dụng, giữ nguyên MySQL: `docker stop clinic_app`

## 2. Đưa lên Render

Render không có MySQL, nên cần tạo **MySQL 8** ở dịch vụ khác trước (cho phép kết nối từ Internet, có TLS). Không dùng TiDB: đã thử, migration V8 lỗi và tiếp đón đồng thời bị trùng số thứ tự.

**Cách A – không cần quyền chủ repo:** Render → New → Web Service → Public Git Repository → dán địa chỉ repo, chọn nhánh, Language `Docker`, Region `Singapore`, Instance `Free`, Health Check Path `/`, rồi nhập các biến bên dưới. Cách này không tự deploy khi có commit mới, phải bấm Manual Deploy.

**Cách B – chủ repo thực hiện:** Render → New → Blueprint → chọn repo. Render đọc `render.yaml` và chỉ hỏi các biến còn thiếu.

| Biến | Giá trị |
| :--- | :--- |
| `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD` | Lấy từ nơi tạo MySQL |
| `DB_SSL_MODE` | `REQUIRED` |
| `JWT_SECRET` | Chuỗi Base64 ngẫu nhiên (bấm Generate trên Render) |
| `COOKIE_SECURE` | `true` |
| `GOOGLE_CLIENT_ID` | Để trống nếu không dùng đăng nhập Google |
| `MAIL_HTTP_URL`, `MAIL_HTTP_SECRET` | Để trống nếu chưa cần gửi email, xem mục 4 |

Địa chỉ trang web được lấy tự động từ `RENDER_EXTERNAL_URL`; chỉ đặt `FRONTEND_URL` và `CORS_ALLOWED_ORIGINS` khi dùng tên miền riêng.

## 3. Sau khi triển khai

- **Đổi mật khẩu các tài khoản seed ngay**, nhất là `admin`: mật khẩu mặc định đang công khai trong repo.
- Chỉ dùng dữ liệu giả lập.
- Gói miễn phí của Render tự ngủ sau 15 phút không có ai truy cập. Lần mở lại đầu tiên mất khoảng 1,5–2 phút, nên mở trước khi demo.
- Khi ngủ, ứng dụng không gửi nhắc lịch khám.
- Khi chưa cấu hình email, bệnh nhân tự đăng ký sẽ không nhận được thư. Mã xác thực (OTP 6 số, hiệu lực 10 phút) nằm trong mục Logs của Render, tìm chữ `OTP`.

## 4. Gửi email

**Chạy trên máy:** điền `MAIL_HOST`, `MAIL_USERNAME`, `MAIL_PASSWORD` trong `.env` để gửi qua Gmail SMTP.

**Trên Render:** gói miễn phí chặn cổng SMTP (25, 465, 587), nên gửi qua HTTPS bằng Google Apps Script. Không tốn phí, mỗi ngày gửi được khoảng 100 thư với Gmail thường.

1. **Xoá email của bệnh nhân mẫu trước.** Hệ thống tự gửi nhắc lịch, mà nhiều địa chỉ mẫu trông như thật và có thể là của người lạ. Trên database mới, chạy `UPDATE patients SET email = NULL;`.
2. Đăng nhập Gmail dùng để gửi thư (nên lập riêng cho phòng khám, vì người nhận thấy địa chỉ này), rồi mở https://script.new.
3. Xoá mã có sẵn, dán nội dung `scripts/gmail-relay.gs`. Thay `THAY_BANG_CHUOI_BI_MAT` bằng một chuỗi ngẫu nhiên từ 32 ký tự (ví dụ tạo bằng `openssl rand -hex 32`) và lưu lại.
4. Deploy → New deployment → Web app, chọn Execute as **Me** và Who has access **Anyone**, rồi cấp quyền. Google cảnh báo ứng dụng chưa được xác minh vì script do chính bạn tạo: chọn Advanced để đi tiếp. Script chỉ xin quyền gửi thư, không đọc được hộp thư.
5. Trên Render, đặt `MAIL_HTTP_URL` là địa chỉ Web app (kết thúc bằng `/exec`) và `MAIL_HTTP_SECRET` là chuỗi ở bước 3.

Khi sửa script, vào Deploy → Manage deployments → Edit → New version thì bản mới mới có hiệu lực. Có `MAIL_HTTP_URL` thì ứng dụng gửi qua đường này, không dùng SMTP.
