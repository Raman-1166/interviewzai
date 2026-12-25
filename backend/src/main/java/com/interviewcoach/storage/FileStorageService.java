package com.interviewcoach.storage;

public interface FileStorageService {

    void store(String storageKey, byte[] content, String contentType);

    byte[] load(String storageKey);

    void delete(String storageKey);

    String providerName();
}
