package com.kairos.meeting;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MeetingRepository extends JpaRepository<Meeting, UUID> {

    List<Meeting> findByOrganizerIdOrderByCreatedAtDesc(UUID organizerId);

    /** Meetings the user organizes or participates in. */
    @Query("""
            select m from Meeting m
            where m.organizer.id = :userId
               or exists (select p.id from Participant p where p.meeting = m and p.user.id = :userId)
            """)
    Page<Meeting> findVisibleTo(@Param("userId") UUID userId, Pageable pageable);

    @Query("""
            select m from Meeting m
            where m.status = :status
              and (m.organizer.id = :userId
                   or exists (select p.id from Participant p where p.meeting = m and p.user.id = :userId))
            """)
    Page<Meeting> findVisibleToByStatus(@Param("userId") UUID userId,
                                        @Param("status") MeetingStatus status,
                                        Pageable pageable);

    /** True if a confirmed meeting already occupies the room at any moment of [start, end). */
    @Query("""
            select count(m) > 0 from Meeting m
            where m.room.id = :roomId
              and m.status = com.kairos.meeting.MeetingStatus.CONFIRMED
              and m.startTime < :end
              and m.endTime > :start
            """)
    boolean existsConfirmedInRoom(@Param("roomId") UUID roomId,
                                  @Param("start") Instant start,
                                  @Param("end") Instant end);

    /** Confirmed meetings that occupy the room at some moment of [from, to). */
    @Query("""
            select m from Meeting m
            where m.room.id = :roomId
              and m.status = com.kairos.meeting.MeetingStatus.CONFIRMED
              and m.startTime < :to
              and m.endTime > :from
            """)
    List<Meeting> findConfirmedInRoom(@Param("roomId") UUID roomId,
                                      @Param("from") Instant from,
                                      @Param("to") Instant to);
}
