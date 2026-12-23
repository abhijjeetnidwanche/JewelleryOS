package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ProductImageStorageService {

    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB

    private static final Map<String, String> MIME_TO_EXT = Map.of(
        "image/jpeg", "jpg",
        "image/jpg", "jpg",
        "image/png", "png",
        "image/webp", "webp"
    );

    private final Path rootDir;

    public ProductImageStorageService(
        @Value("${app.storage.product-images-dir:storage/product-images}") String storageDir
    ) {
        this.rootDir = Paths.get(storageDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize product image storage directory: " + this.rootDir, ex);
        }
    }

    public record StoredImageFile(
        String storageKey,
        String originalFilename,
        String contentType,
        long sizeBytes,
        String sha256Checksum
    ) {}

    public StoredImageFile store(Long organizationId, Long productId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "EMPTY_IMAGE", "Please select an image file to upload.");
        }
        if (file.getSize() > MAX_FILE_SIZE_BYTES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "IMAGE_TOO_LARGE",
                "Image exceeds the maximum allowed size of 5 MB.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "IMAGE_READ_ERROR", "Could not read uploaded image.");
        }

        if (bytes.length == 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "EMPTY_IMAGE", "Uploaded image file is empty.");
        }
        if (bytes.length > MAX_FILE_SIZE_BYTES) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "IMAGE_TOO_LARGE",
                "Image exceeds the maximum allowed size of 5 MB.");
        }

        String detectedMime = detectSupportedMime(bytes, file.getContentType());
        if (detectedMime == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_IMAGE_FORMAT",
                "Unsupported image format. Only JPG, PNG, and WebP images are allowed.");
        }

        String ext = MIME_TO_EXT.get(detectedMime);
        String checksum = sha256Hex(bytes);
        String storageKey = "org-" + organizationId + "/prod-" + productId + "/" + UUID.randomUUID() + "." + ext;
        Path target = resolveSafePath(storageKey);

        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "IMAGE_STORAGE_ERROR",
                "Failed to persist image file to storage.");
        }

        String originalName = sanitizeFilename(file.getOriginalFilename(), ext);
        return new StoredImageFile(storageKey, originalName, detectedMime, bytes.length, checksum);
    }

    public Resource loadAsResource(String storageKey) {
        Path file = resolveSafePath(storageKey);
        if (!Files.exists(file) || !Files.isReadable(file)) {
            throw new ResourceNotFoundException("Product image file not found");
        }
        try {
            return new UrlResource(file.toUri());
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Product image file cannot be read");
        }
    }

    public void deleteQuietly(String storageKey) {
        if (storageKey == null || storageKey.isBlank()) {
            return;
        }
        try {
            Path file = resolveSafePath(storageKey);
            Files.deleteIfExists(file);
        } catch (Exception ignored) {
        }
    }

    private Path resolveSafePath(String storageKey) {
        Path resolved = rootDir.resolve(storageKey).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_STORAGE_KEY", "Invalid image storage key.");
        }
        return resolved;
    }

    private static String detectSupportedMime(byte[] b, String declaredContentType) {
        // JPEG: FF D8 FF
        if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
            return "image/jpeg";
        }
        // PNG: 89 50 4E 47 0D 0A 1A 0A
        if (b.length >= 8
            && (b[0] & 0xFF) == 0x89 && b[1] == 0x50 && b[2] == 0x4E && b[3] == 0x47
            && b[4] == 0x0D && b[5] == 0x0A && b[6] == 0x1A && b[7] == 0x0A) {
            return "image/png";
        }
        // WebP: RIFF....WEBP
        if (b.length >= 12
            && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        return null;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String sanitizeFilename(String raw, String ext) {
        if (raw == null || raw.isBlank()) {
            return "image." + ext;
        }
        String base = Paths.get(raw).getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
        if (base.isBlank()) {
            return "image." + ext;
        }
        return base.length() > 200 ? base.substring(0, 200) : base;
    }
}
