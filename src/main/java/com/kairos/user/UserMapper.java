package com.kairos.user;

import com.kairos.user.dto.UserResponse;
import com.kairos.user.dto.UserSummary;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "teamId", source = "team.id")
    UserResponse toResponse(User user);

    UserSummary toSummary(User user);
}
