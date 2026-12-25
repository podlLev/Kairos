package com.kairos.availability.dto;

import com.kairos.availability.BusySlotType;

import java.time.Instant;
import java.util.UUID;

public record BusySlotResponse(UUID id, Instant start, Instant end, BusySlotType type, String title, UUID meetingId) {
}
