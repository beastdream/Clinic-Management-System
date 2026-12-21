# BẢNG THEO DÕI TÍNH NĂNG DỰ ÁN (FEATURE_CHECKLIST.MD)

> **Dự án**: Clinic Management System  
> **Trạng thái quy chuẩn**: `NOT STARTED`, `IN PROGRESS`, `COMPLETE`, `BLOCKED`  
> **Cập nhật lần cuối**: Phase 04 (Dược) & Phase 06 (Cổng Bệnh nhân) (2026-12-14)

---

## 1. PHASE 00: PHÂN TÍCH HỆ THỐNG VÀ THIẾT KẾ KIẾN TRÚC

| STT | Hạng mục / Tính năng | Mô tả chi tiết | Trạng thái |
| :---: | :--- | :--- | :---: |
| 1.1 | Kiểm tra Workspace & Thiết lập Quy chuẩn | Khởi tạo tài liệu quy tắc phát triển `AGENTS.md` | `COMPLETE` |
| 1.2 | Thiết kế Kiến trúc Hệ thống | Hoàn thiện `docs/architecture.md` (Modular Monolith, Decoupling, Security) | `COMPLETE` |
| 1.3 | Thiết kế Cơ sở Dữ liệu Tổng thể | Hoàn thiện `docs/erd.md` (Mermaid ERD, Schemas, Constraints, Indexes) | `COMPLETE` |
| 1.4 | Ma trận Phân quyền & Kiểm soát Truy cập | Hoàn thiện `docs/rbac-matrix.md` (6 roles, SoD, Data Ownership, Admin restriction) | `COMPLETE` |
| 1.5 | Đặc tả Chu trình & Máy Trạng thái | Hoàn thiện `docs/workflows.md` (Appointment, Encounter, Rx, Invoice, Payment, FEFO) | `COMPLETE` |
| 1.6 | Đặc tả Danh mục Use Case | Hoàn thiện `docs/use-cases.md` (Use case tổng & Use case chi tiết 6 vai trò) | `COMPLETE` |
| 1.7 | Kế hoạch & Danh mục Thiết kế REST API | Hoàn thiện `docs/api-plan.md` (Endpoint catalog, Response envelope, Error spec) | `COMPLETE` |
| 1.8 | Kế hoạch Triển khai theo Giai đoạn | Hoàn thiện `docs/development-plan.md` (Lộ trình 8 phase, Deliverables, DoD) | `COMPLETE` |
| 1.9 | Chiến lược Kiểm thử Chất lượng | Hoàn thiện `docs/testing-strategy.md` (Unit, Integration, Security, FEFO test) | `COMPLETE` |
| 1.10| Thiết lập Feature Checklist Báo cáo | Khởi tạo bảng theo dõi tiến độ `reports/FEATURE_CHECKLIST.md` | `COMPLETE` |

---

## 2. PHASE 01: KHUNG NỀN TẢNG, BẢO MẬT & DANH MỤC DÙNG CHUNG (CORE & MASTER DATA)

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 2.1 | Khởi tạo Spring Boot 3.x (Java 21) & Maven | Developer | `COMPLETE` |
| 2.2 | Cấu hình MySQL 8.4 LTS & Flyway Migration | Developer | `COMPLETE` |
| 2.3 | Flyway Migration `V1__init_core_schema.sql` (18 bảng) & `V2__seed_initial_data.sql` | Developer | `COMPLETE` |
| 2.4 | Spring Security 6, JWT Filter, Refresh Token | Tất cả | `COMPLETE` |
| 2.5 | Cơ chế Khóa tài khoản sau 5 lần sai mật khẩu | ADMIN | `COMPLETE` |
| 2.6 | Quản lý Tài khoản Người dùng & Nhân viên (`staff_profiles`) | ADMIN | `COMPLETE` |
| 2.7 | Quản lý Danh mục Cơ sở, Chuyên khoa, Phòng ốc | ADMIN | `COMPLETE` |
| 2.8 | Quản lý Danh mục Dịch vụ Kỹ thuật & Bảng giá (`service_prices`)| ADMIN | `COMPLETE` |
| 2.9 | Khởi tạo React + TypeScript + Vite + Tailwind + shadcn/ui | Developer | `COMPLETE` |
| 2.10| Auth Layout, Dashboard Layout, Sidebar theo Role | Tất cả | `COMPLETE` |
| 2.11| Trang Đăng nhập (`/login`) dùng react-hook-form + zod, chuyển hướng về trang trước, đăng xuất về `/login` | Tất cả | `COMPLETE` |
| 2.12| Bệnh nhân tự đăng ký tài khoản Portal (`POST /api/v1/auth/register`, trang `/register`): tạo User `ROLE_PATIENT` + hồ sơ bệnh nhân + liên kết 1-1, ghi audit | PATIENT | `COMPLETE` |
| 2.14| Xác thực email khi bệnh nhân đăng ký (Flyway `V8`, token SHA-256 hết hạn 24h, gửi lại có giới hạn 60s, chặn đăng nhập khi chưa xác thực) | PATIENT | `COMPLETE` |
| 2.15| Đăng ký / đăng nhập bằng Google (Google Identity Services, xác minh ID token ở backend, bổ sung hồ sơ lần đầu, chặn tài khoản nhân viên) | PATIENT | `COMPLETE` (cần cấu hình `GOOGLE_CLIENT_ID`) |
| 2.16| Bảng điều khiển riêng cho Tiếp tân (hàng chờ tiếp đón hôm nay, nút Tiếp đón) và Thu ngân (đã thu / chờ thu, hóa đơn chờ thanh toán); sidebar & route `/appointments` cho Tiếp tân; cho Tiếp tân/Thu ngân tra cứu nhanh bệnh nhân (`GET /patients/top`) | RECEPTIONIST, CASHIER | `COMPLETE` |
| 2.13| Ghi audit đăng nhập (LOGIN / LOGIN_FAILED / ACCOUNT_LOCKED) & sửa lỗi rollback khiến không lưu số lần đăng nhập sai | Tất cả | `COMPLETE` |

