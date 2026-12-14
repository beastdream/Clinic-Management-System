package com.clinicmanagement.inventory.controller;

import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.DispensingDtos.DispenseRequest;
import com.clinicmanagement.inventory.dto.DispensingDtos.DispensingDetailResponse;
import com.clinicmanagement.inventory.dto.DispensingDtos.DispensingQueueItem;
import com.clinicmanagement.inventory.service.DispensingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Quầy cấp phát thuốc theo đơn. Chỉ DƯỢC SĨ được truy cập (kể cả xem):
 * màn hình có chẩn đoán và tiền sử dị ứng của bệnh nhân nên Admin không được xem (Clinical Privacy).
 */
@RestController
@RequestMapping("/api/v1/pharmacy/dispensing")
@PreAuthorize("hasRole('PHARMACIST')")
@Tag(name = "Pharmacy - Dispensing", description = "Cấp phát thuốc theo đơn, xuất kho FEFO")
public class DispensingController {

    private final DispensingService dispensingService;

    public DispensingController(DispensingService dispensingService) {
        this.dispensingService = dispensingService;
    }

    @GetMapping("/prescriptions")
    @Operation(summary = "Hàng chờ / lịch sử cấp phát",
            description = "status=ACTIVE: đơn chờ cấp phát (cũ nhất trước); status=DISPENSED: đơn đã cấp phát (mới nhất trước)")
    public ResponseEntity<ApiResponse<PageResponse<DispensingQueueItem>>> queue(
            @RequestParam(defaultValue = "ACTIVE") String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Sort sort = "DISPENSED".equalsIgnoreCase(status)
                ? Sort.by(Sort.Direction.DESC, "updatedAt")
                : Sort.by(Sort.Direction.ASC, "createdAt");
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách đơn thuốc thành công",
                dispensingService.searchQueue(status, search, PharmacyControllerSupport.page(page, size, sort))));
    }

    @GetMapping("/prescriptions/{id}")
    @Operation(summary = "Chi tiết đơn thuốc để cấp phát",
            description = "Kèm tồn kho dùng được, phân bổ lô FEFO dự kiến, cảnh báo dị ứng và phiếu cấp phát (nếu đã cấp)")
    public ResponseEntity<ApiResponse<DispensingDetailResponse>> detail(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(dispensingService.getDetail(id)));
    }

    @PostMapping("/prescriptions/{id}/dispense")
    @Operation(summary = "Cấp phát thuốc theo đơn",
            description = "Xuất kho FEFO toàn bộ đơn trong 1 giao dịch, chuyển đơn sang DISPENSED, ghi audit log")
    public ResponseEntity<ApiResponse<DispensingDetailResponse>> dispense(@PathVariable String id,
                                                                          @Valid @RequestBody DispenseRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cấp phát thuốc thành công",
                dispensingService.dispense(id, request, PharmacyControllerSupport.currentUserId())));
    }
}
