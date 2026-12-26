package com.ttrp.manager.dto.map.response;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record MapObjectResponse (
        Long id,
        Long assetId,
        String name,
        String assetPath,
        Integer gridX,
        Integer gridY,
        Integer widthInCells,
        Integer heightInCells,
        Double rotation,
        Integer zIndex,
        Boolean isLocked
){}



