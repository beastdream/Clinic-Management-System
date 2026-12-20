package com.clinicmanagement.notification.dto;

import java.time.Instant;

public final class UserNotificationDtos {

    private UserNotificationDtos() {
    }

    public record UserNotificationResponse(
            String id,
            String type,
            String severity,
            String title,
            String message,
            String actionUrl,
            String referenceId,
            boolean read,
            Instant readAt,
            Instant createdAt
    ) {
    }

    public record UnreadCountResponse(long unreadCount) {
    }
}
