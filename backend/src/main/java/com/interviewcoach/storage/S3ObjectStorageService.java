package com.interviewcoach.storage;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/**
 * S3-compatible object storage (MinIO via Compose --profile s3, AWS S3, or Cloudflare R2).
 * Required when running multiple stateless backend replicas.
 */
public class S3ObjectStorageService implements FileStorageService {

    private final S3Client s3Client;
    private final String bucket;

    public S3ObjectStorageService(S3Client s3Client, String bucket) {
        this.s3Client = s3Client;
        this.bucket = bucket;
    }

    @Override
    public void store(String storageKey, byte[] content, String contentType) {
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(storageKey)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromBytes(content)
        );
    }

    @Override
    public byte[] load(String storageKey) {
        return s3Client.getObjectAsBytes(
                GetObjectRequest.builder()
                        .bucket(bucket)
                        .key(storageKey)
                        .build()
        ).asByteArray();
    }

    @Override
    public void delete(String storageKey) {
        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(bucket)
                        .key(storageKey)
                        .build()
        );
    }

    @Override
    public String providerName() {
        return "s3";
    }
}
