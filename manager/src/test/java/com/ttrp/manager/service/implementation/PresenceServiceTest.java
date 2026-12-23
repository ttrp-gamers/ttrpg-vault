package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.socket.PresenceUpdate;
import com.ttrp.manager.dto.user.ProfileResponse;
import com.ttrp.manager.entity.type.AccountStatus;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.repository.FriendshipRepository;
import com.ttrp.manager.state.PresenceSessionStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PresenceServiceTest {

    @Mock
    private UserService userService;

    @Mock
    private FriendshipRepository friendshipRepository;

    @Mock
    private SimpMessagingTemplate messagingTemplate;

    @Mock
    private PresenceSessionStore sessionStore;

    private PresenceService presenceService;

    @BeforeEach
    void setUp() {
        presenceService = new PresenceService(userService, friendshipRepository, messagingTemplate, sessionStore);
    }

    @Test
    void addSession_onlyFirstTabCountsAsFirst() {
        assertThat(presenceService.addSession(1L, "tab-a")).isTrue();
        assertThat(presenceService.addSession(1L, "tab-b")).isFalse();
        assertThat(presenceService.hasOpenSession(1L)).isTrue();
    }

    @Test
    void removeSession_onlyLastTabCountsAsLast() {
        presenceService.addSession(1L, "tab-a");
        presenceService.addSession(1L, "tab-b");

        assertThat(presenceService.removeSession(1L, "tab-a")).isFalse();
        assertThat(presenceService.hasOpenSession(1L)).isTrue();

        assertThat(presenceService.removeSession(1L, "tab-b")).isTrue();
        assertThat(presenceService.hasOpenSession(1L)).isFalse();
    }

    @Test
    void removeSession_twiceForSameSession_isOnlyLastOnce() {
        presenceService.addSession(1L, "tab-a");

        assertThat(presenceService.removeSession(1L, "tab-a")).isTrue();
        assertThat(presenceService.removeSession(1L, "tab-a")).isFalse();
    }

    @Test
    void removeSession_unknownSession_keepsOthersOpen() {
        presenceService.addSession(1L, "tab-a");

        assertThat(presenceService.removeSession(1L, "tab-unknown")).isFalse();
        assertThat(presenceService.hasOpenSession(1L)).isTrue();
    }

    @Test
    void setStatus_persistsAndPushesToEveryFriend() {
        ProfileResponse profile = new ProfileResponse(1L, "gm", "gm@test.com", null, null, PlayerStatus.ONLINE, AccountStatus.ACTIVE);
        when(userService.updatePlayerStatus(1L, PlayerStatus.ONLINE)).thenReturn(profile);
        when(friendshipRepository.findFriendIds(1L)).thenReturn(List.of(2L, 3L));

        ProfileResponse result = presenceService.setStatus(1L, PlayerStatus.ONLINE);

        assertThat(result).isEqualTo(profile);
        PresenceUpdate update = new PresenceUpdate(1L, PlayerStatus.ONLINE);
        verify(messagingTemplate).convertAndSendToUser("2", PresenceService.PRESENCE_QUEUE, update);
        verify(messagingTemplate).convertAndSendToUser("3", PresenceService.PRESENCE_QUEUE, update);
    }
}
