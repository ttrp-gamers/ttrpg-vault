package com.ttrp.manager.state.implementation.redis;

import com.ttrp.manager.config.LiveStateStoreProperties;
import com.ttrp.manager.state.LiveConnectionStateStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;


@Component
@ConditionalOnProperty(prefix = "app.live-state", name = "store", havingValue = "redis")
public class RedisLiveConnectionStateStore implements LiveConnectionStateStore {


    private final StringRedisTemplate redisTemplate;
    private final String prefix;

    private RedisLiveConnectionStateStore(StringRedisTemplate redisTemplate, LiveStateStoreProperties properties){
        this.redisTemplate = redisTemplate;
        this.prefix = properties.keyPrefix();
    }

    private String userConnectionsKey(Long userId){
        return prefix + ":user:" + userId + ":active-lcs";
    }

    private String lcParticipantsKey(Long liveConnectionId){
        return prefix + ":lc:" + liveConnectionId + ":participants";
    }

    private String lcGameMasterKey(Long liveConnectionId){
        return prefix + ":lc:" + liveConnectionId + ":gm";

    }


    @Override
    public Set<Long> currentConnection(Long userId) {
        Set<String> members = redisTemplate.opsForSet().members(userConnectionsKey(userId));
        if(members==null || members.isEmpty()){
            return Set.of();
        }
        return members.stream().map(Long::valueOf).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean isMember(Long liveConnectionId, Long userId) {
        Boolean inUserSet = redisTemplate.opsForSet()
                .isMember(userConnectionsKey(userId), String.valueOf(liveConnectionId));
        Boolean inLcSet = redisTemplate.opsForSet()
                .isMember(lcParticipantsKey(liveConnectionId), String.valueOf(userId));
        return Boolean.TRUE.equals(inUserSet) && Boolean.TRUE.equals(inLcSet);
    }

    @Override
    public Optional<Long> gameMaster(Long liveConnectionId) {
        String val = redisTemplate.opsForValue().get(lcGameMasterKey(liveConnectionId));
        return val == null ? Optional.empty() : Optional.of(Long.valueOf(val));
    }

    @Override
    public Set<Long> participants(Long liveConnectionId) {
        Set<String> members = redisTemplate.opsForSet().members(lcParticipantsKey(liveConnectionId));
        if(members == null || members.isEmpty()){
            return Set.of();
        }
        return members.stream().map(Long::valueOf).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public boolean isLive(Long liveConnectionId) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(lcGameMasterKey(liveConnectionId)));
    }

    @Override
    public boolean addParticipant(Long liveConnectionId, Long userId, boolean isGameMaster) {
        Long added = redisTemplate.execute(
                ADD_PARTICIPANT_SCRIPT,
                List.of(
                        userConnectionsKey(userId),
                        lcParticipantsKey(liveConnectionId),
                        lcGameMasterKey(liveConnectionId)
                ),
                String.valueOf(liveConnectionId),
                String.valueOf(userId),
                isGameMaster ? 1 : 0
        );
        return added != null && added == 1L;
    }

    @Override
    public boolean removeParticipant(Long liveConnectionId, Long userId) {
        Long wasGameMaster = redisTemplate.execute(
                REMOVE_PARTICIPANT_SCRIPT,
                List.of(
                        userConnectionsKey(userId),
                        lcParticipantsKey(liveConnectionId),
                        lcGameMasterKey(liveConnectionId)
                ),
                String.valueOf(liveConnectionId),
                String.valueOf(userId)
        );
        return wasGameMaster != null && wasGameMaster == 1L;

    }

    @Override
    public Set<Long> clearConnection(Long liveConnectionId) {
        List<Object> members = redisTemplate.execute(
                CLEAR_CONNECTION_SCRIPT,
                List.of(
                        lcParticipantsKey(liveConnectionId),
                        lcGameMasterKey(liveConnectionId)
                ),
                prefix + ":user:",
                String.valueOf(liveConnectionId)
        );
        if (members == null || members.isEmpty()){
            return Set.of();
        }
        return members.stream()
                .map(Object::toString)
                .map(Long::valueOf)
                .collect(Collectors.toUnmodifiableSet());
    }





    private static final DefaultRedisScript<Long> ADD_PARTICIPANT_SCRIPT = new DefaultRedisScript<>(
            """
            local userConnsKey = KEYS[1]
            local lcParticipantsKey = KEYS[2]
            local lcGmKey = KEYS[3]
            local lcId = ARGV[1]
            local userId = ARGV[2]
            local isGm = ARGV[3]

            local addedToUser = redis.call('SADD', userConnsKey, lcId)
            local addedToLc = redis.call('SADD', lcParticipantsKey, userId)
            if isGm == '1' then
                redis.call('SET', lcGmKey, userId)
            end

            if addedToUser == 1 or addedToLc == 1 then
                return 1
            end
            return 0
            """,
            Long.class
    );

    private static final DefaultRedisScript<Long> REMOVE_PARTICIPANT_SCRIPT = new DefaultRedisScript<>(
            """
            local userConnsKey = KEYS[1]
            local lcParticipantsKey = KEYS[2]
            local lcGmKey = KEYS[3]
            local lcId = ARGV[1]
            local userId = ARGV[2]

            redis.call('SREM', userConnsKey, lcId)
            redis.call('SREM', lcParticipantsKey, userId)

            local gm = redis.call('GET', lcGmKey)
            if gm == userId then
                redis.call('DEL', lcGmKey)
                return 1
            end
            return 0
            """,
            Long.class
    );

    private static final DefaultRedisScript<List> CLEAR_CONNECTION_SCRIPT = new DefaultRedisScript<>(
            """
            local lcParticipantsKey = KEYS[1]
            local lcGmKey = KEYS[2]
            local userKeyPrefix = ARGV[1]
            local lcId = ARGV[2]

            local members = redis.call('SMEMBERS', lcParticipantsKey)
            redis.call('DEL', lcGmKey, lcParticipantsKey)

            for _, memberId in ipairs(members) do
                redis.call('SREM', userKeyPrefix .. memberId .. ':active-lcs', lcId)
            end

            return members
            """,
            List.class
    );



}
