package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.chat.ChatMessage;
import com.ttrp.manager.dto.socket.LiveConnectionEvent;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.state.LiveConnectionStateStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveConnectionSessionServiceTest {

    private static final Long GM = 1L;
    private static final Long PLAYER = 2L;
    private static final Long LC = 10L;
    private static final Long OTHER_LC = 20L;

    @Mock
    private LiveConnectionMemberRepository liveConnectionMemberRepository;

    @Mock
    private PresenceService presenceService;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private LiveConnectionStateStore stateStore;

    private LiveConnectionSessionService sessions;

    @BeforeEach
    void setUp() {
        sessions = new LiveConnectionSessionService(stateStore, liveConnectionMemberRepository, presenceService, messagingTemplate);
        lenient().when(presenceService.hasOpenSession(anyLong())).thenReturn(true);
    }

    private void member(Long liveConnectionId, Long userId, LiveConnectionRole role) {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(liveConnectionId, userId))
                .thenReturn(Optional.of(LiveConnectionMember.builder().role(role).build()));
    }

    private static void assertStatus(Throwable thrown, HttpStatus status) {
        assertThat(thrown).isInstanceOf(LiveConnectionException.class);
        assertThat(((LiveConnectionException) thrown).getStatus()).isEqualTo(status);
    }

    private void verifyBroadcast(Long liveConnectionId, LiveConnectionEvent.Type type, Long userId) {
        verify(messagingTemplate).convertAndSend(
                LiveConnectionSessionService.TOPIC_PREFIX + liveConnectionId,
                new LiveConnectionEvent(type, userId, null));
    }

    @Test
    void join_gameMaster_goesLiveAndInGame() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);

        sessions.join(GM, LC);

        assertThat(sessions.isLive(LC)).isTrue();
        verify(presenceService).setStatus(GM, PlayerStatus.IN_GAME);
        verifyBroadcast(LC, LiveConnectionEvent.Type.JOINED, GM);
    }

    @Test
    void join_notAMember_isNotFound() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(LC, PLAYER)).thenReturn(Optional.empty());

        Throwable thrown = catchThrowable(() -> sessions.join(PLAYER, LC));

        assertStatus(thrown, HttpStatus.NOT_FOUND);
        verify(presenceService, never()).setStatus(eq(PLAYER), any());
    }

    @Test
    void join_withoutOpenSocket_isConflict() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        when(presenceService.hasOpenSession(GM)).thenReturn(false);

        Throwable thrown = catchThrowable(() -> sessions.join(GM, LC));

        assertStatus(thrown, HttpStatus.CONFLICT);
        assertThat(sessions.isLive(LC)).isFalse();
    }

    @Test
    void join_playerWhileGameMasterAway_isConflict() {
        member(LC, PLAYER, LiveConnectionRole.PLAYER);

        Throwable thrown = catchThrowable(() -> sessions.join(PLAYER, LC));

        assertStatus(thrown, HttpStatus.CONFLICT);
        assertThat(thrown).hasMessage("The game master is not connected");
    }

    @Test
    void join_playerWhileLive_goesInGame() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        member(LC, PLAYER, LiveConnectionRole.PLAYER);
        sessions.join(GM, LC);

        sessions.join(PLAYER, LC);

        verify(presenceService).setStatus(PLAYER, PlayerStatus.IN_GAME);
        verifyBroadcast(LC, LiveConnectionEvent.Type.JOINED, PLAYER);
    }

    @Test
    void join_sameLiveConnectionTwice_isNoOp() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);

        sessions.join(GM, LC);
        sessions.join(GM, LC);

        verify(presenceService, times(1)).setStatus(GM, PlayerStatus.IN_GAME);
    }

    @Test
    void join_anotherLiveConnection_leavesTheFirstWithoutFlickeringOnline() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        member(OTHER_LC, GM, LiveConnectionRole.GAME_MASTER);
        sessions.join(GM, LC);

        sessions.join(GM, OTHER_LC);

        assertThat(sessions.isLive(LC)).isFalse();
        assertThat(sessions.isLive(OTHER_LC)).isTrue();
        verifyBroadcast(LC, LiveConnectionEvent.Type.ENDED, null);
        verify(presenceService, never()).setStatus(GM, PlayerStatus.ONLINE);
        verify(presenceService, times(2)).setStatus(GM, PlayerStatus.IN_GAME);
    }

    @Test
    void leave_player_goesBackOnlineAndStaysLive() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        member(LC, PLAYER, LiveConnectionRole.PLAYER);
        sessions.join(GM, LC);
        sessions.join(PLAYER, LC);

        sessions.leave(PLAYER, LC);

        verify(presenceService).setStatus(PLAYER, PlayerStatus.ONLINE);
        verifyBroadcast(LC, LiveConnectionEvent.Type.LEFT, PLAYER);
        assertThat(sessions.isLive(LC)).isTrue();
    }

    @Test
    void leave_gameMaster_endsItForEveryone() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        member(LC, PLAYER, LiveConnectionRole.PLAYER);
        sessions.join(GM, LC);
        sessions.join(PLAYER, LC);

        sessions.leave(GM, LC);

        assertThat(sessions.isLive(LC)).isFalse();
        verify(presenceService).setStatus(GM, PlayerStatus.ONLINE);
        verify(presenceService).setStatus(PLAYER, PlayerStatus.ONLINE);
        verifyBroadcast(LC, LiveConnectionEvent.Type.ENDED, null);

        // the player was kicked out with it
        Throwable thrown = catchThrowable(() -> sessions.leave(PLAYER, LC));
        assertStatus(thrown, HttpStatus.CONFLICT);
    }

    @Test
    void leave_notJoined_isConflict() {
        Throwable thrown = catchThrowable(() -> sessions.leave(PLAYER, LC));

        assertStatus(thrown, HttpStatus.CONFLICT);
    }

    @Test
    void leaveCurrent_gameMasterDisconnects_goesOfflineAndEnds() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        sessions.join(GM, LC);
        when(presenceService.hasOpenSession(GM)).thenReturn(false); // last tab just closed

        assertThat(sessions.leaveCurrent(GM)).isTrue();

        verify(presenceService).setStatus(GM, PlayerStatus.OFFLINE);
        assertThat(sessions.isLive(LC)).isFalse();
    }

    @Test
    void leaveCurrent_notInAnything_returnsFalse() {
        assertThat(sessions.leaveCurrent(PLAYER)).isFalse();
    }

    @Test
    void chat_joined_broadcastsWithServerSideSender() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        sessions.join(GM, LC);

        sessions.chat(GM, "gm", LC, "roll initiative");

        ArgumentCaptor<LiveConnectionEvent> event = ArgumentCaptor.forClass(LiveConnectionEvent.class);
        verify(messagingTemplate, times(2)).convertAndSend(eq(LiveConnectionSessionService.TOPIC_PREFIX + LC), event.capture());
        LiveConnectionEvent chat = event.getAllValues().get(1);
        assertThat(chat.type()).isEqualTo(LiveConnectionEvent.Type.CHAT);
        assertThat(chat.userId()).isEqualTo(GM);
        assertThat(((ChatMessage) chat.payload()).sender()).isEqualTo("gm");
        assertThat(((ChatMessage) chat.payload()).content()).isEqualTo("roll initiative");
    }

    @Test
    void chat_notJoined_isForbidden() {
        Throwable thrown = catchThrowable(() -> sessions.chat(PLAYER, "p", LC, "hi"));

        assertStatus(thrown, HttpStatus.FORBIDDEN);
    }

    @Test
    void chat_blank_isBadRequest() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        sessions.join(GM, LC);

        assertThatThrownBy(() -> sessions.chat(GM, "gm", LC, "   "))
                .isInstanceOf(LiveConnectionException.class)
                .hasMessage("Message can't be empty");
    }

    @Test
    void participantIds_tracksJoinAndLeave() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        member(LC, PLAYER, LiveConnectionRole.PLAYER);

        assertThat(sessions.participantIds(LC)).isEmpty();

        sessions.join(GM, LC);
        sessions.join(PLAYER, LC);
        assertThat(sessions.participantIds(LC)).containsExactlyInAnyOrder(GM, PLAYER);

        sessions.leave(PLAYER, LC);
        assertThat(sessions.participantIds(LC)).containsExactly(GM);
    }

    @Test
    void close_liveSession_endsItForEveryone() {
        member(LC, GM, LiveConnectionRole.GAME_MASTER);
        member(LC, PLAYER, LiveConnectionRole.PLAYER);
        sessions.join(GM, LC);
        sessions.join(PLAYER, LC);

        sessions.close(LC);

        assertThat(sessions.isLive(LC)).isFalse();
        assertThat(sessions.participantIds(LC)).isEmpty();
        verify(presenceService).setStatus(GM, PlayerStatus.ONLINE);
        verify(presenceService).setStatus(PLAYER, PlayerStatus.ONLINE);
        verifyBroadcast(LC, LiveConnectionEvent.Type.ENDED, null);
    }

    @Test
    void close_notLive_doesNothing() {
        sessions.close(LC);

        verify(messagingTemplate, never()).convertAndSend(any(String.class), any(Object.class));
    }
}
