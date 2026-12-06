package com.ttrp.manager.mapper;


import com.ttrp.manager.dto.liveConnectionInvite.LiveConnectionInviteResponse;
import com.ttrp.manager.dto.liveConnectionInvite.LiveConnectionSummary;
import com.ttrp.manager.entity.LiveConnection;
import com.ttrp.manager.entity.LiveConnectionInvite;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring", uses = UserMapper.class)
public interface LiveConnectionInviteMapper {

    LiveConnectionInviteResponse toResponse(LiveConnectionInvite liveConnectionInvite);

    LiveConnectionSummary toLiveConnectionSummary(LiveConnection liveConnection);
}
