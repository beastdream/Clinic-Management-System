package com.clinicmanagement.notification.repository;

import com.clinicmanagement.notification.dto.AppointmentNotice;
import com.clinicmanagement.notification.entity.PatientNotification;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Truy vấn chỉ-đọc dữ liệu lịch hẹn phục vụ thông báo (không sửa bảng appointments của module Lịch hẹn).
 */
public interface AppointmentNoticeRepository extends Repository<PatientNotification, String> {

    String SELECT_NOTICE = """
            SELECT new com.clinicmanagement.notification.dto.AppointmentNotice(
                a.id, a.appointmentCode, a.patientId, p.fullName, p.email,
                a.appointmentDate, a.appointmentTime, a.status, s.name, d.fullName, r.name)
            FROM Appointment a
            JOIN Patient p ON p.id = a.patientId
            LEFT JOIN Specialty s ON s.id = a.specialtyId
            LEFT JOIN StaffProfile d ON d.id = a.doctorId
            LEFT JOIN Room r ON r.id = a.roomId
            """;

    @Query(SELECT_NOTICE + " WHERE a.id = :appointmentId")
    Optional<AppointmentNotice> findNotice(@Param("appointmentId") String appointmentId);

    /** Lịch hẹn còn hiệu lực trong khoảng ngày, chưa được gửi nhắc lịch. */
    @Query(SELECT_NOTICE + """
             WHERE a.deletedAt IS NULL
               AND p.deletedAt IS NULL
               AND a.status IN :statuses
               AND a.appointmentDate BETWEEN :fromDate AND :toDate
               AND NOT EXISTS (
                   SELECT 1 FROM PatientNotification n
                   WHERE n.appointmentId = a.id AND n.type = :reminderType)
             ORDER BY a.appointmentDate, a.appointmentTime
            """)
    List<AppointmentNotice> findReminderCandidates(@Param("fromDate") LocalDate fromDate,
                                                   @Param("toDate") LocalDate toDate,
                                                   @Param("statuses") Collection<String> statuses,
                                                   @Param("reminderType") String reminderType);
}
