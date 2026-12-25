package com.kairos.availability;

import com.kairos.availability.dto.SaveWorkingHoursRequest;
import com.kairos.availability.dto.WorkingHoursEntry;
import com.kairos.availability.dto.WorkingHoursResponse;
import com.kairos.common.exception.BadRequestException;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WorkingHoursServiceTest {

    @Mock
    private WorkingHoursRepository workingHours;
    @Mock
    private UserRepository users;

    @InjectMocks
    private WorkingHoursService service;

    @Test
    void getReturnsTheDefaultScheduleWhenNothingIsConfigured() {
        User user = user("Europe/Kyiv");
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(workingHours.findByUserId(user.getId())).thenReturn(List.of());

        WorkingHoursResponse response = service.get(user.getId());

        assertThat(response.usingDefaults()).isTrue();
        assertThat(response.timeZone()).isEqualTo("Europe/Kyiv");
        assertThat(response.days()).isEqualTo(DefaultWorkingHours.ENTRIES);
    }

    @Test
    void getReturnsTheStoredSchedule() {
        User user = user("UTC");
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(workingHours.findByUserId(user.getId())).thenReturn(List.of(
                WorkingHours.builder().user(user).dayOfWeek(DayOfWeek.TUESDAY)
                        .startTime(LocalTime.of(8, 0)).endTime(LocalTime.of(12, 0)).build()));

        WorkingHoursResponse response = service.get(user.getId());

        assertThat(response.usingDefaults()).isFalse();
        assertThat(response.days()).containsExactly(
                new WorkingHoursEntry(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(12, 0)));
    }

    @Test
    void getSortsDaysByWeekdayNotAlphabetically() {
        User user = user("UTC");
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(workingHours.findByUserId(user.getId())).thenReturn(List.of(
                row(user, DayOfWeek.FRIDAY), row(user, DayOfWeek.MONDAY), row(user, DayOfWeek.THURSDAY)));

        assertThat(service.get(user.getId()).days()).extracting(WorkingHoursEntry::dayOfWeek)
                .containsExactly(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY);
    }

    @Test
    void replaceRejectsEndNotAfterStart() {
        UUID id = UUID.randomUUID();
        SaveWorkingHoursRequest request = new SaveWorkingHoursRequest(List.of(
                new WorkingHoursEntry(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(10, 0))));

        assertThatThrownBy(() -> service.replace(id, request)).isInstanceOf(BadRequestException.class);
        verifyNoInteractions(workingHours);
    }

    @Test
    void replaceRejectsTheSameDayTwice() {
        UUID id = UUID.randomUUID();
        SaveWorkingHoursRequest request = new SaveWorkingHoursRequest(List.of(
                new WorkingHoursEntry(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(12, 0)),
                new WorkingHoursEntry(DayOfWeek.MONDAY, LocalTime.of(13, 0), LocalTime.of(17, 0))));

        assertThatThrownBy(() -> service.replace(id, request)).isInstanceOf(BadRequestException.class);
        verify(workingHours, never()).saveAll(any());
    }

    @Test
    void replaceDeletesTheOldScheduleAndStoresTheNewOneSortedByDay() {
        User user = user("UTC");
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(users.getReferenceById(user.getId())).thenReturn(user);
        SaveWorkingHoursRequest request = new SaveWorkingHoursRequest(List.of(
                new WorkingHoursEntry(DayOfWeek.WEDNESDAY, LocalTime.of(9, 0), LocalTime.of(17, 0)),
                new WorkingHoursEntry(DayOfWeek.MONDAY, LocalTime.of(10, 0), LocalTime.of(14, 0))));

        WorkingHoursResponse response = service.replace(user.getId(), request);

        verify(workingHours).deleteByUserId(user.getId());
        verify(workingHours).saveAll(any());
        assertThat(response.usingDefaults()).isFalse();
        assertThat(response.days()).extracting(WorkingHoursEntry::dayOfWeek)
                .containsExactly(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY);
    }

    private static WorkingHours row(User user, DayOfWeek day) {
        return WorkingHours.builder().user(user).dayOfWeek(day)
                .startTime(LocalTime.of(9, 0)).endTime(LocalTime.of(17, 0)).build();
    }

    private static User user(String timeZone) {
        User user = User.builder().email(UUID.randomUUID() + "@example.com").passwordHash("x")
                .fullName("Test").timeZone(timeZone).build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}
