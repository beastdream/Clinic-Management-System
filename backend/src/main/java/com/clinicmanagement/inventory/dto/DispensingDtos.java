package com.clinicmanagement.inventory.dto;

import com.clinicmanagement.inventory.dto.PharmacyDtos.FefoAllocationLine;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * DTO cho quầy cấp phát thuốc theo đơn.
 */
public final class DispensingDtos {

    private DispensingDtos() {
    }

    public record DispenseRequest(
            /** Dược sĩ xác nhận đã trao đổi với bác sĩ khi đơn có thuốc trùng tiền sử dị ứng. */
            boolean confirmAllergyWarning,

            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String notes
    ) {}

    /** Một dòng trong hàng chờ / lịch sử cấp phát. */
    public record DispensingQueueItem(
            String prescriptionId,
            String prescriptionCode,
            String status,
            Instant prescribedAt,
            String diagnosis,
            String patientId,
            String patientName,
            String patientCode,
            String doctorName,
            int itemCount,
            String dispenseCode,
            Instant dispensedAt
    ) {}

    /** Dòng thuốc trên đơn kèm tồn kho dùng được và phân bổ lô dự kiến (FEFO). */
    public record DispensingLine(
            String prescriptionItemId,
            String medicineId,
            String medicineName,
            String unit,
            int quantity,
            String morningDose,
            String noonDose,
            String eveningDose,
            String nightDose,
            String usageTiming,
            String usageRoute,
            Integer daysCount,
            String instructions,
            int availableQuantity,
            boolean sufficient,
            List<FefoAllocationLine> allocations,
            BigDecimal estimatedAmount
    ) {}

    /** Một dòng xuất kho thực tế (đã cấp phát) theo lô. */
    public record DispensedBatchLine(
            String medicineId,
            String medicineName,
            String unit,
            String batchCode,
            LocalDate expiryDate,
            int quantity,
            BigDecimal unitPrice,
            BigDecimal amount
    ) {}

    public record DispensationSummary(
            String id,
            String dispenseCode,
            Instant dispensedAt,
            String dispensedByName,
            BigDecimal totalAmount,
            boolean allergyWarningAcknowledged,
            String notes,
            List<DispensedBatchLine> items
    ) {}

    public record DispensingDetailResponse(
            String prescriptionId,
            String prescriptionCode,
            String status,
            Instant prescribedAt,
            String diagnosis,
            String advice,
            String doctorName,
            String patientId,
            String patientName,
            String patientCode,
            LocalDate patientDateOfBirth,
            String patientGender,
            String patientAllergies,
            boolean allergyRisk,
            String allergyMessage,
            List<String> allergyMatches,
            List<DispensingLine> lines,
            BigDecimal estimatedTotal,
            boolean canDispense,
            String blockingReason,
            DispensationSummary dispensation
    ) {}
}
