package com.ttrp.manager.state.implementation.inMemory;

import com.ttrp.manager.state.PresenceSessionStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;


@Component
@ConditionalOnMissingBean(PresenceSessionStore.class)
public class InMemoryPresenceSessionStore implements PresenceSessionStore {


    private final Map<Long, Set<String>> sessionsByUser = new ConcurrentHashMap<>();


    @Override
    public boolean addSession(Long userId, String sessionId) {
        AtomicBoolean first = new AtomicBoolean();
        sessionsByUser.compute(userId, (id, sessions) -> {
            Set<String> open = sessions == null ? ConcurrentHashMap.newKeySet() : sessions;
            first.set(open.isEmpty());
            open.add(sessionId);
            return open;
        });
        return first.get();
    }

    @Override
    public boolean removeSession(Long userId, String sessionId) {
        AtomicBoolean last = new AtomicBoolean();
        sessionsByUser.computeIfPresent(userId, (id, open) -> {
            if (!open.remove(sessionId)) {
                return open; // spring can fire disconnect twice for the same session
            }
            last.set(open.isEmpty());
            return open.isEmpty() ? null : open;
        });
        return last.get();
    }

    @Override
    public boolean hasOpenSession(Long userId) {
        Set<String> sessions = sessionsByUser.get(userId);
        return sessions != null && !sessions.isEmpty();
    }

    @Override
    public Set<String> openSessions(Long userId) {
        Set<String> sessions = sessionsByUser.get(userId);
        return sessions == null ? Set.of() : Set.copyOf(sessions);
    }

}
