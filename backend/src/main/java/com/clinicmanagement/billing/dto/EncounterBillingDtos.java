package com.clinicmanagement.billing.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO cho nghiệp vụ lập hóa đơn từ lượt khám và tra cứu trạng thái thanh toán của lượt khám.
 */
public final class EncounterBillingDtos {

    private EncounterBillingDtos() {
    }

    /** Một lượt khám hiển thị ở quầy thu ngân kèm tình trạng lập hóa đơn. */
    public record BillableEncounterResponse(
            String encounterId,
            String encounterCode,
            LocalDateTime encounterDateTime,
            String encounterStatus,
            String patientId,
            String patientCode,
            String patientName,
            String doctorName,
            /** NOT_BILLED, UNPAID, PAID, NEEDS_UPDATE (có chỉ định mới chưa vào hóa đơn) */
            String billingState,
            int unbilledOrderCount,
            List<InvoiceBrief> invoices
    ) {
    }

    public record InvoiceBrief(String invoiceId, String invoiceCode, String status, BigDecimal totalAmount) {
    }

    /** Trạng thái thanh toán của lượt khám (dùng cho Dược sĩ kiểm tra trước khi cấp phát thuốc). */
    public record EncounterPaymentStatusResponse(
            String encounterId,
            boolean fullyPaid,
            int unpaidInvoiceCount,
            BigDecimal unpaidAmount,
            List<InvoiceBrief> invoices
    ) {
    }
}
