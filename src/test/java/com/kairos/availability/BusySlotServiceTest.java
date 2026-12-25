package com.kairos.availability;

import com.kairos.availability.dto.BusySlotRequest;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.meeting.Meeting;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BusySlotServiceTest {

    private static final Instant FROM = Instant.parse("2030-01-14T10:00:00Z");
    private static final Instant TO = Instant.parse("2030-01-14T11:00:00Z");

    @Mock
    private BusySlotRepository busySlots;
    @Mock
    private UserRepository users;
    @Mock
    private BusySlotMapper mapper;

    @InjectMocks
    private BusySlotService service;

    @Test
    void createRejectsEndNotAfterStart() {
        assertThatThrownBy(() -> service.create(UUID.randomUUID(), new BusySlotRequest(TO, FROM, null, null)))
                .isInstanceOf(BadRequestException.class);
        verify(busySlots, never()).saveAndFlush(any());
    }

    @Test
    void createRejectsRangesLongerThanAYear() {
        Instant farEnd = FROM.plusSeconds(400L * 24 * 3600);

        assertThatThrownBy(() -> service.create(UUID.randomUUID(), new BusySlotRequest(FROM, farEnd, null, null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void createRejectsSystemOwnedMeetingType() {
        assertThatThrownBy(() -> service.create(UUID.randomUUID(),
                new BusySlotRequest(FROM, TO, BusySlotType.MEETING, null)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void createDefaultsToPersonalType() {
        User user = user();
        when(users.findById(user.getId())).thenReturn(Optional.of(user));
        when(busySlots.saveAndFlush(any(BusySlot.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(user.getId(), new BusySlotRequest(FROM, TO, null, "Dentist"));

        ArgumentCaptor<BusySlot> saved = ArgumentCaptor.forClass(BusySlot.class);
        verify(busySlots).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getType()).isEqualTo(BusySlotType.PERSONAL);
        assertThat(saved.getValue().getTitle()).isEqualTo("Dentist");
        assertThat(saved.getValue().getUser()).isSameAs(user);
    }

    @Test
    void deleteHidesSlotsOfOtherUsers() {
        User owner = user();
        BusySlot slot = slot(owner, null);
        when(busySlots.findById(slot.getId())).thenReturn(Optional.of(slot));

        assertThatThrownBy(() -> service.delete(UUID.randomUUID(), slot.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(busySlots, never()).delete(any());
    }

    @Test
    void deleteRejectsSlotsCreatedByMeetings() {
        User owner = user();
        BusySlot slot = slot(owner, Meeting.builder().title("Sync").build());
        when(busySlots.findById(slot.getId())).thenReturn(Optional.of(slot));

        assertThatThrownBy(() -> service.delete(owner.getId(), slot.getId()))
                .isInstanceOf(BadRequestException.class);
        verify(busySlots, never()).delete(any());
    }

    @Test
    void deleteRemovesOwnPersonalSlot() {
        User owner = user();
        BusySlot slot = slot(owner, null);
        when(busySlots.findById(slot.getId())).thenReturn(Optional.of(slot));

        service.delete(owner.getId(), slot.getId());

        verify(busySlots).delete(slot);
    }

    @Test
    void listRejectsInvertedRange() {
        assertThatThrownBy(() -> service.list(UUID.randomUUID(), TO, FROM)).isInstanceOf(BadRequestException.class);
    }

    private static User user() {
        User user = User.builder().email(UUID.randomUUID() + "@example.com").passwordHash("x").fullName("T").build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    private static BusySlot slot(User owner, Meeting meeting) {
        BusySlot slot = BusySlot.builder().user(owner).startTime(FROM).endTime(TO).meeting(meeting).build();
        ReflectionTestUtils.setField(slot, "id", UUID.randomUUID());
        return slot;
    }
}
