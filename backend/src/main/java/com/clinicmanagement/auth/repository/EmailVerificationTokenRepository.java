package com.clinicmanagement.auth.repository;

import com.clinicmanagement.auth.entity.EmailVerificationToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface EmailVerificationTokenRepository extends JpaRepository<EmailVerificationToken, String> {

    Optional<EmailVerificationToken> findByTokenHash(String tokenHash);

    Optional<EmailVerificationToken> findFirstByUserIdOrderByCreatedAtDesc(String userId);

    /** Mã còn hiệu lực mới nhất, khóa dòng để đếm số lần nhập sai chính xác khi có yêu cầu đồng thời. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM EmailVerificationToken t WHERE t.userId = :userId AND t.usedAt IS NULL ORDER BY t.createdAt DESC")
    List<EmailVerificationToken> findActiveForUpdate(@Param("userId") String userId);

    /** Vô hiệu hóa mọi token chưa dùng của người dùng (khi gửi lại email hoặc đã xác thực xong). */
    @Modifying
    @Query("UPDATE EmailVerificationToken t SET t.usedAt = :now WHERE t.userId = :userId AND t.usedAt IS NULL")
    int invalidateActiveTokens(@Param("userId") String userId, @Param("now") Instant now);
}
