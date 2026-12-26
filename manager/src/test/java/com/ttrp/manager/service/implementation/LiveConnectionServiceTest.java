package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.liveConnection.LiveConnectionMemberResponse;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.mapper.LiveConnectionMapper;
import com.ttrp.manager.repository.LiveConnectionInviteRepository;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.LiveConnectionRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.repository.CharacterRepository;
import com.ttrp.manager.repository.MonsterRepository;
import com.ttrp.manager.repository.map.MapRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveConnectionServiceTest {

    private static final Long GM = 1L;
    private static final Long PLAYER = 2L;
    private static final Long OFFLINE_PLAYER = 3L;
    private static final Long LC = 10L;

    @Mock
    private LiveConnectionRepository liveConnectionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private LiveConnectionMemberRepository liveConnectionMemberRepository;
    @Mock
    private LiveConnectionInviteRepository liveConnectionInviteRepository;
    @Mock
    private LiveConnectionMapper liveConnectionMapper;
    @Mock
    private PresenceService presenceService;
    @Mock
    private LiveConnectionSessionService liveConnectionSessionService;
    @Mock
    private MapRepository mapRepository;
    @Mock
    private CharacterRepository characterRepository;
    @Mock
    private MonsterRepository monsterRepository;
    @Mock
    private ObjectMapper objectMapper;

    private LiveConnectionService service;

    @BeforeEach
    void setUp() {
        service = new LiveConnectionService(liveConnectionRepository, userRepository, liveConnectionMemberRepository,
                liveConnectionInviteRepository, liveConnectionMapper, presenceService, liveConnectionSessionService,
                mapRepository, characterRepository, monsterRepository, objectMapper);
    }

    private static LiveConnectionMember member(Long userId, String username, LiveConnectionRole role) {
        User user = new User();
        user.setId(userId);
        user.setUsername(username);
        return LiveConnectionMember.builder().user(user).role(role).build();
    }

    @Test
    void listParticipants_returnsOnlyMembersWhoJoined() {
        LiveConnectionMember gm = member(GM, "gm", LiveConnectionRole.GAME_MASTER);
        LiveConnectionMember player = member(PLAYER, "test1", LiveConnectionRole.PLAYER);
        LiveConnectionMember offline = member(OFFLINE_PLAYER, "away", LiveConnectionRole.PLAYER);
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(LC, PLAYER)).thenReturn(true);
        when(liveConnectionSessionService.participantIds(LC)).thenReturn(Set.of(GM, PLAYER));
        when(liveConnectionMemberRepository.findAllByLiveConnectionId(LC)).thenReturn(List.of(gm, player, offline));
        when(liveConnectionMapper.toMemberResponse(gm))
                .thenReturn(new LiveConnectionMemberResponse(GM, "gm", LiveConnectionRole.GAME_MASTER));
        when(liveConnectionMapper.toMemberResponse(player))
                .thenReturn(new LiveConnectionMemberResponse(PLAYER, "test1", LiveConnectionRole.PLAYER));

        List<LiveConnectionMemberResponse> result = service.listParticipants(PLAYER, LC);

        assertThat(result).extracting(LiveConnectionMemberResponse::username).containsExactly("gm", "test1");
        verify(liveConnectionMapper, never()).toMemberResponse(offline);
    }

    @Test
    void listParticipants_nobodyJoined_returnsEmptyWithoutLoadingMembers() {
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(LC, PLAYER)).thenReturn(true);
        when(liveConnectionSessionService.participantIds(LC)).thenReturn(Set.of());

        assertThat(service.listParticipants(PLAYER, LC)).isEmpty();
        verify(liveConnectionMemberRepository, never()).findAllByLiveConnectionId(anyLong());
    }

    @Test
    void listParticipants_notAMember_isNotFound() {
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(LC, PLAYER)).thenReturn(false);

        Throwable thrown = catchThrowable(() -> service.listParticipants(PLAYER, LC));

        assertThat(thrown).isInstanceOf(LiveConnectionException.class);
        assertThat(((LiveConnectionException) thrown).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(liveConnectionSessionService, never()).participantIds(anyLong());
    }

    @Test
    void deleteLiveConnection_gameMaster_deletesChildrenFirstThenClosesSession() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(LC, GM))
                .thenReturn(Optional.of(member(GM, "gm", LiveConnectionRole.GAME_MASTER)));

        service.deleteLiveConnection(GM, LC);

        InOrder order = inOrder(liveConnectionInviteRepository, liveConnectionMemberRepository,
                liveConnectionRepository, liveConnectionSessionService);
        order.verify(liveConnectionInviteRepository).deleteAllByLiveConnectionId(LC);
        order.verify(liveConnectionMemberRepository).deleteAllByLiveConnectionId(LC);
        order.verify(liveConnectionRepository).deleteById(LC);
        order.verify(liveConnectionSessionService).close(LC);
    }

    @Test
    void deleteLiveConnection_player_isForbiddenAndDeletesNothing() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(LC, PLAYER))
                .thenReturn(Optional.of(member(PLAYER, "test1", LiveConnectionRole.PLAYER)));

        Throwable thrown = catchThrowable(() -> service.deleteLiveConnection(PLAYER, LC));

        assertThat(thrown).isInstanceOf(LiveConnectionException.class);
        assertThat(((LiveConnectionException) thrown).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        verify(liveConnectionRepository, never()).deleteById(anyLong());
        verify(liveConnectionSessionService, never()).close(anyLong());
    }

    @Test
    void deleteLiveConnection_notAMember_isNotFound() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(LC, PLAYER)).thenReturn(Optional.empty());

        Throwable thrown = catchThrowable(() -> service.deleteLiveConnection(PLAYER, LC));

        assertThat(thrown).isInstanceOf(LiveConnectionException.class);
        assertThat(((LiveConnectionException) thrown).getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        verify(liveConnectionRepository, never()).deleteById(anyLong());
    }
}
