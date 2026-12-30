package com.kairos.availability;

import com.kairos.availability.dto.FreeSlotsRequest;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FreeIntervalServiceTest {

    // Monday 2030-01-14
    private static final TimeInterval MONDAY = range("2030-01-14T00:00:00Z", "2030-01-15T00:00:00Z");

    @Mock
    private UserRepository users;
    @Mock
    private WorkingHoursRepository workingHours;
    @Mock
    private BusySlotRepository busySlots;

    private FreeIntervalService service;

    @BeforeEach
    void setUp() {
        service = new FreeIntervalService(users, workingHours, busySlots, new WorkingWindowCalculator());
    }

    @Test
    void subtractsBusySlotsFromTheDefaultWorkingDay() {
        User anna = user("UTC");
        User boris = user("UTC");
        Set<UUID> ids = ids(anna, boris);
        when(users.findAllById(ids)).thenReturn(List.of(anna, boris));
        when(workingHours.findByUserIdIn(ids)).thenReturn(List.of());
        when(busySlots.findOverlapping(ids, MONDAY.start(), MONDAY.end()))
                .thenReturn(List.of(busy(boris, "2030-01-14T10:00:00Z", "2030-01-14T12:00:00Z")));

        List<TimeInterval> free = service.commonFreeIntervals(ids, MONDAY, Duration.ofMinutes(30));

        assertThat(free).containsExactly(
                range("2030-01-14T09:00:00Z", "2030-01-14T10:00:00Z"),
                range("2030-01-14T12:00:00Z", "2030-01-14T18:00:00Z"));
    }

    @Test
    void dropsWindowsShorterThanTheRequestedDuration() {
        User anna = user("UTC");
        User boris = user("UTC");
        Set<UUID> ids = ids(anna, boris);
        when(users.findAllById(ids)).thenReturn(List.of(anna, boris));
        when(workingHours.findByUserIdIn(ids)).thenReturn(List.of());
        when(busySlots.findOverlapping(ids, MONDAY.start(), MONDAY.end()))
                .thenReturn(List.of(busy(boris, "2030-01-14T10:00:00Z", "2030-01-14T12:00:00Z")));

        List<TimeInterval> free = service.commonFreeIntervals(ids, MONDAY, Duration.ofMinutes(90));

        assertThat(free).containsExactly(range("2030-01-14T12:00:00Z", "2030-01-14T18:00:00Z"));
    }

    @Test
    void usesTheConfiguredScheduleOfAUserInsteadOfTheDefault() {
        User anna = user("UTC");
        User boris = user("UTC");
        Set<UUID> ids = ids(anna, boris);
        when(users.findAllById(ids)).thenReturn(List.of(anna, boris));
        when(workingHours.findByUserIdIn(ids)).thenReturn(List.of(
                WorkingHours.builder().user(anna).dayOfWeek(DayOfWeek.MONDAY)
                        .startTime(LocalTime.of(12, 0)).endTime(LocalTime.of(14, 0)).build()));
        when(busySlots.findOverlapping(ids, MONDAY.start(), MONDAY.end())).thenReturn(List.of());

        assertThat(service.commonFreeIntervals(ids, MONDAY, Duration.ofMinutes(30)))
                .containsExactly(range("2030-01-14T12:00:00Z", "2030-01-14T14:00:00Z"));
    }

    @Test
    void comparesUsersInDifferentTimeZonesInUtc() {
        // Kyiv 09:00-18:00 (UTC+2) is 07:00-16:00 UTC; London is 09:00-18:00 UTC.
        User kyiv = user("Europe/Kyiv");
        User london = user("Europe/London");
        Set<UUID> ids = ids(kyiv, london);
        when(users.findAllById(ids)).thenReturn(List.of(kyiv, london));
        when(workingHours.findByUserIdIn(ids)).thenReturn(List.of());
        when(busySlots.findOverlapping(ids, MONDAY.start(), MONDAY.end())).thenReturn(List.of());

        assertThat(service.commonFreeIntervals(ids, MONDAY, Duration.ofMinutes(30)))
                .containsExactly(range("2030-01-14T09:00:00Z", "2030-01-14T16:00:00Z"));
    }

    @Test
    void availabilityReturnsEachUsersOwnFreeIntervalsAndZone() {
        User anna = user("UTC");
        User kyiv = user("Europe/Kyiv");
        Set<UUID> ids = ids(anna, kyiv);
        when(users.findAllById(ids)).thenReturn(List.of(anna, kyiv));
        when(workingHours.findByUserIdIn(ids)).thenReturn(List.of());
        when(busySlots.findOverlapping(ids, MONDAY.start(), MONDAY.end()))
                .thenReturn(List.of(busy(anna, "2030-01-14T10:00:00Z", "2030-01-14T11:00:00Z")));

        var result = service.availability(ids, MONDAY);

        assertThat(result.get(anna.getId()).zone().getId()).isEqualTo("UTC");
        assertThat(result.get(anna.getId()).free()).containsExactly(
                range("2030-01-14T09:00:00Z", "2030-01-14T10:00:00Z"),
                range("2030-01-14T11:00:00Z", "2030-01-14T18:00:00Z"));
        assertThat(result.get(kyiv.getId()).zone().getId()).isEqualTo("Europe/Kyiv");
        assertThat(result.get(kyiv.getId()).free()).containsExactly(
                range("2030-01-14T07:00:00Z", "2030-01-14T16:00:00Z"));
    }

    @Test
    void returnsNothingOnWeekends() {
        User anna = user("UTC");
        Set<UUID> ids = ids(anna);
        TimeInterval saturday = range("2030-01-12T00:00:00Z", "2030-01-13T00:00:00Z");
        when(users.findAllById(ids)).thenReturn(List.of(anna));
        when(workingHours.findByUserIdIn(ids)).thenReturn(List.of());
        when(busySlots.findOverlapping(ids, saturday.start(), saturday.end())).thenReturn(List.of());

        assertThat(service.commonFreeIntervals(ids, saturday, Duration.ofMinutes(30))).isEmpty();
    }

    @Test
    void failsWhenAUserDoesNotExist() {
        Set<UUID> ids = Set.of(UUID.randomUUID(), UUID.randomUUID());
        when(users.findAllById(ids)).thenReturn(List.of(user("UTC")));

        assertThatThrownBy(() -> service.commonFreeIntervals(ids, MONDAY, Duration.ofMinutes(30)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void findRejectsInvertedAndTooLongRanges() {
        Set<UUID> ids = Set.of(UUID.randomUUID());

        assertThatThrownBy(() -> service.find(new FreeSlotsRequest(
                ids, MONDAY.end(), MONDAY.start(), 30))).isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.find(new FreeSlotsRequest(
                ids, MONDAY.start(), MONDAY.start().plus(Duration.ofDays(40)), 30)))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(users, workingHours, busySlots);
    }

    @Test
    void findReturnsIntervalsWithTheirLengthInMinutes() {
        User anna = user("UTC");
        Set<UUID> ids = ids(anna);
        when(users.findAllById(ids)).thenReturn(List.of(anna));
        when(workingHours.findByUserIdIn(any())).thenReturn(List.of());
        when(busySlots.findOverlapping(any(), any(), any())).thenReturn(List.of());

        var response = service.find(new FreeSlotsRequest(ids, MONDAY.start(), MONDAY.end(), 60));

        assertThat(response.intervals()).hasSize(1);
        assertThat(response.intervals().get(0).minutes()).isEqualTo(540);
    }

    private static Set<UUID> ids(User... users) {
        return java.util.Arrays.stream(users).map(User::getId).collect(java.util.stream.Collectors.toSet());
    }

    private static User user(String timeZone) {
        User user = User.builder().email(UUID.randomUUID() + "@example.com").passwordHash("x")
                .fullName("Test").timeZone(timeZone).build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    private static BusySlot busy(User user, String from, String to) {
        return BusySlot.builder().user(user).startTime(Instant.parse(from)).endTime(Instant.parse(to)).build();
    }

    private static TimeInterval range(String from, String to) {
        return new TimeInterval(Instant.parse(from), Instant.parse(to));
    }
}
