package com.interviewcoach.storage;

import com.interviewcoach.config.AppProperties;
import java.net.URI;
import java.nio.file.Path;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;
import software.amazon.awssdk.services.s3.S3Configuration;

@Configuration
public class StorageConfig {

    @Bean
    public FileStorageService fileStorageService(AppProperties properties) {
        AppProperties.Storage storage = properties.storage();
        if ("s3".equals(storage.provider())) {
            validateS3Config(storage);
            S3ClientBuilder builder = S3Client.builder()
                    .region(Region.of(storage.s3Region() == null || storage.s3Region().isBlank()
                            ? "us-east-1" : storage.s3Region()))
                    .credentialsProvider(StaticCredentialsProvider.create(
                            AwsBasicCredentials.create(storage.s3AccessKey(), storage.s3SecretKey())))
                    .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build());
            if (storage.s3Endpoint() != null && !storage.s3Endpoint().isBlank()) {
                builder.endpointOverride(URI.create(storage.s3Endpoint().trim()));
            }
            return new S3ObjectStorageService(builder.build(), storage.s3Bucket().trim());
        }
        return new LocalDiskStorageService(Path.of(storage.localDir()));
    }

    static void validateS3Config(AppProperties.Storage storage) {
        if (storage.s3Bucket() == null || storage.s3Bucket().isBlank()) {
            throw new IllegalStateException("S3_BUCKET is required when STORAGE_PROVIDER=s3.");
        }
        if (storage.s3AccessKey() == null || storage.s3AccessKey().isBlank()
                || storage.s3SecretKey() == null || storage.s3SecretKey().isBlank()) {
            throw new IllegalStateException("S3_ACCESS_KEY and S3_SECRET_KEY are required when STORAGE_PROVIDER=s3.");
        }
    }
}
