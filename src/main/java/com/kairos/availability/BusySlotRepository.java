package com.kairos.availability;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface BusySlotRepository extends JpaRepository<BusySlot, UUID> {

    /** Busy slots of the given users that overlap the half-open interval [from, to). */
    @Query("""
            select b from BusySlot b
            where b.user.id in :userIds
              and b.startTime < :to
              and b.endTime > :from
            order by b.startTime
            """)
    List<BusySlot> findOverlapping(@Param("userIds") Collection<UUID> userIds,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    /** Busy slots of one user that overlap the half-open interval [from, to), ordered by start. */
    @Query("""
            select b from BusySlot b
            where b.user.id = :userId
              and b.startTime < :to
              and b.endTime > :from
            order by b.startTime
            """)
    List<BusySlot> findForUser(@Param("userId") UUID userId,
                               @Param("from") Instant from,
                               @Param("to") Instant to);

    /** Removes the slots a meeting created. A bulk delete: the persistence context is deliberately kept. */
    @Modifying(flushAutomatically = true)
    @Query("delete from BusySlot b where b.meeting.id = :meetingId")
    void deleteByMeetingId(@Param("meetingId") UUID meetingId);

    @Modifying(flushAutomatically = true)
    @Query("delete from BusySlot b where b.meeting.id = :meetingId and b.user.id = :userId")
    void deleteByMeetingIdAndUserId(@Param("meetingId") UUID meetingId, @Param("userId") UUID userId);
}
