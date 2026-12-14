package com.clinicmanagement.notification.repository;

import com.clinicmanagement.notification.entity.PatientNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

public interface PatientNotificationRepository extends JpaRepository<PatientNotification, String> {

    Page<PatientNotification> findByPatientId(String patientId, Pageable pageable);

    Page<PatientNotification> findByPatientIdAndReadAtIsNull(String patientId, Pageable pageable);

    long countByPatientIdAndReadAtIsNull(String patientId);

    Optional<PatientNotification> findByIdAndPatientId(String id, String patientId);

    boolean existsByAppointmentIdAndType(String appointmentId, String type);

    @Modifying(clearAutomatically = true)
    @Query("UPDATE PatientNotification n SET n.readAt = :readAt, n.updatedAt = :readAt "
            + "WHERE n.patientId = :patientId AND n.readAt IS NULL")
    int markAllRead(@Param("patientId") String patientId, @Param("readAt") Instant readAt);

    /**
     * Cập nhật kết quả gửi email. Được gọi trong pha AFTER_COMMIT: transaction gốc đã kết thúc nhưng vẫn
     * còn gắn với luồng, nên bắt buộc mở transaction mới (REQUIRES_NEW) thì thay đổi mới được commit.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    @Modifying
    @Query("UPDATE PatientNotification n SET n.emailStatus = :status WHERE n.id = :id")
    int updateEmailStatus(@Param("id") String id, @Param("status") String status);
}
