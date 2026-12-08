package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.inventory.entity.Medicine;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MedicineRepository extends JpaRepository<Medicine, String> {

    Optional<Medicine> findByCode(String code);

    List<Medicine> findByActiveTrue();

    boolean existsByCode(String code);

    long countByActiveTrue();

    /**
     * Khóa bi quan dòng thuốc trước mọi thao tác làm thay đổi tồn kho,
     * đảm bảo các giao dịch trên cùng một thuốc được tuần tự hóa (chống race condition).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Medicine m where m.id = :id")
    Optional<Medicine> findByIdForUpdate(@Param("id") String id);

    @Query("""
            select m from Medicine m
            where (:active is null or m.active = :active)
              and (:kw is null
                   or lower(m.name) like lower(concat('%', :kw, '%'))
                   or lower(m.genericName) like lower(concat('%', :kw, '%'))
                   or lower(m.code) like lower(concat('%', :kw, '%')))
            """)
    Page<Medicine> search(@Param("kw") String keyword, @Param("active") Boolean active, Pageable pageable);
}
