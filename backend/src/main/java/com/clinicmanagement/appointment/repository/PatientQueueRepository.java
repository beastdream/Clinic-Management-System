package com.clinicmanagement.appointment.repository;

import com.clinicmanagement.appointment.entity.PatientQueue;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PatientQueueRepository extends JpaRepository<PatientQueue, String> {

    List<PatientQueue> findByRoomIdAndQueueDateOrderByQueueNumberAsc(String roomId, LocalDate queueDate);

    List<PatientQueue> findByQueueDateAndStatus(LocalDate queueDate, String status);

    Optional<PatientQueue> findByRoomIdAndQueueDateAndQueueNumber(String roomId, LocalDate queueDate, int queueNumber);

    Optional<PatientQueue> findFirstByAppointmentId(String appointmentId);

    List<PatientQueue> findByQueueDateOrderByRoomIdAscQueueNumberAsc(LocalDate queueDate);

    /**
     * Khóa bi quan dòng phòng khám (SELECT ... FOR UPDATE) để tuần tự hóa việc cấp số thứ tự
     * trong cùng một phòng: hai quầy check-in cùng lúc không bao giờ nhận trùng số.
     */
    @Query(value = "SELECT id FROM rooms WHERE id = :roomId FOR UPDATE", nativeQuery = true)
    Optional<String> lockRoomForQueue(@Param("roomId") String roomId);

    /**
     * Đọc có khóa (locking read) để luôn thấy bản ghi mới nhất đã commit. Đọc thường dưới REPEATABLE READ
     * dùng snapshot đầu transaction nên có thể bỏ sót STT vừa cấp bởi quầy khác -> cấp trùng số.
     */
    @Query(value = "SELECT COALESCE(MAX(queue_number), 0) FROM patient_queues WHERE room_id = :roomId AND queue_date = :queueDate FOR UPDATE",
            nativeQuery = true)
    int findMaxQueueNumber(@Param("roomId") String roomId, @Param("queueDate") LocalDate queueDate);
}
