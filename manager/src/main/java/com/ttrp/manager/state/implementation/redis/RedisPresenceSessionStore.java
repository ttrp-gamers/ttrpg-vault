package com.ttrp.manager.state.implementation.redis;

import com.ttrp.manager.config.LiveStateStoreProperties;
import com.ttrp.manager.state.PresenceSessionStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;


@Component
@ConditionalOnProperty(prefix = "app.live-state", name = "store", havingValue = "redis")
public class RedisPresenceSessionStore implements PresenceSessionStore {


    private final StringRedisTemplate redisTemplate;
    private final String prefix;


    public RedisPresenceSessionStore(StringRedisTemplate redisTemplate, LiveStateStoreProperties properties){
        this.redisTemplate = redisTemplate;
        this.prefix = properties.keyPrefix();
    }


    private String sessionKey(Long userId){
        return this.prefix + ":user:" + userId + ":sessions";
    }


    @Override
    public boolean addSession(Long userId, String sessionId) {
        Long first = redisTemplate.execute(
                ADD_SESSION_SCRIPT,
                List.of(sessionKey(userId)),
                sessionId
        );
        return first != null && first == 1L;
    }


    @Override
    public boolean removeSession(Long userId, String sessionId) {
        Long last = redisTemplate.execute(
                REMOVE_SESSION_SCRIPT,
                List.of(sessionKey(userId)),
                sessionId
        );
        return last != null && last == 1L;
    }


    @Override
    public boolean hasOpenSession(Long userId) {
        Long count = redisTemplate.opsForSet().size(sessionKey(userId));
        return count != null && count > 0;
    }

    @Override
    public Set<String> openSessions(Long userId) {
        Set<String> members = redisTemplate.opsForSet().members(sessionKey(userId));
        return members.isEmpty() ? Set.of() : Set.copyOf(members);
    }




    private static final DefaultRedisScript<Long> ADD_SESSION_SCRIPT = new DefaultRedisScript<>(
            """
            local prevCount = redis.call('SCARD', KEYS[1])
            redis.call('SADD', KEYS[1], ARGV[1])
            if prevCount == 0 then
                return 1
            end
            return 0
            """,
            Long.class
    );

    private static final DefaultRedisScript<Long> REMOVE_SESSION_SCRIPT = new DefaultRedisScript<>(
            """
            local removed = redis.call('SREM', KEYS[1], ARGV[1])
            if removed == 0 then
                return 0
            end
            local remaining = redis.call('SCARD', KEYS[1])
            if remaining == 0 then
                return 1
            end
            return 0
            """,
            Long.class
    );
}
