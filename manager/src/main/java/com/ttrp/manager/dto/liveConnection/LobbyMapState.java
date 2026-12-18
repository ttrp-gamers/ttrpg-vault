package com.ttrp.manager.dto.liveConnection;

import java.util.List;

public record LobbyMapState(
        Long mapId,
        String name,
        String backgroundPath,
        Integer columns,
        Integer rows,
        Integer gridSize,
        List<LobbyMapObject> objects
) {}
