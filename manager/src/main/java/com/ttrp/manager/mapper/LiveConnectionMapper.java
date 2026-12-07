package com.ttrp.manager.mapper;

import com.ttrp.manager.dto.liveConnection.LiveConnectionMemberResponse;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.entity.LiveConnectionMember;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface LiveConnectionMapper {

    @Mapping(target = "id", source = "member.liveConnection.id")
    @Mapping(target = "name", source = "member.liveConnection.name")
    @Mapping(target = "role", source = "member.role")
    @Mapping(target = "live", source = "live")
    LiveConnectionResponse toLiveConnectionResponse(LiveConnectionMember member, boolean live);

    @Mapping(target = "userId", source = "user.id")
    @Mapping(target = "username", source = "user.username")
    LiveConnectionMemberResponse toMemberResponse(LiveConnectionMember member);
}
