package com.clinicmanagement.inventory.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * DTO của phân hệ Dược & Kho thuốc (vai trò PHARMACIST).
 */
public final class PharmacyDtos {

    private PharmacyDtos() {
    }

    // ==================== NHÀ CUNG CẤP ====================

    public record SupplierRequest(
            @NotBlank(message = "Mã nhà cung cấp không được để trống")
            @Size(max = 30, message = "Mã nhà cung cấp tối đa 30 ký tự")
            @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Mã nhà cung cấp chỉ gồm chữ không dấu, số, '-' hoặc '_'")
            String code,

            @NotBlank(message = "Tên nhà cung cấp không được để trống")
            @Size(max = 150, message = "Tên nhà cung cấp tối đa 150 ký tự")
            String name,

            @Pattern(regexp = "^$|^[0-9]{10}(-[0-9]{3})?$", message = "Mã số thuế gồm 10 số hoặc 10 số kèm '-xxx'")
            String taxCode,

            @Pattern(regexp = "^$|^[0-9+ ]{8,20}$", message = "Số điện thoại không hợp lệ")
            String phone,

            @Email(message = "Email không hợp lệ")
            @Size(max = 100, message = "Email tối đa 100 ký tự")
            String email,

            @Size(max = 255, message = "Địa chỉ tối đa 255 ký tự")
            String address,

            @Size(max = 100, message = "Tên người liên hệ tối đa 100 ký tự")
            String contactPerson
    ) {}

    public record SupplierResponse(
            String id,
            String code,
            String name,
            String taxCode,
            String phone,
            String email,
            String address,
            String contactPerson,
            boolean active,
            Instant createdAt
    ) {}

    public record ActiveStatusRequest(
            @NotNull(message = "Trạng thái hoạt động không được để trống")
            Boolean active
    ) {}

    // ==================== DANH MỤC THUỐC ====================

    public record MedicineRequest(
            @NotBlank(message = "Mã thuốc không được để trống")
            @Size(max = 30, message = "Mã thuốc tối đa 30 ký tự")
            @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Mã thuốc chỉ gồm chữ không dấu, số, '-' hoặc '_'")
            String code,

            @NotBlank(message = "Tên biệt dược không được để trống")
            @Size(max = 150, message = "Tên biệt dược tối đa 150 ký tự")
            String name,

            @NotBlank(message = "Tên hoạt chất không được để trống")
            @Size(max = 150, message = "Tên hoạt chất tối đa 150 ký tự")
            String genericName,

            @Size(max = 50, message = "Số đăng ký tối đa 50 ký tự")
            String registrationNumber,

            @NotBlank(message = "Đơn vị tính không được để trống")
            @Pattern(regexp = "^(VIEN|VI|HOP|LO|GOI|ONG)$", message = "Đơn vị tính không hợp lệ")
            String unit,

            @NotNull(message = "Giá bán không được để trống")
            @DecimalMin(value = "0", message = "Giá bán không được âm")
            @Digits(integer = 13, fraction = 2, message = "Giá bán không hợp lệ")
            BigDecimal unitPrice,

            @NotNull(message = "Mức tồn tối thiểu không được để trống")
            @Min(value = 0, message = "Mức tồn tối thiểu không được âm")
            @Max(value = 1_000_000, message = "Mức tồn tối thiểu quá lớn")
            Integer minStockAlert,

            @NotNull(message = "Vui lòng chọn thuốc kê đơn hay không kê đơn")
            Boolean prescriptionRequired
    ) {}

    /** Thuốc kèm số liệu tồn kho tính từ các lô. */
    public record MedicineStockResponse(
            String id,
            String code,
            String name,
            String genericName,
            String registrationNumber,
            String unit,
            BigDecimal unitPrice,
            int totalStock,        // Tổng tồn vật lý (kể cả lô quá hạn chưa hủy)
            int usableStock,       // Tồn dùng được (chưa hết hạn)
            int expiredStock,      // Tồn đã quá hạn, chờ hủy
            int minStockAlert,
            boolean lowStock,
            boolean prescriptionRequired,
            boolean active,
            LocalDate nearestExpiry,
            int activeBatchCount
    ) {}

    public record MedicineDetailResponse(
            MedicineStockResponse medicine,
            List<BatchResponse> batches
    ) {}

    // ==================== LÔ THUỐC ====================

    public record BatchResponse(
            String id,
            String medicineId,
            String medicineCode,
            String medicineName,
            String unit,
            String batchCode,
            String supplierId,
            String supplierName,
            String purchaseOrderId,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            long daysToExpiry,
            String expiryState,    // EXPIRED, NEAR_EXPIRY (<= 90 ngày), OK
            BigDecimal importPrice,
            BigDecimal salePrice,
            int initialQuantity,
            int currentQuantity,
            String status,
            Instant createdAt
    ) {}

    public record ExpiryAlertResponse(
            int withinDays,
            List<BatchResponse> expiring,
            List<BatchResponse> expired
    ) {}

    // ==================== PHIẾU NHẬP KHO ====================

