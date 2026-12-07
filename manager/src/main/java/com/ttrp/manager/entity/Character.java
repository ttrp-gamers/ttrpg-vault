package com.ttrp.manager.entity;

import com.ttrp.manager.helper.converter.JsonAttributeConverter;
import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@Entity
@Table(name = "characters")
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class Character {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String name;

    private String characterClass;

    private String species;

    private String background;

    private String alignment;

    @Column(columnDefinition = "TEXT")
    private String notes;

    @Builder.Default
    private Integer level = 1;

    @Builder.Default
    private String ruleset = "D&D 5e";

    @Column(name = "rules_version", nullable = false)
    @Builder.Default
    private String rulesVersion = "1";

    private Integer maxHp;

    private Integer currentHp;

    @Column(name = "token_url", length = 512)
    private String tokenUrl;

    @Convert(converter = JsonAttributeConverter.class)
    @Column(columnDefinition = "TEXT")
    @Builder.Default
    private Map<String, Object> attributes = new HashMap<>();

    private Instant createdAt;

    private Instant updatedAt;
}
