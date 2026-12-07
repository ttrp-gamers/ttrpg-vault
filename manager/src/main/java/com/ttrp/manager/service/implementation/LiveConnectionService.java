package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.liveConnection.CreateLiveConnectionRequest;
import com.ttrp.manager.dto.liveConnection.LiveConnectionResponse;
import com.ttrp.manager.entity.LiveConnection;
import com.ttrp.manager.entity.LiveConnectionMember;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.LiveConnectionRole;
import com.ttrp.manager.mapper.LiveConnectionMapper;
import com.ttrp.manager.repository.LiveConnectionMemberRepository;
import com.ttrp.manager.repository.LiveConnectionRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.service.declaration.ILiveConnectionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LiveConnectionService implements ILiveConnectionService {
    private final LiveConnectionRepository liveConnectionRepository;
    private final UserRepository userRepository;
    private final LiveConnectionMemberRepository liveConnectionMemberRepository;
    private final LiveConnectionMapper liveConnectionMapper;
    private final PresenceService presenceService;
    private final LiveConnectionSessionService liveConnectionSessionService;

    @Override
    @Transactional
    public LiveConnectionResponse createLiveConnection(Long userId, CreateLiveConnectionRequest request) {
        User currentUser = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        LiveConnection liveConnection = liveConnectionRepository.save(LiveConnection.builder()
                .name(request.name())
                .liveConnectionOwner(currentUser)
                .build());

        // The owner is also a member, so membership checks never need an owner special case.
        LiveConnectionMember ownerMembership = liveConnectionMemberRepository.save(LiveConnectionMember.builder()
                .liveConnection(liveConnection)
                .user(currentUser)
                .role(LiveConnectionRole.GAME_MASTER)
                .build());

        if (presenceService.hasOpenSession(userId)) {
            liveConnectionSessionService.join(userId, liveConnection.getId());
        }

        return liveConnectionMapper.toLiveConnectionResponse(
                ownerMembership, liveConnectionSessionService.isLive(liveConnection.getId()));
    }

    @Override
    @Transactional(readOnly = true)
    public List<LiveConnectionResponse> listLiveConnections(Long userId) {
        return liveConnectionMemberRepository.findAllByUserId(userId).stream()
                .map(member -> liveConnectionMapper.toLiveConnectionResponse(
                        member, liveConnectionSessionService.isLive(member.getLiveConnection().getId())))
                .toList();
    }
}
