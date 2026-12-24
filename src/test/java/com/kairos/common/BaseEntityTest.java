package com.kairos.common;

import com.kairos.room.Room;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BaseEntityTest {

    @Test
    void entitiesWithTheSameIdAreEqual() {
        UUID id = UUID.randomUUID();
        Room first = room(id);
        Room second = room(id);

        assertThat(first).isEqualTo(second).hasSameHashCodeAs(second);
    }

    @Test
    void entitiesWithDifferentIdsAreNotEqual() {
        assertThat(room(UUID.randomUUID())).isNotEqualTo(room(UUID.randomUUID()));
    }

    @Test
    void newEntitiesWithoutIdAreOnlyEqualToThemselves() {
        Room unsaved = room(null);

        assertThat(unsaved).isEqualTo(unsaved).isNotEqualTo(room(null));
    }

    @Test
    void isNotEqualToNullOrOtherTypes() {
        Room room = room(UUID.randomUUID());

        assertThat(room).isNotEqualTo(null).isNotEqualTo("room");
    }

    private static Room room(UUID id) {
        Room room = Room.builder().name("R").capacity(1).build();
        ReflectionTestUtils.setField(room, "id", id);
        return room;
    }
}
