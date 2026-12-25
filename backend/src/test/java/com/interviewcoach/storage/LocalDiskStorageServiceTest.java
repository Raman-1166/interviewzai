package com.interviewcoach.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewcoach.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LocalDiskStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void storesLoadsDeletesAndBlocksPathTraversal() {
        LocalDiskStorageService storage = new LocalDiskStorageService(tempDir);
        byte[] data = "sample-pdf-bytes".getBytes(StandardCharsets.UTF_8);

        storage.store("resumes/01900000-test.pdf", data, "application/pdf");
        assertThat(storage.load("resumes/01900000-test.pdf")).isEqualTo(data);

        storage.delete("resumes/01900000-test.pdf");
        storage.delete("resumes/does-not-exist.pdf"); // idempotent

        assertThatThrownBy(() -> storage.store("../escape.pdf", data, "application/pdf"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.load("/etc/passwd"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void storageConfigValidatesRequiredS3Settings() {
        assertThatThrownBy(() -> StorageConfig.validateS3Config(
                new AppProperties.Storage("s3", "./data", 5242880, "http://minio:9000", "us-east-1", "", "ak", "sk")))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> StorageConfig.validateS3Config(
                new AppProperties.Storage("s3", "./data", 5242880, "http://minio:9000", "us-east-1", "bucket", "", "sk")))
                .isInstanceOf(IllegalStateException.class);
    }
}
