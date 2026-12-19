# BÁO CÁO KIỂM THỬ HỆ THỐNG — VÒNG 1

> **Dự án**: Clinic Management System
> **Ngày kiểm thử**: 17/12/2026
> **Phiên bản kiểm thử**: nhánh `main` tại commit `f7d1b59` (đã gộp PR #10 Tiếp đón & Thu ngân, PR #11 Dược & Cổng bệnh nhân)
> **Nhánh chứa bản sửa lỗi**: `fix/system-test-round1`

---

## 1. Tóm tắt

| Hạng mục | Kết quả |
| :--- | :--- |
| Kiểm thử API đầu-cuối (81 ca) | Lần chạy đầu **63/77 đạt**. Sau khi sửa lỗi: **81/81 đạt**, chạy lặp 4 vòng liên tiếp đều đạt |
| Unit test backend (`mvn test`) | **102/102 đạt** (98 ca có sẵn và 4 ca mới cho lỗi IDOR) |
| Frontend (`tsc --noEmit`, `npm run build`) | Không lỗi TypeScript, build thành công |
| Giao diện (Chrome, máy tính và khổ 1024px) | Các màn hình chính của 6 vai trò hiển thị đúng, console không có lỗi |
| Lỗi phát hiện và đã sửa | **7 lỗi** (3 mức Cao, 3 mức Trung bình, 1 mức Thấp), cùng 4 điểm gia cố phòng ngừa |
| Vấn đề còn mở | 10 mục (xem mục 6), không mục nào chặn buổi demo |

Phạm vi lần này gồm cả **Dược, Cổng bệnh nhân và Đặt lịch**. Trên Trello các phân hệ này còn ở cột "Đang thực hiện", nhưng code đã được gộp vào `main` qua PR #11 và `FEATURE_CHECKLIST.md` ghi `COMPLETE`, nên đã kiểm thử được.

---

## 2. Môi trường kiểm thử

| Thành phần | Phiên bản |
| :--- | :--- |
| Hệ điều hành | Windows 11 |
| Java / Maven | Java 24.0.2 / Maven 3.9.15 |
| Cơ sở dữ liệu | MySQL 8.0.46 cài trên máy (Docker không chạy, nên không dùng được MySQL 8.4 trong `docker-compose`) |
| Frontend | Node.js, Vite dev server `http://localhost:5173` |
| Backend | Spring Boot, profile `dev`, `http://localhost:8080/api/v1` |
| Dữ liệu | Dữ liệu seed V2/V4 và dữ liệu giả lập do script kiểm thử tạo ra. Không dùng dữ liệu bệnh nhân thật |

Tài khoản kiểm thử là tài khoản seed của môi trường dev: `admin`, `tieptan_mai`, `bs_minh`, `thungan_hang`, `duocsi_nam`, `benhnhan_an`, `benhnhan_binh`.

---

## 3. Phương pháp

1. **Kiểm thử API đầu-cuối** bằng script `scripts/e2e/system-test.mjs` (Node.js). Script chạy trọn một lượt nghiệp vụ trên backend thật và MySQL thật:
   Tạo hồ sơ → Tiếp đón, cấp số thứ tự → Bác sĩ khám, chỉ định CLS, kê đơn → Thu ngân lập hóa đơn, thanh toán → Dược sĩ cấp phát FEFO → Bệnh nhân tra cứu trên cổng thông tin.
   Song song đó, script kiểm tra 401/403, IDOR, dữ liệu sai đầu vào và thao tác đồng thời (gửi nhiều request cùng lúc bằng `Promise.all`).
2. **Unit test** có sẵn của dự án, cùng các test mới cho lỗi vừa sửa.
3. **Kiểm tra giao diện** trên Chrome: đăng nhập qua form thật, mở các màn hình chính của từng vai trò, đọc lỗi console, thử khổ 1024px (tablet) và kiểm tra tràn ngang.
4. **Đọc code** ở các điểm nghi vấn để tìm nguyên nhân gốc trước khi sửa.

Cách chạy lại:

```powershell
# Backend và frontend đang chạy ở môi trường dev
node scripts/e2e/system-test.mjs
```

> Chỉ chạy trên DB dev cục bộ: mỗi lần chạy script tạo thêm khoảng 15 bệnh nhân "Kiểm Thử …", lượt khám, hóa đơn và phiếu cấp phát giả lập.

---

## 4. Kết quả theo hạng mục của kế hoạch kiểm thử

Mỗi ca được xếp vào đúng một nhóm (cột "Nhóm" trong Phụ lục A); tổng là 81 ca.

| Mục kế hoạch | Nhóm | Số ca | Kết quả | Nội dung chính |
| :---: | :--- | :---: | :---: | :--- |
| 1, 2 | Tiếp đón | 5 | Đạt | Tạo hồ sơ, chặn trùng CCCD, tra cứu theo CCCD, đặt lịch qua điện thoại, hàng chờ |
| 1, 2 | Đặt lịch | 3 | Đạt | Bệnh nhân đặt lịch online, tiếp tân thấy lịch, bệnh nhân tự hủy lịch |
| 1, 2 | Bác sĩ | 7 | Đạt | Hàng chờ bác sĩ, bắt đầu khám, sinh hiệu và ICD-10, chỉ định CLS, kê đơn, hoàn tất, khóa bệnh án sau hoàn tất |
| 1, 2 | Thu ngân | 9 | Đạt | Lập hóa đơn từ lượt khám (270.000 đ = phí khám + CLS), chặn thanh toán lại, chặn thanh toán hóa đơn đã hủy, chặn hủy hóa đơn đã thu |
| 1, 2 | Dược | 4 | Đạt | Chặn cấp phát khi chưa thanh toán, cho cấp phát sau khi thanh toán, xuất lô hết hạn sớm nhất trước (FEFO) |
| 1, 2 | Cổng bệnh nhân | 3 | Đạt | Xem lượt khám, đơn thuốc, hóa đơn của chính mình |
| 2 | Admin | 2 | Đạt | Nhật ký kiểm toán ghi thanh toán, hủy, khám, kê đơn; báo cáo tổng hợp |
| 3 | Bảo mật | 4 | Đạt (sau sửa BUG-01) | 401 khi thiếu token, sai chữ ký, sửa payload/hết hạn, sai mật khẩu |
| 3 | Phân quyền | 24 | Đạt (sau sửa BUG-01, BUG-02) | 403 khi gọi chức năng của vai trò khác; Admin bị chặn đọc bệnh án (4 API); bệnh nhân B không xem được dữ liệu của A (10 API) |
| 4 | Dữ liệu | 12 | Đạt (sau sửa BUG-05, BUG-06) | Dữ liệu sai bị từ chối; tồn kho giảm đúng (1460 → 1450); thẻ kho ghi theo lô; không cho tồn âm |
| 4 | Đồng thời | 8 | Đạt (sau sửa BUG-03, BUG-04) | 6 quầy tiếp đón cùng lúc, 2 quầy check-in cùng một lịch hẹn, tạo hồ sơ, lập hóa đơn, thanh toán, cấp phát cùng lúc |
| 5 | Giao diện | — | Đạt, có ghi chú | Kiểm tra thủ công trên trình duyệt, xem mục 4.1 |

### 4.1. Giao diện

| Kiểm tra | Kết quả |
| :--- | :--- |
| Đăng nhập qua form, chuyển về dashboard theo vai trò | Đạt |
| Màn hình Tiếp đón, Lịch hẹn, Thu ngân, Cấp phát, Kho theo lô, Kết quả khám (portal) | Hiển thị đúng, có Empty State ("Tất cả lượt khám trong ngày đã thu tiền xong") |
| Truy cập trái vai trò (bệnh nhân vào `/billing`, Admin vào `/clinical`) | Hiện trang "403 - Quyền Truy Cập Bị Hạn Chế" kèm nút quay về |
| Phiên hết hạn | Sau BUG-01: tự về trang đăng nhập, hiện cảnh báo "Phiên đăng nhập đã hết hạn" và quay lại trang cũ sau khi đăng nhập |
| Khổ tablet 1024px | Bố cục tự xuống dòng, không tràn ngang |
| Lỗi console | Không có |
| Thuật ngữ tiếng Việt | Đã sửa chỗ trộn tiếng Anh ở trang Thu ngân và Lịch hẹn (BUG-07) |

---

## 5. Danh sách lỗi đã sửa

Mức độ: **Cao** = sai dữ liệu, lộ dữ liệu hoặc hỏng luồng chính; **TB** = sai trong tình huống cụ thể; **Thấp** = hiển thị.

### BUG-01 (Cao) — Token thiếu hoặc hết hạn bị trả 403 thay vì 401, người dùng kẹt ở màn hình lỗi

- **Phát hiện**: TC-01, TC-02, TC-03 trả `403`.
- **Ảnh hưởng**: frontend ([`axios.ts`](../frontend/src/lib/axios.ts)) chỉ xóa phiên khi nhận 401. Hết 15–30 phút, token hết hạn, mọi thao tác báo "không có quyền" nhưng không đưa về trang đăng nhập. Rất dễ xảy ra giữa buổi demo.
- **Nguyên nhân**: `SecurityConfig` chưa khai báo `authenticationEntryPoint`, nên Spring dùng mặc định `Http403ForbiddenEntryPoint`.
- **Cách sửa**:
  - Backend: thêm `authenticationEntryPoint` trả `401 ERR_UNAUTHORIZED`, thêm `accessDeniedHandler` trả `403 ERR_FORBIDDEN` dạng JSON chuẩn, cho phép `/error`. Nếu thiếu hai thay đổi sau, request bị chặn ở tầng URL sẽ bị forward sang `/error` và biến thành 401; lỗi này phát hiện ở lần chạy lại thứ hai.
  - Frontend: khi nhận 401 (trừ các API `/auth/*`) thì xóa phiên và chuyển về `/login?expired=1&redirect=…`. Trang đăng nhập hiện cảnh báo hết phiên và chỉ chấp nhận đường dẫn quay lại nội bộ, để tránh open redirect.
- **Tệp**: `config/SecurityConfig.java`, `frontend/src/lib/axios.ts`, `frontend/src/pages/auth/LoginPage.tsx`.
- **Xác nhận**: TC-01–03 trả 401; mọi ca 403 vẫn đúng; trên trình duyệt, token cũ tự chuyển về trang đăng nhập kèm thông báo.

### BUG-02 (Cao) — Bệnh nhân xem được hồ sơ hành chính của bệnh nhân khác (IDOR)

- **Phát hiện**: TC-76. `benhnhan_binh` gọi `GET /api/v1/patients/{id của bệnh nhân An}` và nhận về `200` kèm CCCD, số điện thoại, địa chỉ, dị ứng, tiền sử của người khác.
- **Nguyên nhân**: endpoint cho phép vai trò `PATIENT` nhưng `PatientService.getPatientById` không kiểm tra quyền sở hữu. Lỗi này đã được ghi ở mục 7.8 của checklist.
- **Cách sửa**: tài khoản bệnh nhân (không kiêm vai trò bác sĩ) chỉ được xem hồ sơ có liên kết với chính tài khoản của mình, nếu không thì báo `DATA_OWNERSHIP_VIOLATION`.
- **Tệp**: `patient/service/PatientService.java`; test mới `PatientServiceOwnershipTest` (4 ca).
- **Xác nhận**: TC-76 trả 403; bác sĩ và chính bệnh nhân vẫn xem được.

### BUG-03 (Cao) — Hai quầy tiếp đón cùng lúc thì một quầy bị lỗi (deadlock)

- **Phát hiện**: TC-24, hai bệnh nhân khác nhau được tiếp đón cùng lúc vào cùng phòng, một quầy nhận `409`. Log backend: `Deadlock found when trying to get lock` (MySQL 1213).
- **Nguyên nhân**: luồng tiếp đón INSERT lịch hẹn trước. Khóa ngoại `room_id` khiến InnoDB đặt khóa chia sẻ (S) lên dòng `rooms`, sau đó `SELECT … FROM rooms FOR UPDATE` xin khóa độc quyền (X). Hai request cùng giữ S và cùng chờ X, nên MySQL hủy một bên.
- **Cách sửa**: khóa dòng phòng **trước** mọi lệnh ghi, qua phương thức mới `ReceptionQueueService.lockRoomBeforeWrite`, áp dụng cho cả tiếp nhận vãng lai lẫn check-in lịch hẹn.
- **Tệp**: `appointment/service/ReceptionQueueService.java`, `appointment/service/AppointmentService.java`.
- **Xác nhận**: TC-24 và TC-26 (6 quầy cùng lúc) đều 6/6 thành công, số thứ tự không trùng, 4 vòng chạy liên tiếp đều đạt.

### BUG-04 (TB) — Sinh mã nghiệp vụ bằng `COUNT(*) + 1` dễ trùng mã khi thao tác đồng thời

- **Phát hiện**: đọc code khi điều tra lỗi tiếp đón đồng thời (TC-24, TC-25). Mã lịch hẹn `LH-`, mã bệnh nhân `BN-`, mã đơn thuốc `DT-`, mã chỉ định `CD-` đều lấy `count() + 1`. Hai request cùng lúc đọc cùng một số đếm nên sinh cùng mã, và request thứ hai lỗi vì trùng khóa. Mã `DT-` và `CD-` còn không có vòng kiểm tra trùng.
  Trước khi sửa, TC-25 (bấm tiếp đón hai lần cho một bệnh nhân) chỉ đạt **nhờ may mắn**: request thứ hai trùng mã lịch hẹn nên lỗi, chứ phép kiểm tra "bệnh nhân đã có số" không chặn được.
- **Cách sửa**:
  - Thêm bảng `code_sequences` (Flyway **`V15__init_code_sequences.sql`**) và `common/sequence/CodeSequenceService`. Số được tăng nguyên tử bằng `INSERT … ON DUPLICATE KEY UPDATE` trong transaction riêng (`REQUIRES_NEW`). Mã cũ đã tồn tại sẽ được bỏ qua.
  - Khóa dòng bệnh nhân ở đầu luồng tiếp nhận vãng lai và khóa dòng lịch hẹn ở đầu luồng check-in, để phép kiểm tra trùng luôn đọc được dữ liệu mới nhất.
- **Tệp**: `common/sequence/CodeSequenceService.java` (mới), `V15__init_code_sequences.sql` (mới), `AppointmentService`, `PatientService`, `ClinicalPrescriptionService`, `ClinicalServiceOrderService`, `AppointmentRepository`, `PrescriptionRepository`, `ServiceOrderRepository`.
- **Xác nhận**: TC-22 (2 quầy tạo hồ sơ cùng lúc ra 2 mã BN khác nhau), TC-25 (hiện báo đúng thông báo "đã có số thứ tự"), TC-30 (2 quầy check-in cùng một lịch hẹn, hàng chờ chỉ có 1 dòng).

### BUG-05 (TB) — Kê đơn chấp nhận số lượng 0 hoặc đơn rỗng, ghi đè đơn đã kê làm Dược không cấp phát được

- **Phát hiện**: TC-42, kê đơn với `quantity = 0` vẫn trả `201`. Vì mỗi lượt khám chỉ có một đơn, lệnh này **ghi đè** đơn hợp lệ trước đó. Hệ quả là các ca cấp phát phía sau lỗi theo: "Thuốc … có số lượng kê không hợp lệ".
- **Nguyên nhân**: danh sách `items` trong `CreatePrescriptionRequest` chỉ có `@NotNull`, thiếu `@Valid`, nên `@Positive` của từng dòng thuốc không được kiểm tra; đơn rỗng cũng lọt qua.
- **Cách sửa**: đổi sang `@NotEmpty @Valid`.
- **Tệp**: `clinical/dto/DoctorPillarDtos.java`.
- **Xác nhận**: TC-42 trả 400; luồng cấp phát TC-62 đến TC-65 đạt.

### BUG-06 (TB) — Sinh hiệu không kiểm tra miền giá trị

- **Phát hiện**: TC-39, nhiệt độ 99 °C và mạch −5 vẫn được lưu.
- **Cách sửa**: thêm ràng buộc vào `CreateEncounterRequest` và `UpdateEncounterRequest`: nhiệt độ 30–45 °C, mạch 20–250 lần/phút, nhịp thở 5–80 lần/phút, cân nặng 0,3–300 kg, chiều cao 20–250 cm, huyết áp dạng `120/80`. Thông báo lỗi bằng tiếng Việt.
- **Xác nhận**: TC-39 trả 400; TC-38 với sinh hiệu hợp lệ vẫn lưu được.

### BUG-07 (Thấp) — Giao diện trộn tiếng Anh

- Trang Thu ngân: "Thu ngân & Viện phí (Billing & Invoices)", "(PAID)", "(UNPAID)" đổi thành nhãn tiếng Việt.
- Trang Lịch hẹn: "09:30:00 (MORNING)" đổi thành "09:30 (Ca sáng)".
- **Tệp**: `frontend/src/pages/billing/BillingInvoicesPage.tsx`, `frontend/src/pages/AppointmentsPage.tsx`.

### Gia cố phòng ngừa (theo phân tích code, chưa tái hiện được thành lỗi)

MySQL mặc định dùng mức cô lập REPEATABLE READ: lệnh đọc thường sau khi khóa vẫn có thể thấy snapshot cũ. Các chỗ dưới đây đã chuyển sang đọc có khóa để chắc chắn thấy dữ liệu mới nhất:

| Vị trí | Thay đổi |
| :--- | :--- |
| `PatientQueueRepository.findMaxQueueNumber` | Đọc `MAX(queue_number)` có `FOR UPDATE` |
| `InvoiceRepository.findActiveByEncounterIdForUpdate` | Đọc hóa đơn của lượt khám có khóa khi lập hoặc đồng bộ hóa đơn |

> Ghi chú trung thực: ở lần chạy đầu, TC-49 (lập hóa đơn 2 lần cùng lúc) bị đánh trượt vì **điều kiện kiểm tra trong script đặt sai**. Hai lần bấm thực ra đã trả về **cùng một** hóa đơn, và DB không có hóa đơn trùng. Thay đổi ở `InvoiceRepository` vì vậy chỉ là gia cố, không phải sửa lỗi đã xác nhận.

---

## 6. Vấn đề còn mở (chưa sửa ở vòng này)

| # | Mức | Vấn đề | Đề xuất |
| :---: | :---: | :--- | :--- |
| 1 | TB | **Dữ liệu kiểm thử nằm trong DB dev dùng để demo**: hàng chờ hôm nay có nhiều bệnh nhân "Kiểm Thử …"; đơn `DT-20261217-003` bị BUG-05 ghi đè thành số lượng 0 nên vẫn nằm trong hàng chờ cấp phát | Dọn dữ liệu hoặc reset DB demo trước buổi demo |
| 2 | TB | Mã phiếu cấp phát `CP-` và phiếu nhập `PN-` vẫn dùng `COUNT + 1`: 2 dược sĩ cấp phát 2 đơn **khác nhau** cùng lúc thì một người nhận lỗi 409 (bấm lại sẽ được) | Chuyển sang `CodeSequenceService` như BUG-04 |
| 3 | Thấp | Mã hóa đơn `HD-` là số ngẫu nhiên 4 chữ số: tối đa 10.000 hóa đơn/ngày, càng gần giới hạn càng chậm | Chuyển sang `CodeSequenceService` |
| 4 | Thấp | Body sai định dạng trả 400 trước khi kiểm tra quyền, vì `@Valid` chạy trước `@PreAuthorize` | Thêm luật theo URL trong `SecurityConfig` cho các API nhạy cảm |
| 5 | TB | Form sinh hiệu ở frontend chưa có schema zod (vi phạm DoD mục 3) | Thêm zod với cùng ngưỡng như BUG-06 |
| 6 | TB | Test tích hợp `ClinicManagementApplicationTests` chạy Flyway thẳng trên DB dev thật (migration lỗi sẽ làm bẩn `flyway_schema_history` của dev) | Tạo profile `test` với schema riêng hoặc Testcontainers |
| 7 | Thấp | Gói JS frontend 941 kB, Vite cảnh báo vượt 500 kB | Tách code theo route bằng `React.lazy` |
| 8 | — | **Chưa kiểm thử**: SQL injection, XSS, luồng refresh token, khóa tài khoản sau 5 lần sai (không thử để tránh khóa tài khoản seed), in phiếu thu (`window.print`), gửi email | Đưa vào vòng 2 |
| 9 | — | Môi trường kiểm thử dùng MySQL 8.0, chưa phải 8.4 LTS như quy chuẩn | Chạy lại vòng 2 trên Docker MySQL 8.4 |
| 10 | — | Migration `V15` có thể trùng số với nhánh khác đang làm song song | Kiểm tra trước khi gộp; đổi số nếu trùng |

---

## Phụ lục A — Danh sách ca kiểm thử (lần chạy cuối, 81/81 đạt)

| Mã | Nhóm | Ca kiểm thử | Mong đợi | Kết quả thực tế | Đạt |
| :--- | :--- | :--- | :--- | :--- | :---: |
| TC-01 | Bảo mật | Gọi API nghiệp vụ không có token | 401 | 401 ERR_UNAUTHORIZED Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại. | ✔ |
| TC-02 | Bảo mật | Token sai chữ ký | 401 | 401 ERR_UNAUTHORIZED Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại. | ✔ |
| TC-03 | Bảo mật | Token hết hạn / bị sửa payload | 401 | 401 ERR_UNAUTHORIZED Phiên đăng nhập không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại. | ✔ |
| TC-04 | Bảo mật | Đăng nhập sai tài khoản | 401 | 401 AUTH_INVALID_CREDENTIALS Tên đăng nhập hoặc mật khẩu không chính xác | ✔ |
| TC-05 | Phân quyền | Bệnh nhân gọi API lịch hẹn nội bộ | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-06 | Phân quyền | Bệnh nhân xem hàng chờ | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-07 | Phân quyền | Tiếp tân thu tiền | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-08 | Phân quyền | Dược sĩ thu tiền | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-09 | Phân quyền | Thu ngân vào cấp phát thuốc | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-10 | Phân quyền | Thu ngân kê đơn | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-11 | Phân quyền | Tiếp tân vào hàng chờ bác sĩ | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-12 | Phân quyền | Bác sĩ vào quản trị người dùng | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-13 | Phân quyền | Dược sĩ tra cứu quầy tiếp đón | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-14 | Phân quyền | Bác sĩ gọi API cổng bệnh nhân | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-15 | Phân quyền | Admin đọc danh sách bệnh án | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-16 | Phân quyền | Admin đọc EMR | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-17 | Phân quyền | Admin đọc đơn thuốc cũ | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-18 | Tiếp đón | Tạo hồ sơ bệnh nhân hợp lệ | 200/201 + mã BN | 201 SUCCESS Tạo hồ sơ bệnh nhân thành công BN-2026-0072 | ✔ |
| TC-19 | Tiếp đón | Tạo hồ sơ trùng CCCD | 409/400, không lưu | 409 PATIENT_IDENTITY_EXISTS Số CCCD 072767454675 đã có hồ sơ BN-2026-0072 - Kiểm Thử Một. Vui lòng tra cứu … | ✔ |
| TC-20 | Dữ liệu | Tạo hồ sơ SĐT sai định dạng | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-21 | Dữ liệu | Ngày sinh ở tương lai | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-22 | Đồng thời | 2 quầy tạo hồ sơ bệnh nhân mới cùng lúc | cả 2 thành công, mã BN khác nhau | BN-2026-0074 \|  BN-2026-0073 | ✔ |
| TC-23 | Tiếp đón | Tra cứu bệnh nhân theo CCCD | tìm thấy | 200 SUCCESS Tra cứu bệnh nhân thành công found=true | ✔ |
| TC-24 | Đồng thời | 2 tiếp tân check-in cùng lúc cùng phòng | cả 2 thành công, STT khác nhau | 201/201 STT 37 & 36 | ✔ |
| TC-25 | Đồng thời | Bấm tiếp đón 2 lần cùng lúc cho 1 bệnh nhân | chỉ 1 lượt được tạo | 409 ERR_CONFLICT Bệnh nhân Trần Quốc An đã có số thứ tự chuyên khoa Nội Tổng Quát hôm nay \| 201 SUCCESS Ti… | ✔ |
| TC-26 | Đồng thời | 6 bệnh nhân tiếp đón cùng lúc cùng phòng | 6/6 thành công, 6 STT khác nhau | 6/6 thành công, STT [42,39,40,44,41,43] | ✔ |
| TC-27 | Dữ liệu | Tiếp đón thiếu chuyên khoa, ưu tiên sai | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-28 | Tiếp đón | Hàng chờ hiển thị bệnh nhân vừa tiếp đón | có trong hàng chờ | 200 SUCCESS Lấy hàng chờ khám thành công n=44 | ✔ |
| TC-29 | Tiếp đón | Tiếp tân đặt lịch hẹn qua điện thoại cho hôm nay | 201 | 201 SUCCESS Đặt lịch hẹn khám thành công LH-20261217-046 | ✔ |
| TC-30 | Đồng thời | 2 quầy check-in cùng 1 lịch hẹn cùng lúc | chỉ 1 số thứ tự trong hàng chờ | 200 SUCCESS Tiếp đón thành công - STT 45 STT 45 \| 200 SUCCESS Tiếp đón thành công - STT 45 STT 45 \| số dò… | ✔ |
| TC-31 | Đặt lịch | Bệnh nhân đặt lịch online | 200/201 | 201 SUCCESS Đặt lịch khám thành công LH-20261219-005 | ✔ |
| TC-32 | Dữ liệu | Đặt lịch ngày quá khứ | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-33 | Đặt lịch | Tiếp tân thấy lịch hẹn online | có lịch vừa đặt | 200 SUCCESS Lấy danh sách lịch hẹn thành công | ✔ |
| TC-34 | Phân quyền | Bệnh nhân B hủy lịch của bệnh nhân A | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bạn chỉ được hủy lịch hẹn của chính mình | ✔ |
| TC-35 | Đặt lịch | Bệnh nhân hủy lịch của mình | 200 | 200 SUCCESS Đã hủy lịch hẹn | ✔ |
| TC-36 | Bác sĩ | Bệnh nhân vừa tiếp đón xuất hiện ở hàng chờ bác sĩ | có | 200 SUCCESS Lấy danh sách hàng chờ khám thành công appt=f1211c46-4902-4065-8fbc-d3a2606aabbf | ✔ |
| TC-37 | Bác sĩ | Bắt đầu lượt khám | 200 IN_PROGRESS | 201 SUCCESS Khởi tạo lượt khám thành công IN_PROGRESS | ✔ |
| TC-38 | Bác sĩ | Ghi sinh hiệu và chẩn đoán ICD-10 | 200 | 200 SUCCESS Cập nhật phiếu khám thành công | ✔ |
| TC-39 | Dữ liệu | Sinh hiệu vô lý (nhiệt độ 99°C, mạch âm) | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-40 | Bác sĩ | Chỉ định cận lâm sàng | 200 | 201 SUCCESS Chỉ định dịch vụ kỹ thuật thành công Tổng Phân Tích Tế Bào Máu (CBC) 120000 | ✔ |
| TC-41 | Bác sĩ | Kê đơn thuốc | 200 | 201 SUCCESS Kê đơn thuốc thành công DT-20261217-006 | ✔ |
| TC-42 | Dữ liệu | Kê đơn số lượng 0 | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-43 | Bác sĩ | Hoàn thành lượt khám | 200 COMPLETED | 200 SUCCESS Hoàn tất lượt khám bệnh thành công COMPLETED | ✔ |
| TC-44 | Bác sĩ | Sửa bệnh án sau khi đã hoàn thành | 400/409, bị chặn | 400 ENCOUNTER_ALREADY_COMPLETED Lượt khám đã hoàn tất và được khóa an toàn, không thể chỉnh sửa | ✔ |
| TC-45 | Phân quyền | Admin đọc chi tiết bệnh án | 403 | 403 ERR_FORBIDDEN Bạn không có quyền thực hiện thao tác này | ✔ |
| TC-46 | Dược | Đơn chưa thanh toán: không được cấp phát | canDispense=false | 200 SUCCESS Thao tác thành công canDispense=false (Bệnh nhân còn 1 hóa đơn chưa thanh toán. Vui lòng hướng … | ✔ |
| TC-47 | Dược | Gọi cấp phát khi chưa thanh toán | bị từ chối 4xx | 400 INVALID_STATE_TRANSITION Bệnh nhân còn 1 hóa đơn chưa thanh toán. Vui lòng hướng dẫn bệnh nhân đến quầy… | ✔ |
| TC-48 | Thu ngân | Lượt khám xuất hiện trong danh sách chờ lập hóa đơn | có | 200 SUCCESS Lấy danh sách lượt khám thành công | ✔ |
| TC-49 | Đồng thời | Lập hóa đơn từ lượt khám 2 lần cùng lúc | chỉ 1 hóa đơn (2 lần bấm trả cùng hóa đơn) | 201 SUCCESS Lập hóa đơn từ lượt khám thành công HD-20261217-9996 \| 201 SUCCESS Lập hóa đơn từ lượt khám th… | ✔ |
| TC-50 | Thu ngân | Tổng tiền = tổng các dòng (phí khám + CLS) | 270000 | 270000 (Tổng Phân Tích Tế Bào Máu (CBC), Khám Bệnh Nội Tổng Quát) | ✔ |
| TC-51 | Dữ liệu | Phương thức thanh toán không hợp lệ | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-52 | Đồng thời | Thanh toán 1 hóa đơn 2 lần cùng lúc | 1 thành công, 1 bị chặn | 400 INVOICE_ALREADY_PAID Hóa đơn đã được thanh toán trước đó \| 200 SUCCESS Xác nhận thanh toán hóa đơn thà… | ✔ |
| TC-53 | Thu ngân | Thanh toán lại hóa đơn đã thu | bị chặn 4xx | 400 INVOICE_ALREADY_PAID Hóa đơn đã được thanh toán trước đó | ✔ |
| TC-54 | Thu ngân | Hóa đơn chuyển PAID, có dữ liệu phiếu thu | PAID | 200 SUCCESS Lấy thông tin chi tiết hóa đơn thành công PAID | ✔ |
| TC-55 | Thu ngân | Trạng thái thanh toán lượt khám | fullyPaid=true | 200 SUCCESS Lấy trạng thái thanh toán thành công fullyPaid=true | ✔ |
| TC-56 | Thu ngân | Tạo hóa đơn thủ công (2 x dịch vụ) | 300000 | 201 SUCCESS Tạo hóa đơn viện phí thành công total=300000 | ✔ |
| TC-57 | Dữ liệu | Hóa đơn số lượng 0 | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-58 | Dữ liệu | Hủy hóa đơn không ghi lý do | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-59 | Thu ngân | Hủy hóa đơn có lý do | 200 CANCELLED | 200 SUCCESS Hủy hóa đơn viện phí thành công CANCELLED | ✔ |
| TC-60 | Thu ngân | Thanh toán hóa đơn đã hủy | bị chặn 4xx | 400 INVOICE_ALREADY_CANCELLED Hóa đơn đã bị hủy, không thể thực hiện giao dịch | ✔ |
| TC-61 | Thu ngân | Hủy hóa đơn đã thanh toán | bị chặn (cần hoàn tiền) | 400 INVOICE_CANNOT_BE_CANCELLED Không thể hủy hóa đơn đã thanh toán | ✔ |
| TC-62 | Dược | Sau thanh toán: được phép cấp phát | canDispense=true | 200 SUCCESS Thao tác thành công canDispense=true | ✔ |
| TC-63 | Dược | Phân bổ lô theo FEFO (lô hết hạn sớm nhất trước) | LO-0001-A | ["LO-0001-A:10:2027-02-14"] | ✔ |
| TC-64 | Đồng thời | 2 dược sĩ cấp phát cùng 1 đơn cùng lúc | 1 thành công, 1 bị chặn | 409 ERR_CONFLICT Đơn thuốc đã được cấp phát trước đó \| 200 SUCCESS Cấp phát thuốc thành công | ✔ |
| TC-65 | Dữ liệu | Tồn kho giảm đúng số lượng cấp phát (10) | 1460 -> 1450 | 1460 -> 1450 | ✔ |
| TC-66 | Dữ liệu | Có giao dịch xuất kho ghi lại lô | có giao dịch | 200 SUCCESS Lấy thẻ kho thành công n=5 | ✔ |
| TC-67 | Dữ liệu | Điều chỉnh kho làm tồn âm | 400 | 400 VALIDATION_FAILED Dữ liệu gửi lên không đúng định dạng | ✔ |
| TC-68 | Cổng BN | Bệnh nhân thấy lượt khám của mình | có | 200 SUCCESS Thao tác thành công | ✔ |
| TC-69 | Cổng BN | Bệnh nhân thấy đơn thuốc của mình | có | 200 SUCCESS Thao tác thành công | ✔ |
| TC-70 | Cổng BN | Bệnh nhân thấy hóa đơn của mình | có | 200 SUCCESS Thao tác thành công | ✔ |
| TC-71 | Phân quyền | Bệnh nhân B xem lượt khám của A qua portal | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem hồ sơ khám của chính mình | ✔ |
| TC-72 | Phân quyền | Bệnh nhân B xem hóa đơn của A qua portal | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem hóa đơn của chính mình | ✔ |
| TC-73 | Phân quyền | Bệnh nhân B đọc bệnh án A qua /clinical/encounters/{id} | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem hồ sơ khám của chính mình | ✔ |
| TC-74 | Phân quyền | Bệnh nhân B liệt kê bệnh án A qua /clinical/encounters/patient/{id} | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem lịch sử khám của chính mình | ✔ |
| TC-75 | Phân quyền | Bệnh nhân B gọi /clinical/encounters (danh sách chung) | chỉ thấy của mình | 200 SUCCESS Lấy danh sách phiếu khám thành công lộ A=false | ✔ |
| TC-76 | Phân quyền | Bệnh nhân B xem hồ sơ hành chính A qua /patients/{id} | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem hồ sơ của chính mình | ✔ |
| TC-77 | Phân quyền | Bệnh nhân B xem hóa đơn A qua /billing/invoices/{id} | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem hóa đơn của chính mình | ✔ |
| TC-78 | Phân quyền | Bệnh nhân B liệt kê hóa đơn qua /billing/invoices | chỉ thấy của mình | 200 SUCCESS Lấy danh sách hóa đơn thành công lộ A=false | ✔ |
| TC-79 | Phân quyền | Bệnh nhân B xem kết quả CLS của A | 403/404 | 403 DATA_OWNERSHIP_VIOLATION Bệnh nhân chỉ được xem hồ sơ khám của chính mình | ✔ |
| TC-80 | Admin | Nhật ký kiểm toán có ghi thao tác nghiệp vụ (đã thấy: PAY_INVOICE, CANCEL_INVOICE, START/COMPLETE_ENCOUNTER, CREATE_PRESCRIPTION; chưa kiểm riêng cấp phát, tiếp đón) | có các action | 200 SUCCESS Thao tác thành công | ✔ |
| TC-81 | Admin | Báo cáo tổng hợp | 200 | 200 SUCCESS Thao tác thành công | ✔ |

_Bảng sinh tự động từ kết quả chạy `scripts/e2e/system-test.mjs`._
