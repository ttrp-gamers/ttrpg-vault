package com.ttrp.manager.dto.liveConnection;

import jakarta.validation.constraints.NotBlank;

public record CreateLiveConnectionRequest(
        @NotBlank(message = "Live connection name is required")
        String name
) {
}