---

## 3. PHASE 02: QUẢN LÝ BỆNH NHÂN, LỊCH HẸN & TIẾP ĐÓN HÀNG CHỜ

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 3.1 | Flyway Migration `V3__init_patient_appointment_queue.sql` & `V4__seed_comprehensive_demo_data.sql` | Developer | `COMPLETE` |
| 3.2 | Quản lý Hồ sơ Bệnh nhân (Tìm kiếm CCCD/SĐT, Sinh mã `BN-XXX`); quầy tiếp đón tra cứu theo họ tên/SĐT/CCCD/mã BN (`GET /reception/patients`, chỉ thông tin hành chính) và tạo hồ sơ mới chặn trùng CCCD (`POST /reception/patients`, react-hook-form + zod) | RECEPTIONIST, DOCTOR | `COMPLETE` |
| 3.3 | Quản lý Bác sĩ & Chuyên khoa (`/doctors`) | ADMIN, RECEPTIONIST | `COMPLETE` |
| 3.4 | Đặt lịch hẹn Khám bệnh (Tại quầy / Qua điện thoại / Lọc chuyên khoa) | RECEPTIONIST, PATIENT | `COMPLETE` |
| 3.5 | Tiếp đón & Check-in Bệnh nhân tại quầy (`/reception`): check-in đúng ngày hẹn, tiếp nhận vãng lai (`POST /reception/walk-in`), ghi `audit_logs` cho tạo hồ sơ / check-in / hủy lịch | RECEPTIONIST | `COMPLETE` |
| 3.6 | Điều phối Hàng chờ Phòng khám: cấp STT theo phòng/ngày khi check-in (khóa bi quan dòng phòng, không cấp trùng số), mức ưu tiên (cao tuổi, mang thai, cấp cứu), in phiếu số, hàng chờ tự cập nhật theo tiến độ khám (`GET /reception/queue`) | RECEPTIONIST, DOCTOR | `COMPLETE` |
| 3.7 | Xử lý Hủy lịch hẹn & Đổi trạng thái lịch hẹn | RECEPTIONIST, SYSTEM | `COMPLETE` |

---

## 4. PHASE 03: KHÁM LÂM SÀNG, BỆNH ÁN ĐIỆN TỬ & KÊ ĐƠN THUỐC

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 4.1 | Flyway Migration `V5__init_clinical_encounters.sql` | Developer | `COMPLETE` |
| 4.2 | Bắt đầu Lượt khám (`Encounter: IN_PROGRESS`) từ Hàng chờ tiếp đón | DOCTOR | `COMPLETE` |
| 4.3 | Đo đạc & Ghi nhận Chỉ số Sinh hiệu (Vitals, BMI tự động tính) | DOCTOR, RECEPTIONIST | `COMPLETE` |
| 4.4 | Khám lâm sàng & Chẩn đoán Mã bệnh chuẩn **ICD-10** | DOCTOR | `COMPLETE` |
| 4.5 | Chỉ định điều trị, ghi chú thăm khám & hướng xử trí | DOCTOR | `COMPLETE` |
| 4.6 | Hoàn thành Lượt khám & Khóa bệnh án chống chỉnh sửa bất hợp pháp| DOCTOR | `COMPLETE` |
| 4.7 | Rào cản Bảo mật: Chặn Admin đọc Bệnh án lâm sàng | ADMIN, DOCTOR | `COMPLETE` |

---

