package com.ttrp.manager.repository;

import com.ttrp.manager.entity.LiveConnectionMember;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LiveConnectionMemberRepository extends JpaRepository<LiveConnectionMember, Long> {
    List<LiveConnectionMember> findAllByUserId(Long userId);

    boolean existsByLiveConnectionIdAndUserId(Long liveConnectionId, Long userId);

    Optional<LiveConnectionMember> findByLiveConnectionIdAndUserId(Long liveConnectionId, Long userId);

    @EntityGraph(attributePaths = "user")
    List<LiveConnectionMember> findAllByLiveConnectionId(Long liveConnectionId);

    @Modifying
    @Query("DELETE FROM LiveConnectionMember lcm WHERE lcm.liveConnection.id = :liveConnectionId")
    void deleteAllByLiveConnectionId(@Param("liveConnectionId") Long liveConnectionId);
}
