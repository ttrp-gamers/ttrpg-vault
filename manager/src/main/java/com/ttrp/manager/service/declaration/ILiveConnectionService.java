package com.ttrp.manager.service.declaration;

import com.ttrp.manager.dto.liveConnection.CreateLiveConnectionRequest;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.dto.liveConnection.LobbyMapState;

import java.util.List;

public interface ILiveConnectionService {
    LiveConnectionResponse createLiveConnection(Long userId, CreateLiveConnectionRequest request);
    List<LiveConnectionResponse> listLiveConnections(Long userId);
    void deleteLiveConnection(Long userId, Long liveConnectionId);
    LobbyMapState getLobbyMapState(Long userId, Long liveConnectionId);
    LobbyMapState selectLobbyMap(Long userId, Long liveConnectionId, Long mapId);
    LobbyMapState saveLobbyMapState(Long userId, Long liveConnectionId, LobbyMapState state);
}
