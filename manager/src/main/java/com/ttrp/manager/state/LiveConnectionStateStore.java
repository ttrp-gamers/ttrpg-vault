package com.ttrp.manager.state;

import java.util.Optional;
import java.util.Set;

public interface LiveConnectionStateStore {
    Set<Long> currentConnection(Long userId);
    boolean isMember(Long liveConnectionId, Long userId);
    Optional<Long> gameMaster(Long liveConnectionId);


    Set<Long> participants(Long liveConnectionId);
    boolean isLive(Long liveConnectionId);


    boolean addParticipant(Long liveConnectionId, Long userId, boolean isGameMaster);
    boolean removeParticipant(Long liveConnectionId, Long userId);

    Set<Long> clearConnection(Long liveConnectionId);

}
