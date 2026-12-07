package com.ttrp.manager.dto.liveConnectionInvite;

import jakarta.validation.constraints.NotNull;

public record LiveConnectionInviteRequest(
        @NotNull Long liveConnectionId,
        @NotNull Long receiverId
) {}
