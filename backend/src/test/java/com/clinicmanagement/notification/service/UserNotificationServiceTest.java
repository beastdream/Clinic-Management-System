package com.clinicmanagement.notification.service;

import com.clinicmanagement.common.exception.BusinessException;
import com.clinicmanagement.common.exception.ErrorCode;
import com.clinicmanagement.notification.dto.UserNotificationDtos.UserNotificationResponse;
import com.clinicmanagement.notification.entity.UserNotification;
import com.clinicmanagement.notification.repository.UserNotificationRepository;
import com.clinicmanagement.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserNotificationServiceTest {

    @Mock UserNotificationRepository notificationRepository;
    @Mock UserRepository userRepository;

    private UserNotificationService service;

    @BeforeEach
    void setUp() {
        service = new UserNotificationService(notificationRepository, userRepository);
    }

    @Test
    @DisplayName("notifyRole gửi thông báo tới tất cả tài khoản ACTIVE có vai trò tương ứng")
    void notifyRoleSendsToAllActiveUsers() {
        when(userRepository.findActiveUserIdsByRoleCode("ROLE_ADMIN")).thenReturn(List.of("admin-1", "admin-2"));

        service.notifyRole("ROLE_ADMIN", "LEAVE_REQUEST_SUBMITTED", "INFO",
                "Đơn mới", "BS. Minh xin nghỉ phép", "/admin/leave-requests", "leave-1");

        ArgumentCaptor<UserNotification> captor = ArgumentCaptor.forClass(UserNotification.class);
        verify(notificationRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(UserNotification::getUserId)
                .containsExactly("admin-1", "admin-2");
    }

    @Test
    @DisplayName("markAsRead kiểm tra quyền sở hữu: user khác đánh dấu đọc bị 403 FORBIDDEN")
    void markAsReadEnforcesOwnership() {
        UserNotification n = new UserNotification();
        n.setId("notif-1");
        n.setUserId("user-a");
        n.setType("LEAVE_REQUEST_APPROVED");
        n.setSeverity("SUCCESS");
        n.setTitle("Đã duyệt");
        n.setMessage("Đơn đã được duyệt");

        when(notificationRepository.findById("notif-1")).thenReturn(Optional.of(n));
        when(notificationRepository.save(any(UserNotification.class))).thenAnswer(inv -> inv.getArgument(0));

        assertThatThrownBy(() -> service.markAsRead("user-b", "notif-1"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.FORBIDDEN);

        UserNotificationResponse read = service.markAsRead("user-a", "notif-1");
        assertThat(read.read()).isTrue();
        assertThat(read.readAt()).isNotNull();
    }
}
