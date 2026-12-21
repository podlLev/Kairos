package com.kairos.persistence;

import com.kairos.availability.BusySlot;
import com.kairos.availability.BusySlotRepository;
import com.kairos.meeting.Meeting;
import com.kairos.meeting.MeetingRepository;
import com.kairos.meeting.Participant;
import com.kairos.meeting.ParticipantRepository;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies that Liquibase migrations and JPA mappings agree (Hibernate runs in "validate" mode)
 * and that key database constraints work. Every test is rolled back.
 */
@SpringBootTest
@Transactional
class PersistenceSchemaTest {

    @Autowired
    private UserRepository users;
    @Autowired
    private MeetingRepository meetings;
    @Autowired
    private ParticipantRepository participants;
    @Autowired
    private BusySlotRepository busySlots;

    @Test
    void savesUserWithGeneratedUuidAndDefaults() {
        User saved = users.saveAndFlush(newUser("anna@example.com"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getTimeZone()).isEqualTo("UTC");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(users.findByEmailIgnoreCase("ANNA@example.com")).isPresent();
    }

    @Test
    void rejectsDuplicateEmail() {
        users.saveAndFlush(newUser("dup@example.com"));

        assertThatThrownBy(() -> users.saveAndFlush(newUser("dup@example.com")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void participantMustBeEitherUserOrExternalEmail() {
        Meeting meeting = newMeeting(users.saveAndFlush(newUser("org@example.com")));

        assertThatThrownBy(() -> participants.saveAndFlush(Participant.builder().meeting(meeting).build()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void savesExternalParticipantWithPendingStatus() {
        Meeting meeting = newMeeting(users.saveAndFlush(newUser("org2@example.com")));

        Participant saved = participants.saveAndFlush(Participant.builder()
                .meeting(meeting)
                .externalEmail("client@example.com")
                .inviteTokenHash("a".repeat(64))
                .build());

        assertThat(saved.getStatus().name()).isEqualTo("PENDING");
        assertThat(participants.findByInviteTokenHash("a".repeat(64))).isPresent();
    }

    @Test
    void findsOnlyOverlappingBusySlots() {
        User user = users.saveAndFlush(newUser("busy@example.com"));
        Instant base = Instant.parse("2030-01-10T10:00:00Z");
        busySlots.saveAndFlush(slot(user, base, base.plus(Duration.ofHours(1))));
        busySlots.saveAndFlush(slot(user, base.plus(Duration.ofHours(5)), base.plus(Duration.ofHours(6))));

        List<BusySlot> found = busySlots.findOverlapping(
                Set.of(user.getId()), base.plus(Duration.ofMinutes(30)), base.plus(Duration.ofHours(2)));

        assertThat(found).hasSize(1);
        assertThat(busySlots.findOverlapping(Set.of(UUID.randomUUID()), base, base.plus(Duration.ofDays(1))))
                .isEmpty();
    }

    private User newUser(String email) {
        return User.builder().email(email).passwordHash("{noop}test").fullName("Test User").build();
    }

    private Meeting newMeeting(User organizer) {
        return meetings.saveAndFlush(Meeting.builder()
                .title("Sync")
                .organizer(organizer)
                .durationMinutes(60)
                .build());
    }

    private BusySlot slot(User user, Instant from, Instant to) {
        return BusySlot.builder().user(user).startTime(from).endTime(to).build();
    }
}
