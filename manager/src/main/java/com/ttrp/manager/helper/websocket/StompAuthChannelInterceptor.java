package com.ttrp.manager.helper.websocket;

import com.ttrp.manager.entity.User;
import com.ttrp.manager.helper.authentication.TokenCredentials;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.service.implementation.JwtService;
import com.ttrp.manager.service.implementation.SessionService;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.stereotype.Component;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

// AI generated this, low-key I have no idea if it's correct.
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Pattern LIVE_CONNECTION_TOPIC = Pattern.compile("^/topic/live-connection/(\\d+)$");

    private final JwtService jwtService;
    private final SessionService sessionService;
    private final UserRepository userRepository;
    private final LiveConnectionMemberRepository liveConnectionMemberRepository;

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        switch (accessor.getCommand()) {
            case CONNECT -> accessor.setUser(authenticate(accessor.getFirstNativeHeader("Authorization")));
            case SUBSCRIBE -> authorizeSubscription(requireUser(accessor), accessor.getDestination());
            case SEND -> requireUser(accessor);
            default -> {
            }
        }
        return message;
    }

    private WsPrincipal authenticate(String authHeader) {
        if (authHeader == null || !authHeader.startsWith(BEARER_PREFIX)) {
            throw new MessagingException("Missing bearer token");
        }

        TokenCredentials credentials = jwtService.extractIfValidToken(authHeader.substring(BEARER_PREFIX.length()))
                .orElseThrow(() -> new MessagingException("Invalid token"));

        UserIdentity identity = sessionService
                .validateSessionViaJwtAndGetUser(credentials.refreshTokenId(), credentials.userEmail())
                .filter(UserIdentity::isEnabled)
                .orElseThrow(() -> new MessagingException("Session expired, revoked or account inactive"));

        String username = userRepository.findById(identity.id())
                .map(User::getUsername)
                .orElseThrow(() -> new MessagingException("User not found"));

        return new WsPrincipal(identity.id(), username, identity);
    }

    private WsPrincipal requireUser(StompHeaderAccessor accessor) {
        if (accessor.getUser() instanceof WsPrincipal principal) {
            return principal;
        }
        throw new MessagingException("Not authenticated");
    }

    private void authorizeSubscription(WsPrincipal principal, String destination) {
        if (destination == null || !destination.startsWith("/topic/")) {
            return;
        }

        Matcher matcher = LIVE_CONNECTION_TOPIC.matcher(destination);
        if (!matcher.matches()) {
            throw new MessagingException("Unknown topic");
        }

        Long liveConnectionId = Long.parseLong(matcher.group(1));
        if (!liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(liveConnectionId, principal.userId())) {
            throw new MessagingException("Not a member of this live connection");
        }
    }
}
