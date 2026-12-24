package com.kairos.room.dto;

import java.util.UUID;

public record RoomResponse(UUID id, String name, int capacity, String location, boolean active) {
}
