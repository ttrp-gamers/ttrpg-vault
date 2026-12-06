package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.dto.liveConnectionInvite.LiveConnectionInviteResponse;
import com.ttrp.manager.entity.LiveConnection;
import com.ttrp.manager.entity.LiveConnectionInvite;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.AccountStatus;
import com.ttrp.manager.entity.type.LiveConnectionInviteStatus;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.entity.type.UserRole;
import com.ttrp.manager.exception.LiveConnectionInviteException;
import com.ttrp.manager.helper.websocket.UserNotificationEvent;
import com.ttrp.manager.mapper.LiveConnectionInviteMapper;
import com.ttrp.manager.mapper.LiveConnectionMapper;
import com.ttrp.manager.mapper.UserMapperImpl;
import com.ttrp.manager.repository.FriendshipRepository;
import com.ttrp.manager.repository.LiveConnectionInviteRepository;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class LiveConnectionInviteServiceTest {

    @Mock
    private LiveConnectionInviteRepository liveConnectionInviteRepository;

    @Mock
    private LiveConnectionMemberRepository liveConnectionMemberRepository;

    @Mock
    private FriendshipRepository friendshipRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private LiveConnectionSessionService liveConnectionSessionService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    private final LiveConnectionInviteMapper liveConnectionInviteMapper = Mappers.getMapper(LiveConnectionInviteMapper.class);
    private final LiveConnectionMapper liveConnectionMapper = Mappers.getMapper(LiveConnectionMapper.class);

    private LiveConnectionInviteService liveConnectionInviteService;

    private User liveConnectionMaster;
    private User friend;
    private LiveConnection liveConnection;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(liveConnectionInviteMapper, "userMapper", new UserMapperImpl());

        liveConnectionInviteService = new LiveConnectionInviteService(
                liveConnectionInviteRepository,
                liveConnectionMemberRepository,
                friendshipRepository,
                userRepository,
                liveConnectionInviteMapper,
                liveConnectionMapper,
                liveConnectionSessionService,
                eventPublisher
        );

        liveConnectionMaster = user(1L, "gm");
        friend = user(2L, "friend");
        liveConnection = LiveConnection.builder().id(10L).name("Saturday Night Campaign").liveConnectionOwner(liveConnectionMaster).build();
    }

    private static User user(Long id, String username) {
        return User.builder()
                .id(id)
                .username(username)
                .email(username + "@test.com")
                .password("encoded_password")
                .userRole(UserRole.USER)
                .accountStatus(AccountStatus.ACTIVE)
                .build();
    }

    private LiveConnectionMember membership(User user, LiveConnectionRole role) {
        return LiveConnectionMember.builder().id(100L + user.getId()).liveConnection(liveConnection).user(user).role(role).build();
    }

    private LiveConnectionInvite pendingInvite() {
        return LiveConnectionInvite.builder()
                .id(50L)
                .liveConnection(liveConnection)
                .sender(liveConnectionMaster)
                .receiver(friend)
                .status(LiveConnectionInviteStatus.PENDING)
                .createdAt(Instant.now())
                .build();
    }

    private static void assertStatus(Throwable thrown, HttpStatus status) {
        assertThat(thrown).isInstanceOf(LiveConnectionInviteException.class);
        assertThat(((LiveConnectionInviteException) thrown).getStatus()).isEqualTo(status);
    }

    // ---- send ----

    @Test
    void sendInvite_createsPendingInvite() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(membership(liveConnectionMaster, LiveConnectionRole.GAME_MASTER)));
        when(friendshipRepository.existsBetween(1L, 2L)).thenReturn(true);
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(10L, 2L)).thenReturn(false);
        when(liveConnectionInviteRepository.existsPendingForLiveConnection(10L, 2L)).thenReturn(false);
        when(userRepository.findById(2L)).thenReturn(Optional.of(friend));
        when(liveConnectionInviteRepository.save(any(LiveConnectionInvite.class))).thenAnswer(inv -> inv.getArgument(0));

        LiveConnectionInviteResponse response = liveConnectionInviteService.sendInvite(1L, 10L, 2L);

        assertThat(response.status()).isEqualTo(LiveConnectionInviteStatus.PENDING);
        assertThat(response.liveConnection().id()).isEqualTo(10L);
        assertThat(response.liveConnection().name()).isEqualTo("Saturday Night Campaign");
        assertThat(response.sender().username()).isEqualTo("gm");
        assertThat(response.receiver().username()).isEqualTo("friend");
        // inviting must not make anyone a member yet
        verify(liveConnectionMemberRepository, never()).save(any());
        verify(eventPublisher).publishEvent(new UserNotificationEvent(2L, LiveConnectionInviteService.INVITE_QUEUE, response));
    }

    @Test
    void sendInvite_toSelf_isBadRequest() {
        assertThatThrownBy(() -> liveConnectionInviteService.sendInvite(1L, 10L, 1L))
                .satisfies(t -> assertStatus(t, HttpStatus.BAD_REQUEST));
    }

    @Test
    void sendInvite_notAMember_isNotFound() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(10L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> liveConnectionInviteService.sendInvite(1L, 10L, 2L))
                .satisfies(t -> assertStatus(t, HttpStatus.NOT_FOUND));
    }

    @Test
    void sendInvite_byPlayer_isForbidden() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(membership(liveConnectionMaster, LiveConnectionRole.PLAYER)));

        assertThatThrownBy(() -> liveConnectionInviteService.sendInvite(1L, 10L, 2L))
                .satisfies(t -> assertStatus(t, HttpStatus.FORBIDDEN));
    }

    @Test
    void sendInvite_toNonFriend_isBadRequest() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(membership(liveConnectionMaster, LiveConnectionRole.GAME_MASTER)));
        when(friendshipRepository.existsBetween(1L, 2L)).thenReturn(false);

        assertThatThrownBy(() -> liveConnectionInviteService.sendInvite(1L, 10L, 2L))
                .satisfies(t -> assertStatus(t, HttpStatus.BAD_REQUEST));
    }

    @Test
    void sendInvite_toExistingMember_isConflict() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(membership(liveConnectionMaster, LiveConnectionRole.GAME_MASTER)));
        when(friendshipRepository.existsBetween(1L, 2L)).thenReturn(true);
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(10L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> liveConnectionInviteService.sendInvite(1L, 10L, 2L))
                .satisfies(t -> assertStatus(t, HttpStatus.CONFLICT));
    }

    @Test
    void sendInvite_whenAlreadyPending_isConflict() {
        when(liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(10L, 1L))
                .thenReturn(Optional.of(membership(liveConnectionMaster, LiveConnectionRole.GAME_MASTER)));
        when(friendshipRepository.existsBetween(1L, 2L)).thenReturn(true);
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(10L, 2L)).thenReturn(false);
        when(liveConnectionInviteRepository.existsPendingForLiveConnection(10L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> liveConnectionInviteService.sendInvite(1L, 10L, 2L))
                .satisfies(t -> assertStatus(t, HttpStatus.CONFLICT));
        verify(eventPublisher, never()).publishEvent(any(Object.class));
    }

    // ---- accept / deny / cancel ----

    @Test
    void acceptInvite_addsReceiverAsPlayer() {
        LiveConnectionInvite invite = pendingInvite();
        when(liveConnectionInviteRepository.findByIdAndReceiverIdAndStatus(50L, 2L, LiveConnectionInviteStatus.PENDING))
                .thenReturn(Optional.of(invite));
        when(liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(10L, 2L)).thenReturn(false);
        when(liveConnectionMemberRepository.save(any(LiveConnectionMember.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<LiveConnectionResponse> response = liveConnectionInviteService.acceptInvite(50L, 2L);

        assertThat(response).isPresent();
        assertThat(response.get().id()).isEqualTo(10L);
        assertThat(response.get().role()).isEqualTo(LiveConnectionRole.PLAYER);
        assertThat(invite.getStatus()).isEqualTo(LiveConnectionInviteStatus.ACCEPTED);
        assertThat(invite.getRespondedAt()).isNotNull();

        ArgumentCaptor<LiveConnectionMember> captor = ArgumentCaptor.forClass(LiveConnectionMember.class);
        verify(liveConnectionMemberRepository).save(captor.capture());
        assertThat(captor.getValue().getUser()).isEqualTo(friend);
        assertThat(captor.getValue().getRole()).isEqualTo(LiveConnectionRole.PLAYER);

        // the GM hears about it
        ArgumentCaptor<UserNotificationEvent> notification = ArgumentCaptor.forClass(UserNotificationEvent.class);
        verify(eventPublisher).publishEvent(notification.capture());
        assertThat(notification.getValue().userId()).isEqualTo(1L);
        assertThat(((LiveConnectionInviteResponse) notification.getValue().payload()).status()).isEqualTo(LiveConnectionInviteStatus.ACCEPTED);
    }

    @Test
    void acceptInvite_notFoundForThisReceiver_isEmpty() {
        when(liveConnectionInviteRepository.findByIdAndReceiverIdAndStatus(50L, 3L, LiveConnectionInviteStatus.PENDING))
                .thenReturn(Optional.empty());

        assertThat(liveConnectionInviteService.acceptInvite(50L, 3L)).isEmpty();
        verify(liveConnectionMemberRepository, never()).save(any());
    }

    @Test
    void denyInvite_marksDenied() {
        LiveConnectionInvite invite = pendingInvite();
        when(liveConnectionInviteRepository.findByIdAndReceiverIdAndStatus(50L, 2L, LiveConnectionInviteStatus.PENDING))
                .thenReturn(Optional.of(invite));
        when(liveConnectionInviteRepository.save(any(LiveConnectionInvite.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<LiveConnectionInviteResponse> response = liveConnectionInviteService.denyInvite(50L, 2L);

        assertThat(response).isPresent();
        assertThat(response.get().status()).isEqualTo(LiveConnectionInviteStatus.DENIED);
        verify(liveConnectionMemberRepository, never()).save(any());
        verify(eventPublisher).publishEvent(new UserNotificationEvent(1L, LiveConnectionInviteService.INVITE_QUEUE, response.get()));
    }

    @Test
    void cancelInvite_bySender_marksCanceled() {
        LiveConnectionInvite invite = pendingInvite();
        when(liveConnectionInviteRepository.findByIdAndSenderIdAndStatus(50L, 1L, LiveConnectionInviteStatus.PENDING))
                .thenReturn(Optional.of(invite));
        when(liveConnectionInviteRepository.save(any(LiveConnectionInvite.class))).thenAnswer(inv -> inv.getArgument(0));

        Optional<LiveConnectionInviteResponse> response = liveConnectionInviteService.cancelInvite(50L, 1L);

        assertThat(response).isPresent();
        assertThat(response.get().status()).isEqualTo(LiveConnectionInviteStatus.CANCELED);
        verify(eventPublisher).publishEvent(new UserNotificationEvent(2L, LiveConnectionInviteService.INVITE_QUEUE, response.get()));
    }
}
