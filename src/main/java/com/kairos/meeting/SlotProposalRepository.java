package com.kairos.meeting;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface SlotProposalRepository extends JpaRepository<SlotProposal, UUID> {

    List<SlotProposal> findByMeetingIdOrderByScoreDescStartTimeAsc(UUID meetingId);

    /** Bulk delete; the persistence context is deliberately kept. */
    @Modifying(flushAutomatically = true)
    @Query("delete from SlotProposal p where p.meeting.id = :meetingId")
    void deleteByMeetingId(@Param("meetingId") UUID meetingId);
}
