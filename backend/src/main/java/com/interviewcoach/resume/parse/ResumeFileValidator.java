package com.interviewcoach.resume.parse;

import com.interviewcoach.common.error.ApiException;
import com.interviewcoach.common.error.ErrorCode;
import com.interviewcoach.config.AppProperties;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.springframework.stereotype.Component;

/**
 * Validates uploaded resumes against extension allowlist, size limit, magic bytes,
 * DOCX internal structure, macros, and zip-bomb thresholds.
 */
@Component
public class ResumeFileValidator {

    private static final String MIME_PDF = "application/pdf";
    private static final String MIME_DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final byte[] PDF_MAGIC = new byte[]{'%', 'P', 'D', 'F', '-'};
    private static final byte[] ZIP_MAGIC = new byte[]{'P', 'K', 0x03, 0x04};
    private static final int MAX_ZIP_ENTRIES = 250;
    private static final long MAX_UNCOMPRESSED_BYTES = 25L * 1024L * 1024L;

    private final long maxUploadBytes;

    public ResumeFileValidator(AppProperties properties) {
        this.maxUploadBytes = properties.storage().maxUploadBytes();
    }

    public ValidatedFile validate(String originalFilename, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new ApiException(ErrorCode.INVALID_FILE, "Uploaded file is empty.");
        }
        if (bytes.length > maxUploadBytes) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "Resume must not exceed " + (maxUploadBytes / (1024 * 1024)) + " MB.");
        }

        String sanitized = sanitizeFilename(originalFilename);
        String lower = sanitized.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf")) {
            if (!startsWith(bytes, PDF_MAGIC)) {
                throw new ApiException(ErrorCode.INVALID_FILE, "File content is not a valid PDF document.");
            }
            return new ValidatedFile(sanitized, MIME_PDF, "pdf", sha256Hex(bytes), bytes);
        }
        if (lower.endsWith(".docx")) {
            validateDocxStructure(bytes);
            return new ValidatedFile(sanitized, MIME_DOCX, "docx", sha256Hex(bytes), bytes);
        }
        throw new ApiException(ErrorCode.INVALID_FILE, "Only PDF (.pdf) and Word (.docx) resumes are supported.");
    }

    private static void validateDocxStructure(byte[] bytes) {
        if (!startsWith(bytes, ZIP_MAGIC)) {
            throw new ApiException(ErrorCode.INVALID_FILE, "File content is not a valid DOCX archive.");
        }
        boolean hasContentTypes = false;
        boolean hasDocumentXml = false;
        int entryCount = 0;
        long totalUncompressed = 0L;
        byte[] buffer = new byte[8192];

        try (ZipInputStream zis = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                entryCount++;
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw new ApiException(ErrorCode.INVALID_FILE, "DOCX archive contains too many entries.");
                }
                String name = entry.getName().toLowerCase(Locale.ROOT);
                if (name.contains("vbaproject.bin") || name.endsWith(".exe") || name.endsWith(".js")) {
                    throw new ApiException(ErrorCode.INVALID_FILE, "Macro-enabled or executable content is not allowed.");
                }
                if ("[content_types].xml".equals(name)) {
                    hasContentTypes = true;
                } else if ("word/document.xml".equals(name)) {
                    hasDocumentXml = true;
                }
                int read;
                while ((read = zis.read(buffer)) != -1) {
                    totalUncompressed += read;
                    if (totalUncompressed > MAX_UNCOMPRESSED_BYTES) {
                        throw new ApiException(ErrorCode.INVALID_FILE, "DOCX uncompressed content exceeds safety limit.");
                    }
                }
                zis.closeEntry();
            }
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INVALID_FILE, "DOCX archive could not be read safely.");
        }

        if (!hasContentTypes || !hasDocumentXml) {
            throw new ApiException(ErrorCode.INVALID_FILE, "File is not a valid DOCX document.");
        }
        if (bytes.length > 0 && totalUncompressed / (double) bytes.length > 100.0) {
            throw new ApiException(ErrorCode.INVALID_FILE, "DOCX compression ratio exceeds safety limit.");
        }
    }

    private static String sanitizeFilename(String raw) {
        if (raw == null || raw.isBlank()) {
            return "resume";
        }
        String name = raw.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\p{Cntrl}]", "").trim();
        if (name.isEmpty()) {
            return "resume";
        }
        return name.length() > 255 ? name.substring(name.length() - 255) : name;
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static String sha256Hex(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    public record ValidatedFile(
            String sanitizedFilename,
            String contentType,
            String extension,
            String sha256,
            byte[] bytes
    ) {
    }
}
