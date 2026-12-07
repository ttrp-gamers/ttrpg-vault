package com.ttrp.manager.service.implementation;

import com.ttrp.manager.dto.character.CharacterRequest;
import com.ttrp.manager.dto.character.CharacterResponse;
import com.ttrp.manager.entity.Character;
import com.ttrp.manager.entity.User;
import com.ttrp.manager.mapper.CharacterMapper;
import com.ttrp.manager.repository.CharacterRepository;
import com.ttrp.manager.repository.UserRepository;
import com.ttrp.manager.service.declaration.ICharacterService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class CharacterService implements ICharacterService {

    private final CharacterRepository characterRepository;
    private final UserRepository userRepository;
    private final CharacterMapper characterMapper;
    private final TokenImageService tokenImageService;

    @Override
    @Transactional
    public CharacterResponse createCharacter(Long userId, CharacterRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));
        tokenImageService.validateTokenUrl(request.tokenUrl(), userId);

        Character character = characterMapper.toEntity(request);
        character.setUser(user);
        character.setAttributes(copyAttributes(request.attributes()));

        Instant now = Instant.now();
        character.setCreatedAt(now);
        character.setUpdatedAt(now);

        // New characters start at full health when current HP is omitted.
        if (character.getCurrentHp() == null) {
            character.setCurrentHp(character.getMaxHp());
        }

        Character saved = characterRepository.save(character);
        return characterMapper.toResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<CharacterResponse> getCharactersByUser(Long userId) {
        return characterRepository.findAllByUserIdOrderByUpdatedAtDesc(userId)
                .stream()
                .map(characterMapper::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public CharacterResponse getCharacterById(Long userId, Long characterId) {
        Character character = characterRepository.findByIdAndUserId(characterId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found"));
        return characterMapper.toResponse(character);
    }

    @Override
    @Transactional
    public CharacterResponse updateCharacter(Long userId, Long characterId, CharacterRequest request) {
        Character character = characterRepository.findByIdAndUserId(characterId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found"));
        tokenImageService.validateTokenUrl(request.tokenUrl(), userId);

        String oldTokenUrl = character.getTokenUrl();
        characterMapper.updateEntity(character, request);
        character.setTokenUrl(request.tokenUrl());
        if (request.attributes() != null) {
            character.setAttributes(copyAttributes(request.attributes()));
        }
        character.setUpdatedAt(Instant.now());
        Character saved = characterRepository.save(character);
        if (!Objects.equals(oldTokenUrl, saved.getTokenUrl())) {
            tokenImageService.deleteIfUnreferencedAfterCommit(oldTokenUrl, userId);
        }
        return characterMapper.toResponse(saved);
    }

    @Override
    @Transactional
    public void deleteCharacter(Long userId, Long characterId) {
        Character character = characterRepository.findByIdAndUserId(characterId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Character not found"));
        characterRepository.delete(character);
        tokenImageService.deleteIfUnreferencedAfterCommit(character.getTokenUrl(), userId);
    }

    private HashMap<String, Object> copyAttributes(java.util.Map<String, Object> attributes) {
        Map<String, Object> source = attributes == null ? Map.of() : attributes;
        HashMap<String, Object> normalized = new LinkedHashMap<>(source);
        normalized.putIfAbsent("sheetVersion", 1);
        normalized.putIfAbsent("values", new LinkedHashMap<>(source));
        normalized.putIfAbsent("resources", new LinkedHashMap<>());
        normalized.putIfAbsent("hitDie", 8);
        normalized.putIfAbsent("autoCalculateHp", true);
        return normalized;
    }
}
