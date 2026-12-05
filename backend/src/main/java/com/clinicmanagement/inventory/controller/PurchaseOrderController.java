package com.clinicmanagement.inventory.controller;

import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.CreatePurchaseOrderRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.PurchaseOrderResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.ReasonRequest;
import com.clinicmanagement.inventory.service.PurchaseOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v1/pharmacy/purchase-orders")
@Tag(name = "Pharmacy - Purchase Orders", description = "Phiếu nhập kho dược phẩm theo lô và hạn sử dụng")
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    public PurchaseOrderController(PurchaseOrderService purchaseOrderService) {
        this.purchaseOrderService = purchaseOrderService;
    }

    @GetMapping
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Danh sách phiếu nhập kho", description = "Lọc theo trạng thái, nhà cung cấp, khoảng ngày, mã phiếu / số hóa đơn VAT")
    public ResponseEntity<ApiResponse<PageResponse<PurchaseOrderResponse>>> search(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String supplierId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách phiếu nhập thành công",
                purchaseOrderService.search(status, supplierId, fromDate, toDate, search,
                        PharmacyControllerSupport.page(page, size, Sort.by(Sort.Direction.DESC, "createdAt")))));
    }

    @GetMapping("/{id}")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Chi tiết phiếu nhập kho")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> get(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(purchaseOrderService.get(id)));
    }

    @PostMapping
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Lập phiếu nhập kho (nháp)", description = "Phiếu ở trạng thái DRAFT, chưa làm thay đổi tồn kho")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> create(@Valid @RequestBody CreatePurchaseOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Lập phiếu nhập kho thành công",
                purchaseOrderService.create(request, PharmacyControllerSupport.currentUserId())));
    }

    @PostMapping("/{id}/receive")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Hoàn tất nhập kho", description = "Tạo lô thuốc, ghi thẻ kho và tăng tồn trong cùng một transaction")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> receive(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("Hoàn tất nhập kho thành công",
                purchaseOrderService.receive(id, PharmacyControllerSupport.currentUserId())));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Hủy phiếu nhập kho nháp", description = "Chỉ hủy được phiếu chưa nhập kho, bắt buộc nhập lý do")
    public ResponseEntity<ApiResponse<PurchaseOrderResponse>> cancel(@PathVariable String id,
                                                                     @Valid @RequestBody ReasonRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Đã hủy phiếu nhập kho",
                purchaseOrderService.cancel(id, request.reason(), PharmacyControllerSupport.currentUserId())));
    }
}
