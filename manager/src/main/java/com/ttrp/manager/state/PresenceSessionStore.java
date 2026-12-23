package com.ttrp.manager.state;

import java.util.Set;

public interface PresenceSessionStore {

    boolean addSession(Long userId, String sessionId);
    boolean removeSession(Long userId, String sessionId);
    boolean hasOpenSession(Long userId);
    Set<String> openSessions(Long userId);


}
