package com.clinicmanagement.clinical.event;

/**
 * Phát ra khi bác sĩ thêm / hủy chỉ định cận lâm sàng của một lượt khám.
 * Module viện phí lắng nghe để đồng bộ hóa đơn chưa thanh toán của lượt khám đó.
 */
public record EncounterBillingChangedEvent(String encounterId) {
}
