package com.ttrp.manager.entity;

import com.ttrp.manager.entity.type.LiveConnectionRole;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "live_connection_members", uniqueConstraints = @UniqueConstraint(columnNames = {"live_connection_id", "user_id"}))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LiveConnectionMember {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "live_connection_id", nullable = false)
    private LiveConnection liveConnection;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LiveConnectionRole role;
}