    public record PurchaseOrderItemRequest(
            @NotBlank(message = "Vui lòng chọn thuốc")
            String medicineId,

            @NotBlank(message = "Số lô không được để trống")
            @Size(max = 50, message = "Số lô tối đa 50 ký tự")
            @Pattern(regexp = "^[A-Za-z0-9./_-]+$", message = "Số lô chỉ gồm chữ không dấu, số và các ký tự . / _ -")
            String batchCode,

            // Ràng buộc ngày so với "hôm nay" kiểm tra ở PurchaseOrderService theo giờ Việt Nam (JVM chạy UTC)
            LocalDate manufactureDate,

            @NotNull(message = "Hạn sử dụng không được để trống")
            LocalDate expiryDate,

            @NotNull(message = "Số lượng nhập không được để trống")
            @Min(value = 1, message = "Số lượng nhập phải lớn hơn 0")
            @Max(value = 1_000_000, message = "Số lượng nhập quá lớn")
            Integer quantity,

            @NotNull(message = "Giá nhập không được để trống")
            @DecimalMin(value = "0", message = "Giá nhập không được âm")
            @Digits(integer = 13, fraction = 2, message = "Giá nhập không hợp lệ")
            BigDecimal importPrice,

            @DecimalMin(value = "0", message = "Giá bán không được âm")
            @Digits(integer = 13, fraction = 2, message = "Giá bán không hợp lệ")
            BigDecimal salePrice
    ) {}

    public record CreatePurchaseOrderRequest(
            @NotBlank(message = "Vui lòng chọn nhà cung cấp")
            String supplierId,

            @Size(max = 50, message = "Số hóa đơn VAT tối đa 50 ký tự")
            String vatInvoiceNo,

            // Ràng buộc ngày so với "hôm nay" kiểm tra ở PurchaseOrderService theo giờ Việt Nam (JVM chạy UTC)
            LocalDate orderDate,

            @Size(max = 1000, message = "Ghi chú tối đa 1000 ký tự")
            String notes,

            @NotEmpty(message = "Phiếu nhập phải có ít nhất 1 dòng thuốc")
            @Size(max = 100, message = "Phiếu nhập tối đa 100 dòng thuốc")
            List<@Valid PurchaseOrderItemRequest> items
    ) {}

    public record ReasonRequest(
            @NotBlank(message = "Vui lòng nhập lý do")
            @Size(min = 5, max = 255, message = "Lý do từ 5 đến 255 ký tự")
            String reason
    ) {}

    public record PurchaseOrderItemResponse(
            String id,
            String medicineId,
            String medicineCode,
            String medicineName,
            String unit,
            String batchCode,
            LocalDate manufactureDate,
            LocalDate expiryDate,
            int quantity,
            BigDecimal importPrice,
            BigDecimal salePrice,
            BigDecimal lineTotal
    ) {}

    public record PurchaseOrderResponse(
            String id,
            String poCode,
            String supplierId,
            String supplierName,
            String vatInvoiceNo,
            LocalDate orderDate,
            String status,
            BigDecimal totalAmount,
            String notes,
            int itemCount,
            Instant receivedAt,
            String receivedByName,
            Instant cancelledAt,
            String cancellationReason,
            String createdByName,
            Instant createdAt,
            List<PurchaseOrderItemResponse> items
    ) {}

    // ==================== KIỂM KÊ & THẺ KHO ====================

    public record AdjustmentRequest(
            @NotBlank(message = "Vui lòng chọn lô thuốc")
            String batchId,

            @NotBlank(message = "Vui lòng chọn loại điều chỉnh")
            @Pattern(regexp = "^(ADJUST_IN|ADJUST_OUT|EXPIRE_WRITE_OFF)$", message = "Loại điều chỉnh không hợp lệ")
            String type,

            @Min(value = 1, message = "Số lượng điều chỉnh phải lớn hơn 0")
            @Max(value = 1_000_000, message = "Số lượng điều chỉnh quá lớn")
            Integer quantity, // Bỏ trống với EXPIRE_WRITE_OFF (hủy toàn bộ tồn của lô)

            @NotBlank(message = "Vui lòng nhập lý do điều chỉnh")
            @Size(min = 10, max = 255, message = "Lý do điều chỉnh từ 10 đến 255 ký tự")
            String reason
    ) {}

    public record TransactionResponse(
            String id,
            String medicineId,
            String medicineCode,
            String medicineName,
            String unit,
            String batchId,
            String batchCode,
            String transactionType,
            int quantity,
            int balanceAfter,
            String referenceType,
            String referenceId,
            String reason,
            String performedByName,
            Instant createdAt
    ) {}

    // ==================== FEFO ====================

    public record FefoAllocationLine(
            String batchId,
            String batchCode,
            LocalDate expiryDate,
            int quantity
    ) {}

    public record FefoPreviewResponse(
            String medicineId,
            String medicineName,
            String unit,
            int requestedQuantity,
            int availableQuantity,
            boolean sufficient,
            List<FefoAllocationLine> allocations
    ) {}

    // ==================== DASHBOARD ====================

    public record PharmacyDashboardResponse(
            long activeMedicines,
            long lowStockCount,
            long expiringSoonBatchCount,
            long expiredBatchCount,
            long draftPurchaseOrders,
            long pendingPrescriptions,
            long importsToday,
            BigDecimal usableStockValue,
            List<BatchResponse> expiringSoon,
            List<MedicineStockResponse> lowStock
    ) {}
}
