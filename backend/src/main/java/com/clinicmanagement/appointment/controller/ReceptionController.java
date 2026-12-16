package com.clinicmanagement.appointment.controller;

import com.clinicmanagement.appointment.dto.AppointmentResponse;
import com.clinicmanagement.appointment.dto.ReceptionDtos.QueueItemResponse;
import com.clinicmanagement.appointment.dto.ReceptionDtos.ReceptionPatientResponse;
import com.clinicmanagement.appointment.dto.ReceptionDtos.RegisterPatientRequest;
import com.clinicmanagement.appointment.dto.ReceptionDtos.WalkInRequest;
import com.clinicmanagement.appointment.service.AppointmentService;
import com.clinicmanagement.appointment.service.ReceptionQueueService;
import com.clinicmanagement.appointment.service.ReceptionService;
import com.clinicmanagement.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Nghiệp vụ quầy Tiếp đón: tra cứu / đăng ký bệnh nhân, tiếp nhận vãng lai, hàng chờ khám.
 */
@RestController
@RequestMapping("/api/v1/reception")
@Tag(name = "Reception", description = "Tiếp đón bệnh nhân tại quầy và hàng chờ khám")
public class ReceptionController {

    private final ReceptionService receptionService;
    private final AppointmentService appointmentService;
    private final ReceptionQueueService queueService;

    public ReceptionController(ReceptionService receptionService,
                               AppointmentService appointmentService,
                               ReceptionQueueService queueService) {
        this.receptionService = receptionService;
        this.appointmentService = appointmentService;
        this.queueService = queueService;
    }

    @GetMapping("/patients")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    @Operation(summary = "Tra cứu bệnh nhân tại quầy", description = "Tìm theo họ tên, SĐT, CCCD hoặc mã bệnh nhân (chỉ thông tin hành chính)")
    public ResponseEntity<ApiResponse<List<ReceptionPatientResponse>>> searchPatients(@RequestParam String keyword) {
        return ResponseEntity.ok(ApiResponse.success("Tra cứu bệnh nhân thành công", receptionService.searchPatients(keyword)));
    }

    @GetMapping("/patients/{id}")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    @Operation(summary = "Xem thông tin hành chính bệnh nhân")
    public ResponseEntity<ApiResponse<ReceptionPatientResponse>> getPatient(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("Lấy thông tin bệnh nhân thành công", receptionService.getPatient(id)));
    }

    @PostMapping("/patients")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    @Operation(summary = "Đăng ký hồ sơ bệnh nhân mới tại quầy")
    public ResponseEntity<ApiResponse<ReceptionPatientResponse>> registerPatient(@Valid @RequestBody RegisterPatientRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tạo hồ sơ bệnh nhân thành công", receptionService.registerPatient(request)));
    }

    @PostMapping("/walk-in")
    @PreAuthorize("hasRole('RECEPTIONIST')")
    @Operation(summary = "Tiếp nhận bệnh nhân vãng lai", description = "Tạo lượt khám hôm nay, check-in và cấp số thứ tự ngay")
    public ResponseEntity<ApiResponse<AppointmentResponse>> walkIn(@Valid @RequestBody WalkInRequest request) {
        AppointmentResponse response = appointmentService.receiveWalkIn(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Tiếp nhận bệnh nhân thành công - STT " + response.getQueueNumber(), response));
    }

    @GetMapping("/queue")
    @PreAuthorize("hasAnyRole('RECEPTIONIST', 'DOCTOR')")
    @Operation(summary = "Hàng chờ khám theo ngày", description = "Danh sách bệnh nhân đã cấp số, sắp theo phòng, mức ưu tiên và STT")
    public ResponseEntity<ApiResponse<List<QueueItemResponse>>> getQueue(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date
    ) {
        LocalDate queueDate = date != null ? date : LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        return ResponseEntity.ok(ApiResponse.success("Lấy hàng chờ khám thành công", queueService.getQueue(queueDate)));
    }
}
