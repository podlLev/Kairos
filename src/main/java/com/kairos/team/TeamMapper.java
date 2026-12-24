package com.kairos.team;

import com.kairos.team.dto.TeamResponse;
import com.kairos.user.UserMapper;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring", uses = UserMapper.class)
public interface TeamMapper {

    TeamResponse toResponse(Team team);
}
