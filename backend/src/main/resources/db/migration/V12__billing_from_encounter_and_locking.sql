-- =====================================================================
-- V12: Lập hóa đơn từ lượt khám & chống thanh toán trùng
-- - invoice_items.source_type / service_order_id: biết mỗi dòng hóa đơn đến từ đâu
--   (phí khám, chỉ định cận lâm sàng, hay thu ngân nhập tay) để không tính tiền trùng
-- - invoices.version: khóa lạc quan (@Version), lớp bảo vệ thứ hai bên cạnh khóa bi quan khi thu tiền
-- =====================================================================

ALTER TABLE invoice_items
    ADD COLUMN source_type VARCHAR(20) NOT NULL DEFAULT 'MANUAL'
        COMMENT 'MANUAL, EXAM_FEE, SERVICE_ORDER' AFTER total_price,
    ADD COLUMN service_order_id CHAR(36) NULL
        COMMENT 'Chỉ định cận lâm sàng tương ứng (nếu có)' AFTER source_type,
    ADD INDEX idx_items_service_order (service_order_id);

ALTER TABLE invoices
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0
        COMMENT 'Khóa lạc quan chống cập nhật đồng thời' AFTER deleted_at;
