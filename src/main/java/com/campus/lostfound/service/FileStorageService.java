package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import com.campus.lostfound.exception.ResourceNotFoundException;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class FileStorageService {

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png", "webp");
    private static final Map<String, String> EXTENSION_TO_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private final Path rootLocation;
    private final long maxFileBytes;

    public FileStorageService(
            @Value("${app.upload.dir:uploads}") String uploadDir,
            @Value("${app.upload.max-bytes:5242880}") long maxFileBytes) {
        this.rootLocation = Paths.get(uploadDir).toAbsolutePath().normalize();
        this.maxFileBytes = maxFileBytes;
    }

    @PostConstruct
    public void init() {
        try {
            Files.createDirectories(rootLocation.resolve("items"));
            Files.createDirectories(rootLocation.resolve("evidence"));
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize upload storage directories", ex);
        }
    }

    public String storeItemImage(MultipartFile file) {
        return storeImage(file, "items");
    }

    public String storeEvidenceImage(MultipartFile file) {
        return storeImage(file, "evidence");
    }

    private String storeImage(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            return null;
        }
        if (file.getSize() > maxFileBytes) {
            throw new BadRequestException("Image exceeds maximum allowed size of " + (maxFileBytes / (1024 * 1024)) + " MB.");
        }

        String originalName = file.getOriginalFilename();
        if (originalName == null || originalName.isBlank()) {
            throw new BadRequestException("Invalid file name.");
        }
        if (originalName.contains("..") || originalName.contains("/") || originalName.contains("\\") || originalName.contains("\0")) {
            throw new BadRequestException("Unsafe file name detected.");
        }

        String ext = extractExtension(originalName);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw new BadRequestException("Unsupported file type. Allowed formats: JPG, JPEG, PNG, WEBP.");
        }

        String contentType = file.getContentType();
        if (contentType == null || !EXTENSION_TO_MIME.containsValue(contentType.toLowerCase(Locale.ROOT))) {
            throw new BadRequestException("Invalid image MIME type.");
        }

        validateMagicBytes(file, ext);

        String generatedFilename = UUID.randomUUID() + "." + ext;
        String relativeKey = folder + "/" + generatedFilename;

        try {
            Path folderPath = rootLocation.resolve(folder).normalize();
            Files.createDirectories(folderPath);
            Path targetPath = folderPath.resolve(generatedFilename).normalize();
            if (!targetPath.startsWith(folderPath)) {
                throw new BadRequestException("Invalid storage path.");
            }
            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
            return relativeKey;
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to store uploaded image.", ex);
        }
    }

    public Resource loadAsResource(String folder, String filename) {
        if (folder == null || filename == null
                || filename.contains("..") || filename.contains("/") || filename.contains("\\") || filename.contains("\0")) {
            throw new BadRequestException("Invalid file path.");
        }
        if (!"items".equals(folder) && !"evidence".equals(folder)) {
            throw new BadRequestException("Invalid storage folder.");
        }

        try {
            Path folderPath = rootLocation.resolve(folder).normalize();
            Path filePath = folderPath.resolve(filename).normalize();
            if (!filePath.startsWith(folderPath)) {
                throw new BadRequestException("Access outside storage root is prohibited.");
            }
            Resource resource = new UrlResource(filePath.toUri());
            if (!resource.exists() || !resource.isReadable()) {
                throw new ResourceNotFoundException("File not found.");
            }
            return resource;
        } catch (MalformedURLException ex) {
            throw new ResourceNotFoundException("File not found.");
        }
    }

    public String detectMimeType(String filename) {
        String ext = extractExtension(filename);
        return EXTENSION_TO_MIME.getOrDefault(ext, "application/octet-stream");
    }

    private String extractExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        if (lastDot < 0 || lastDot == filename.length() - 1) {
            return "";
        }
        return filename.substring(lastDot + 1).toLowerCase(Locale.ROOT);
    }

    private void validateMagicBytes(MultipartFile file, String ext) {
        try (InputStream is = file.getInputStream()) {
            byte[] header = is.readNBytes(12);
            if (header.length < 4) {
                throw new BadRequestException("Uploaded file is corrupted or empty.");
            }
            boolean valid = switch (ext) {
                case "jpg", "jpeg" -> (header[0] & 0xFF) == 0xFF
                        && (header[1] & 0xFF) == 0xD8
                        && (header[2] & 0xFF) == 0xFF;
                case "png" -> (header[0] & 0xFF) == 0x89
                        && header[1] == 'P' && header[2] == 'N' && header[3] == 'G';
                case "webp" -> header.length >= 12
                        && header[0] == 'R' && header[1] == 'I' && header[2] == 'F' && header[3] == 'F'
                        && header[8] == 'W' && header[9] == 'E' && header[10] == 'B' && header[11] == 'P';
                default -> false;
            };
            if (!valid) {
                throw new BadRequestException("File contents do not match the declared image format.");
            }
        } catch (IOException ex) {
            throw new BadRequestException("Could not read uploaded image.");
        }
    }
}
