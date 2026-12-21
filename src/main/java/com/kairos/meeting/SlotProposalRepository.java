package com.kairos.meeting;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface SlotProposalRepository extends JpaRepository<SlotProposal, UUID> {

    List<SlotProposal> findByMeetingIdOrderByScoreDesc(UUID meetingId);
}
