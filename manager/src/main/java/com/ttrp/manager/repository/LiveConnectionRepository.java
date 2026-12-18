package com.ttrp.manager.repository;

import com.ttrp.manager.entity.LiveConnection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LiveConnectionRepository extends JpaRepository<LiveConnection, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT connection FROM LiveConnection connection WHERE connection.id = :id")
    java.util.Optional<LiveConnection> findByIdForUpdate(@Param("id") Long id);
}
