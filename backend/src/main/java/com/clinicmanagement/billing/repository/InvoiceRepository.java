package com.clinicmanagement.billing.repository;

import com.clinicmanagement.billing.entity.Invoice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface InvoiceRepository extends JpaRepository<Invoice, String> {

    Optional<Invoice> findByIdAndDeletedAtIsNull(String id);

    Optional<Invoice> findByInvoiceCodeAndDeletedAtIsNull(String invoiceCode);

    boolean existsByInvoiceCode(String invoiceCode);

    List<Invoice> findByPatientIdAndDeletedAtIsNullOrderByCreatedAtDesc(String patientId);

    /** Khóa bi quan hóa đơn (SELECT ... FOR UPDATE) khi thu tiền / hủy để chống thanh toán trùng. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.id = :id AND i.deletedAt IS NULL")
    Optional<Invoice> findByIdForUpdate(@Param("id") String id);

    /** Các hóa đơn chưa hủy của một lượt khám. */
    @Query("SELECT i FROM Invoice i WHERE i.encounterId = :encounterId AND i.deletedAt IS NULL AND i.status <> 'CANCELLED' ORDER BY i.createdAt ASC")
    List<Invoice> findActiveByEncounterId(@Param("encounterId") String encounterId);

    /**
     * Như {@link #findActiveByEncounterId} nhưng đọc có khóa (FOR UPDATE): luôn thấy hóa đơn mới nhất đã commit.
     * Đọc thường dưới REPEATABLE READ dùng snapshot cũ nên thu ngân thứ hai không thấy hóa đơn vừa lập -> lập trùng.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Invoice i WHERE i.encounterId = :encounterId AND i.deletedAt IS NULL AND i.status <> 'CANCELLED' ORDER BY i.createdAt ASC")
    List<Invoice> findActiveByEncounterIdForUpdate(@Param("encounterId") String encounterId);

    List<Invoice> findByEncounterIdInAndDeletedAtIsNull(Collection<String> encounterIds);

    /**
     * Khóa dòng lượt khám để tuần tự hóa việc lập / đồng bộ hóa đơn cho cùng một lượt khám
     * (hai thu ngân bấm cùng lúc không tạo ra hai hóa đơn).
     */
    @Query(value = "SELECT id FROM encounters WHERE id = :encounterId FOR UPDATE", nativeQuery = true)
    Optional<String> lockEncounterForBilling(@Param("encounterId") String encounterId);

    @Query("SELECT i FROM Invoice i WHERE i.deletedAt IS NULL " +
           "AND (:patientId IS NULL OR i.patientId = :patientId) " +
           "AND (:status IS NULL OR i.status = :status) " +
           "AND (:fromDate IS NULL OR i.createdAt >= :fromDate) " +
           "AND (:toDate IS NULL OR i.createdAt <= :toDate) " +
           "AND (:search IS NULL OR LOWER(i.invoiceCode) LIKE LOWER(CONCAT('%', :search, '%')) " +
           "     OR LOWER(i.notes) LIKE LOWER(CONCAT('%', :search, '%'))) " +
           "ORDER BY i.createdAt DESC")
    Page<Invoice> searchInvoices(
            @Param("patientId") String patientId,
            @Param("status") String status,
            @Param("fromDate") Instant fromDate,
            @Param("toDate") Instant toDate,
            @Param("search") String search,
            Pageable pageable
    );

    @Query("SELECT COALESCE(SUM(i.paidAmount), 0) FROM Invoice i WHERE i.deletedAt IS NULL AND i.status = 'PAID'")
    BigDecimal calculateTotalPaidRevenue();

    @Query("SELECT COALESCE(SUM(i.totalAmount), 0) FROM Invoice i WHERE i.deletedAt IS NULL AND i.status = 'UNPAID'")
    BigDecimal calculateTotalUnpaidAmount();

    long countByDeletedAtIsNullAndStatus(String status);

    long countByDeletedAtIsNull();
}

