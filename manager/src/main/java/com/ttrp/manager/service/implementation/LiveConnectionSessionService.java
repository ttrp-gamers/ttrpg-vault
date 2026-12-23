package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.chat.ChatMessage;
import com.ttrp.manager.dto.socket.LiveConnectionEvent;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.state.LiveConnectionStateStore;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class LiveConnectionSessionService {

    public static final String TOPIC_PREFIX = "/topic/live-connection/";
    private static final int MAX_CHAT_LENGTH = 2000;

    private final LiveConnectionStateStore stateStore;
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
        if (!isGameMaster && !stateStore.isLive(liveConnectionId)) {
            throw new LiveConnectionException(HttpStatus.CONFLICT, "The game master is not connected");
        }

        boolean added = stateStore.addParticipant(liveConnectionId, userId, isGameMaster);
        if(!added){
            return;
        }

        presenceService.setStatus(userId, PlayerStatus.IN_GAME);
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.JOINED, userId, null));
    }

    public synchronized void leave(Long userId, Long liveConnectionId) {
        if (!stateStore.isMember(liveConnectionId, userId)) {
            throw new LiveConnectionException(HttpStatus.CONFLICT, "You are not in this live connection");
        }
        leaveInternal(userId, liveConnectionId, true);
    }

    public synchronized boolean leaveCurrent(Long userId) {
        Set<Long> current = Set.copyOf(stateStore.currentConnection(userId));
        if (current.isEmpty()) {
            return false;
        }
        for(Long liveConnection: current){
            leaveInternal(userId, liveConnection, true);
        }
        updateIdleStatusIfUnassigned(userId);
        return true;
    }

    public synchronized void chat(Long userId, String username, Long liveConnectionId, String content) {
        if (!stateStore.isMember(liveConnectionId, userId)) {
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
        return stateStore.isLive(liveConnectionId);
    }

    // Ends the session if it's live: everyone in it gets ENDED and goes back to ONLINE / OFFLINE.
    public synchronized void close(Long liveConnectionId) {
        if (!stateStore.isLive(liveConnectionId) && stateStore.participants(liveConnectionId).isEmpty()) {
            return;
        }
        end(liveConnectionId);
    }

    // copy, so callers never touch the live set outside the lock
    public synchronized Set<Long> participantIds(Long liveConnectionId) {
        return Set.copyOf(stateStore.participants(liveConnectionId));
    }

    private void leaveInternal(Long userId, Long liveConnectionId, boolean resetStatus) {
        boolean wasGameMaster = stateStore.removeParticipant(liveConnectionId, userId);

        if (resetStatus) {
            updateIdleStatusIfUnassigned(userId);
        }
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.LEFT, userId, null));

        if (wasGameMaster) {
            end(liveConnectionId);
        }
    }

    private void end(Long liveConnectionId) {
        Set<Long> remainingParticipants = stateStore.clearConnection(liveConnectionId);
        for (Long participant : remainingParticipants) {
            updateIdleStatusIfUnassigned(participant);
        }
        broadcast(liveConnectionId, new LiveConnectionEvent(LiveConnectionEvent.Type.ENDED, null, null));
    }

    private void updateIdleStatusIfUnassigned(Long userId) {
        if(stateStore.currentConnection(userId).isEmpty()){
            PlayerStatus targetStatus = presenceService.hasOpenSession(userId)
                    ? PlayerStatus.ONLINE
                    : PlayerStatus.OFFLINE;
            presenceService.setStatus(userId, targetStatus);
        }
    }

    private void broadcast(Long liveConnectionId, LiveConnectionEvent event) {
        messagingTemplate.convertAndSend(TOPIC_PREFIX + liveConnectionId, event);
    }
}
