package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.inventory.entity.PurchaseOrder;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Optional;

@Repository
public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, String> {

    boolean existsByPoCode(String poCode);

    long countByPoCodeStartingWith(String prefix);

    long countByStatus(String status);

    /** Khóa phiếu nhập để chống bấm "Hoàn tất nhập kho" hai lần đồng thời. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PurchaseOrder p where p.id = :id")
    Optional<PurchaseOrder> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select p from PurchaseOrder p
            where (:status is null or p.status = :status)
              and (:supplierId is null or p.supplierId = :supplierId)
              and (:fromDate is null or p.orderDate >= :fromDate)
              and (:toDate is null or p.orderDate <= :toDate)
              and (:kw is null
                   or lower(p.poCode) like lower(concat('%', :kw, '%'))
                   or lower(p.vatInvoiceNo) like lower(concat('%', :kw, '%')))
            """)
    Page<PurchaseOrder> search(@Param("status") String status,
                               @Param("supplierId") String supplierId,
                               @Param("fromDate") LocalDate fromDate,
                               @Param("toDate") LocalDate toDate,
                               @Param("kw") String keyword,
                               Pageable pageable);
}
