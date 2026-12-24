package com.kairos.room;

import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.room.dto.RoomRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoomServiceTest {

    @Mock
    private RoomRepository rooms;
    @Mock
    private RoomMapper mapper;

    @InjectMocks
    private RoomService service;

    @Test
    void createRejectsDuplicateName() {
        when(rooms.existsByNameIgnoreCase("Blue")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new RoomRequest("Blue", 10, null, null)))
                .isInstanceOf(ConflictException.class);
        verify(rooms, never()).saveAndFlush(any());
    }

    @Test
    void createMakesTheRoomActiveByDefault() {
        when(rooms.existsByNameIgnoreCase("Blue")).thenReturn(false);
        when(rooms.saveAndFlush(any(Room.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(new RoomRequest(" Blue ", 10, "Floor 2", null));

        ArgumentCaptor<Room> saved = ArgumentCaptor.forClass(Room.class);
        verify(rooms).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getName()).isEqualTo("Blue");
        assertThat(saved.getValue().getCapacity()).isEqualTo(10);
        assertThat(saved.getValue().isActive()).isTrue();
    }

    @Test
    void updateKeepsTheActiveFlagWhenNotSent() {
        Room room = room("Blue", false);
        when(rooms.findById(room.getId())).thenReturn(Optional.of(room));
        when(rooms.existsByNameIgnoreCaseAndIdNot("Green", room.getId())).thenReturn(false);

        service.update(room.getId(), new RoomRequest("Green", 20, null, null));

        assertThat(room.getName()).isEqualTo("Green");
        assertThat(room.getCapacity()).isEqualTo(20);
        assertThat(room.isActive()).isFalse();
    }

    @Test
    void updateRejectsNameOfAnotherRoom() {
        Room room = room("Blue", true);
        when(rooms.findById(room.getId())).thenReturn(Optional.of(room));
        when(rooms.existsByNameIgnoreCaseAndIdNot("Green", room.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.update(room.getId(), new RoomRequest("Green", 20, null, true)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void getRejectsUnknownRoom() {
        UUID id = UUID.randomUUID();
        when(rooms.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void listWithoutActiveFilterIgnoresTheFlag() {
        when(rooms.findByCapacityGreaterThanEqual(eq(5), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.list(null, 5, PageRequest.of(0, 20));

        verify(rooms).findByCapacityGreaterThanEqual(eq(5), any(Pageable.class));
        verify(rooms, never()).findByActiveAndCapacityGreaterThanEqual(eq(true), eq(5), any(Pageable.class));
    }

    @Test
    void listWithActiveFilterUsesIt() {
        when(rooms.findByActiveAndCapacityGreaterThanEqual(eq(false), eq(0), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        service.list(false, -3, PageRequest.of(0, 20));

        verify(rooms).findByActiveAndCapacityGreaterThanEqual(eq(false), eq(0), any(Pageable.class));
    }

    private static Room room(String name, boolean active) {
        Room room = Room.builder().name(name).capacity(5).active(active).build();
        ReflectionTestUtils.setField(room, "id", UUID.randomUUID());
        return room;
    }
}
