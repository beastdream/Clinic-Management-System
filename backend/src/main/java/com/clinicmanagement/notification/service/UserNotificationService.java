package com.clinicmanagement.notification.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.common.response.PageResponse;
import com.clinicmanagement.notification.dto.UserNotificationDtos.UserNotificationResponse;
import com.clinicmanagement.notification.entity.UserNotification;
import com.clinicmanagement.notification.repository.UserNotificationRepository;
import com.clinicmanagement.user.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class UserNotificationService {

    private static final Logger log = LoggerFactory.getLogger(UserNotificationService.class);

    public static final String SEVERITY_INFO = "INFO";
    public static final String SEVERITY_SUCCESS = "SUCCESS";
    public static final String SEVERITY_WARNING = "WARNING";
    public static final String SEVERITY_ERROR = "ERROR";

    private final UserNotificationRepository notificationRepository;
    private final UserRepository userRepository;

    public UserNotificationService(
            UserNotificationRepository notificationRepository,
            UserRepository userRepository
    ) {
        this.notificationRepository = notificationRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void notifyUser(
            String userId,
            String type,
            String severity,
            String title,
            String message,
            String actionUrl,
            String referenceId
    ) {
        if (userId == null || userId.isBlank()) {
            return;
        }
        try {
            UserNotification n = new UserNotification();
            n.setUserId(userId);
            n.setType(truncate(type, 50));
            n.setSeverity(severity != null ? truncate(severity.toUpperCase(), 20) : SEVERITY_INFO);
            n.setTitle(truncate(title, 200));
            n.setMessage(truncate(message, 1000));
            n.setActionUrl(actionUrl != null ? truncate(actionUrl, 255) : null);
            n.setReferenceId(referenceId);
            notificationRepository.save(n);
        } catch (Exception ex) {
            log.warn("Không thể lưu thông báo [{}] cho user {}: {}", type, userId, ex.getMessage());
        }
    }

    @Transactional
    public void notifyRole(
            String roleCode,
            String type,
            String severity,
            String title,
            String message,
            String actionUrl,
            String referenceId
    ) {
        try {
            List<String> userIds = userRepository.findActiveUserIdsByRoleCode(roleCode);
            for (String uid : userIds) {
                notifyUser(uid, type, severity, title, message, actionUrl, referenceId);
            }
        } catch (Exception ex) {
            log.warn("Không thể gửi thông báo [{}] cho vai trò {}: {}", type, roleCode, ex.getMessage());
        }
    }

    public PageResponse<UserNotificationResponse> getMyNotifications(String userId, Pageable pageable) {
        return PageResponse.from(
                notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable).map(this::toResponse));
    }

    public long countUnread(String userId) {
        return notificationRepository.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public UserNotificationResponse markAsRead(String userId, String notificationId) {
        UserNotification n = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND, "Không tìm thấy thông báo"));
        if (!n.getUserId().equals(userId)) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "Bạn không có quyền truy cập thông báo này");
        }
        if (n.getReadAt() == null) {
            n.setReadAt(Instant.now());
            n = notificationRepository.save(n);
        }
        return toResponse(n);
    }

    @Transactional
    public int markAllAsRead(String userId) {
        return notificationRepository.markAllReadByUserId(userId, Instant.now());
    }

    private UserNotificationResponse toResponse(UserNotification n) {
        return new UserNotificationResponse(
                n.getId(),
                n.getType(),
                n.getSeverity(),
                n.getTitle(),
                n.getMessage(),
                n.getActionUrl(),
                n.getReferenceId(),
                n.getReadAt() != null,
                n.getReadAt(),
                n.getCreatedAt()
        );
    }

    private String truncate(String val, int max) {
        if (val == null) return "";
        return val.length() <= max ? val : val.substring(0, max);
    }
}
