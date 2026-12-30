package com.ttrp.manager.entity;

import jakarta.persistence.*;
import lombok.*;
import com.ttrp.manager.entity.map.Map;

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "selected_map_id",
            foreignKey = @ForeignKey(
                    name = "fk_live_connections_selected_map",
                    foreignKeyDefinition = "FOREIGN KEY (selected_map_id) REFERENCES maps(id) ON DELETE SET NULL"
            )
    )
    private Map selectedMap;

    @Column(name = "map_state", columnDefinition = "TEXT")
    private String mapState;
}
