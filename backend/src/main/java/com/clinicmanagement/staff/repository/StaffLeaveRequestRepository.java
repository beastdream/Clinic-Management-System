package com.clinicmanagement.staff.repository;

import com.clinicmanagement.staff.entity.StaffLeaveRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

@Repository
public interface StaffLeaveRequestRepository extends JpaRepository<StaffLeaveRequest, String> {

    boolean existsByRequestCode(String requestCode);

    @Query("""
            SELECT COUNT(r) > 0 FROM StaffLeaveRequest r
            WHERE r.staffId = :staffId
              AND r.status IN ('PENDING', 'APPROVED')
              AND r.startDate <= :endDate
              AND r.endDate >= :startDate
            """)
    boolean existsOverlappingActiveRequest(
            @Param("staffId") String staffId,
            @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate
    );

    @Query("""
            SELECT r FROM StaffLeaveRequest r
            WHERE r.userId = :userId
              AND (:status IS NULL OR r.status = :status)
            ORDER BY r.createdAt DESC
            """)
    Page<StaffLeaveRequest> findMyRequests(
            @Param("userId") String userId,
            @Param("status") String status,
            Pageable pageable
    );

    @Query("""
            SELECT r FROM StaffLeaveRequest r
            JOIN StaffProfile sp ON sp.id = r.staffId
            WHERE (:status IS NULL OR r.status = :status)
              AND (:kw IS NULL
                   OR LOWER(r.requestCode) LIKE :kw
                   OR LOWER(sp.fullName) LIKE :kw
                   OR LOWER(sp.staffCode) LIKE :kw
                   OR LOWER(r.reason) LIKE :kw)
            ORDER BY CASE WHEN r.status = 'PENDING' THEN 0 ELSE 1 END, r.createdAt DESC
            """)
    Page<StaffLeaveRequest> searchForAdmin(
            @Param("status") String status,
            @Param("kw") String kw,
            Pageable pageable
    );

    long countByStatus(String status);

    long countByUserIdAndStatus(String userId, String status);

    @Query("""
            SELECT COALESCE(SUM(r.totalDays), 0) FROM StaffLeaveRequest r
            WHERE r.userId = :userId
              AND r.status = 'APPROVED'
              AND r.startDate >= :yearStart
              AND r.startDate <= :yearEnd
            """)
    long sumApprovedDaysByUserInRange(
            @Param("userId") String userId,
            @Param("yearStart") LocalDate yearStart,
            @Param("yearEnd") LocalDate yearEnd
    );
}
