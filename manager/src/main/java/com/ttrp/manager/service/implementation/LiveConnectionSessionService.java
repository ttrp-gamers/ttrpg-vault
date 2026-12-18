package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.chat.ChatMessage;
import com.ttrp.manager.dto.socket.LiveConnectionEvent;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class LiveConnectionSessionService {

    public static final String TOPIC_PREFIX = "/topic/live-connection/";
    private static final int MAX_CHAT_LENGTH = 2000;

    private final Map<Long, Long> currentByUser = new HashMap<>();
    private final Map<Long, Set<Long>> participantsByLiveConnection = new HashMap<>();
    private final Map<Long, Long> gameMasterByLiveConnection = new HashMap<>();

    private final LiveConnectionMemberRepository liveConnectionMemberRepository;
    private final PresenceService presenceService;
    private final SimpMessagingTemplate messagingTemplate;

    public synchronized void join(Long userId, Long liveConnectionId) {
        LiveConnectionMember membership = liveConnectionMemberRepository
                .findByLiveConnectionIdAndUserId(liveConnectionId, userId)
                .orElseThrow(() -> new LiveConnectionException(HttpStatus.NOT_FOUND, "Live connection not found"));

        if (!presenceService.hasOpenSession(userId)) {
            throw new LiveConnectionException(HttpStatus.CONFLICT, "You need an open connection to join");
        }

        boolean isGameMaster = membership.getRole() == LiveConnectionRole.GAME_MASTER;
        if (!isGameMaster && !gameMasterByLiveConnection.containsKey(liveConnectionId)) {
            throw new LiveConnectionException(HttpStatus.CONFLICT, "The game master is not connected");
        }

        Long current = currentByUser.get(userId);
        if (liveConnectionId.equals(current)) {
            return;
        }
        if (current != null) {
            leaveInternal(userId, current, false); // we're about to set IN_GAME anyway
        }

        currentByUser.put(userId, liveConnectionId);
        participantsByLiveConnection.computeIfAbsent(liveConnectionId, id -> new HashSet<>()).add(userId);
        if (isGameMaster) {
            gameMasterByLiveConnection.put(liveConnectionId, userId);
        }

        presenceService.setStatus(userId, PlayerStatus.IN_GAME);
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.JOINED, userId, null));
    }

    public synchronized void leave(Long userId, Long liveConnectionId) {
        if (!liveConnectionId.equals(currentByUser.get(userId))) {
            throw new LiveConnectionException(HttpStatus.CONFLICT, "You are not in this live connection");
        }
        leaveInternal(userId, liveConnectionId, true);
    }

    public synchronized boolean leaveCurrent(Long userId) {
        Long current = currentByUser.get(userId);
        if (current == null) {
            return false;
        }
        leaveInternal(userId, current, true);
        return true;
    }

    public synchronized void chat(Long userId, String username, Long liveConnectionId, String content) {
        if (!liveConnectionId.equals(currentByUser.get(userId))) {
            throw new LiveConnectionException(HttpStatus.FORBIDDEN, "Join the live connection before chatting");
        }
        if (content == null || content.isBlank()) {
            throw new LiveConnectionException(HttpStatus.BAD_REQUEST, "Message can't be empty");
        }
        if (content.length() > MAX_CHAT_LENGTH) {
            throw new LiveConnectionException(HttpStatus.BAD_REQUEST, "Message is too long");
        }

        ChatMessage message = new ChatMessage(username, content, Instant.now());
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.CHAT, userId, message));
    }

    public synchronized boolean isLive(Long liveConnectionId) {
        return gameMasterByLiveConnection.containsKey(liveConnectionId);
    }

    public synchronized void publishMapState(Long liveConnectionId, Long userId, Object state) {
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.MAP_STATE, userId, state));
    }

    public synchronized void endLiveConnection(Long liveConnectionId) {
        Set<Long> participants = new HashSet<>(participantsByLiveConnection.getOrDefault(liveConnectionId, Set.of()));
        Long gameMaster = gameMasterByLiveConnection.get(liveConnectionId);
        if (gameMaster != null) {
            participants.add(gameMaster);
        }

        participantsByLiveConnection.remove(liveConnectionId);
        gameMasterByLiveConnection.remove(liveConnectionId);
        for (Long participant : participants) {
            if (liveConnectionId.equals(currentByUser.get(participant))) {
                currentByUser.remove(participant);
                presenceService.setStatus(participant, idleStatus(participant));
            }
        }
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.ENDED, null, null));
    }

    private void leaveInternal(Long userId, Long liveConnectionId, boolean resetStatus) {
        currentByUser.remove(userId);
        Set<Long> participants = participantsByLiveConnection.getOrDefault(liveConnectionId, new HashSet<>());
        participants.remove(userId);

        if (resetStatus) {
            presenceService.setStatus(userId, idleStatus(userId));
        }
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.LEFT, userId, null));

        if (userId.equals(gameMasterByLiveConnection.get(liveConnectionId))) {
            end(liveConnectionId, participants);
        } else if (participants.isEmpty()) {
            participantsByLiveConnection.remove(liveConnectionId);
        }
    }

    private void end(Long liveConnectionId, Set<Long> participants) {
        gameMasterByLiveConnection.remove(liveConnectionId);
        participantsByLiveConnection.remove(liveConnectionId);

        for (Long participant : List.copyOf(participants)) {
            currentByUser.remove(participant);
            presenceService.setStatus(participant, idleStatus(participant));
        }
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.ENDED, null, null));
    }

    private PlayerStatus idleStatus(Long userId) {
        return presenceService.hasOpenSession(userId) ? PlayerStatus.ONLINE : PlayerStatus.OFFLINE;
    }

    private void broadcast(Long liveConnectionId, LiveConnectionEvent event) {
        messagingTemplate.convertAndSend(TOPIC_PREFIX + liveConnectionId, event);
    }
}
