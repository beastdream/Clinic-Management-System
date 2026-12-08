package com.clinicmanagement.inventory.controller;

import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.*;
import com.clinicmanagement.inventory.entity.MedicineBatch;
import com.clinicmanagement.inventory.service.InventoryQueryService;
import com.clinicmanagement.inventory.service.PharmacyMapper;
import com.clinicmanagement.inventory.service.StockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/pharmacy")
@Tag(name = "Pharmacy - Inventory", description = "Lô thuốc, cảnh báo hạn dùng, thẻ kho, kiểm kê và tổng quan kho dược")
public class InventoryController {

    private final InventoryQueryService queryService;
    private final StockService stockService;
    private final PharmacyMapper mapper;

    public InventoryController(InventoryQueryService queryService, StockService stockService, PharmacyMapper mapper) {
        this.queryService = queryService;
        this.stockService = stockService;
        this.mapper = mapper;
    }

    @GetMapping("/dashboard")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Số liệu tổng quan kho dược")
    public ResponseEntity<ApiResponse<PharmacyDashboardResponse>> dashboard() {
        return ResponseEntity.ok(ApiResponse.success(queryService.dashboard()));
    }

    @GetMapping("/batches")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Tra cứu lô thuốc", description = "Sắp xếp theo hạn dùng tăng dần (thứ tự FEFO)")
    public ResponseEntity<ApiResponse<PageResponse<BatchResponse>>> searchBatches(
            @RequestParam(required = false) String medicineId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách lô thuốc thành công",
                queryService.searchBatches(medicineId, status, search, PharmacyControllerSupport.page(page, size))));
    }

    @GetMapping("/batches/{id}")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Chi tiết lô thuốc")
    public ResponseEntity<ApiResponse<BatchResponse>> getBatch(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(queryService.getBatch(id)));
    }

    @GetMapping("/batches/alerts/expiring")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Cảnh báo lô cận hạn và lô đã quá hạn còn tồn", description = "Mặc định cận hạn trong vòng 90 ngày")
    public ResponseEntity<ApiResponse<ExpiryAlertResponse>> expiryAlerts(@RequestParam(defaultValue = "90") int days) {
        return ResponseEntity.ok(ApiResponse.success(queryService.expiryAlerts(days)));
    }

    @GetMapping("/inventory/fefo-preview")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Xem trước phân bổ xuất kho FEFO", description = "Không thay đổi dữ liệu")
    public ResponseEntity<ApiResponse<FefoPreviewResponse>> fefoPreview(@RequestParam String medicineId,
                                                                        @RequestParam int quantity) {
        return ResponseEntity.ok(ApiResponse.success(stockService.previewFefo(medicineId, quantity)));
    }

    @GetMapping("/inventory/transactions")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Thẻ kho - lịch sử biến động tồn")
    public ResponseEntity<ApiResponse<PageResponse<TransactionResponse>>> transactions(
            @RequestParam(required = false) String medicineId,
            @RequestParam(required = false) String batchId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success("Lấy thẻ kho thành công",
                queryService.searchTransactions(medicineId, batchId, type, PharmacyControllerSupport.page(page, size))));
    }

    @PostMapping("/inventory/adjustments")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Điều chỉnh kiểm kê tồn kho", description = "Tăng / giảm theo kiểm kê hoặc hủy lô hết hạn. Bắt buộc lý do, ghi audit log")
    public ResponseEntity<ApiResponse<BatchResponse>> adjust(@Valid @RequestBody AdjustmentRequest request) {
        MedicineBatch batch = stockService.adjust(request, PharmacyControllerSupport.currentUserId());
        return ResponseEntity.ok(ApiResponse.success("Điều chỉnh tồn kho thành công", mapper.toBatch(batch)));
    }
}
