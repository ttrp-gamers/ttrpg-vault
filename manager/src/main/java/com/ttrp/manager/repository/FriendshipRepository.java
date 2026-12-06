package com.ttrp.manager.repository;

import com.ttrp.manager.entity.Friendship;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FriendshipRepository extends JpaRepository<Friendship, Long> {

    @Query("SELECT COUNT(f) > 0 FROM Friendship f WHERE " +
            "(f.userA.id = :userA AND f.userB.id = :userB) OR (f.userA.id = :userB AND f.userB.id = :userA)")
    boolean existsBetween(@Param("userA") Long userA, @Param("userB") Long userB);

    @Query("SELECT f FROM Friendship f WHERE " +
            "(f.userA.id = :userA AND f.userB.id = :userB) OR (f.userA.id = :userB AND f.userB.id = :userA)")
    Optional<Friendship> getFriendship(@Param("userA") Long userA, @Param("userB") Long userB);

    @Query("SELECT f FROM Friendship f WHERE " +
            "(f.userA.id = :userId) OR (f.userB.id = :userId)")
    List<Friendship> getAllFriendshipsById(@Param("userId") Long userId);

    @Query("SELECT CASE WHEN f.userA.id = :userId THEN f.userB.id ELSE f.userA.id END FROM Friendship f " +
            "WHERE f.userA.id = :userId OR f.userB.id = :userId")
    List<Long> findFriendIds(@Param("userId") Long userId);
}
