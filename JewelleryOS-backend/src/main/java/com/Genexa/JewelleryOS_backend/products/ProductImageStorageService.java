package com.Genexa.JewelleryOS_backend.products;

import com.Genexa.JewelleryOS_backend.common.BusinessException;
import com.Genexa.JewelleryOS_backend.common.ResourceNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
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

    public static final long MAX_FILE_SIZE_BYTES = 5L * 1024 * 1024; // 5 MB for images
    public static final long MAX_VIDEO_SIZE_BYTES = 50L * 1024 * 1024; // 50 MB for videos

    private static final Map<String, String> MIME_TO_EXT = Map.of(
        "image/jpeg", "jpg",
        "image/jpg", "jpg",
        "image/png", "png",
        "image/webp", "webp",
        "image/gif", "gif",
        "video/mp4", "mp4",
        "video/webm", "webm"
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
        String mediaType,
        long sizeBytes,
        String sha256Checksum
    ) {}

    public StoredImageFile store(Long organizationId, Long productId, MultipartFile file) {
        return store(organizationId, productId, file, false);
    }

    public StoredImageFile store(Long organizationId, Long productId, MultipartFile file, boolean videoRequired) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                videoRequired ? "EMPTY_VIDEO" : "EMPTY_IMAGE",
                videoRequired ? "Please select a video file to upload." : "Please select an image file to upload.");
        }
        long maxAllowed = videoRequired ? MAX_VIDEO_SIZE_BYTES : MAX_FILE_SIZE_BYTES;
        if (file.getSize() > maxAllowed) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                videoRequired ? "VIDEO_TOO_LARGE" : "IMAGE_TOO_LARGE",
                videoRequired ? "Video exceeds the maximum allowed size of 50 MB." : "Image exceeds the maximum allowed size of 5 MB.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "MEDIA_READ_ERROR", "Could not read uploaded media file.");
        }

        if (bytes.length == 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "EMPTY_MEDIA", "Uploaded media file is empty.");
        }
        if (bytes.length > maxAllowed) {
            throw new BusinessException(HttpStatus.BAD_REQUEST,
                videoRequired ? "VIDEO_TOO_LARGE" : "IMAGE_TOO_LARGE",
                videoRequired ? "Video exceeds the maximum allowed size of 50 MB." : "Image exceeds the maximum allowed size of 5 MB.");
        }

        String detectedMime = detectSupportedMime(bytes, file.getContentType(), file.getOriginalFilename());
        if (detectedMime == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_MEDIA_FORMAT",
                videoRequired
                    ? "Unsupported video format. Only MP4 and WebM videos are allowed."
                    : "Unsupported image format. Only JPG, PNG, WebP, and GIF images are allowed.");
        }

        boolean isVideo = detectedMime.startsWith("video/");
        if (videoRequired && !isVideo) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "VIDEO_REQUIRED",
                "Please upload an MP4 or WebM video for a video slot.");
        }
        if (!videoRequired && isVideo) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "IMAGE_REQUIRED",
                "Please upload a JPG, PNG, WebP, or GIF image for an image slot.");
        }

        String ext = MIME_TO_EXT.get(detectedMime);
        String checksum = sha256Hex(bytes);
        String storageKey = "org-" + organizationId + "/prod-" + productId + "/" + UUID.randomUUID() + "." + ext;
        Path target = resolveSafePath(storageKey);

        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        } catch (IOException ex) {
            throw new BusinessException(HttpStatus.INTERNAL_SERVER_ERROR, "MEDIA_STORAGE_ERROR",
                "Failed to persist media file to storage.");
        }

        String originalName = sanitizeFilename(file.getOriginalFilename(), ext);
        return new StoredImageFile(storageKey, originalName, detectedMime, isVideo ? "video" : "image", bytes.length, checksum);
    }

    public Resource loadAsResource(String storageKey) {
        Path file = resolveSafePath(storageKey);
        if (!Files.exists(file) || !Files.isReadable(file)) {
            throw new ResourceNotFoundException("Product media file not found");
        }
        try {
            return new UrlResource(file.toUri());
        } catch (IOException ex) {
            throw new ResourceNotFoundException("Product media file cannot be read");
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
            throw new BusinessException(HttpStatus.BAD_REQUEST, "INVALID_STORAGE_KEY", "Invalid media storage key.");
        }
        return resolved;
    }

    private static String detectSupportedMime(byte[] b, String declaredContentType, String originalFilename) {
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
        // GIF: GIF87a or GIF89a
        if (b.length >= 6 && b[0] == 'G' && b[1] == 'I' && b[2] == 'F' && b[3] == '8') {
            return "image/gif";
        }
        // WebP: RIFF....WEBP
        if (b.length >= 12
            && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
            && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') {
            return "image/webp";
        }
        // MP4: ftyp at bytes 4..7
        if (b.length >= 8 && b[4] == 'f' && b[5] == 't' && b[6] == 'y' && b[7] == 'p') {
            return "video/mp4";
        }
        // WebM / EBML: 1A 45 DF A3
        if (b.length >= 4
            && (b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45
            && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) {
            return "video/webm";
        }
        String ct = declaredContentType == null ? "" : declaredContentType.toLowerCase(Locale.ROOT);
        String name = originalFilename == null ? "" : originalFilename.toLowerCase(Locale.ROOT);
        if (b.length >= 16 && (ct.equals("video/mp4") || name.endsWith(".mp4"))) {
            return "video/mp4";
        }
        if (b.length >= 16 && (ct.equals("video/webm") || name.endsWith(".webm"))) {
            return "video/webm";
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
            return "media." + ext;
        }
        String base = Paths.get(raw).getFileName().toString().replaceAll("[^a-zA-Z0-9._-]", "_");
        if (base.isBlank()) {
            return "media." + ext;
        }
        return base.length() > 200 ? base.substring(0, 200) : base;
    }
}
