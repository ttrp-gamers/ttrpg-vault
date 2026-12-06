package com.ttrp.manager.helper.websocket;

import com.ttrp.manager.helper.authentication.UserIdentity;

import java.security.Principal;

public record WsPrincipal(Long userId, String username, UserIdentity identity) implements Principal {

    @Override
    public String getName() {
        return String.valueOf(userId);
    }
}
