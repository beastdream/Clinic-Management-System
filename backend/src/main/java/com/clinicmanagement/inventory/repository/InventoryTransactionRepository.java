package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.inventory.entity.InventoryTransaction;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface InventoryTransactionRepository extends JpaRepository<InventoryTransaction, String> {

    @Query(value = """
            select t from InventoryTransaction t
            where (:medicineId is null or t.medicineId = :medicineId)
              and (:batchId is null or t.batchId = :batchId)
              and (:type is null or t.transactionType = :type)
            order by t.createdAt desc
            """,
            countQuery = """
            select count(t) from InventoryTransaction t
            where (:medicineId is null or t.medicineId = :medicineId)
              and (:batchId is null or t.batchId = :batchId)
              and (:type is null or t.transactionType = :type)
            """)
    Page<InventoryTransaction> search(@Param("medicineId") String medicineId,
                                      @Param("batchId") String batchId,
                                      @Param("type") String type,
                                      Pageable pageable);

    long countByTransactionTypeAndCreatedAtGreaterThanEqual(String transactionType, Instant from);
}
