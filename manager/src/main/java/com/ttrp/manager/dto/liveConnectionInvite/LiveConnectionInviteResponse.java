package com.ttrp.manager.dto.liveConnectionInvite;

import com.ttrp.manager.dto.user.UserSummary;
import com.ttrp.manager.entity.type.LiveConnectionInviteStatus;

import java.time.Instant;

public record LiveConnectionInviteResponse(
        Long id,
        LiveConnectionSummary liveConnection,
        UserSummary sender,
        UserSummary receiver,
        LiveConnectionInviteStatus status,
        Instant createdAt,
        Instant respondedAt
) {}
