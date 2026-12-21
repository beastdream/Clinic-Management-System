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

Địa chỉ trang web được lấy tự động từ `RENDER_EXTERNAL_URL`; chỉ đặt `FRONTEND_URL` và `CORS_ALLOWED_ORIGINS` khi dùng tên miền riêng.

## 3. Sau khi triển khai

- **Đổi mật khẩu các tài khoản seed ngay**, nhất là `admin`: mật khẩu mặc định đang công khai trong repo.
- Chỉ dùng dữ liệu giả lập.
- Gói miễn phí của Render tự ngủ sau 15 phút không có ai truy cập. Lần mở lại đầu tiên mất khoảng 1,5–2 phút, nên mở trước khi demo.
- Khi ngủ, ứng dụng không gửi nhắc lịch khám.
- Gói miễn phí chặn cổng SMTP (25, 465, 587) nên không gửi được email. Khi để trống `MAIL_HOST`, link xác thực tài khoản nằm trong mục Logs của Render.
