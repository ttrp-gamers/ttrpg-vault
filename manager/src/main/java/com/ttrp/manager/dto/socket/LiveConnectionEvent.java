package com.ttrp.manager.dto.socket;

// Everything broadcast on /topic/live-connection/{id}. payload is only set for CHAT (a ChatMessage).
public record LiveConnectionEvent(Type type, Long userId, Object payload) {

    public enum Type {
        JOINED,
        LEFT,
        ENDED,
        CHAT,
        MAP_STATE
    }
}
