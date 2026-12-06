package com.ttrp.manager.service.implementation;


import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.dto.liveConnectionInvite.LiveConnectionInviteResponse;
import com.ttrp.manager.entity.LiveConnectionInvite;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.LiveConnectionInviteStatus;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.exception.LiveConnectionInviteException;
import com.ttrp.manager.mapper.LiveConnectionInviteMapper;
import com.ttrp.manager.mapper.LiveConnectionMapper;
import com.ttrp.manager.repository.FriendshipRepository;
import com.ttrp.manager.repository.LiveConnectionInviteRepository;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.helper.websocket.UserNotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class LiveConnectionInviteService {

    private final LiveConnectionInviteRepository liveConnectionInviteRepository;
    private final LiveConnectionMemberRepository liveConnectionMemberRepository;
    private final FriendshipRepository friendshipRepository;
    private final UserRepository userRepository;
    private final LiveConnectionInviteMapper liveConnectionInviteMapper;
    private final LiveConnectionMapper liveConnectionMapper;
    private final LiveConnectionSessionService liveConnectionSessionService;
    private final ApplicationEventPublisher eventPublisher;

    public static final String INVITE_QUEUE = "/queue/invites";

    @Transactional
    public LiveConnectionInviteResponse sendInvite(Long senderId, Long liveConnectionId, Long receiverId) {
        if (senderId.equals(receiverId)) {
            throw new LiveConnectionInviteException(HttpStatus.BAD_REQUEST, "Cannot invite yourself to a live connection");
        }

        // not being a member at all looks the same as the live connection not existing, so we don't leak live connection ids
        LiveConnectionMember senderMembership = liveConnectionMemberRepository.findByLiveConnectionIdAndUserId(liveConnectionId, senderId)
                .orElseThrow(() -> new LiveConnectionInviteException(HttpStatus.NOT_FOUND, "Live connection not found"));

        if (senderMembership.getRole() != LiveConnectionRole.GAME_MASTER) {
            throw new LiveConnectionInviteException(HttpStatus.FORBIDDEN, "Only the game master can invite players");
        }

        if (!friendshipRepository.existsBetween(senderId, receiverId)) {
            throw new LiveConnectionInviteException(HttpStatus.BAD_REQUEST, "You can only invite friends to a live connection");
        }

        if (liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(liveConnectionId, receiverId)) {
            throw new LiveConnectionInviteException(HttpStatus.CONFLICT, "User is already a member of this live connection");
        }

        if (liveConnectionInviteRepository.existsPendingForLiveConnection(liveConnectionId, receiverId)) {
            throw new LiveConnectionInviteException(HttpStatus.CONFLICT, "This user already has a pending invite to this live connection");
        }

        User receiver = userRepository.findById(receiverId)
                .orElseThrow(() -> new LiveConnectionInviteException(HttpStatus.NOT_FOUND, "Receiver not found"));

        LiveConnectionInvite liveConnectionInvite = LiveConnectionInvite.builder()
                .liveConnection(senderMembership.getLiveConnection())
                .sender(senderMembership.getUser())
                .receiver(receiver)
                .status(LiveConnectionInviteStatus.PENDING)
                .createdAt(Instant.now())
                .build();

        LiveConnectionInviteResponse response = liveConnectionInviteMapper.toResponse(liveConnectionInviteRepository.save(liveConnectionInvite));
        notify(receiverId, response);
        return response;
    }


    // receiver only; returns the live connection from the new member's point of view
    @Transactional
    public Optional<LiveConnectionResponse> acceptInvite(Long inviteId, Long currentUserId) {
        return liveConnectionInviteRepository.findByIdAndReceiverIdAndStatus(inviteId, currentUserId, LiveConnectionInviteStatus.PENDING)
                .map(liveConnectionInvite -> {
                    if (liveConnectionMemberRepository.existsByLiveConnectionIdAndUserId(liveConnectionInvite.getLiveConnection().getId(), currentUserId)) {
                        throw new LiveConnectionInviteException(HttpStatus.CONFLICT, "You are already a member of this live connection");
                    }

                    liveConnectionInvite.setStatus(LiveConnectionInviteStatus.ACCEPTED);
                    liveConnectionInvite.setRespondedAt(Instant.now());
                    liveConnectionInviteRepository.save(liveConnectionInvite);
                    notify(liveConnectionInvite.getSender().getId(), liveConnectionInviteMapper.toResponse(liveConnectionInvite));

                    LiveConnectionMember membership = liveConnectionMemberRepository.save(LiveConnectionMember.builder()
                            .liveConnection(liveConnectionInvite.getLiveConnection())
                            .user(liveConnectionInvite.getReceiver())
                            .role(LiveConnectionRole.PLAYER)
                            .build());

                    return liveConnectionMapper.toLiveConnectionResponse(
                            membership, liveConnectionSessionService.isLive(liveConnectionInvite.getLiveConnection().getId()));
                });
    }


    // receiver only
    @Transactional
    public Optional<LiveConnectionInviteResponse> denyInvite(Long inviteId, Long currentUserId) {
        return liveConnectionInviteRepository.findByIdAndReceiverIdAndStatus(inviteId, currentUserId, LiveConnectionInviteStatus.PENDING)
                .map(liveConnectionInvite -> {
                    liveConnectionInvite.setStatus(LiveConnectionInviteStatus.DENIED);
                    liveConnectionInvite.setRespondedAt(Instant.now());
                    LiveConnectionInviteResponse response = liveConnectionInviteMapper.toResponse(liveConnectionInviteRepository.save(liveConnectionInvite));
                    notify(liveConnectionInvite.getSender().getId(), response);
                    return response;
                });
    }


    // sender only: withdraws a pending invite
    @Transactional
    public Optional<LiveConnectionInviteResponse> cancelInvite(Long inviteId, Long currentUserId) {
        return liveConnectionInviteRepository.findByIdAndSenderIdAndStatus(inviteId, currentUserId, LiveConnectionInviteStatus.PENDING)
                .map(liveConnectionInvite -> {
                    liveConnectionInvite.setStatus(LiveConnectionInviteStatus.CANCELED);
                    liveConnectionInvite.setRespondedAt(Instant.now());
                    LiveConnectionInviteResponse response = liveConnectionInviteMapper.toResponse(liveConnectionInviteRepository.save(liveConnectionInvite));
                    notify(liveConnectionInvite.getReceiver().getId(), response);
                    return response;
                });
    }


    private void notify(Long userId, LiveConnectionInviteResponse invite) {
        eventPublisher.publishEvent(new UserNotificationEvent(userId, INVITE_QUEUE, invite));
    }


    @Transactional(readOnly = true)
    public List<LiveConnectionInviteResponse> listIncoming(Long userId) {
        return liveConnectionInviteRepository.findByReceiverIdAndStatus(userId, LiveConnectionInviteStatus.PENDING)
                .stream()
                .map(liveConnectionInviteMapper::toResponse)
                .toList();
    }


    @Transactional(readOnly = true)
    public List<LiveConnectionInviteResponse> listOutgoing(Long userId) {
        return liveConnectionInviteRepository.findBySenderIdAndStatus(userId, LiveConnectionInviteStatus.PENDING)
                .stream()
                .map(liveConnectionInviteMapper::toResponse)
                .toList();
    }
}
