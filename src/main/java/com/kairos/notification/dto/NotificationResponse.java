package com.kairos.notification.dto;

import com.kairos.notification.NotificationType;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        NotificationType type,
        String message,
        UUID meetingId,
        boolean read,
        Instant createdAt) {
}
