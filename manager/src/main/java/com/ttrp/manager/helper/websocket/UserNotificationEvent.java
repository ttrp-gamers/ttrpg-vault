package com.ttrp.manager.helper.websocket;

public record UserNotificationEvent(Long userId, String destination, Object payload) {
}
