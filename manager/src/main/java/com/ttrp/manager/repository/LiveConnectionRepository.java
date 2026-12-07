package com.ttrp.manager.repository;

import com.ttrp.manager.entity.LiveConnection;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LiveConnectionRepository extends JpaRepository<LiveConnection, Long> {
}
