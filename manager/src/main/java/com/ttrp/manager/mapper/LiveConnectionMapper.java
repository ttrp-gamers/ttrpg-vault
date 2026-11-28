package com.ttrp.manager.mapper;

import com.ttrp.manager.dto.liveConnection.LiveConnectionMemberResponse;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.entity.LiveConnectionMember;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface LiveConnectionMapper {

    @Mapping(target = "id", source = "liveConnection.id")
    @Mapping(target = "name", source = "liveConnection.name")
    LiveConnectionResponse toLiveConnectionResponse(LiveConnectionMember member);

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "username", source = "user.username")
    LiveConnectionMemberResponse toMemberResponse(LiveConnectionMember member);
}
