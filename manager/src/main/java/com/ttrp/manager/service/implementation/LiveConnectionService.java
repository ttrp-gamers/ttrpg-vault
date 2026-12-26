package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.liveConnection.CreateLiveConnectionRequest;
import com.ttrp.manager.dto.liveConnection.LiveConnectionMemberResponse;
import com.ttrp.manager.dto.liveConnection.LobbyMapObject;
import com.ttrp.manager.dto.liveConnection.LobbyMapState;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.entity.Character;
import com.ttrp.manager.entity.LiveConnection;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.Monster;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.entity.map.Map;
import com.ttrp.manager.entity.map.MapObject;
import com.ttrp.manager.repository.CharacterRepository;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.mapper.LiveConnectionMapper;
import com.ttrp.manager.repository.LiveConnectionInviteRepository;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.LiveConnectionRepository;
import com.ttrp.manager.repository.MonsterRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.repository.map.MapRepository;
import com.ttrp.manager.service.declaration.ILiveConnectionService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class LiveConnectionService implements ILiveConnectionService {
    private final LiveConnectionRepository liveConnectionRepository;
    private final UserRepository userRepository;
    private final LiveConnectionMemberRepository liveConnectionMemberRepository;
    private final LiveConnectionInviteRepository liveConnectionInviteRepository;
    private final LiveConnectionMapper liveConnectionMapper;
    private final PresenceService presenceService;
    private final LiveConnectionSessionService liveConnectionSessionService;
    private final MapRepository mapRepository;
    private final CharacterRepository characterRepository;
    private final MonsterRepository monsterRepository;
    private final ObjectMapper objectMapper;

    @Override
    @Transactional
    public LiveConnectionResponse createLiveConnection(Long userId, CreateLiveConnectionRequest request) {
        User currentUser = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        LiveConnection liveConnection = liveConnectionRepository.save(LiveConnection.builder()
                .name(request.name())
                .liveConnectionOwner(currentUser)
                .build());

        // The owner is also a member, so membership checks never need an owner special case.
        LiveConnectionMember ownerMembership = liveConnectionMemberRepository.save(LiveConnectionMember.builder()
                .liveConnection(liveConnection)
                .user(currentUser)
                .role(LiveConnectionRole.GAME_MASTER)
                .build());

        if (presenceService.hasOpenSession(userId)) {
            liveConnectionSessionService.join(userId, liveConnection.getId());
        }

        return liveConnectionMapper.toLiveConnectionResponse(
                ownerMembership, liveConnectionSessionService.isLive(liveConnection.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<LiveConnectionResponse> listLiveConnections(Long userId) {
        return liveConnectionMemberRepository.findAllByUserId(userId).stream()
                .map(member -> liveConnectionMapper.toLiveConnectionResponse(
                        member, liveConnectionSessionService.isLive(member.getLiveConnection().getId())))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public LobbyMapState getLobbyMapState(Long userId, Long liveConnectionId) {
        LiveConnection connection = getConnectionForMember(userId, liveConnectionId);
        return readMapState(connection);
    }

    @Override
    @Transactional
    public LobbyMapState selectLobbyMap(Long userId, Long liveConnectionId, Long mapId) {
        LiveConnectionMember membership = getMembership(userId, liveConnectionId);
        if (membership.getRole() != LiveConnectionRole.GAME_MASTER) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the game master can select the lobby map.");
        }

        Map map = mapRepository.findByIdAndOwnerId(mapId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Map not found."));
        LiveConnection connection = lockConnection(liveConnectionId);
        connection.setSelectedMap(map);
        LobbyMapState state = mapStateFromMap(map);
        writeMapState(connection, state);
        liveConnectionRepository.save(connection);
        liveConnectionSessionService.publishMapState(liveConnectionId, userId, state);
        return state;
    }

    @Override
    @Transactional
    public LobbyMapState saveLobbyMapState(Long userId, Long liveConnectionId, LobbyMapState requestedState) {
        LiveConnectionMember membership = getMembership(userId, liveConnectionId);
        LiveConnection connection = lockConnection(liveConnectionId);
        LobbyMapState currentState = readMapState(connection);
        if (currentState == null || requestedState == null || !Objects.equals(currentState.mapId(), requestedState.mapId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "The game master has not selected a map.");
        }

        LobbyMapState normalized = membership.getRole() == LiveConnectionRole.GAME_MASTER
                ? normalizeHostState(userId, requestedState, currentState)
                : normalizePlayerState(userId, requestedState, currentState);
        writeMapState(connection, normalized);
        liveConnectionRepository.save(connection);
        liveConnectionSessionService.publishMapState(liveConnectionId, userId, normalized);
        return normalized;
    }

    private LiveConnection getConnectionForMember(Long userId, Long liveConnectionId) {
        return getMembership(userId, liveConnectionId).getLiveConnection();
    }

    private LiveConnection lockConnection(Long liveConnectionId) {
        return liveConnectionRepository.findByIdForUpdate(liveConnectionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Live connection not found."));
    }

    private LiveConnectionMember getMembership(Long userId, Long liveConnectionId) {
        return liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(liveConnectionId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Live connection not found."));
    }

    private LobbyMapState mapStateFromMap(Map map) {
        List<LobbyMapObject> objects = new ArrayList<>();
        for (MapObject object : map.getObjects()) {
            objects.add(new LobbyMapObject(
                    "asset-" + object.getId(),
                    object.getAsset().getId(),
                    object.getAsset().getName(),
                    object.getAsset().getAssetPath(),
                    null,
                    null,
                    null,
                    null,
                    object.getGridX(),
                    object.getGridY(),
                    object.getWidthInCells(),
                    object.getHeightInCells(),
                    object.getRotation(),
                    object.getZIndex()
            ));
        }
        return new LobbyMapState(
                map.getId(),
                map.getName(),
                map.getBackgroundPath(),
                map.getColumns(),
                map.getRows(),
                map.getGridSize(),
                objects
        );
    }

    private LobbyMapState normalizeHostState(Long userId, LobbyMapState requested, LobbyMapState current) {
        validateMapDimensions(requested, current);
        List<LobbyMapObject> objects = requested.objects() == null ? List.of() : requested.objects();
        java.util.Map<String, LobbyMapObject> oldById = indexObjects(current.objects());
        java.util.Map<String, LobbyMapObject> newById = indexObjects(objects);
        List<LobbyMapObject> normalized = new ArrayList<>();
        for (LobbyMapObject object : newById.values()) {
            LobbyMapObject oldObject = oldById.get(object.instanceId());
            if (oldObject == null) {
                if (object.tokenType() == null) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only saved tokens can be added to the lobby map.");
                }
                normalized.add(normalizeOwnedToken(object, userId, true));
            } else if (oldObject.tokenType() == null) {
                if (object.tokenType() != null || !Objects.equals(oldObject.assetId(), object.assetId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Map asset identity cannot be changed.");
                }
                normalized.add(withPosition(oldObject, object));
            } else if (Objects.equals(oldObject.ownerUserId(), userId)) {
                normalized.add(normalizeOwnedToken(object, userId, true));
            } else {
                if (!Objects.equals(oldObject.tokenType(), object.tokenType())
                        || !Objects.equals(oldObject.tokenId(), object.tokenId())
                        || !Objects.equals(oldObject.ownerUserId(), object.ownerUserId())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Token ownership cannot be changed.");
                }
                if (!sameTokenPosition(oldObject, object)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only move tokens that you own.");
                }
                normalized.add(withPosition(oldObject, object));
            }
        }
        for (LobbyMapObject oldObject : oldById.values()) {
            if (oldObject.tokenType() != null && !Objects.equals(oldObject.ownerUserId(), userId)
                    && !newById.containsKey(oldObject.instanceId())) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only remove tokens that you own.");
            }
        }
        return new LobbyMapState(current.mapId(), current.name(), current.backgroundPath(),
                current.columns(), current.rows(), current.gridSize(), normalized);
    }

    private LobbyMapState normalizePlayerState(Long userId, LobbyMapState requested, LobbyMapState current) {
        validateMapDimensions(requested, current);
        java.util.Map<String, LobbyMapObject> oldById = indexObjects(current.objects());
        java.util.Map<String, LobbyMapObject> newById = indexObjects(requested.objects());
        List<LobbyMapObject> normalized = new ArrayList<>();

        for (LobbyMapObject oldObject : oldById.values()) {
            boolean isOwnedCharacter = "CHARACTER".equals(oldObject.tokenType())
                    && Objects.equals(oldObject.ownerUserId(), userId);
            LobbyMapObject replacement = newById.get(oldObject.instanceId());
            if (!isOwnedCharacter) {
                if (!Objects.equals(oldObject, replacement)) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You can only move your own character tokens.");
                }
                normalized.add(oldObject);
            } else if (replacement != null) {
                normalized.add(normalizeOwnedToken(replacement, userId, false));
            }
        }

        for (LobbyMapObject object : newById.values()) {
            if (!oldById.containsKey(object.instanceId())) {
                if (!"CHARACTER".equals(object.tokenType())) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Players can only add their own character tokens.");
                }
                normalized.add(normalizeOwnedToken(object, userId, false));
            }
        }
        return new LobbyMapState(current.mapId(), current.name(), current.backgroundPath(),
                current.columns(), current.rows(), current.gridSize(), normalized);
    }

    private LobbyMapObject normalizeOwnedToken(LobbyMapObject object, Long userId, boolean isGameMaster) {
        if (object.instanceId() == null || object.tokenId() == null
                || !Objects.equals(object.ownerUserId(), userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Token ownership could not be verified.");
        }
        String name;
        String tokenUrl;
        if ("CHARACTER".equals(object.tokenType())) {
            Character character = characterRepository.findByIdAndUserId(object.tokenId(), userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Character token not owned by current user."));
            name = character.getName();
            tokenUrl = character.getTokenUrl();
        } else if ("MONSTER".equals(object.tokenType()) && isGameMaster) {
            Monster monster = monsterRepository.findByIdAndUserId(object.tokenId(), userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Monster token not owned by the game master."));
            name = monster.getName();
            tokenUrl = monster.getTokenUrl();
        } else {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "This token type cannot be placed by this user.");
        }
        if (tokenUrl == null || tokenUrl.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The saved sheet has no token image.");
        }
        return new LobbyMapObject(object.instanceId(), null, name, null, object.tokenType(), object.tokenId(),
                userId, tokenUrl, object.gridX(), object.gridY(), object.widthInCells(), object.heightInCells(),
                object.rotation(), object.zIndex());
    }

    private LobbyMapObject withPosition(LobbyMapObject original, LobbyMapObject submitted) {
        return new LobbyMapObject(
                original.instanceId(), original.assetId(), original.name(), original.assetPath(),
                original.tokenType(), original.tokenId(), original.ownerUserId(), original.tokenUrl(),
                submitted.gridX(), submitted.gridY(), submitted.widthInCells(), submitted.heightInCells(),
                submitted.rotation(), submitted.zIndex()
        );
    }

    private boolean sameTokenPosition(LobbyMapObject first, LobbyMapObject second) {
        return second != null
                && Objects.equals(first.gridX(), second.gridX())
                && Objects.equals(first.gridY(), second.gridY())
                && Objects.equals(first.widthInCells(), second.widthInCells())
                && Objects.equals(first.heightInCells(), second.heightInCells())
                && Objects.equals(first.rotation(), second.rotation());
    }

    private void validateMapDimensions(LobbyMapState requested, LobbyMapState current) {
        if (requested == null || !Objects.equals(requested.mapId(), current.mapId())
                || !Objects.equals(requested.name(), current.name())
                || !Objects.equals(requested.backgroundPath(), current.backgroundPath())
                || !Objects.equals(requested.columns(), current.columns())
                || !Objects.equals(requested.rows(), current.rows())
                || !Objects.equals(requested.gridSize(), current.gridSize())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Lobby map metadata cannot be changed.");
        }
    }

    private java.util.Map<String, LobbyMapObject> indexObjects(List<LobbyMapObject> objects) {
        java.util.Map<String, LobbyMapObject> indexed = new HashMap<>();
        if (objects == null) return indexed;
        for (LobbyMapObject object : objects) {
            if (object.instanceId() == null || indexed.putIfAbsent(object.instanceId(), object) != null) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Map object identifiers must be unique.");
            }
        }
        return indexed;
    }

    private LobbyMapState readMapState(LiveConnection connection) {
        if (connection.getMapState() == null || connection.getMapState().isBlank()) return null;
        try {
            return objectMapper.readValue(connection.getMapState(), new TypeReference<>() {});
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Stored lobby map state is invalid.", error);
        }
    }

    private void writeMapState(LiveConnection connection, LobbyMapState state) {
        try {
            connection.setMapState(objectMapper.writeValueAsString(state));
        } catch (JsonProcessingException error) {
            throw new IllegalStateException("Could not serialize lobby map state.", error);
        }
    }

    // Who is in the live connection right now (joined over the socket), not every member.
    @Override
    @Transactional(readOnly = true)
    public List<LiveConnectionMemberResponse> listParticipants(Long userId, Long liveConnectionId) {
        if (!liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(liveConnectionId, userId)) {
            // same answer as a missing one, so non-members can't probe which ids exist
            throw new LiveConnectionException(HttpStatus.NOT_FOUND, "Live connection not found");
        }

        Set<Long> participantIds = liveConnectionSessionService.participantIds(liveConnectionId);
        if (participantIds.isEmpty()) {
            return List.of();
        }

        return liveConnectionMemberRepository.findAllByLiveConnectionId(liveConnectionId).stream()
                .filter(member -> participantIds.contains(member.getUser().getId()))
                .map(liveConnectionMapper::toMemberResponse)
                .toList();
    }

    @Override
    @Transactional
    public void deleteLiveConnection(Long userId, Long liveConnectionId) {
        LiveConnectionMember membership = liveConnectionMemberRepository
                .findByLiveConnectionIdAndUserId(liveConnectionId, userId)
                // same answer as a missing one, so non-members can't probe which ids exist
                .orElseThrow(() -> new LiveConnectionException(HttpStatus.NOT_FOUND, "Live connection not found"));

        if (membership.getRole() != LiveConnectionRole.GAME_MASTER) {
            throw new LiveConnectionException(HttpStatus.FORBIDDEN, "Only the game master can delete this live connection");
        }

        // invites and members point at the live connection and the FKs don't cascade, so they go first
        liveConnectionInviteRepository.deleteAllByLiveConnectionId(liveConnectionId);
        liveConnectionMemberRepository.deleteAllByLiveConnectionId(liveConnectionId);
        liveConnectionRepository.deleteById(liveConnectionId);

        // only once the deletes went through: kick everyone out of the running session
        liveConnectionSessionService.close(liveConnectionId);
    }
}
