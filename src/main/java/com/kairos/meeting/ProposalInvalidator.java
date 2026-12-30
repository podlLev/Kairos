package com.kairos.meeting;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Suggested slots were computed for the participants, duration and room a meeting had at that moment.
 * When one of them changes the suggestions are stale: they are dropped and the meeting goes back to a draft.
 */
@Component
@RequiredArgsConstructor
public class ProposalInvalidator {

    private final SlotProposalRepository proposals;

    public void invalidate(Meeting meeting) {
        if (meeting.getStatus() == MeetingStatus.PROPOSED) {
            proposals.deleteByMeetingId(meeting.getId());
            meeting.setStatus(MeetingStatus.DRAFT);
        }
    }
}
