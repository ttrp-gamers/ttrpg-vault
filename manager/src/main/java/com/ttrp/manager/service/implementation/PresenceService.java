package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.socket.PresenceUpdate;
import com.ttrp.manager.dto.user.ProfileResponse;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.repository.FriendshipRepository;
import com.ttrp.manager.state.PresenceSessionStore;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;


@Service
@RequiredArgsConstructor
public class PresenceService {

    public static final String PRESENCE_QUEUE = "/queue/presence";

    private final UserService userService;
    private final FriendshipRepository friendshipRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final PresenceSessionStore sessionStore;


    public boolean addSession(Long userId, String sessionId) {
        return sessionStore.addSession(userId, sessionId);
    }

    public boolean removeSession(Long userId, String sessionId) {
        return sessionStore.removeSession(userId, sessionId);
    }

    public boolean hasOpenSession(Long userId) {
        return sessionStore.hasOpenSession(userId);
    }

    public ProfileResponse setStatus(Long userId, PlayerStatus status) {
        ProfileResponse profile = userService.updatePlayerStatus(userId, status);

        PresenceUpdate update = new PresenceUpdate(userId, status);
        friendshipRepository.findFriendIds(userId)
                .forEach(friendId -> messagingTemplate.convertAndSendToUser(
                        friendId.toString(),
                        PRESENCE_QUEUE,
                        update
                ));

        return profile;
    }
}
