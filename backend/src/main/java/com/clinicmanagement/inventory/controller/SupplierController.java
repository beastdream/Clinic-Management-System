package com.clinicmanagement.inventory.controller;

import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.ActiveStatusRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.SupplierRequest;
import com.clinicmanagement.inventory.dto.PharmacyDtos.SupplierResponse;
import com.clinicmanagement.inventory.service.SupplierService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/pharmacy/suppliers")
@Tag(name = "Pharmacy - Suppliers", description = "Quản lý nhà cung cấp dược phẩm")
public class SupplierController {

    private final SupplierService supplierService;

    public SupplierController(SupplierService supplierService) {
        this.supplierService = supplierService;
    }

    @GetMapping
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Tra cứu nhà cung cấp")
    public ResponseEntity<ApiResponse<PageResponse<SupplierResponse>>> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách nhà cung cấp thành công",
                supplierService.search(search, active, PharmacyControllerSupport.page(page, size, Sort.by("name")))));
    }

    @GetMapping("/active")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Danh sách nhà cung cấp đang hợp tác (dùng cho ô chọn khi lập phiếu nhập)")
    public ResponseEntity<ApiResponse<List<SupplierResponse>>> listActive() {
        return ResponseEntity.ok(ApiResponse.success(supplierService.listActive()));
    }

    @PostMapping
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Thêm nhà cung cấp")
    public ResponseEntity<ApiResponse<SupplierResponse>> create(@Valid @RequestBody SupplierRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success("Thêm nhà cung cấp thành công",
                supplierService.create(request, PharmacyControllerSupport.currentUserId())));
    }

    @PutMapping("/{id}")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Cập nhật nhà cung cấp")
    public ResponseEntity<ApiResponse<SupplierResponse>> update(@PathVariable String id,
                                                                @Valid @RequestBody SupplierRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật nhà cung cấp thành công",
                supplierService.update(id, request, PharmacyControllerSupport.currentUserId())));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Ngừng / mở lại hợp tác với nhà cung cấp", description = "Không xóa vật lý")
    public ResponseEntity<ApiResponse<SupplierResponse>> setStatus(@PathVariable String id,
                                                                   @Valid @RequestBody ActiveStatusRequest request) {
        SupplierResponse response = supplierService.setActive(id, request.active(), PharmacyControllerSupport.currentUserId());
        return ResponseEntity.ok(ApiResponse.success(
                request.active() ? "Đã mở lại hợp tác với nhà cung cấp" : "Đã ngừng hợp tác với nhà cung cấp", response));
    }
}