## 5. PHASE 04: DƯỢC PHẨM, NHẬP KHO THEO LÔ (BATCH/HSD) & CẤP PHÁT FEFO

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 5.1 | Flyway Migration `V11__init_pharmacy_inventory.sql` (suppliers, purchase_orders, medicine_batches, inventory_transactions) & `V13__init_pharmacy_dispensing.sql` (dispensations, dispensation_items) | Developer | `COMPLETE` |
| 5.2 | Quản lý Danh mục Biệt dược, Hoạt chất, Quy cách đóng gói (`/pharmacy/medicines`) | PHARMACIST | `COMPLETE` |
| 5.3 | Quản lý Nhà cung cấp Dược phẩm (`/pharmacy/suppliers`) | PHARMACIST | `COMPLETE` |
| 5.4 | Nhập kho Dược phẩm theo Đơn mua (Số Lô, Hạn sử dụng, Giá vốn) (`/pharmacy/purchase-orders`) | PHARMACIST | `COMPLETE` |
| 5.5 | Cơ chế Khóa bi quan (`Pessimistic Lock`) chống Race Condition kho (khóa thuốc → khóa lô, kèm `@Version`; khóa đơn thuốc + UNIQUE chống cấp phát trùng) | PHARMACIST | `COMPLETE` |
| 5.6 | Xuất kho Cấp phát Thuốc theo Đơn tự động **FEFO** (`/pharmacy/dispensing`: hàng chờ, phân bổ lô dự kiến, cảnh báo dị ứng, phiếu cấp phát ghi rõ lô/HSD). Chặn cấp phát khi lượt khám chưa lập hóa đơn hoặc còn hóa đơn chưa thanh toán. *Chưa kiểm tra riêng tiền thuốc — chờ hóa đơn hỗ trợ dòng thuốc* | PHARMACIST | `COMPLETE` |
| 5.7 | Cảnh báo Thuốc sắp hết hạn (<= 90 ngày) & Dưới tồn tối thiểu | PHARMACIST | `COMPLETE` |
| 5.8 | Điều chỉnh Kiểm kê Tồn kho Thủ công & Ghi nhận Audit Log (ADMIN chỉ xem) | PHARMACIST, ADMIN | `COMPLETE` |

---

## 6. PHASE 05: VIỆN PHÍ, HÓA ĐƠN & GIAO DỊCH THANH TOÁN

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 6.1 | Flyway Migration `V6__init_billing_invoices.sql` & `V7__add_updated_at_to_payments.sql` | Developer | `COMPLETE` |
| 6.2 | Tự động Tính toán Viện phí trên Backend (Server-side calculation, `DECIMAL(15, 2)` / `BigDecimal`) | SYSTEM, CASHIER | `COMPLETE` |
| 6.3 | Thu tiền Đa phương thức (Tiền mặt `CASH`, QR Chuyển khoản `BANK_TRANSFER`) | CASHIER | `COMPLETE` |
| 6.4 | Cơ chế Chống thanh toán trùng & Chặn thanh toán hóa đơn hủy: khóa bi quan `SELECT ... FOR UPDATE` khi thu/hủy + `@Version` (Flyway `V12`); đã kiểm thử 2 yêu cầu thu tiền đồng thời chỉ ghi nhận 1 giao dịch | CASHIER | `COMPLETE` |
| 6.5 | Phân loại trạng thái Hóa đơn (`UNPAID`, `PAID`, `CANCELLED`) & Hủy hóa đơn lưu vết | CASHIER, ADMIN | `COMPLETE` |
| 6.6 | Xem Chi tiết & In Phiếu Hóa đơn viện phí chuẩn y tế (`window.print()`) | CASHIER, PATIENT | `COMPLETE` |
| 6.7 | Báo cáo Doanh thu Viện phí thực thu (Loại trừ triệt để hóa đơn đã hủy) | CASHIER, ADMIN | `COMPLETE` |
| 6.8 | Giao diện Quản lý Viện phí React TypeScript (`/billing`) & Phân trang, Lọc theo ngày | CASHIER, RECEPTIONIST, ADMIN | `COMPLETE` |
| 6.9 | Lập hóa đơn từ lượt khám (`POST /billing/invoices/from-encounter/{id}`): phí khám theo chuyên khoa + chỉ định CLS phát sinh, tự đồng bộ khi bác sĩ thêm/hủy chỉ định, hóa đơn bổ sung nếu đã thu; chặn lập trùng hóa đơn cho cùng lượt khám | CASHIER | `COMPLETE` |
| 6.10 | Thu tiền xong chuyển chỉ định CLS sang `PAID`; API trạng thái thanh toán lượt khám cho Dược sĩ kiểm tra trước khi cấp phát (`GET /billing/invoices/encounter/{id}/payment-status`); QR chuyển khoản giả lập; mở phiếu thu để in ngay sau thanh toán | CASHIER, PHARMACIST | `COMPLETE` |
| 6.11 | Phân quyền: chỉ Thu ngân/Admin được thu tiền, hủy hóa đơn; bệnh nhân chưa liên kết hồ sơ không xem được hóa đơn của người khác; bệnh nhân không gọi được API lịch hẹn nội bộ | CASHIER, PATIENT | `COMPLETE` |

