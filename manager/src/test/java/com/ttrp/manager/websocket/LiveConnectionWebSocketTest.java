package com.ttrp.manager.websocket;

import com.ttrp.manager.dto.liveConnection.CreateLiveConnectionRequest;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.dto.socket.LiveConnectionEvent;
import com.ttrp.manager.dto.socket.PresenceUpdate;
import com.ttrp.manager.dto.socket.SendChatMessageRequest;
import com.ttrp.manager.dto.socket.SocketError;
import com.ttrp.manager.entity.Friendship;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.AccountStatus;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.entity.type.UserRole;
import com.ttrp.manager.helper.authentication.UserIdentity;
import com.ttrp.manager.repository.FriendshipRepository;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.LiveConnectionRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.service.implementation.JwtService;
import com.ttrp.manager.service.implementation.LiveConnectionService;
import com.ttrp.manager.service.implementation.LiveConnectionSessionService;
import com.ttrp.manager.service.implementation.PresenceService;
import com.ttrp.manager.service.implementation.SessionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.messaging.converter.JacksonJsonMessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.messaging.simp.user.SimpUserRegistry;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;

import java.lang.reflect.Type;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Real server, real STOMP client, H2. Covers what the unit tests can't: that spring actually carries the
// principal from CONNECT through to the session events, user queues and @MessageMapping handlers.
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class LiveConnectionWebSocketTest {

    private static final long TIMEOUT_SECONDS = 5;

    @LocalServerPort
    private int port;

    @Autowired private UserRepository userRepository;
    @Autowired private FriendshipRepository friendshipRepository;
    @Autowired private LiveConnectionRepository liveConnectionRepository;
    @Autowired private LiveConnectionMemberRepository liveConnectionMemberRepository;
    @Autowired private SessionService sessionService;
    @Autowired private JwtService jwtService;
    @Autowired private LiveConnectionService liveConnectionService;
    @Autowired private LiveConnectionSessionService liveConnectionSessionService;
    @Autowired private PresenceService presenceService;
    @Autowired private SimpUserRegistry simpUserRegistry;

    private WebSocketStompClient stompClient;
    private final List<StompSession> openSessions = new ArrayList<>();

    private User gm;
    private User friend;

    @BeforeEach
    void setUp() {
        stompClient = new WebSocketStompClient(new StandardWebSocketClient());
        stompClient.setMessageConverter(new JacksonJsonMessageConverter());

        gm = createUser("gm");
        friend = createUser("friend");
        friendshipRepository.save(Friendship.builder().userA(gm).userB(friend).createdAt(Instant.now()).build());
    }

    @AfterEach
    void tearDown() {
        openSessions.stream().filter(StompSession::isConnected).forEach(StompSession::disconnect);
        stompClient.stop();
    }

    // ---- helpers ----

    private User createUser(String prefix) {
        String unique = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        return userRepository.save(User.builder()
                .username(unique)
                .email(unique + "@test.com")
                .password("irrelevant")
                .userRole(UserRole.USER)
                .accountStatus(AccountStatus.ACTIVE)
                .build());
    }

    private String jwtFor(User user) {
        Long refreshTokenId = sessionService.createRefreshToken(user.getId()).getId();
        return jwtService.generateToken(
                new UserIdentity(user.getId(), user.getEmail(), user.getAccountStatus(), user.getAuthorities()),
                refreshTokenId);
    }

    private StompSession connect(User user) throws Exception {
        StompHeaders connectHeaders = new StompHeaders();
        connectHeaders.add("Authorization", "Bearer " + jwtFor(user));
        StompSession session = stompClient
                .connectAsync(url(), new WebSocketHttpHeaders(), connectHeaders, new StompSessionHandlerAdapter() { })
                .get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        openSessions.add(session);
        awaitTrue(() -> presenceService.hasOpenSession(user.getId()));
        return session;
    }

    private String url() {
        return "ws://localhost:" + port + "/ws";
    }

    private <T> BlockingQueue<T> subscribe(StompSession session, User user, String destination, Class<T> type) throws Exception {
        BlockingQueue<T> received = new LinkedBlockingQueue<>();
        session.subscribe(destination, new StompFrameHandler() {
            @Override
            public Type getPayloadType(StompHeaders headers) {
                return type;
            }

            @Override
            @SuppressWarnings("unchecked")
            public void handleFrame(StompHeaders headers, Object payload) {
                received.add((T) payload);
            }
        });
        // the simple broker doesn't send receipts, so wait until the server has registered the subscription
        awaitTrue(() -> isSubscribed(user, destination));
        return received;
    }

    private boolean isSubscribed(User user, String destination) {
        var simpUser = simpUserRegistry.getUser(user.getId().toString());
        return simpUser != null && simpUser.getSessions().stream()
                .flatMap(s -> s.getSubscriptions().stream())
                .anyMatch(sub -> sub.getDestination().equals(destination));
    }

    private static void awaitTrue(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TimeUnit.SECONDS.toMillis(TIMEOUT_SECONDS);
        while (!condition.getAsBoolean()) {
            if (System.currentTimeMillis() > deadline) {
                throw new AssertionError("condition not met within " + TIMEOUT_SECONDS + "s");
            }
            Thread.sleep(20);
        }
    }

    private static <T> T next(BlockingQueue<T> queue) throws InterruptedException {
        T value = queue.poll(TIMEOUT_SECONDS, TimeUnit.SECONDS);
        assertThat(value).as("expected a message within " + TIMEOUT_SECONDS + "s").isNotNull();
        return value;
    }

    private PlayerStatus statusInDb(User user) {
        return userRepository.findById(user.getId()).orElseThrow().getPlayerStatus();
    }

    // ---- tests ----

    @Test
    void connect_withoutToken_isRejected() {
        var future = stompClient.connectAsync(url(), new WebSocketHttpHeaders(), new StompHeaders(), new StompSessionHandlerAdapter() { });

        assertThatThrownBy(() -> future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS)).isInstanceOf(ExecutionException.class);
    }

    @Test
    void presence_followsTheSocket_andCreatingMakesTheGameMasterLive() throws Exception {
        StompSession friendSession = connect(friend);
        BlockingQueue<PresenceUpdate> friendPresence = subscribe(friendSession, friend, "/user/queue/presence", PresenceUpdate.class);

        // GM opens the app -> friend sees ONLINE
        StompSession gmSession = connect(gm);
        assertThat(next(friendPresence)).isEqualTo(new PresenceUpdate(gm.getId(), PlayerStatus.ONLINE));
        assertThat(statusInDb(gm)).isEqualTo(PlayerStatus.ONLINE);

        // GM creates a live connection -> auto-joins, it's live, friend sees IN_GAME
        LiveConnectionResponse created = liveConnectionService.createLiveConnection(gm.getId(), new CreateLiveConnectionRequest("Saturday"));
        assertThat(created.live()).isTrue();
        assertThat(next(friendPresence)).isEqualTo(new PresenceUpdate(gm.getId(), PlayerStatus.IN_GAME));
        assertThat(statusInDb(gm)).isEqualTo(PlayerStatus.IN_GAME);

        // GM closes the tab -> live connection ends, friend sees OFFLINE
        gmSession.disconnect();
        assertThat(next(friendPresence)).isEqualTo(new PresenceUpdate(gm.getId(), PlayerStatus.OFFLINE));
        assertThat(liveConnectionSessionService.isLive(created.id())).isFalse();
        assertThat(statusInDb(gm)).isEqualTo(PlayerStatus.OFFLINE);
    }

    @Test
    void player_canOnlyJoinWhileLive_thenChats() throws Exception {
        StompSession gmSession = connect(gm);
        LiveConnectionResponse created = liveConnectionService.createLiveConnection(gm.getId(), new CreateLiveConnectionRequest("Saturday"));
        liveConnectionMemberRepository.save(LiveConnectionMember.builder()
                .liveConnection(liveConnectionRepository.findById(created.id()).orElseThrow())
                .user(friend)
                .role(LiveConnectionRole.PLAYER)
                .build());
        String topic = LiveConnectionSessionService.TOPIC_PREFIX + created.id();

        StompSession friendSession = connect(friend);
        BlockingQueue<LiveConnectionEvent> events = subscribe(friendSession, friend, topic, LiveConnectionEvent.class);
        BlockingQueue<SocketError> errors = subscribe(friendSession, friend, "/user/queue/errors", SocketError.class);

        friendSession.send("/app/live-connection/" + created.id() + "/join", null);
        LiveConnectionEvent joined = next(events);
        assertThat(joined.type()).isEqualTo(LiveConnectionEvent.Type.JOINED);
        assertThat(joined.userId()).isEqualTo(friend.getId());
        awaitTrue(() -> statusInDb(friend) == PlayerStatus.IN_GAME);

        friendSession.send("/app/live-connection/" + created.id() + "/chat", new SendChatMessageRequest("hello table"));
        LiveConnectionEvent chat = next(events);
        assertThat(chat.type()).isEqualTo(LiveConnectionEvent.Type.CHAT);
        assertThat(chat.payload()).asString().contains("hello table").contains(friend.getUsername());

        // GM leaves -> it ends, the friend is kicked back to ONLINE, and re-joining is refused
        gmSession.send("/app/live-connection/" + created.id() + "/leave", null);
        assertThat(next(events).type()).isEqualTo(LiveConnectionEvent.Type.LEFT);
        assertThat(next(events).type()).isEqualTo(LiveConnectionEvent.Type.ENDED);
        awaitTrue(() -> statusInDb(friend) == PlayerStatus.ONLINE);

        friendSession.send("/app/live-connection/" + created.id() + "/join", null);
        SocketError error = next(errors);
        assertThat(error.status()).isEqualTo(409);
        assertThat(error.message()).isEqualTo("The game master is not connected");
    }
}
