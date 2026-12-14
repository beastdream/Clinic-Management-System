package com.clinicmanagement.staff.repository;

import com.clinicmanagement.staff.entity.StaffProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StaffProfileRepository extends JpaRepository<StaffProfile, String> {

    Optional<StaffProfile> findByUserId(String userId);

    Optional<StaffProfile> findByStaffCode(String staffCode);

    boolean existsByStaffCode(String staffCode);

    @Query("SELECT COUNT(DISTINCT s.id) FROM StaffProfile s, com.clinicmanagement.user.entity.User u JOIN u.roles r WHERE u.id = s.userId AND r.code = 'ROLE_DOCTOR'")
    long countDoctors();
}
