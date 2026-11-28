package com.ttrp.manager.dto.liveConnection;

import com.ttrp.manager.entity.type.LiveConnectionRole;

public record LiveConnectionMemberResponse(Long userId, String username, LiveConnectionRole role) {
}
