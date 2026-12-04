package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.monster.MonsterRequest;
import com.ttrp.manager.dto.monster.MonsterResponse;
import com.ttrp.manager.entity.Monster;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.entity.type.AccountStatus;
import com.ttrp.manager.entity.type.UserRole;
import com.ttrp.manager.repository.MonsterRepository;
import com.ttrp.manager.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MonsterServiceTest {

    @Mock
    private MonsterRepository monsterRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private TokenImageService tokenImageService;

    private MonsterService monsterService;
    private User testUser;

    @BeforeEach
    void setUp() {
        monsterService = new MonsterService(monsterRepository, userRepository, tokenImageService);
        testUser = User.builder()
                .id(1L)
                .username("adventurer")
                .email("adventurer@example.com")
                .password("secret")
                .userRole(UserRole.USER)
                .accountStatus(AccountStatus.ACTIVE)
                .build();
    }

    @Test
    void savesMonsterTokenUrlWithTheStatblock() {
        String tokenUrl = "/files/tokens/1/goblin.png";
        MonsterRequest request = new MonsterRequest(
                "Goblin", "2014", "Custom", "Humanoid", "1/4",
                7, 7, Map.of("armorClass", 15), tokenUrl
        );
        when(userRepository.findById(1L)).thenReturn(Optional.of(testUser));
        when(monsterRepository.save(any(Monster.class))).thenAnswer(invocation -> {
            Monster monster = invocation.getArgument(0);
            monster.setId(12L);
            return monster;
        });

        MonsterResponse response = monsterService.createMonster(1L, request);

        assertThat(response.tokenUrl()).isEqualTo(tokenUrl);
    }
}
