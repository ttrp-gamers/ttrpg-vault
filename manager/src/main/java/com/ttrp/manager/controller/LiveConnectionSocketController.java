package com.ttrp.manager.controller;

import com.ttrp.manager.dto.socket.SendChatMessageRequest;
import com.ttrp.manager.dto.socket.SocketError;
import com.ttrp.manager.exception.LiveConnectionException;
import com.ttrp.manager.helper.websocket.WsPrincipal;
import com.ttrp.manager.service.implementation.LiveConnectionSessionService;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.stereotype.Controller;

import java.security.Principal;

@Controller
@RequiredArgsConstructor
public class LiveConnectionSocketController {

    private final LiveConnectionSessionService liveConnectionSessionService;

    @MessageMapping("/live-connection/{id}/join")
    public void join(@DestinationVariable Long id, Principal principal) {
        liveConnectionSessionService.join(user(principal).userId(), id);
    }

    @MessageMapping("/live-connection/{id}/leave")
    public void leave(@DestinationVariable Long id, Principal principal) {
        liveConnectionSessionService.leave(user(principal).userId(), id);
    }

    @MessageMapping("/live-connection/{id}/chat")
    public void chat(@DestinationVariable Long id, @Payload SendChatMessageRequest request, Principal principal) {
        WsPrincipal user = user(principal);
        liveConnectionSessionService.chat(user.userId(), user.username(), id, request.content());
    }

    @MessageExceptionHandler(LiveConnectionException.class)
    @SendToUser(destinations = "/queue/errors", broadcast = false)
    public SocketError handleLiveConnectionException(LiveConnectionException ex) {
        return new SocketError(ex.getStatus().value(), ex.getMessage());
    }

    private static WsPrincipal user(Principal principal) {
        return (WsPrincipal) principal;
    }
}
