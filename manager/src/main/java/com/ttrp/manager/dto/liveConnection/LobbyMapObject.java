package com.ttrp.manager.dto.liveConnection;

public record LobbyMapObject(
        String instanceId,
        Long assetId,
        String name,
        String assetPath,
        String tokenType,
        Long tokenId,
        Long ownerUserId,
        String tokenUrl,
        Integer gridX,
        Integer gridY,
        Integer widthInCells,
        Integer heightInCells,
        Double rotation,
        Integer zIndex
) {}
