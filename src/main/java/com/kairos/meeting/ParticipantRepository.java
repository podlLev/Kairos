package com.kairos.meeting;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ParticipantRepository extends JpaRepository<Participant, UUID> {

    // The user is fetched together with the participant: it is needed for every response.
    @EntityGraph(attributePaths = "user")
    List<Participant> findByMeetingIdOrderByCreatedAtAsc(UUID meetingId);

    Optional<Participant> findByInviteTokenHash(String inviteTokenHash);

    Optional<Participant> findByMeetingIdAndUserId(UUID meetingId, UUID userId);

    boolean existsByMeetingIdAndUserId(UUID meetingId, UUID userId);
}
