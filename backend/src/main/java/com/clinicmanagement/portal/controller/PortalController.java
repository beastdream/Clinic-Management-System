package com.clinicmanagement.portal.controller;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.billing.dto.InvoiceResponse;
import com.clinicmanagement.clinical.dto.DoctorPillarDtos.PrescriptionDto;
import com.clinicmanagement.clinical.dto.EncounterResponse;
import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.patient.dto.PatientResponse;
import com.clinicmanagement.portal.dto.PortalDtos.*;
import com.clinicmanagement.portal.service.PortalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Cổng thông tin Bệnh nhân. Không endpoint nào nhận patientId: dữ liệu luôn thuộc về tài khoản đang đăng nhập.
 */
@RestController
@RequestMapping("/api/v1/portal")
@PreAuthorize("hasRole('PATIENT')")
@Tag(name = "Patient Portal", description = "Cổng thông tin bệnh nhân: hồ sơ, lịch hẹn, kết quả khám, đơn thuốc, hóa đơn của chính mình")
public class PortalController {

    private final PortalService portalService;

    public PortalController(PortalService portalService) {
        this.portalService = portalService;
    }

    @GetMapping("/summary")
    @Operation(summary = "Tổng quan trang chủ cổng bệnh nhân")
    public ResponseEntity<ApiResponse<PortalSummaryResponse>> summary() {
        return ResponseEntity.ok(ApiResponse.success(portalService.getSummary()));
    }

    // ---------- Hồ sơ ----------

    @GetMapping("/profile")
    @Operation(summary = "Xem hồ sơ cá nhân")
    public ResponseEntity<ApiResponse<PatientResponse>> profile() {
        return ResponseEntity.ok(ApiResponse.success(portalService.getProfile()));
    }

    @PutMapping("/profile")
    @Operation(summary = "Cập nhật thông tin liên lạc", description = "Họ tên, ngày sinh, CCCD chỉ được sửa tại quầy tiếp đón")
    public ResponseEntity<ApiResponse<PatientResponse>> updateProfile(@Valid @RequestBody ProfileUpdateRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật thông tin liên lạc thành công", portalService.updateProfile(request)));
    }

    // ---------- Lịch hẹn ----------

    @GetMapping("/appointments")
    @Operation(summary = "Lịch hẹn của tôi")
    public ResponseEntity<ApiResponse<List<AppointmentResponse>>> appointments() {
        return ResponseEntity.ok(ApiResponse.success(portalService.getAppointments()));
    }

    @PostMapping("/appointments")
    @Operation(summary = "Đặt lịch khám trực tuyến")
    public ResponseEntity<ApiResponse<AppointmentResponse>> book(@Valid @RequestBody BookAppointmentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Đặt lịch khám thành công", portalService.bookAppointment(request)));
    }

    @PatchMapping("/appointments/{id}/cancel")
    @Operation(summary = "Hủy lịch hẹn", description = "Chỉ hủy được lịch chưa tiếp đón và trước giờ hẹn ít nhất 2 giờ")
    public ResponseEntity<ApiResponse<AppointmentResponse>> cancel(@PathVariable String id,
                                                                   @Valid @RequestBody CancelAppointmentRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã hủy lịch hẹn", portalService.cancelAppointment(id, request.reason())));
    }

    // ---------- Kết quả khám ----------

    @GetMapping("/encounters")
    @Operation(summary = "Lịch sử khám bệnh (lượt khám đã hoàn tất)")
    public ResponseEntity<ApiResponse<List<EncounterResponse>>> encounters() {
        return ResponseEntity.ok(ApiResponse.success(portalService.getEncounters()));
    }

    @GetMapping("/encounters/{id}")
    @Operation(summary = "Chi tiết kết quả một lượt khám")
    public ResponseEntity<ApiResponse<EncounterResponse>> encounter(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(portalService.getEncounter(id)));
    }

    @GetMapping("/encounters/{id}/service-orders")
    @Operation(summary = "Kết quả cận lâm sàng của một lượt khám",
            description = "Xét nghiệm / chẩn đoán hình ảnh được chỉ định trong lượt khám; kết quả chỉ hiển thị khi đã hoàn tất")
    public ResponseEntity<ApiResponse<List<PortalServiceOrderResponse>>> serviceOrders(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(portalService.getEncounterServiceOrders(id)));
    }

    // ---------- Đơn thuốc ----------

    @GetMapping("/prescriptions")
    @Operation(summary = "Đơn thuốc của tôi kèm hướng dẫn sử dụng")
    public ResponseEntity<ApiResponse<List<PrescriptionDto>>> prescriptions() {
        return ResponseEntity.ok(ApiResponse.success(portalService.getPrescriptions()));
    }

    // ---------- Hóa đơn ----------

    @GetMapping("/invoices")
    @Operation(summary = "Hóa đơn viện phí của tôi")
    public ResponseEntity<ApiResponse<PageResponse<InvoiceResponse>>> invoices(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success(portalService.getInvoices(status, page, size)));
    }

    @GetMapping("/invoices/{id}")
    @Operation(summary = "Chi tiết hóa đơn và biên lai thanh toán")
    public ResponseEntity<ApiResponse<InvoiceResponse>> invoice(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(portalService.getInvoice(id)));
    }

    // ---------- Thông báo / nhắc lịch ----------

    @GetMapping("/notifications")
    @Operation(summary = "Thông báo của tôi", description = "Xác nhận đặt lịch, nhắc lịch khám trước 24 giờ, thông báo hủy lịch")
    public ResponseEntity<ApiResponse<PageResponse<PortalNotificationResponse>>> notifications(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(ApiResponse.success(portalService.getNotifications(unreadOnly, page, size)));
    }

    @GetMapping("/notifications/unread-count")
    @Operation(summary = "Số thông báo chưa đọc")
    public ResponseEntity<ApiResponse<PortalNotificationCount>> unreadNotificationCount() {
        return ResponseEntity.ok(ApiResponse.success(new PortalNotificationCount(portalService.getUnreadNotificationCount())));
    }

    @PatchMapping("/notifications/read-all")
    @Operation(summary = "Đánh dấu tất cả thông báo đã đọc")
    public ResponseEntity<ApiResponse<PortalNotificationCount>> markAllNotificationsRead() {
        portalService.markAllNotificationsRead();
        return ResponseEntity.ok(ApiResponse.success("Đã đánh dấu tất cả thông báo là đã đọc", new PortalNotificationCount(0)));
    }

    @PatchMapping("/notifications/{id}/read")
    @Operation(summary = "Đánh dấu một thông báo đã đọc")
    public ResponseEntity<ApiResponse<PortalNotificationResponse>> markNotificationRead(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(portalService.markNotificationRead(id)));
    }
}
