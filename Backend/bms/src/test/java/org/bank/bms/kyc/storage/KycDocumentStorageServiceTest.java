package org.bank.bms.kyc.storage;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.mock.web.MockMultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class KycDocumentStorageServiceTest {

    @TempDir
    Path tempDir;

    private KycDocumentStorageService createStorageService() {
        return new KycDocumentStorageService(
                tempDir.resolve("kyc").toString()
        );
    }

    @Test
    void shouldStoreValidPdfFile() throws IOException {
        KycDocumentStorageService storageService =
                createStorageService();

        byte[] content = "%PDF-1.4 test document"
                .getBytes();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                content
        );

        String storedFilename = storageService.storeFile(file);

        Path storedFile = tempDir.resolve("kyc")
                .resolve(storedFilename);

        assertTrue(Files.exists(storedFile));
        assertNotEquals("identity.pdf", storedFilename);
        assertTrue(storedFilename.endsWith(".pdf"));
        assertArrayEquals(content, Files.readAllBytes(storedFile));
    }

    @Test
    void shouldRejectNullFile() {
        KycDocumentStorageService storageService =
                createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(null)
        );
    }

    @Test
    void shouldRejectEmptyFile() {
        KycDocumentStorageService storageService =
                createStorageService();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                new byte[0]
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldRejectUnsupportedContentType() {
        KycDocumentStorageService storageService =
                createStorageService();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.txt",
                "text/plain",
                "test document".getBytes()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldRejectNullContentType() {
        KycDocumentStorageService storageService =
                createStorageService();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.pdf",
                null,
                "%PDF-1.4 test document".getBytes()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldRejectFilenameWithoutExtension() {
        KycDocumentStorageService storageService =
                createStorageService();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity",
                "application/pdf",
                "%PDF-1.4 test document".getBytes()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldRejectUnsupportedFileExtension() {
        KycDocumentStorageService storageService =
                createStorageService();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.exe",
                "application/pdf",
                "%PDF-1.4 test document".getBytes()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldRejectFileLargerThan5MB() {
        KycDocumentStorageService storageService =
                createStorageService();

        byte[] largeContent = new byte[5 * 1024 * 1024 + 1];
        largeContent[0] = '%';
        largeContent[1] = 'P';
        largeContent[2] = 'D';
        largeContent[3] = 'F';
        largeContent[4] = '-';

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                largeContent
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldRejectPdfWithInvalidFileSignature() {
        KycDocumentStorageService storageService =
                createStorageService();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                "This is not a real PDF".getBytes()
        );

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.storeFile(file)
        );
    }

    @Test
    void shouldStoreValidJpegFile() throws IOException {
        KycDocumentStorageService storageService =
                createStorageService();

        byte[] content = {
                (byte) 0xFF,
                (byte) 0xD8,
                (byte) 0xFF,
                0x01,
                0x02
        };

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.jpg",
                "image/jpeg",
                content
        );

        String storedFilename = storageService.storeFile(file);

        Path storedFile = tempDir.resolve("kyc")
                .resolve(storedFilename);

        assertTrue(Files.exists(storedFile));
        assertTrue(storedFilename.endsWith(".jpg"));
        assertArrayEquals(content, Files.readAllBytes(storedFile));
    }

    @Test
    void shouldStoreValidPngFile() throws IOException {
        KycDocumentStorageService storageService =
                createStorageService();

        byte[] content = {
                (byte) 0x89,
                0x50,
                0x4E,
                0x47,
                0x0D,
                0x0A,
                0x1A,
                0x0A,
                0x01
        };

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.png",
                "image/png",
                content
        );

        String storedFilename = storageService.storeFile(file);

        Path storedFile = tempDir.resolve("kyc")
                .resolve(storedFilename);

        assertTrue(Files.exists(storedFile));
        assertTrue(storedFilename.endsWith(".png"));
        assertArrayEquals(content, Files.readAllBytes(storedFile));
    }

    @Test
    void shouldLoadStoredFile() throws IOException {
        KycDocumentStorageService storageService =
                createStorageService();

        byte[] content = "%PDF-1.4 test document"
                .getBytes();

        MockMultipartFile file = new MockMultipartFile(
                "file",
                "identity.pdf",
                "application/pdf",
                content
        );

        String storedFilename = storageService.storeFile(file);

        Resource resource = storageService.loadFile(storedFilename);

        assertTrue(resource.exists());
        assertTrue(resource.isReadable());
        assertArrayEquals(content, resource.getInputStream().readAllBytes());
    }

    @Test
    void shouldRejectNullFilenameWhenLoadingFile() {
        KycDocumentStorageService storageService =
                createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.loadFile(null)
        );
    }

    @Test
    void shouldRejectBlankFilenameWhenLoadingFile() {
        KycDocumentStorageService storageService =
                createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.loadFile(" ")
        );
    }

    @Test
    void shouldRejectMissingFileWhenLoadingFile() {
        KycDocumentStorageService storageService =
                createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.loadFile("missing.pdf")
        );
    }

    @Test
    void shouldRejectPathTraversalWhenLoadingFile() {
        KycDocumentStorageService storageService =
                createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.loadFile("../outside.pdf")
        );
    }

    @Test
    void shouldRejectFilenameContainingDirectorySeparator() {
        KycDocumentStorageService storageService =
                createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.loadFile("folder/identity.pdf")
        );
    }

    @Test
    void shouldRejectUnsupportedStorageProvider() {
        assertThrows(
                IllegalStateException.class,
                () -> new KycDocumentStorageService(
                        tempDir.resolve("kyc").toString(),
                        "invalid",
                        "",
                        "",
                        ""
                )
        );
    }

    @Test
    void shouldRequireCloudinaryCredentialsWhenCloudinaryIsEnabled() {
        assertThrows(
                IllegalStateException.class,
                () -> new KycDocumentStorageService(
                        tempDir.resolve("kyc").toString(),
                        "cloudinary",
                        "",
                        "",
                        ""
                )
        );
    }

    @Test
    void shouldRejectMalformedCloudinaryReference() {
        KycDocumentStorageService storageService = createStorageService();

        assertThrows(
                IllegalArgumentException.class,
                () -> storageService.loadFile("cloudinary:invalid-reference")
        );
    }

}