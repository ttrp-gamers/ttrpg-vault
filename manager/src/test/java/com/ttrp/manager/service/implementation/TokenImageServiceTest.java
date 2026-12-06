package com.ttrp.manager.service.implementation;

import com.ttrp.manager.repository.CharacterRepository;
import com.ttrp.manager.repository.MonsterRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TokenImageServiceTest {

    @TempDir
    Path storageDirectory;

    private TokenImageService tokenImageService;
    private CharacterRepository characterRepository;
    private MonsterRepository monsterRepository;

    @BeforeEach
    void setUp() {
        characterRepository = mock(CharacterRepository.class);
        monsterRepository = mock(MonsterRepository.class);
        tokenImageService = new TokenImageService(characterRepository, monsterRepository);
        ReflectionTestUtils.setField(tokenImageService, "storageLocation", storageDirectory.toString());
    }

    @Test
    void storesValidPngUnderTheUploadingUsersDirectory() throws IOException {
        byte[] imageBytes = createPng();
        MockMultipartFile file = new MockMultipartFile("file", "token.png", "image/png", imageBytes);

        String tokenUrl = tokenImageService.store(file, 42L);
        Path storedFile = storageDirectory.resolve("tokens").resolve("42")
                .resolve(tokenUrl.substring(tokenUrl.lastIndexOf('/') + 1));

        assertThat(tokenUrl).startsWith("/files/tokens/42/").endsWith(".png");
        assertThat(Files.readAllBytes(storedFile)).containsExactly(imageBytes);
        tokenImageService.validateTokenUrl(tokenUrl, 42L);
    }

    @Test
    void rejectsTokenUrlsOwnedByAnotherUserOrOutsideTokenStorage() {
        assertThatThrownBy(() -> tokenImageService.validateTokenUrl(
                "/files/tokens/43/00000000-0000-4000-8000-000000000000.png", 42L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("belong to the current user");
        assertThatThrownBy(() -> tokenImageService.validateTokenUrl("https://example.com/token.png", 42L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("belong to the current user");
    }

    @Test
    void deletesAnUnreferencedTokenAfterRecordRemoval() throws IOException {
        String tokenUrl = tokenImageService.store(
                new MockMultipartFile("file", "token.png", "image/png", createPng()),
                42L
        );
        Path storedFile = storageDirectory.resolve("tokens").resolve("42")
                .resolve(tokenUrl.substring(tokenUrl.lastIndexOf('/') + 1));

        tokenImageService.deleteIfUnreferencedAfterCommit(tokenUrl, 42L);

        assertThat(storedFile).doesNotExist();
    }

    @Test
    void retainsTokenImagesStillReferencedByAnotherRecord() throws IOException {
        String tokenUrl = tokenImageService.store(
                new MockMultipartFile("file", "token.png", "image/png", createPng()),
                42L
        );
        Path storedFile = storageDirectory.resolve("tokens").resolve("42")
                .resolve(tokenUrl.substring(tokenUrl.lastIndexOf('/') + 1));
        when(characterRepository.existsByTokenUrl(tokenUrl)).thenReturn(true);

        tokenImageService.deleteIfUnreferencedAfterCommit(tokenUrl, 42L);

        assertThat(storedFile).exists();
    }

    @Test
    void rejectsNonImageFilesEvenWhenTheyClaimToBePng() {
        MockMultipartFile file = new MockMultipartFile("file", "token.png", "image/png", new byte[]{1, 2, 3});

        assertThatThrownBy(() -> tokenImageService.store(file, 42L))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("valid PNG or JPEG");
    }

    private byte[] createPng() throws IOException {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
