package com.kairos.meeting;

import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.security.AuthenticatedUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

/**
 * Who may see and change a meeting. The organizer and the participants see it, administrators see
 * everything; everybody else gets "not found", so that the existence of a meeting is not revealed.
 * Only the organizer (or an administrator) may change it.
 */
@Component
@RequiredArgsConstructor
public class MeetingAccessPolicy {

    private final ParticipantRepository participants;

    public void assertCanView(Meeting meeting, AuthenticatedUser actor) {
        if (actor.isAdmin() || isOrganizer(meeting, actor)
                || participants.existsByMeetingIdAndUserId(meeting.getId(), actor.id())) {
            return;
        }
        throw new ResourceNotFoundException("Meeting not found");
    }

    public void assertCanManage(Meeting meeting, AuthenticatedUser actor) {
        assertCanView(meeting, actor);
        if (!actor.isAdmin() && !isOrganizer(meeting, actor)) {
            throw new AccessDeniedException("Only the organizer can do this");
        }
    }

    public static boolean isOrganizer(Meeting meeting, AuthenticatedUser actor) {
        return meeting.getOrganizer().getId().equals(actor.id());
    }
}
