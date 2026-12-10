package com.ttrp.manager.repository;

import com.ttrp.manager.entity.LiveConnectionInvite;
import com.ttrp.manager.entity.type.LiveConnectionInviteStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface LiveConnectionInviteRepository extends JpaRepository<LiveConnectionInvite, Long> {

    @Query("SELECT lci FROM LiveConnectionInvite lci JOIN FETCH lci.liveConnection JOIN FETCH lci.sender JOIN FETCH lci.receiver " +
            "WHERE lci.id = :id AND lci.receiver.id = :receiverId AND lci.status = :status")
    Optional<LiveConnectionInvite> findByIdAndReceiverIdAndStatus(
            @Param("id") Long id,
            @Param("receiverId") Long receiverId,
            @Param("status") LiveConnectionInviteStatus status
    );

    @Query("SELECT lci FROM LiveConnectionInvite lci JOIN FETCH lci.liveConnection JOIN FETCH lci.sender JOIN FETCH lci.receiver " +
            "WHERE lci.id = :id AND lci.sender.id = :senderId AND lci.status = :status")
    Optional<LiveConnectionInvite> findByIdAndSenderIdAndStatus(
            @Param("id") Long id,
            @Param("senderId") Long senderId,
            @Param("status") LiveConnectionInviteStatus status
    );

    @Query("SELECT lci FROM LiveConnectionInvite lci JOIN FETCH lci.liveConnection JOIN FETCH lci.sender JOIN FETCH lci.receiver " +
            "WHERE lci.receiver.id = :receiverId AND lci.status = :status")
    List<LiveConnectionInvite> findByReceiverIdAndStatus(
            @Param("receiverId") Long receiverId,
            @Param("status") LiveConnectionInviteStatus status
    );

    @Query("SELECT lci FROM LiveConnectionInvite lci JOIN FETCH lci.liveConnection JOIN FETCH lci.sender JOIN FETCH lci.receiver " +
            "WHERE lci.sender.id = :senderId AND lci.status = :status")
    List<LiveConnectionInvite> findBySenderIdAndStatus(
            @Param("senderId") Long senderId,
            @Param("status") LiveConnectionInviteStatus status
    );

    @Query("SELECT COUNT(lci) > 0 FROM LiveConnectionInvite lci WHERE lci.status = 'PENDING' " +
            "AND lci.liveConnection.id = :liveConnectionId AND lci.receiver.id = :receiverId")
    boolean existsPendingForLiveConnection(@Param("liveConnectionId") Long liveConnectionId, @Param("receiverId") Long receiverId);

    @Modifying
    @Query("DELETE FROM LiveConnectionInvite lci WHERE lci.liveConnection.id = :liveConnectionId")
    void deleteAllByLiveConnectionId(@Param("liveConnectionId") Long liveConnectionId);
}
