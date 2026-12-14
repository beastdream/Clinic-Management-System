package com.clinicmanagement.inventory.repository;

import com.clinicmanagement.clinical.entity.Prescription;
import com.clinicmanagement.patient.entity.Patient;
import com.clinicmanagement.staff.entity.StaffProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Truy vấn chỉ-đọc phục vụ quầy cấp phát thuốc (đơn thuốc, bệnh nhân, bác sĩ, trạng thái lượt khám).
 * Đặt trong module Dược để không phải sửa repository của module Khám bệnh.
 * Chỉ cho phép một thao tác ghi duy nhất trên đơn thuốc: khóa dòng trước khi cấp phát.
 */
public interface DispensingPrescriptionRepository extends org.springframework.data.repository.Repository<Prescription, String> {

    String QUEUE_WHERE = """
            from Prescription p, Encounter e, Patient pt
            where e.id = p.encounterId and pt.id = p.patientId
              and p.deletedAt is null and e.deletedAt is null
              and e.status = 'COMPLETED'
              and p.status = :status
              and (:kw is null
                   or lower(p.prescriptionCode) like :kw
                   or lower(pt.fullName) like :kw
                   or lower(pt.patientCode) like :kw)
            """;

    /** Hàng chờ cấp phát / lịch sử: chỉ các đơn thuộc lượt khám đã hoàn tất (bệnh án đã khóa). */
    @Query(value = "select p " + QUEUE_WHERE, countQuery = "select count(p) " + QUEUE_WHERE)
    Page<Prescription> searchQueue(@Param("status") String status, @Param("kw") String keywordPattern, Pageable pageable);

    @Query("""
            select count(p) from Prescription p, Encounter e
            where e.id = p.encounterId and p.deletedAt is null and e.deletedAt is null
              and e.status = 'COMPLETED' and p.status = 'ACTIVE'
            """)
    long countPendingDispensing();

    @Query("select p from Prescription p where p.id = :id and p.deletedAt is null")
    Optional<Prescription> findActiveById(@Param("id") String id);

    /**
     * Khóa dòng đơn thuốc (SELECT ... FOR UPDATE) để hai dược sĩ không thể cấp phát cùng một đơn.
     * Phải là truy vấn đầu tiên trong transaction cấp phát để các lần đọc sau thấy dữ liệu mới nhất.
     */
    @Query(value = "SELECT status FROM prescriptions WHERE id = :id AND deleted_at IS NULL FOR UPDATE", nativeQuery = true)
    Optional<String> lockStatusForUpdate(@Param("id") String id);

    @Query("select e.status from Encounter e where e.id = :id and e.deletedAt is null")
    Optional<String> findEncounterStatus(@Param("id") String encounterId);

    @Query("select pt from Patient pt where pt.id in :ids")
    List<Patient> findPatients(@Param("ids") Collection<String> ids);

    @Query("select s from StaffProfile s where s.id in :ids")
    List<StaffProfile> findStaffProfiles(@Param("ids") Collection<String> ids);
}
