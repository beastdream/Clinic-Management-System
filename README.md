# MediCare — Hệ Thống Quản Lý Phòng Khám Đa Khoa (Clinic Management System)

![Java](https://img.shields.io/badge/Java-21%20LTS-007396?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.5-6DB33F?logo=springboot&logoColor=white)
![React](https://img.shields.io/badge/React-18-61DAFB?logo=react&logoColor=black)
![TypeScript](https://img.shields.io/badge/TypeScript-5-3178C6?logo=typescript&logoColor=white)
![MySQL](https://img.shields.io/badge/MySQL-8.0%20%2F%208.4-4479A1?logo=mysql&logoColor=white)
![Flyway](https://img.shields.io/badge/Flyway-V1%E2%80%93V17-CC0200?logo=flyway&logoColor=white)

**MediCare Clinic Management System** là hệ thống quản lý vận hành phòng khám đa khoa toàn diện được xây dựng theo kiến trúc **Modular Monolith**. Hệ thống hỗ trợ trọn vẹn chu trình từ đặt lịch trực tuyến, tiếp đón hàng chờ, khám lâm sàng – bệnh án điện tử (EMR), chỉ định cận lâm sàng, kê đơn thuốc điện tử, thu viện phí cho tới quản lý kho dược theo lô/hạn dùng (FEFO) và quản trị bảo mật đa vai trò (RBAC).

---

## Mục Lục

1. [Tính Năng Chính Theo Vai Trò](#1-tính-năng-chính-theo-vai-trò)
2. [Kiến Trúc & Công Nghệ](#2-kiến-trúc--công-nghệ)
3. [Cấu Trúc Thư Mục](#3-cấu-trúc-thư-mục)
4. [Yêu Cầu Hệ Thống](#4-yêu-cầu-hệ-thống)
5. [Hướng Dẫn Cài Đặt & Khởi Chạy](#5-hướng-dẫn-cài-đặt--khởi-chạy)
6. [Tài Khoản Mẫu Môi Trường Phát Triển](#6-tài-khoản-mẫu-môi-trường-phát-triển)
7. [Kiểm Thử Hệ Thống](#7-kiểm-thử-hệ-thống)
8. [Danh Sách Kiểm Tra Bảo Mật Khi Triển Khai](#8-danh-sách-kiểm-tra-bảo-mật-khi-triển-khai)
9. [Tài Liệu Kỹ Thuật](#9-tài-liệu-kỹ-thuật)

---

## 1. Tính Năng Chính Theo Vai Trò

Hệ thống phân quyền chặt chẽ theo **6 vai trò chuẩn** và hỗ trợ **nhân viên đa vai trò (Multi-role Staff)** thông qua quan hệ `users` – `roles` (N–N):

| Vai trò | Phạm vi & Nghiệp vụ chính |
| :--- | :--- |
| **Quản trị viên (`ROLE_ADMIN`)** | Quản lý danh mục dùng chung (Chuyên khoa, Phòng khám, Dịch vụ & Bảng giá), quản lý hồ sơ nhân sự & phân quyền đa vai trò, **phê duyệt / từ chối đơn xin nghỉ phép** (`/admin/leave-requests`), quản lý tài khoản (khóa/mở khóa/đặt lại mật khẩu), cấu hình bảo mật & chế độ bảo trì hệ thống, trung tâm Nhật ký kiểm toán (`audit_logs`) và Báo cáo thống kê quản trị (xuất CSV UTF-8). *Không có quyền đọc bệnh án lâm sàng (Clinical Privacy).* |
| **Tiếp tân (`ROLE_RECEPTIONIST`)** | Bảng điều khiển tiếp đón trong ngày, quầy tiếp đón (`/reception`), đặt lịch hẹn tại quầy, tra cứu & đăng ký hồ sơ hành chính bệnh nhân, xác nhận Check-in, cấp số thứ tự/điều phối hàng chờ khám và hủy lịch có lý do. |
| **Bác sĩ (`ROLE_DOCTOR`)** | Hàng chờ khám được phân công, mở/lưu nháp/hoàn tất & khóa bệnh án, chuẩn hóa chẩn đoán theo mã bệnh **ICD-10**, kê đơn thuốc điện tử kèm **cảnh báo dị ứng & dị ứng chéo** và tái kê đơn 1-click, chỉ định cận lâm sàng (tự động đẩy viện phí) & nhập kết quả/kết luận, xem bệnh án dọc **EMR** kèm biểu đồ diễn tiến **Huyết áp & BMI**, hẹn tái khám nhanh (+3/+7/+14 ngày/+1 tháng) và in toa thuốc / phiếu chỉ định chuẩn A4. |
| **Thu ngân (`ROLE_CASHIER`)** | Bảng điều khiển doanh thu & công nợ trong ngày, lập hóa đơn tự động từ lượt khám (gom phí khám + chỉ định CLS, tính tiền hoàn toàn ở Backend bằng `BigDecimal`), ghi nhận thanh toán Tiền mặt / Chuyển khoản (kèm QR mô phỏng) chống thanh toán trùng, hủy hóa đơn có lưu vết (không xóa vật lý) và in phiếu hóa đơn. |
| **Dược sĩ (`ROLE_PHARMACIST`)** | Bảng điều khiển khoa Dược (cảnh báo lô cận hạn ≤ 90 ngày, quá hạn, dưới tồn tối thiểu), quản lý danh mục thuốc & nhà cung cấp, lập & tiếp nhận phiếu nhập kho theo **Lô & Hạn sử dụng**, quầy **Cấp phát thuốc theo đơn** (`/pharmacy/dispensing`) kiểm tra thanh toán & dị ứng, tra cứu thẻ kho, kiểm kê điều chỉnh tồn có audit log và thuật toán phân bổ xuất kho **FEFO** dùng khóa bi quan (`Pessimistic Lock`). |
| **Bệnh nhân (`ROLE_PATIENT`)** | Cổng thông tin tự phục vụ (Patient Portal): tự đăng ký kèm xác thực email hoặc đăng nhập bằng **Google**, đặt/hủy lịch khám trực tuyến theo khung giờ, nhận **Thông báo cá nhân** (`/portal/notifications`), xem kết quả khám đã hoàn tất, tra cứu đơn thuốc, hóa đơn và tự cập nhật thông tin liên lạc cá nhân. |

---

## 2. Kiến Trúc & Công Nghệ

### Tech Stack

| Lớp | Công nghệ |
| :--- | :--- |
| **Backend** | Java 21, Spring Boot 3.3.5, Spring Security 6 (JWT + Refresh Token), Spring Data JPA (Hibernate), Flyway, Bean Validation, Springdoc OpenAPI |
| **Frontend** | React 18, TypeScript, Vite 5, Tailwind CSS, TanStack React Query, React Hook Form + Zod, Lucide Icons, Axios |
| **Database** | MySQL 8.0 / 8.4 LTS (`InnoDB`, `utf8mb4_unicode_ci`) |
| **Testing** | JUnit 5, Mockito, Spring Boot Test, TypeScript Strict Build |

### Nguyên Tắc Kiến Trúc & Bảo Mật Cốt Lõi
- **Tách biệt `User` và `Patient`**: Bệnh nhân vãng lai không bắt buộc có tài khoản đăng nhập; tài khoản Portal liên kết 1–1 qua `patient_user_links`.
- **Phòng vệ đa tầng (Defense in Depth)**: Kiểm soát truy cập ở cả `SecurityConfig`, `@PreAuthorize` từng Controller, kiểm tra quyền sở hữu dữ liệu (`Data Ownership`) tại tầng Service và `RoleGuard` trên Frontend.
- **Bảo mật bệnh án (Clinical Privacy)**: Tài khoản `ADMIN` bị chặn đọc/sửa hồ sơ bệnh án lâm sàng.
- **Không xóa vật lý (No Hard Delete)**: Hồ sơ y tế và hóa đơn tài chính sử dụng Soft Delete hoặc chuyển trạng thái (`CANCELLED`), mọi thao tác quan trọng đều ghi `audit_logs`.
- **Toàn vẹn Tài chính & Kho**: Dùng `BigDecimal` / `DECIMAL` cho tiền tệ (VNĐ), `@Transactional` cho nghiệp vụ nhiều bước và `Pessimistic Lock` + `@Version` cho xuất nhập kho FEFO.

---

## 3. Cấu Trúc Thư Mục

```text
Clinic Management System/
├── backend/                               # Spring Boot 3.3.5 Modular Monolith (Java 21)
│   ├── src/main/java/com/clinicmanagement/
│   │   ├── admin/                         # Cấu hình hệ thống, danh mục, nhân sự, audit, báo cáo
│   │   ├── appointment/                   # Lịch hẹn & hàng chờ tiếp đón
│   │   ├── audit/                         # Entity & Repository nhật ký kiểm toán
│   │   ├── auth/                          # Đăng nhập JWT, đăng ký, xác thực email, Google OAuth
│   │   ├── billing/                       # Hóa đơn viện phí & thanh toán
│   │   ├── clinic/                        # Cơ sở, chuyên khoa, phòng chức năng, dịch vụ & giá
│   │   ├── clinical/                      # Lượt khám, ICD-10, kê đơn, chỉ định CLS, EMR
│   │   ├── common/                        # BaseEntity, ApiResponse, PageResponse, Exception
│   │   ├── config/                        # SecurityConfig, OpenApiConfig
│   │   ├── dashboard/                     # API thống kê tổng quan
│   │   ├── inventory/                     # Dược phẩm, nhà cung cấp, phiếu nhập, lô/HSD, FEFO
│   │   ├── notification/                  # Gửi email xác thực (SMTP / Dev log)
│   │   ├── patient/                       # Hồ sơ bệnh nhân & liên kết tài khoản Portal
│   │   ├── portal/                        # Cổng thông tin tự phục vụ bệnh nhân
│   │   ├── security/                      # JwtTokenProvider, JwtAuthenticationFilter (kèm bảo trì)
│   │   ├── staff/                         # Hồ sơ nhân sự & lịch làm việc
│   │   └── user/                          # Tài khoản, Vai trò & Phân quyền
│   └── src/main/resources/
│       ├── application.yml                # Cấu hình gốc an toàn (yêu cầu JWT_SECRET từ env)
│       ├── application-dev.yml            # Cấu hình môi trường phát triển cục bộ
│       └── db/migration/                  # Flyway Migrations (V1 → V17)
├── frontend/                              # React 18 + TypeScript + Vite + Tailwind CSS
│   └── src/
│       ├── components/                    # UI kit, Header, Sidebar, RoleGuard, Auth components
│       ├── layouts/                       # AuthLayout, DashboardLayout
│       ├── pages/                         # admin/, auth/, billing/, cashier/, clinical/,
│       │                                  # patient/, pharmacy/, receptionist/
│       ├── routes/                        # AppRoutes & phân quyền route
│       ├── services/                      # Axios API clients theo từng phân hệ
│       └── types/                         # TypeScript interfaces & Zod schemas
├── docs/                                  # Kiến trúc, ERD, RBAC, Use Cases, API Plan, Workflows
├── reports/                               # Feature Checklist, Code Audit, Phase Reports
├── scripts/                               # Script kiểm thử End-to-End (PowerShell)
├── .env.example                           # Mẫu biến môi trường (KHÔNG chứa secret thật)
├── docker-compose.yml                     # Khởi chạy nhanh MySQL 8.4 bằng Docker
└── AGENTS.md                              # Quy chuẩn phát triển & kiến trúc dự án
```

---

## 4. Yêu Cầu Hệ Thống

| Thành phần | Phiên bản tối thiểu | Lệnh kiểm tra |
| :--- | :--- | :--- |
| **Java Development Kit (JDK)** | Java 21 LTS (hoặc mới hơn) | `java -version` |
| **Apache Maven** | Maven 3.9+ | `mvn -version` |
| **Node.js & npm** | Node.js 20+ & npm 10+ | `node -v` và `npm -v` |
| **MySQL Server** | MySQL 8.0+ / 8.4 LTS | Chạy cổng `3306`, engine `InnoDB`, `utf8mb4` |
| **Docker** *(tùy chọn)* | Docker Desktop 4+ | `docker compose version` |

---

## 5. Hướng Dẫn Cài Đặt & Khởi Chạy

### Bước 1: Khởi tạo Cơ sở Dữ liệu MySQL

Tạo cơ sở dữ liệu và nên cấp một tài khoản MySQL có **quyền tối thiểu** chỉ trên database `clinic_management` (tránh dùng `root` cho ứng dụng):

```sql
CREATE DATABASE IF NOT EXISTS clinic_management
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_unicode_ci;

CREATE USER IF NOT EXISTS 'clinic_app'@'localhost' IDENTIFIED BY '<MAT_KHAU_MANH>';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES, DROP
  ON clinic_management.* TO 'clinic_app'@'localhost';
FLUSH PRIVILEGES;
```

> **Cách thay thế (Docker Compose):** Thiết lập biến `DB_PASSWORD` trong file `.env` rồi chạy `docker compose up -d` tại thư mục gốc dự án để khởi chạy container MySQL 8.4 trên cổng `3306`.

### Bước 2: Cấu hình Biến Môi trường (`.env`)

1. Sao chép file mẫu thành file `.env` ở thư mục gốc dự án (file `.env` đã được chặn trong `.gitignore`, **tuyệt đối không commit lên Git**):
   ```powershell
   Copy-Item .env.example .env
   ```
2. Sinh khóa bí mật `JWT_SECRET` ngẫu nhiên chuẩn **Base64 (64 bytes)** cho thuật toán HMAC-SHA512:
   - **Windows PowerShell:**
     ```powershell
     $b = New-Object byte[] 64; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
     ```
   - **macOS / Linux / Git Bash:**
     ```bash
     openssl rand -base64 64
     ```
3. Mở file `.env` và điền `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (cùng `MAIL_*` và `GOOGLE_CLIENT_ID` nếu cần bật gửi email thật / đăng nhập Google). Spring Boot sẽ tự động nạp file `.env` khi khởi động.

### Bước 3: Khởi chạy Backend (Spring Boot)

```powershell
cd backend
mvn spring-boot:run
```

Khi khởi chạy, **Flyway** tự động áp dụng 17 phiên bản migration (`V1` → `V17`):
- `V1`–`V2`: Lược đồ lõi (Users, Roles, Permissions, Clinic Master, Audit) & dữ liệu khởi tạo.
- `V3`–`V4`: Bệnh nhân, lịch hẹn, hàng chờ & dữ liệu demo tổng hợp.
- `V5`–`V7`: Lượt khám lâm sàng, hóa đơn viện phí & giao dịch thanh toán.
- `V8`–`V9`: Xác thực email, Google Login & bảng cấu hình vận hành hệ thống (`system_settings`).
- `V10`: 6 trụ cột lâm sàng Bác sĩ (ICD-10, đơn thuốc điện tử, chỉ định CLS, hẹn tái khám).
- `V11`: Quản lý kho dược theo lô/hạn dùng (`suppliers`, `purchase_orders`, `medicine_batches`, `inventory_transactions`).
- `V12`: Lập hóa đơn tự động từ lượt khám (`from-encounter`) & khóa chống lập trùng.
- `V13`: Cấp phát thuốc theo đơn (`dispensations`, `dispensation_items`) kết hợp xuất kho FEFO.
- `V14`: Hệ thống thông báo cá nhân cho Bệnh nhân (`patient_notifications`).
- `V15`: Bộ đếm sinh mã nghiệp vụ nguyên tử chống trùng khi đồng thời (`code_sequences`).
- `V16`: Quản lý đơn xin nghỉ phép nhân sự (`staff_leave_requests`) và quy trình phê duyệt của Admin.
- `V17`: Trung tâm thông báo tài khoản trên thanh Header (`user_notifications`) cho toàn bộ vai trò.

**Địa chỉ dịch vụ Backend:**
- API Base URL: `http://localhost:8080/api/v1`
- Health Check: `http://localhost:8080/api/v1/health`
- Swagger UI *(chỉ khả dụng khi `SWAGGER_ENABLED=true` ở môi trường dev)*: `http://localhost:8080/swagger-ui.html`

### Bước 4: Khởi chạy Frontend (React + Vite)

Mở terminal mới tại thư mục gốc dự án:

```powershell
cd frontend
npm install
npm run dev
```

Truy cập giao diện tại `http://localhost:5173`. Các phân hệ chính sẽ tự động hiển thị trên Sidebar theo vai trò tài khoản đang đăng nhập:
- **Quản trị (`ADMIN`)**: `/admin/settings`, `/admin/master-data`, `/admin/staff`, `/admin/leave-requests`, `/admin/audit-logs`, `/admin/reports`
- **Tiếp đón (`RECEPTIONIST`)**: `/reception`, `/appointments`, `/doctors`, `/leave-requests`
- **Bác sĩ (`DOCTOR`)**: `/clinical`, `/patients`, `/doctors`, `/leave-requests`
- **Thu ngân (`CASHIER`)**: `/billing`, `/doctors`, `/leave-requests`
- **Kho Dược (`PHARMACIST`)**: `/pharmacy`, `/pharmacy/dispensing`, `/pharmacy/medicines`, `/pharmacy/purchase-orders`, `/pharmacy/inventory`, `/pharmacy/suppliers`, `/leave-requests`
- **Cổng Bệnh nhân (`PATIENT`)**: `/portal`, `/portal/appointments`, `/portal/records`, `/portal/prescriptions`, `/portal/invoices`, `/portal/notifications`, `/portal/profile`

---

## 6. Tài Khoản Mẫu Môi Trường Phát Triển

> [!WARNING]
> **Chỉ dành cho môi trường phát triển cục bộ (Local Dev / Demo).**  
> Tuyệt đối không sử dụng tài khoản hoặc mật khẩu seed mặc định trên môi trường Staging/Production. Bắt buộc đổi toàn bộ mật khẩu hoặc vô hiệu hóa migration seed trước khi đưa lên môi trường thật.

Khi chạy profile `dev`, Flyway (`V2`, `V4`) khởi tạo sẵn tài khoản mẫu cho cả 6 vai trò để phục vụ kiểm thử phân quyền:

| Vai trò | Tên đăng nhập mẫu | Ghi chú |
| :--- | :--- | :--- |
| `ROLE_ADMIN` | `admin` | Quản trị hệ thống (bị chặn xem bệnh án) |
| `ROLE_DOCTOR` | `bs_minh`, `bs_huong` | Khám lâm sàng, ICD-10, kê đơn, CLS, EMR |
| `ROLE_RECEPTIONIST` | `tieptan_mai` | Đặt lịch hẹn & Check-in tiếp đón |
| `ROLE_CASHIER` | `thungan_hang` | Lập hóa đơn & thu viện phí |
| `ROLE_PHARMACIST` | `duocsi_nam` | Nhập kho theo lô/HSD & quản lý kho FEFO |
| `ROLE_PATIENT` | `benhnhan_an` | Cổng thông tin bệnh nhân (Portal) |

*(Mật khẩu khởi tạo cho môi trường dev cục bộ được ghi chú trong header của file seed migration `backend/src/main/resources/db/migration/V2__seed_initial_data.sql` và `V4__seed_comprehensive_demo_data.sql`.)*

---

## 7. Kiểm Thử Hệ Thống

### Backend (Unit Tests & Spring Integration Tests)
```powershell
cd backend
mvn test
```

### Frontend (TypeScript Type-Check & Production Build)
```powershell
cd frontend
npm run build
```

### Kịch bản kiểm thử End-to-End (PowerShell)
Trước khi chạy script trong thư mục `scripts/`, hãy kiểm tra nội dung file và chạy với phạm vi tiến trình (`RemoteSigned`):
```powershell
powershell -ExecutionPolicy RemoteSigned -Scope Process -File "scripts/verify_clinical_encounter.ps1"
powershell -ExecutionPolicy RemoteSigned -Scope Process -File "scripts/verify_billing_module.ps1"
powershell -ExecutionPolicy RemoteSigned -Scope Process -File "scripts/verify_dashboard_and_rbac.ps1"
```

---

## 8. Danh Sách Kiểm Tra Bảo Mật Khi Triển Khai

Trước khi triển khai hệ thống ra ngoài `localhost`, đảm bảo hoàn tất tất cả các mục sau:

- [ ] **Bí mật & Khóa ký**: Sinh mới `JWT_SECRET` (Base64 ≥ 64 bytes) và lưu trong Secret Manager / biến môi trường server; không bao giờ dùng khóa mẫu hoặc commit `.env`.
- [ ] **Tắt Swagger & Chế độ Dev**: Đặt `SPRING_PROFILES_ACTIVE=prod` và `SWAGGER_ENABLED=false` để ẩn `/swagger-ui.html`, `/v3/api-docs` và log SQL.
- [ ] **Mã hóa đường truyền (HTTPS/TLS)**: Triển khai sau Reverse Proxy có chứng chỉ SSL/TLS (Nginx/Caddy/Cloudflare) và đặt `COOKIE_SECURE=true`.
- [ ] **Cơ sở dữ liệu**: Dùng tài khoản MySQL riêng có quyền tối thiểu trên `clinic_management` (không dùng `root`), bật SSL kết nối DB nếu chạy khác host và thiết lập sao lưu tự động có mã hóa.
- [ ] **CORS**: Giới hạn `CORS_ALLOWED_ORIGINS` đúng tên miền frontend chính thức, không dùng `*`.
- [ ] **Tài khoản mặc định**: Đổi mật khẩu hoặc vô hiệu hóa toàn bộ tài khoản demo seed; kiểm tra cấu hình ngưỡng khóa tài khoản trong `/admin/settings`.
- [ ] **Email & OAuth**: Cấu hình SMTP bằng App Password riêng và giới hạn Authorized JavaScript Origins trên Google Cloud Console.

---

## 9. Tài Liệu Kỹ Thuật

- [AGENTS.md](AGENTS.md) — 10 nguyên tắc kiến trúc cốt lõi & quy chuẩn phát triển.
- [docs/architecture.md](docs/architecture.md) — Đặc tả kiến trúc Modular Monolith.
- [docs/erd.md](docs/erd.md) — Sơ đồ quan hệ thực thể (ERD) & thiết kế CSDL.
- [docs/rbac-matrix.md](docs/rbac-matrix.md) — Ma trận phân quyền 6 vai trò & Data Ownership.
- [docs/workflows.md](docs/workflows.md) — Chu trình nghiệp vụ & máy trạng thái.
- [docs/api-plan.md](docs/api-plan.md) — Danh mục REST API chuẩn.
- [reports/FEATURE_CHECKLIST.md](reports/FEATURE_CHECKLIST.md) — Bảng theo dõi tiến độ tính năng.
