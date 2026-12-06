package com.campus.lostfound.service;

import com.campus.lostfound.exception.BadRequestException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    private FileStorageService fileStorageService;

    @BeforeEach
    void setUp() {
        fileStorageService = new FileStorageService(tempDir.toString(), 5 * 1024 * 1024L);
        fileStorageService.init();
    }

    @Test
    void storesValidPngImageWithServerGeneratedUuidName() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        MockMultipartFile file = new MockMultipartFile("image", "backpack.png", "image/png", pngHeader);

        String stored = fileStorageService.storeItemImage(file);

        assertThat(stored).startsWith("items/").endsWith(".png");
        assertThat(stored).doesNotContain("backpack");

        String filename = stored.substring("items/".length());
        Resource loaded = fileStorageService.loadAsResource("items", filename);
        assertThat(loaded.exists()).isTrue();
    }

    @Test
    void rejectsInvalidExtension() {
        MockMultipartFile file = new MockMultipartFile("image", "script.exe", "application/octet-stream", "MZ".getBytes());

        assertThatThrownBy(() -> fileStorageService.storeItemImage(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported file type");
    }

    @Test
    void rejectsOversizedImage() {
        byte[] large = new byte[(5 * 1024 * 1024) + 100];
        large[0] = (byte) 0x89;
        large[1] = 'P';
        large[2] = 'N';
        large[3] = 'G';
        MockMultipartFile file = new MockMultipartFile("image", "huge.png", "image/png", large);

        assertThatThrownBy(() -> fileStorageService.storeItemImage(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("exceeds maximum");
    }

    @Test
    void rejectsPathTraversalFilenameAndLoadPath() {
        byte[] pngHeader = new byte[]{(byte) 0x89, 'P', 'N', 'G', 0, 0, 0, 0};
        MockMultipartFile file = new MockMultipartFile("image", "../../evil.png", "image/png", pngHeader);

        assertThatThrownBy(() -> fileStorageService.storeItemImage(file))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsafe file name");

        assertThatThrownBy(() -> fileStorageService.loadAsResource("items", "../secret.txt"))
                .isInstanceOf(BadRequestException.class);
    }
}
