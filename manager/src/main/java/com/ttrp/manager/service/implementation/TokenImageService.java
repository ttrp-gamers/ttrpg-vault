package com.ttrp.manager.service.implementation;

import com.ttrp.manager.repository.CharacterRepository;
import com.ttrp.manager.repository.MonsterRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Iterator;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@Slf4j
@RequiredArgsConstructor
public class TokenImageService {

    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024;
    private static final int MAX_IMAGE_DIMENSION = 4096;
    private static final long MAX_IMAGE_PIXELS = 16_777_216;
    private static final String PNG_CONTENT_TYPE = "image/png";
    private static final String JPEG_CONTENT_TYPE = "image/jpeg";
    private static final Pattern TOKEN_URL = Pattern.compile(
            "^/files/tokens/(\\d+)/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\\.(png|jpg)$"
    );

    private final CharacterRepository characterRepository;
    private final MonsterRepository monsterRepository;

    @Value("${app.storage.location:./storage}")
    private String storageLocation;

    public String store(MultipartFile file, Long userId) {
        if (userId == null || userId < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid user is required to store a token image.");
        }
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token image cannot be empty.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Token images must be 5 MB or smaller.");
        }

        String contentType = file.getContentType();
        String extension = extensionFor(contentType);
        byte[] imageBytes;
        try {
            imageBytes = file.getBytes();
            if (imageBytes.length > MAX_FILE_SIZE) {
                throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Token images must be 5 MB or smaller.");
            }
            validateImage(imageBytes, contentType);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Could not read the token image.", exception);
        }

        Path storageRoot = Paths.get(storageLocation).toAbsolutePath().normalize();
        Path tokenDirectory = storageRoot.resolve(Paths.get("tokens", String.valueOf(userId))).normalize();
        String fileName = UUID.randomUUID() + extension;
        Path target = tokenDirectory.resolve(fileName).normalize();
        if (!tokenDirectory.startsWith(storageRoot) || !target.startsWith(tokenDirectory)) {
            throw new IllegalStateException("Token image destination escapes the configured storage directory.");
        }

        Path temporaryFile = null;
        try {
            if (Files.isSymbolicLink(storageRoot.resolve("tokens")) || Files.isSymbolicLink(tokenDirectory)) {
                throw new IllegalStateException("Token image directories cannot be symbolic links.");
            }
            Files.createDirectories(tokenDirectory);
            if (Files.isSymbolicLink(storageRoot.resolve("tokens")) || Files.isSymbolicLink(tokenDirectory)) {
                throw new IllegalStateException("Token image directories cannot be symbolic links.");
            }
            if (!tokenDirectory.toRealPath().startsWith(storageRoot.toRealPath())) {
                throw new IllegalStateException("Token image directory resolves outside configured storage.");
            }
            temporaryFile = Files.createTempFile(tokenDirectory, ".token-", ".tmp");
            Files.write(temporaryFile, imageBytes, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE);
            try {
                Files.move(temporaryFile, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryFile, target);
            }
        } catch (IOException exception) {
            if (temporaryFile != null) {
                try {
                    Files.deleteIfExists(temporaryFile);
                } catch (IOException cleanupException) {
                    exception.addSuppressed(cleanupException);
                }
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Failed to store token image.", exception);
        }

        return "/files/tokens/" + userId + "/" + fileName;
    }

    public void validateTokenUrl(String tokenUrl, Long userId) {
        if (tokenUrl == null) {
            return;
        }

        Path imagePath = resolveTokenPath(tokenUrl, userId);
        if (!Files.isRegularFile(imagePath, LinkOption.NOFOLLOW_LINKS)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token image must be uploaded before it is assigned.");
        }
    }

    public void deleteIfUnreferencedAfterCommit(String tokenUrl, Long userId) {
        if (tokenUrl == null) {
            return;
        }

        Path imagePath;
        try {
            imagePath = resolveTokenPath(tokenUrl, userId);
        } catch (ResponseStatusException exception) {
            log.warn("Skipping cleanup for invalid token image URL belonging to user {}", userId);
            return;
        }

        Runnable cleanup = () -> {
            try {
                if (characterRepository.existsByTokenUrl(tokenUrl) || monsterRepository.existsByTokenUrl(tokenUrl)) {
                    return;
                }
                Files.deleteIfExists(imagePath);
            } catch (IOException | RuntimeException exception) {
                log.error("Failed to remove unused token image for user {}", userId, exception);
            }
        };

        if (TransactionSynchronizationManager.isSynchronizationActive()
                && TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanup.run();
                }
            });
        } else {
            cleanup.run();
        }
    }

    private String extensionFor(String contentType) {
        if (PNG_CONTENT_TYPE.equals(contentType)) {
            return ".png";
        }
        if (JPEG_CONTENT_TYPE.equals(contentType)) {
            return ".jpg";
        }
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "Only PNG and JPEG token images are supported.");
    }

    private void validateImage(byte[] bytes, String contentType) throws IOException {
        try (ImageInputStream imageInput = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            if (imageInput == null) {
                throw invalidImage();
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw invalidImage();
            }

            ImageReader reader = readers.next();
            try {
                reader.setInput(imageInput, true, true);
                String format = reader.getFormatName();
                if ((PNG_CONTENT_TYPE.equals(contentType) && !format.equalsIgnoreCase("png"))
                        || (JPEG_CONTENT_TYPE.equals(contentType) && !format.equalsIgnoreCase("jpeg")
                        && !format.equalsIgnoreCase("jpg"))) {
                    throw invalidImage();
                }

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width < 1 || height < 1 || width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION
                        || (long) width * height > MAX_IMAGE_PIXELS) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token images must be no larger than 4096 by 4096 pixels.");
                }
                if (reader.read(0) == null) {
                    throw invalidImage();
                }
            } finally {
                reader.dispose();
            }
        }
    }

    private ResponseStatusException invalidImage() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "The uploaded file is not a valid PNG or JPEG image.");
    }

    private Path resolveTokenPath(String tokenUrl, Long userId) {
        Matcher matcher = TOKEN_URL.matcher(tokenUrl);
        if (userId == null || !matcher.matches() || !String.valueOf(userId).equals(matcher.group(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token image must belong to the current user.");
        }

        Path storageRoot = Paths.get(storageLocation).toAbsolutePath().normalize();
        Path tokenDirectory = storageRoot.resolve(Paths.get("tokens", String.valueOf(userId))).normalize();
        Path imagePath = tokenDirectory.resolve(matcher.group(2) + "." + matcher.group(3)).normalize();
        if (!tokenDirectory.startsWith(storageRoot) || !imagePath.startsWith(tokenDirectory)
                || Files.isSymbolicLink(storageRoot.resolve("tokens")) || Files.isSymbolicLink(tokenDirectory)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid token image path.");
        }
        return imagePath;
    }
}
