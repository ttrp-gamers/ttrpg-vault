package com.ttrp.manager.dto.liveConnection;

import com.ttrp.manager.entity.type.LiveConnectionRole;

// live = the game master is currently joined over the websocket
public record LiveConnectionResponse(Long id, String name, LiveConnectionRole role, boolean live) {
}
