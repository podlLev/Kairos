package com.kairos.notification;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Published by business services; delivered to users by the notification module. The text is not
 * part of the event: it is rendered per recipient, in the recipient's language and time zone.
 *
 * @param messageKey key in the message bundle
 * @param when       optional moment, formatted for each recipient and passed as the last message argument
 * @param args       message arguments that do not depend on the recipient
 */
public record NotificationEvent(
        NotificationType type,
        String messageKey,
        UUID meetingId,
        Instant when,
        List<String> args,
        Collection<UUID> recipientIds) {
}
