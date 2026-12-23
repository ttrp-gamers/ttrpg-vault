package com.ttrp.manager.state.implementation.inMemory;

import com.ttrp.manager.state.LiveConnectionStateStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import java.util.*;


@Component
@ConditionalOnMissingBean(LiveConnectionStateStore.class)
public class InMemoryLiveConnectionStateStore implements LiveConnectionStateStore {


    private final Map<Long, Set<Long>> currentByUser = new HashMap<>();
    private final Map<Long, Set<Long>> participantsByLiveConnection = new HashMap<>();
    private final Map<Long, Long> gameMasterByLiveConnection = new HashMap<>();

    /// Adding some ConcurrencyHashMaps here
    /// UserLocks and LiveConnectionLocks
    /// new ReentrantLock setter/getter -> return computeIfAbsent on ConcurrencyHashMaps
    /// lock and unlock in the methods to prevent


    @Override
    public Set<Long> currentConnection(Long userId) {
        Set<Long> connections = currentByUser.get(userId);
        return connections == null ? Set.of() : Set.copyOf(connections);
    }

    @Override
    public boolean isMember(Long liveConnectionId, Long userId) {
        Set<Long> userConnections = currentByUser.get(userId);
        Set<Long> lcParticipants = participantsByLiveConnection.get(liveConnectionId);
        boolean inUserSet = userConnections != null && userConnections.contains(liveConnectionId);
        boolean inLcSet = lcParticipants != null && lcParticipants.contains(userId);
        return inUserSet && inLcSet;
    }

    @Override
    public Optional<Long> gameMaster(Long liveConnectionId) {
        return Optional.ofNullable(gameMasterByLiveConnection.get(liveConnectionId));
    }

    @Override
    public Set<Long> participants(Long liveConnectionId) {
        Set<Long> participants = participantsByLiveConnection.get(liveConnectionId);
        return participants == null ? Set.of() : Set.copyOf(participants);
    }

    @Override
    public boolean isLive(Long liveConnectionId) {
        return gameMasterByLiveConnection.containsKey(liveConnectionId);
    }

    @Override
    public boolean addParticipant(Long liveConnectionId, Long userId, boolean isGameMaster) {

        boolean addedToUser = currentByUser
                .computeIfAbsent(userId, id -> new HashSet<>())
                .add(liveConnectionId);
        boolean addedToLc = participantsByLiveConnection
                .computeIfAbsent(liveConnectionId, id -> new HashSet<>())
                .add(userId);

        if (isGameMaster) {
            gameMasterByLiveConnection.put(liveConnectionId, userId);
        }

        return addedToUser || addedToLc;
    }



    @Override
    public boolean removeParticipant(Long liveConnectionId, Long userId) {
        removeUserConnectionEntry(userId, liveConnectionId);
        removeLcParticipantEntry(liveConnectionId, userId);

        boolean wasGm = userId.equals(gameMasterByLiveConnection.get(liveConnectionId));
        if (wasGm) {
            gameMasterByLiveConnection.remove(liveConnectionId);
        }
        return wasGm;
    }

    private void removeLcParticipantEntry(Long liveConnectionId, Long userId) {
        Set<Long> liveConnectionParticipants = participantsByLiveConnection.get(liveConnectionId);
        if(liveConnectionParticipants != null){
            liveConnectionParticipants.remove(userId);
            if(liveConnectionParticipants.isEmpty()){
                participantsByLiveConnection.remove(liveConnectionId);
            }
        }
    }

    private void removeUserConnectionEntry(Long userId, Long liveConnectionId) {
        Set<Long> userLiveConnections = currentByUser.get(userId);
        if(userLiveConnections != null){
            userLiveConnections.remove(liveConnectionId);
            if(userLiveConnections.isEmpty()){
                currentByUser.remove(userId);
            }
        }
    }

    @Override
    public Set<Long> clearConnection(Long liveConnectionId) {
        gameMasterByLiveConnection.remove(liveConnectionId);
        Set<Long> removed = participantsByLiveConnection.remove(liveConnectionId);
        Set<Long> snapshot = removed == null ? Set.of() : Set.copyOf(removed);

        for (Long participantId : snapshot) {
            removeUserConnectionEntry(participantId, liveConnectionId);
        }

        return snapshot;
    }


    
}
