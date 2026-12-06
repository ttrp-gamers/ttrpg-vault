package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.socket.PresenceUpdate;
import com.ttrp.manager.dto.user.ProfileResponse;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.repository.FriendshipRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class PresenceService {

    public static final String PRESENCE_QUEUE = "/queue/presence";

    private final Map<Long, Set<String>> sessionsByUser = new ConcurrentHashMap<>();

    private final UserService userService;
    private final FriendshipRepository friendshipRepository;
    private final SimpMessagingTemplate messagingTemplate;

    public boolean addSession(Long userId, String sessionId) {
        AtomicBoolean first = new AtomicBoolean();
        sessionsByUser.compute(userId, (id, sessions) -> {
            Set<String> open = sessions == null ? ConcurrentHashMap.newKeySet() : sessions;
            first.set(open.isEmpty());
            open.add(sessionId);
            return open;
        });
        return first.get();
    }

    public boolean removeSession(Long userId, String sessionId) {
        AtomicBoolean last = new AtomicBoolean();
        sessionsByUser.computeIfPresent(userId, (id, open) -> {
            if (!open.remove(sessionId)) {
                return open; // spring can fire disconnect twice for the same session
            }
            last.set(open.isEmpty());
            return open.isEmpty() ? null : open;
        });
        return last.get();
    }

    public boolean hasOpenSession(Long userId) {
        return sessionsByUser.containsKey(userId);
    }

    public ProfileResponse setStatus(Long userId, PlayerStatus status) {
        ProfileResponse profile = userService.updatePlayerStatus(userId, status);

        PresenceUpdate update = new PresenceUpdate(userId, status);
        friendshipRepository.findFriendIds(userId)
                .forEach(friendId -> messagingTemplate.convertAndSendToUser(friendId.toString(), PRESENCE_QUEUE, update));

        return profile;
    }
}
