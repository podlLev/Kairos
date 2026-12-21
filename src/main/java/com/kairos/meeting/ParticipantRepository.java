package com.kairos.meeting;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRepository extends JpaRepository<Participant, UUID> {

    List<Participant> findByMeetingId(UUID meetingId);

    Optional<Participant> findByInviteTokenHash(String inviteTokenHash);
}
