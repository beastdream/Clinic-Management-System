package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.inventory.entity.Supplier;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupplierRepository extends JpaRepository<Supplier, String> {

    boolean existsByCode(String code);

    List<Supplier> findByActiveTrueOrderByNameAsc();

    @Query("""
            select s from Supplier s
            where (:active is null or s.active = :active)
              and (:kw is null
                   or lower(s.name) like lower(concat('%', :kw, '%'))
                   or lower(s.code) like lower(concat('%', :kw, '%'))
                   or s.taxCode like concat('%', :kw, '%')
                   or s.phone like concat('%', :kw, '%'))
            """)
    Page<Supplier> search(@Param("kw") String keyword, @Param("active") Boolean active, Pageable pageable);
}
