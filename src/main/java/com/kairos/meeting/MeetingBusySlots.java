package com.kairos.meeting;

import com.kairos.availability.BusySlot;
import com.kairos.availability.BusySlotType;
import com.kairos.user.User;

/** Creates the busy slot that a confirmed meeting puts into a participant's calendar. */
final class MeetingBusySlots {

    private MeetingBusySlots() {
    }

    static BusySlot forMeeting(Meeting meeting, User user) {
        return BusySlot.builder()
                .user(user)
                .startTime(meeting.getStartTime())
                .endTime(meeting.getEndTime())
                .type(BusySlotType.MEETING)
                .title(meeting.getTitle())
                .meeting(meeting)
                .build();
    }
}
