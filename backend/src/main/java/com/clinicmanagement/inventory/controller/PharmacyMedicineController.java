package com.clinicmanagement.inventory.controller;

import com.clinicmanagement.common.response.ApiResponse;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.inventory.dto.PharmacyDtos.*;
import com.clinicmanagement.inventory.service.PharmacyMedicineService;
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
@RequestMapping("/api/v1/pharmacy/medicines")
@Tag(name = "Pharmacy - Medicines", description = "Dược sĩ quản lý danh mục thuốc kèm tồn kho theo lô")
public class PharmacyMedicineController {

    private final PharmacyMedicineService medicineService;

    public PharmacyMedicineController(PharmacyMedicineService medicineService) {
        this.medicineService = medicineService;
    }

    @GetMapping
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Tra cứu danh mục thuốc kèm tồn kho", description = "Tìm theo mã, tên biệt dược, hoạt chất; lọc theo trạng thái kinh doanh")
    public ResponseEntity<ApiResponse<PageResponse<MedicineStockResponse>>> search(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh mục thuốc thành công",
                medicineService.search(search, active, PharmacyControllerSupport.page(page, size, Sort.by("name")))));
    }

    @GetMapping("/low-stock")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Thuốc dưới mức tồn tối thiểu", description = "Chỉ tính tồn còn hạn dùng")
    public ResponseEntity<ApiResponse<List<MedicineStockResponse>>> lowStock() {
        return ResponseEntity.ok(ApiResponse.success("Lấy danh sách thuốc dưới tồn tối thiểu thành công", medicineService.lowStock()));
    }

    @GetMapping("/{id}")
    @PreAuthorize(PharmacyControllerSupport.CAN_READ)
    @Operation(summary = "Chi tiết thuốc và các lô trong kho")
    public ResponseEntity<ApiResponse<MedicineDetailResponse>> get(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success(medicineService.getDetail(id)));
    }

    @PostMapping
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Thêm thuốc mới vào danh mục", description = "Tồn kho ban đầu = 0, chỉ tăng khi nhập kho theo lô")
    public ResponseEntity<ApiResponse<MedicineStockResponse>> create(@Valid @RequestBody MedicineRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Thêm thuốc vào danh mục thành công", medicineService.create(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Cập nhật thông tin thuốc", description = "Không cho phép sửa tồn kho trực tiếp")
    public ResponseEntity<ApiResponse<MedicineStockResponse>> update(@PathVariable String id,
                                                                     @Valid @RequestBody MedicineRequest request) {
        return ResponseEntity.ok(ApiResponse.success("Cập nhật thông tin thuốc thành công", medicineService.update(id, request)));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize(PharmacyControllerSupport.CAN_WRITE)
    @Operation(summary = "Ngừng / mở lại kinh doanh thuốc", description = "Không xóa vật lý thuốc khỏi danh mục")
    public ResponseEntity<ApiResponse<MedicineStockResponse>> setStatus(@PathVariable String id,
                                                                        @Valid @RequestBody ActiveStatusRequest request) {
        MedicineStockResponse response = medicineService.setActive(id, request.active());
        return ResponseEntity.ok(ApiResponse.success(
                request.active() ? "Đã mở lại kinh doanh thuốc" : "Đã ngừng kinh doanh thuốc", response));
    }
}
