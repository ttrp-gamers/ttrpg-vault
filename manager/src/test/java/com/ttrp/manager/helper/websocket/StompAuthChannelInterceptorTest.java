package com.ttrp.manager.helper.websocket;

import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.AccountStatus;
import com.ttrp.manager.helper.authentication.TokenCredentials;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.service.implementation.JwtService;
import com.ttrp.manager.service.implementation.SessionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.messaging.support.MessageHeaderAccessor;

import java.security.Principal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StompAuthChannelInterceptorTest {

    @Mock
    private JwtService jwtService;

    @Mock
    private SessionService sessionService;

    @Mock
    private UserRepository userRepository;

    @Mock
    private LiveConnectionMemberRepository liveConnectionMemberRepository;

    private final MessageChannel channel = mock(MessageChannel.class);
    private StompAuthChannelInterceptor interceptor;

    private final UserIdentity activeIdentity = new UserIdentity(1L, "gm@test.com", AccountStatus.ACTIVE, List.of());
    private final WsPrincipal principal = new WsPrincipal(1L, "gm", activeIdentity);

    @BeforeEach
    void setUp() {
        interceptor = new StompAuthChannelInterceptor(jwtService, sessionService, userRepository, liveConnectionMemberRepository);
    }

    private static Message<byte[]> frame(StompCommand command, String authHeader, String destination, Principal user) {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(command);
        if (authHeader != null) {
            accessor.setNativeHeader("Authorization", authHeader);
        }
        accessor.setDestination(destination);
        accessor.setUser(user);
        accessor.setLeaveMutable(true);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    private void validToken() {
        when(jwtService.extractIfValidToken("good")).thenReturn(Optional.of(new TokenCredentials(5L, "gm@test.com")));
    }

    @Test
    void connect_validToken_setsPrincipal() {
        validToken();
        when(sessionService.validateSessionViaJwtAndGetUser(5L, "gm@test.com")).thenReturn(Optional.of(activeIdentity));
        when(userRepository.findById(1L)).thenReturn(Optional.of(User.builder().id(1L).username("gm").build()));

        Message<?> result = interceptor.preSend(frame(StompCommand.CONNECT, "Bearer good", null, null), channel);

        Principal user = MessageHeaderAccessor.getAccessor(result, StompHeaderAccessor.class).getUser();
        assertThat(user).isEqualTo(principal);
        assertThat(user.getName()).isEqualTo("1");
    }

    @Test
    void connect_withoutHeader_isRejected() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.CONNECT, null, null, null), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void connect_invalidToken_isRejected() {
        when(jwtService.extractIfValidToken("bad")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.CONNECT, "Bearer bad", null, null), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void connect_revokedSession_isRejected() {
        validToken();
        when(sessionService.validateSessionViaJwtAndGetUser(5L, "gm@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.CONNECT, "Bearer good", null, null), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void connect_deactivatedAccount_isRejected() {
        validToken();
        UserIdentity deactivated = new UserIdentity(1L, "gm@test.com", AccountStatus.DEACTIVATED, List.of());
        when(sessionService.validateSessionViaJwtAndGetUser(5L, "gm@test.com")).thenReturn(Optional.of(deactivated));

        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.CONNECT, "Bearer good", null, null), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void send_withoutPrincipal_isRejected() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SEND, null, "/app/live-connection/10/join", null), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void subscribe_liveConnectionTopicAsMember_isAllowed() {
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(10L, 1L)).thenReturn(true);

        Message<byte[]> message = frame(StompCommand.SUBSCRIBE, null, "/topic/live-connection/10", principal);

        assertThat(interceptor.preSend(message, channel)).isSameAs(message);
    }

    @Test
    void subscribe_liveConnectionTopicAsNonMember_isRejected() {
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(10L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, null, "/topic/live-connection/10", principal), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void subscribe_unknownTopic_isRejected() {
        assertThatThrownBy(() -> interceptor.preSend(frame(StompCommand.SUBSCRIBE, null, "/topic/chat/anything", principal), channel))
                .isInstanceOf(MessagingException.class);
    }

    @Test
    void subscribe_ownUserQueue_isAllowed() {
        Message<byte[]> message = frame(StompCommand.SUBSCRIBE, null, "/user/queue/invites", principal);

        assertThat(interceptor.preSend(message, channel)).isSameAs(message);
    }
}
