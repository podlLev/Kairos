package com.kairos.availability;

import com.kairos.availability.dto.BusySlotResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface BusySlotMapper {

    @Mapping(target = "start", source = "startTime")
    @Mapping(target = "end", source = "endTime")
    @Mapping(target = "meetingId", source = "meeting.id")
    BusySlotResponse toResponse(BusySlot slot);
}
