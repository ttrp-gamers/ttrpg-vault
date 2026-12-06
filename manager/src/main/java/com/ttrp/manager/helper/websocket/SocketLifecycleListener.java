package com.ttrp.manager.helper.websocket;

import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.service.implementation.LiveConnectionSessionService;
import com.ttrp.manager.service.implementation.PresenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
@RequiredArgsConstructor
public class SocketLifecycleListener {

    private final PresenceService presenceService;
    private final LiveConnectionSessionService liveConnectionSessionService;
    private final UserRepository userRepository;

    @EventListener
    public void onConnected(SessionConnectedEvent event) {
        if (!(event.getUser() instanceof WsPrincipal principal)) {
            return;
        }
        String sessionId = StompHeaderAccessor.wrap(event.getMessage()).getSessionId();
        if (presenceService.addSession(principal.userId(), sessionId)) {
            presenceService.setStatus(principal.userId(), PlayerStatus.ONLINE);
        }
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        if (!(event.getUser() instanceof WsPrincipal principal)) {
            return;
        }
        if (presenceService.removeSession(principal.userId(), event.getSessionId())
                && !liveConnectionSessionService.leaveCurrent(principal.userId())) {
            presenceService.setStatus(principal.userId(), PlayerStatus.OFFLINE);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void resetStatusesOnStartup() {
        userRepository.resetAllPlayerStatuses(PlayerStatus.OFFLINE);
    }
}