---

## 7. PHASE 06: CỔNG THÔNG TIN BỆNH NHÂN (PATIENT PORTAL) & THÔNG BÁO

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 7.1 | Flyway Migration `V14__init_patient_notifications.sql` (patient_notifications, UNIQUE appointment_id + type) | Developer | `COMPLETE` |
| 7.2 | Đăng ký & Đăng nhập Cổng Bệnh nhân (Tự phục vụ) — đăng ký tự tạo hồ sơ bệnh nhân và liên kết tài khoản (phân hệ Auth) | PATIENT | `COMPLETE` |
| 7.3 | Đặt lịch khám Bệnh trực tuyến trên Portal (`/portal/appointments`) | PATIENT | `COMPLETE` |
| 7.4 | Tra cứu Lịch sử Khám bệnh, Chẩn đoán & Kết quả CLS (`/portal/records`; kết quả CLS chỉ hiện khi chỉ định đã hoàn tất) | PATIENT | `COMPLETE` |
| 7.5 | Xem Đơn thuốc điện tử & Hướng dẫn sử dụng thuốc (`/portal/prescriptions`) | PATIENT | `COMPLETE` |
| 7.6 | Tra cứu Hóa đơn Viện phí & Xem Biên lai điện tử (`/portal/invoices`) | PATIENT | `COMPLETE` |
| 7.7 | Hệ thống Thông báo In-app & Nhắc lịch khám (phía bệnh nhân: xác nhận đặt lịch, nhắc lịch tự động trước 24 giờ mỗi 15 phút, thông báo hủy lịch, email khi có SMTP hoặc Gmail qua HTTPS; chưa có màn hình cho Tiếp tân và SMS) | PATIENT, RECEPTIONIST | `IN PROGRESS` |
| 7.8 | Kiểm soát Quyền sở hữu Dữ liệu (Bệnh nhân chỉ xem hồ sơ mình) — `/api/v1/portal/**` đã hoàn tất (patientId lấy từ token); `PatientService.getPatientById` đã bổ sung kiểm tra (sửa lỗi IDOR BUG-02, vòng kiểm thử 1); `GET /billing/invoices` đã xác nhận chỉ trả hóa đơn của chính bệnh nhân (TC-78) | PATIENT | `COMPLETE` |

---

## 8. PHASE 07: KIỂM THỬ TỔNG THỂ, BẢO MẬT & ĐÓNG GÓI TRIỂN KHAI

| STT | Hạng mục / Tính năng | Vai trò liên quan | Trạng thái |
| :---: | :--- | :--- | :---: |
| 8.1 | Kiểm thử Tích hợp Chu trình Thăm khám Toàn vẹn (End-to-End): vòng 1 — 81 ca kiểm thử API (`scripts/e2e/system-test.mjs`), báo cáo `reports/TEST_REPORT_ROUND1.md` | QA, Developer | `COMPLETE` |
| 8.2 | Kiểm thử Tải Đồng thời (check-in, tạo hồ sơ, lập hóa đơn, thanh toán, cấp phát cùng lúc); sửa deadlock cấp STT và sinh mã trùng (Flyway `V15`) | QA, Developer | `COMPLETE` |
| 8.3 | Kiểm thử Xâm nhập & Bảo mật: đã kiểm 401/403, RBAC 6 vai trò, IDOR cổng bệnh nhân (sửa BUG-01, BUG-02), ẩn địa chỉ database ở `/api/v1/health`; chưa kiểm SQLi, XSS | QA, Security | `IN PROGRESS` |
| 8.4 | Tối ưu hóa Chỉ mục MySQL 8.4 LTS & Truy vấn chậm | Database Admin | `NOT STARTED` |
| 8.5 | Đóng gói Ứng dụng Backend Spring Boot thành JAR thực thi (trong image Docker, xem `docs/DEPLOY.md`) | DevOps | `COMPLETE` |
| 8.6 | Build Ứng dụng Frontend React Vite thành Production Assets (phục vụ cùng địa chỉ với API trong image Docker) | Frontend Lead | `COMPLETE` |
| 8.7 | Kịch bản Khởi chạy Dịch vụ Tự động trên Windows 10/11 Server | DevOps, Admin | `NOT STARTED` |
| 8.8 | Nghiệm thu Bàn giao Vận hành Hệ thống | Tất cả | `NOT STARTED` |
