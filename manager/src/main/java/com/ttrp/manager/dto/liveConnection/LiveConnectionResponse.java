package com.ttrp.manager.dto.liveConnection;

import com.ttrp.manager.entity.type.LiveConnectionRole;

public record LiveConnectionResponse(Long id, String name, LiveConnectionRole role) {
}
