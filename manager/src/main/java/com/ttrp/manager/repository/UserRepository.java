package com.ttrp.manager.repository;

import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.PlayerStatus;
import com.ttrp.manager.entity.type.UserRole;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;



public interface UserRepository extends JpaRepository<User, Long>, JpaSpecificationExecutor<User> {

    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByUsername(String username);
    boolean existsByUserRole(UserRole userRole);

    @Transactional
    @Modifying
    @Query("UPDATE User u SET u.playerStatus = :status WHERE u.playerStatus <> :status")
    int resetAllPlayerStatuses(@Param("status") PlayerStatus status);
}
