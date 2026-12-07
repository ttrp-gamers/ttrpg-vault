package com.ttrp.manager.dto.socket;

import com.ttrp.manager.entity.type.PlayerStatus;

public record PresenceUpdate(Long userId, PlayerStatus status) {
}
