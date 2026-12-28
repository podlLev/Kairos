package com.kairos.notification;

import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Handles events synchronously, inside the publisher's transaction, so a notification exists
 * exactly when the business change that caused it was committed. E-mail delivery will be a
 * second listener that runs after the commit.
 */
@Component
@RequiredArgsConstructor
class NotificationEventListener {

    private final NotificationService notificationService;

    @EventListener
    void on(NotificationEvent event) {
        notificationService.create(event);
    }
}
