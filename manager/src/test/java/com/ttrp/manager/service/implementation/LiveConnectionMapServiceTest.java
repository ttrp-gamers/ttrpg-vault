package com.ttrp.manager.service.implementation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ttrp.manager.dto.liveConnection.LobbyMapObject;
import com.ttrp.manager.dto.liveConnection.LobbyMapState;
import com.ttrp.manager.entity.Character;
import com.ttrp.manager.entity.LiveConnection;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.Monster;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.mapper.LiveConnectionMapper;
import com.ttrp.manager.repository.CharacterRepository;
import com.ttrp.manager.repository.LiveConnectionInviteRepository;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.LiveConnectionRepository;
import com.ttrp.manager.repository.MonsterRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.repository.map.MapRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveConnectionMapServiceTest {

    @Mock private LiveConnectionRepository liveConnectionRepository;
    @Mock private UserRepository userRepository;
    @Mock private LiveConnectionMemberRepository liveConnectionMemberRepository;
    @Mock private LiveConnectionInviteRepository liveConnectionInviteRepository;
    @Mock private LiveConnectionMapper liveConnectionMapper;
    @Mock private PresenceService presenceService;
    @Mock private LiveConnectionSessionService liveConnectionSessionService;
    @Mock private MapRepository mapRepository;
    @Mock private CharacterRepository characterRepository;
    @Mock private MonsterRepository monsterRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private LiveConnectionService service;

    @BeforeEach
    void setUp() {
        service = new LiveConnectionService(
                liveConnectionRepository,
                userRepository,
                liveConnectionMemberRepository,
                liveConnectionInviteRepository,
                liveConnectionMapper,
                presenceService,
                liveConnectionSessionService,
                mapRepository,
                characterRepository,
                monsterRepository,
                objectMapper
        );
    }

    @Test
    void deleteLiveConnection_removesDependentRowsAndEndsSession() {
        LiveConnection connection = LiveConnection.builder().id(20L).build();
        LiveConnectionMember membership = LiveConnectionMember.builder()
                .liveConnection(connection)
                .role(LiveConnectionRole.GAME_MASTER)
                .build();
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(20L, 2L))
                .thenReturn(Optional.of(membership));

        service.deleteLiveConnection(2L, 20L);

        verify(liveConnectionInviteRepository).deleteAllByLiveConnectionId(20L);
        verify(liveConnectionMemberRepository).deleteAllByLiveConnectionId(20L);
        verify(liveConnectionRepository).deleteById(20L);
        verify(liveConnectionSessionService).close(20L);
    }

    @Test
    void deleteLiveConnection_rejectsPlayers() {
        LiveConnection connection = LiveConnection.builder().id(20L).build();
        LiveConnectionMember membership = LiveConnectionMember.builder()
                .liveConnection(connection)
                .role(LiveConnectionRole.PLAYER)
                .build();
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(20L, 2L))
                .thenReturn(Optional.of(membership));

        assertThatThrownBy(() -> service.deleteLiveConnection(2L, 20L))
                .isInstanceOfSatisfying(LiveConnectionException.class, error ->
                        assertThat(error.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(liveConnectionInviteRepository, never()).deleteAllByLiveConnectionId(20L);
        verify(liveConnectionRepository, never()).delete(any(LiveConnection.class));
        verify(liveConnectionRepository, never()).deleteById(20L);
        verify(liveConnectionSessionService, never()).close(20L);
    }

    @Test
    void saveLobbyMapState_playerCannotMoveAnotherPlayersCharacter() throws Exception {
        LobbyMapObject anotherPlayersToken = new LobbyMapObject(
                "character-token-1", null, "Other", null, "CHARACTER", 1L, 3L,
                "/files/tokens/other.png", 1, 2, 1, 1, 0.0, 0
        );
        LobbyMapState current = mapState(List.of(anotherPlayersToken));
        LiveConnection connection = connectionWithState(current);
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(20L, 2L))
                .thenReturn(Optional.of(membership(connection, LiveConnectionRole.PLAYER)));
        when(liveConnectionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(connection));

        LobbyMapObject movedToken = new LobbyMapObject(
                "character-token-1", null, "Other", null, "CHARACTER", 1L, 3L,
                "/files/tokens/other.png", 5, 2, 1, 1, 0.0, 0
        );

        assertThatThrownBy(() -> service.saveLobbyMapState(2L, 20L, mapState(List.of(movedToken))))
                .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
        verify(liveConnectionRepository, never()).save(any(LiveConnection.class));
    }

    @Test
    void saveLobbyMapState_gameMasterCannotMovePlayerCharacter() throws Exception {
        LobbyMapObject playersToken = new LobbyMapObject(
                "character-token-1", null, "Player", null, "CHARACTER", 1L, 2L,
                "/files/tokens/player.png", 1, 2, 1, 1, 0.0, 0
        );
        LiveConnection connection = connectionWithState(mapState(List.of(playersToken)));
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(membership(connection, LiveConnectionRole.GAME_MASTER)));
        when(liveConnectionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(connection));

        LobbyMapObject movedToken = new LobbyMapObject(
                "character-token-1", null, "Player", null, "CHARACTER", 1L, 2L,
                "/files/tokens/player.png", 5, 2, 1, 1, 0.0, 0
        );

        assertThatThrownBy(() -> service.saveLobbyMapState(1L, 20L, mapState(List.of(movedToken))))
                .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void saveLobbyMapState_playerCanAddOwnCharacterAndServerResolvesTokenData() throws Exception {
        LiveConnection connection = connectionWithState(mapState(List.of()));
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(20L, 2L))
                .thenReturn(Optional.of(membership(connection, LiveConnectionRole.PLAYER)));
        when(liveConnectionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(connection));
        when(characterRepository.findByIdAndUserId(11L, 2L)).thenReturn(Optional.of(
                Character.builder().id(11L).name("Hero").tokenUrl("/files/tokens/hero.png").build()
        ));

        LobbyMapObject submitted = new LobbyMapObject(
                "new-token-1", null, "Forged name", null, "CHARACTER", 11L, 2L,
                "/files/tokens/forged.png", 4, 3, 1, 1, 0.0, 0
        );
        LobbyMapState result = service.saveLobbyMapState(2L, 20L, mapState(List.of(submitted)));

        assertThat(result.objects()).containsExactly(new LobbyMapObject(
                "new-token-1", null, "Hero", null, "CHARACTER", 11L, 2L,
                "/files/tokens/hero.png", 4, 3, 1, 1, 0.0, 0
        ));
        verify(liveConnectionRepository).save(connection);
        verify(liveConnectionSessionService).publishMapState(20L, 2L, result);
    }

    @Test
    void saveLobbyMapState_gameMasterCanAddOwnedMonster() throws Exception {
        LiveConnection connection = connectionWithState(mapState(List.of()));
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(20L, 1L))
                .thenReturn(Optional.of(membership(connection, LiveConnectionRole.GAME_MASTER)));
        when(liveConnectionRepository.findByIdForUpdate(20L)).thenReturn(Optional.of(connection));
        when(monsterRepository.findByIdAndUserId(22L, 1L)).thenReturn(Optional.of(
                Monster.builder().id(22L).name("Goblin").tokenUrl("/files/tokens/goblin.png").build()
        ));

        LobbyMapObject monster = new LobbyMapObject(
                "monster-token-22", null, "Goblin", null, "MONSTER", 22L, 1L,
                "/files/tokens/goblin.png", 2, 4, 1, 1, 0.0, 0
        );
        LobbyMapState result = service.saveLobbyMapState(1L, 20L, mapState(List.of(monster)));

        assertThat(result.objects()).hasSize(1);
        assertThat(result.objects().get(0).tokenType()).isEqualTo("MONSTER");
        assertThat(result.objects().get(0).ownerUserId()).isEqualTo(1L);
    }

    private LiveConnection connectionWithState(LobbyMapState state) throws Exception {
        return LiveConnection.builder()
                .id(20L)
                .name("test lobby")
                .mapState(objectMapper.writeValueAsString(state))
                .build();
    }

    private LiveConnectionMember membership(LiveConnection connection, LiveConnectionRole role) {
        return LiveConnectionMember.builder()
                .liveConnection(connection)
                .role(role)
                .build();
    }

    private LobbyMapState mapState(List<LobbyMapObject> objects) {
        return new LobbyMapState(7L, "Test map", "/files/maps/test.png", 32, 18, 40, objects);
    }
}
