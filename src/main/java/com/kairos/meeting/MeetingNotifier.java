package com.kairos.meeting;

import com.kairos.notification.NotificationEvent;
import com.kairos.notification.NotificationType;
import com.kairos.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/** Publishes the notification events of the meeting lifecycle. Callers exclude the acting user. */
@Component
@RequiredArgsConstructor
public class MeetingNotifier {

    private final ApplicationEventPublisher publisher;

    public void invited(Meeting meeting, Collection<UUID> recipientIds) {
        publish(NotificationType.MEETING_INVITATION, "notification.meeting.invitation", meeting,
                List.of(meeting.getTitle(), meeting.getOrganizer().getFullName()), recipientIds);
    }

    public void updated(Meeting meeting, Collection<UUID> recipientIds) {
        publish(NotificationType.MEETING_UPDATED, "notification.meeting.updated", meeting,
                List.of(meeting.getTitle()), recipientIds);
    }

    public void cancelled(Meeting meeting, Collection<UUID> recipientIds) {
        publish(NotificationType.MEETING_CANCELLED, "notification.meeting.cancelled", meeting,
                List.of(meeting.getTitle()), recipientIds);
    }

    /** Tells the organizer how a participant answered. */
    public void responded(Meeting meeting, User participant, ParticipantStatus answer) {
        String key = answer == ParticipantStatus.ACCEPTED
                ? "notification.participant.accepted"
                : "notification.participant.declined";
        publisher.publishEvent(new NotificationEvent(NotificationType.PARTICIPANT_RESPONDED, key, meeting.getId(), null,
                List.of(participant.getFullName(), meeting.getTitle()), List.of(meeting.getOrganizer().getId())));
    }

    private void publish(NotificationType type, String key, Meeting meeting, List<String> args,
                         Collection<UUID> recipientIds) {
        if (recipientIds.isEmpty()) {
            return;
        }
        publisher.publishEvent(new NotificationEvent(
                type, key, meeting.getId(), meeting.getStartTime(), args, recipientIds));
    }
}
