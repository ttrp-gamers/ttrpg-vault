package com.ttrp.manager.controller;

import com.ttrp.manager.dto.liveConnection.CreateLiveConnectionRequest;
import com.ttrp.manager.dto.liveConnection.LiveConnectionMemberResponse;
import com.ttrp.manager.dto.liveConnection.LobbyMapState;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.dto.liveConnection.SelectLobbyMapRequest;
import com.ttrp.manager.helper.CurrentUser;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.helper.authentication.annotation.IsRegisteredUser;
import com.ttrp.manager.service.declaration.ILiveConnectionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/live-connections")
@IsRegisteredUser
@RequiredArgsConstructor
public class LiveConnectionController {

    private final ILiveConnectionService liveConnectionService;

    @PostMapping
    public ResponseEntity<LiveConnectionResponse> createLiveConnection(
            @CurrentUser UserIdentity activeUser,
            @Valid @RequestBody CreateLiveConnectionRequest request
    ) {
        LiveConnectionResponse response = liveConnectionService.createLiveConnection(activeUser.id(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<List<LiveConnectionResponse>> listLiveConnections(
            @CurrentUser UserIdentity activeUser
    ) {
        return ResponseEntity.ok(liveConnectionService.listLiveConnections(activeUser.id()));
    }

    @DeleteMapping("/{liveConnectionId}")
    public ResponseEntity<Void> deleteLiveConnection(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long liveConnectionId
    ) {
        liveConnectionService.deleteLiveConnection(activeUser.id(), liveConnectionId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{liveConnectionId}/map-state")
    public ResponseEntity<LobbyMapState> getLobbyMapState(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long liveConnectionId
    ) {
        LobbyMapState state = liveConnectionService.getLobbyMapState(activeUser.id(), liveConnectionId);
        return state == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(state);
    }

    @PutMapping("/{liveConnectionId}/map")
    public ResponseEntity<LobbyMapState> selectLobbyMap(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long liveConnectionId,
            @RequestBody SelectLobbyMapRequest request
    ) {
        return ResponseEntity.ok(liveConnectionService.selectLobbyMap(activeUser.id(), liveConnectionId, request.mapId()));
    }

    @PutMapping("/{liveConnectionId}/map-state")
    public ResponseEntity<LobbyMapState> saveLobbyMapState(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long liveConnectionId,
            @RequestBody LobbyMapState state
    ) {
        return ResponseEntity.ok(liveConnectionService.saveLobbyMapState(activeUser.id(), liveConnectionId, state));
    }

    @GetMapping("/{id}/participants")
    public ResponseEntity<List<LiveConnectionMemberResponse>> listParticipants(
            @CurrentUser UserIdentity activeUser,
            @PathVariable Long id
    ) {
        return ResponseEntity.ok(liveConnectionService.listParticipants(activeUser.id(), id));
    }
}
