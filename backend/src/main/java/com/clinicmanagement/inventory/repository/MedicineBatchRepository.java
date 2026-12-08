package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.inventory.entity.MedicineBatch;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface MedicineBatchRepository extends JpaRepository<MedicineBatch, String> {

    Optional<MedicineBatch> findByMedicineIdAndBatchCode(String medicineId, String batchCode);

    List<MedicineBatch> findByMedicineIdOrderByExpiryDateAsc(String medicineId);

    List<MedicineBatch> findByMedicineIdInAndStatus(Collection<String> medicineIds, String status);

    /** Các lô dùng được theo thứ tự FEFO (hạn dùng sớm nhất trước) - chỉ đọc, dùng cho xem trước. */
    @Query("""
            select b from MedicineBatch b
            where b.medicineId = :medicineId and b.status = 'ACTIVE'
              and b.currentQuantity > 0 and b.expiryDate >= :today
            order by b.expiryDate asc, b.createdAt asc
            """)
    List<MedicineBatch> findUsableBatches(@Param("medicineId") String medicineId, @Param("today") LocalDate today);

    /** Như trên nhưng khóa bi quan (SELECT ... FOR UPDATE) - dùng khi trừ kho thật. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select b from MedicineBatch b
            where b.medicineId = :medicineId and b.status = 'ACTIVE'
              and b.currentQuantity > 0 and b.expiryDate >= :today
            order by b.expiryDate asc, b.createdAt asc
            """)
    List<MedicineBatch> findUsableBatchesForUpdate(@Param("medicineId") String medicineId, @Param("today") LocalDate today);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from MedicineBatch b where b.id = :id")
    Optional<MedicineBatch> findByIdForUpdate(@Param("id") String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from MedicineBatch b where b.medicineId = :medicineId and b.batchCode = :batchCode")
    Optional<MedicineBatch> findByMedicineIdAndBatchCodeForUpdate(@Param("medicineId") String medicineId,
                                                                  @Param("batchCode") String batchCode);

    /** Chỉ lấy medicine_id của lô (không nạp entity) để khóa thuốc trước rồi mới khóa lô. */
    @Query("select b.medicineId from MedicineBatch b where b.id = :id")
    Optional<String> findMedicineIdById(@Param("id") String id);

    /** Tổng tồn dùng được (chưa hết hạn) theo từng thuốc: [medicineId, sum]. */
    @Query("""
            select b.medicineId, sum(b.currentQuantity) from MedicineBatch b
            where b.status = 'ACTIVE' and b.currentQuantity > 0 and b.expiryDate >= :today
            group by b.medicineId
            """)
    List<Object[]> sumUsableQuantityByMedicine(@Param("today") LocalDate today);

    /** Lô còn hàng, chưa hết hạn nhưng sẽ hết hạn trước hoặc đúng ngày :until. */
    @Query("""
            select b from MedicineBatch b
            where b.status = 'ACTIVE' and b.currentQuantity > 0
              and b.expiryDate >= :today and b.expiryDate <= :until
            order by b.expiryDate asc
            """)
    List<MedicineBatch> findExpiringBetween(@Param("today") LocalDate today, @Param("until") LocalDate until);

    /** Lô đã quá hạn nhưng vẫn còn tồn - cần lập biên bản hủy. */
    @Query("""
            select b from MedicineBatch b
            where b.status = 'ACTIVE' and b.currentQuantity > 0 and b.expiryDate < :today
            order by b.expiryDate asc
            """)
    List<MedicineBatch> findExpiredWithStock(@Param("today") LocalDate today);

    /** Giá trị tồn kho theo giá vốn (chỉ tính lô chưa hết hạn). */
    @Query("""
            select coalesce(sum(b.currentQuantity * b.importPrice), 0) from MedicineBatch b
            where b.status = 'ACTIVE' and b.currentQuantity > 0 and b.expiryDate >= :today
            """)
    Number sumUsableStockValue(@Param("today") LocalDate today);

    @Query(value = """
            select b from MedicineBatch b, Medicine m
            where m.id = b.medicineId
              and (:medicineId is null or b.medicineId = :medicineId)
              and (:status is null or b.status = :status)
              and (:kw is null
                   or lower(m.name) like lower(concat('%', :kw, '%'))
                   or lower(m.code) like lower(concat('%', :kw, '%'))
                   or lower(b.batchCode) like lower(concat('%', :kw, '%')))
            order by b.expiryDate asc, b.createdAt asc
            """,
            countQuery = """
            select count(b) from MedicineBatch b, Medicine m
            where m.id = b.medicineId
              and (:medicineId is null or b.medicineId = :medicineId)
              and (:status is null or b.status = :status)
              and (:kw is null
                   or lower(m.name) like lower(concat('%', :kw, '%'))
                   or lower(m.code) like lower(concat('%', :kw, '%'))
                   or lower(b.batchCode) like lower(concat('%', :kw, '%')))
            """)
    Page<MedicineBatch> search(@Param("medicineId") String medicineId,
                               @Param("status") String status,
                               @Param("kw") String keyword,
                               Pageable pageable);
}
