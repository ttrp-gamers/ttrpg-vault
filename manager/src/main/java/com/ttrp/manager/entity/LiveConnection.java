package com.ttrp.manager.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "live_connections")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LiveConnection {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private String name;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "live_connection_owner_id", nullable = false)
    private User liveConnectionOwner;
}
