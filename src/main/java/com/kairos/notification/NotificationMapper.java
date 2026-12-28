package com.kairos.notification;

import com.kairos.notification.dto.NotificationResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface NotificationMapper {

    @Mapping(target = "meetingId", source = "meeting.id")
    NotificationResponse toResponse(Notification notification);
}
