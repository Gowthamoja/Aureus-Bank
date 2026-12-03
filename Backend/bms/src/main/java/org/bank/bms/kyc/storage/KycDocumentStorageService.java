package org.bank.bms.kyc.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.utils.ObjectUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class KycDocumentStorageService {

    private static final long MAX_FILE_SIZE = 5L * 1024 * 1024;
    private static final String CLOUDINARY_REFERENCE_PREFIX = "cloudinary:";
    private static final String CLOUDINARY_FOLDER = "bms/kyc";

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf", "image/jpeg", "image/png"
    );
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".pdf", ".jpg", ".jpeg", ".png"
    );

    private final Path storageLocation;
    private final String provider;
    private final Cloudinary cloudinary;
    private final HttpClient httpClient;

    /** Constructor retained for existing unit tests and local callers. */
    public KycDocumentStorageService(String uploadDirectory) {
        this(uploadDirectory, "local", "", "", "");
    }

    @Autowired
    public KycDocumentStorageService(
            @Value("${app.upload.dir:uploads/kyc}") String uploadDirectory,
            @Value("${app.upload.provider:local}") String provider,
            @Value("${cloudinary.cloud-name:}") String cloudName,
            @Value("${cloudinary.api-key:}") String apiKey,
            @Value("${cloudinary.api-secret:}") String apiSecret
    ) {
        this.storageLocation = Paths.get(uploadDirectory).toAbsolutePath().normalize();
        this.provider = provider == null ? "local" : provider.trim().toLowerCase(Locale.ROOT);
        this.cloudinary = createCloudinary(cloudName, apiKey, apiSecret);
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(15))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        if (!this.provider.equals("local") && !this.provider.equals("cloudinary")) {
            throw new IllegalStateException("Unsupported KYC storage provider: " + provider);
        }
        if (this.provider.equals("cloudinary") && this.cloudinary == null) {
            throw new IllegalStateException(
                    "Cloudinary storage is enabled but cloud name, API key, or API secret is missing"
            );
        }
    }

    private Cloudinary createCloudinary(String cloudName, String apiKey, String apiSecret) {
        if (isBlank(cloudName) || isBlank(apiKey) || isBlank(apiSecret)) {
            return null;
        }
        return new Cloudinary(ObjectUtils.asMap(
                "cloud_name", cloudName.trim(),
                "api_key", apiKey.trim(),
                "api_secret", apiSecret.trim(),
                "secure", true
        ));
    }

    public String storeFile(MultipartFile file) {
        byte[] content = validateAndRead(file);
        String extension = getExtension(file.getOriginalFilename());

        if (provider.equals("cloudinary")) {
            return storeInCloudinary(content, extension);
        }
        return storeLocally(content, extension);
    }

    private byte[] validateAndRead(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select a file");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("File size must not exceed 5 MB");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Only PDF, JPEG, and PNG files are allowed");
        }

        String originalFilename = file.getOriginalFilename();
        if (originalFilename == null || originalFilename.isBlank()) {
            throw new IllegalArgumentException("Filename is required");
        }

        String extension = getExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                    "File extension must be .pdf, .jpg, .jpeg, or .png"
            );
        }

        try {
            byte[] content = file.getBytes();
            if (!hasValidFileSignature(content, contentType)) {
                throw new IllegalArgumentException(
                        "File contents do not match the declared file type"
                );
            }
            return content;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the uploaded file", exception);
        }
    }

    private String storeLocally(byte[] content, String extension) {
        String storedFilename = UUID.randomUUID() + extension;
        Path destination = storageLocation.resolve(storedFilename).normalize();
        if (!destination.startsWith(storageLocation)) {
            throw new IllegalArgumentException("Invalid file path");
        }
        try {
            Files.createDirectories(storageLocation);
            Files.write(destination, content);
            return storedFilename;
        } catch (IOException exception) {
            throw new IllegalStateException("Could not store the uploaded file", exception);
        }
    }

    private String storeInCloudinary(byte[] content, String extension) {
        String publicId = UUID.randomUUID().toString();
        String format = extension.substring(1);
        try {
            Map<?, ?> result = cloudinary.uploader().upload(
                    content,
                    ObjectUtils.asMap(
                            "resource_type", "image",
                            "type", "authenticated",
                            "folder", CLOUDINARY_FOLDER,
                            "public_id", publicId,
                            "format", format,
                            "overwrite", false,
                            "unique_filename", false,
                            "use_filename", false
                    )
            );
            Object returnedPublicId = result.get("public_id");
            Object returnedFormat = result.get("format");
            if (returnedPublicId == null || returnedFormat == null) {
                throw new IllegalStateException("Cloudinary did not return the uploaded asset identifier");
            }
            return CLOUDINARY_REFERENCE_PREFIX + returnedPublicId + "|" + returnedFormat;
        } catch (Exception exception) {
            throw new IllegalStateException("Could not upload the KYC document to Cloudinary", exception);
        }
    }

    public Resource loadFile(String storedReference) {
        if (isBlank(storedReference)) {
            throw new IllegalArgumentException("Filename is required");
        }
        if (storedReference.startsWith(CLOUDINARY_REFERENCE_PREFIX)) {
            return loadFromCloudinary(storedReference);
        }
        return loadLocally(storedReference);
    }

    private Resource loadLocally(String filename) {
        Path filePath = storageLocation.resolve(filename).normalize();
        if (!filePath.startsWith(storageLocation)
                || filename.contains("/")
                || filename.contains("\\")
                || filename.contains("..")) {
            throw new IllegalArgumentException("Invalid filename");
        }
        if (!Files.isRegularFile(filePath) || !Files.isReadable(filePath)) {
            throw new IllegalArgumentException("Document not found");
        }
        return new FileSystemResource(filePath);
    }

    private Resource loadFromCloudinary(String reference) {
        String value = reference.substring(CLOUDINARY_REFERENCE_PREFIX.length());
        int separator = value.lastIndexOf('|');
        if (separator <= 0 || separator == value.length() - 1) {
            throw new IllegalArgumentException("Invalid Cloudinary document reference");
        }

        String publicId = value.substring(0, separator);
        String format = value.substring(separator + 1).toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains("." + format)) {
            throw new IllegalArgumentException("Unsupported Cloudinary document format");
        }
        if (cloudinary == null) {
            throw new IllegalStateException("Cloudinary credentials are not configured");
        }

        try {
            String signedUrl = cloudinary.url()
                    .resourceType("image")
                    .type("authenticated")
                    .format(format)
                    .secure(true)
                    .signed(true)
                    .generate(publicId);

            HttpRequest request = HttpRequest.newBuilder(URI.create(signedUrl))
                    .timeout(Duration.ofSeconds(30))
                    .GET()
                    .build();

            HttpResponse<InputStream> response = httpClient.send(
                    request, HttpResponse.BodyHandlers.ofInputStream()
            );

            try (InputStream responseBody = response.body()) {
                if (response.statusCode() != 200) {
                    throw new IllegalStateException(
                            "Cloudinary document retrieval failed with HTTP status " + response.statusCode()
                    );
                }

                // Read at most 5 MB + 1 byte so an oversized response is detected
                // without buffering an unbounded response in application memory.
                byte[] content = responseBody.readNBytes((int) MAX_FILE_SIZE + 1);
                if (content.length == 0 || content.length > MAX_FILE_SIZE) {
                    throw new IllegalStateException("Retrieved KYC document has an invalid size");
                }

                String expectedContentType = getContentTypeForFormat(format);
                if (!hasValidFileSignature(content, expectedContentType)) {
                    throw new IllegalStateException(
                            "Retrieved KYC document contents do not match the stored file format"
                    );
                }

                return new ByteArrayResource(content) {
                    @Override
                    public String getFilename() {
                        return UUID.randomUUID() + "." + format;
                    }
                };
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Cloudinary document retrieval was interrupted", exception);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read the KYC document from Cloudinary", exception);
        } catch (Exception exception) {
            if (exception instanceof IllegalStateException illegalStateException) {
                throw illegalStateException;
            }
            throw new IllegalStateException("Could not retrieve the KYC document from Cloudinary", exception);
        }
    }

    private String getContentTypeForFormat(String format) {
        return switch (format) {
            case "pdf" -> "application/pdf";
            case "jpg", "jpeg" -> "image/jpeg";
            case "png" -> "image/png";
            default -> throw new IllegalArgumentException("Unsupported document format");
        };
    }

    private String getExtension(String filename) {
        int lastDot = filename.lastIndexOf('.');
        return lastDot < 0 ? "" : filename.substring(lastDot).toLowerCase(Locale.ROOT);
    }

    private boolean hasValidFileSignature(byte[] content, String contentType) {
        if (contentType.equals("application/pdf")) {
            return content.length >= 5 && content[0] == '%'
                    && content[1] == 'P' && content[2] == 'D'
                    && content[3] == 'F' && content[4] == '-';
        }
        if (contentType.equals("image/jpeg")) {
            return content.length >= 3 && (content[0] & 0xFF) == 0xFF
                    && (content[1] & 0xFF) == 0xD8
                    && (content[2] & 0xFF) == 0xFF;
        }
        if (contentType.equals("image/png")) {
            byte[] signature = {
                    (byte) 0x89, 0x50, 0x4E, 0x47,
                    0x0D, 0x0A, 0x1A, 0x0A
            };
            if (content.length < signature.length) return false;
            for (int i = 0; i < signature.length; i++) {
                if (content[i] != signature[i]) return false;
            }
            return true;
        }
        return false;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
