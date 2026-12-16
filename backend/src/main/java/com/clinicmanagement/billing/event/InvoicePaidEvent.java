package com.clinicmanagement.billing.event;

import java.util.List;

/**
 * Phát ra (đồng bộ, trong cùng transaction) khi một hóa đơn được thanh toán thành công.
 * Module lâm sàng lắng nghe để chuyển các chỉ định cận lâm sàng tương ứng sang PAID.
 */
public record InvoicePaidEvent(String invoiceId, String encounterId, List<String> serviceOrderIds) {
}
