package com.ttrp.manager.entity;


import com.ttrp.manager.entity.type.LiveConnectionInviteStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "live_connection_invites")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class LiveConnectionInvite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "live_connection_id", nullable = false)
    private LiveConnection liveConnection;

    // always the game master of the live connection at the time of sending
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sender_id", nullable = false)
    private User sender;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receiver_id", nullable = false)
    private User receiver;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LiveConnectionInviteStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    @Column
    private Instant respondedAt;
}
