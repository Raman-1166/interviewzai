package com.interviewcoach.storage;

import com.interviewcoach.queue.domain.BackgroundJob;
import com.interviewcoach.queue.domain.JobType;
import com.interviewcoach.queue.service.JobHandler;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Deletes orphaned resume/audio blobs queued by resume delete or account deletion jobs.
 */
@Component
public class StorageCleanupHandlers {

    static void deleteKeys(FileStorageService storage, BackgroundJob job) {
        Object rawKeys = job.getPayload().get("storageKeys");
        if (rawKeys instanceof List<?> keys) {
            for (Object key : keys) {
                if (key instanceof String s && !s.isBlank()) {
                    storage.delete(s);
                }
            }
        }
        Object single = job.getPayload().get("storageKey");
        if (single instanceof String s && !s.isBlank()) {
            storage.delete(s);
        }
    }

    @Component
    public static class SingleStorageCleanupHandler implements JobHandler {
        private final FileStorageService storage;

        public SingleStorageCleanupHandler(FileStorageService storage) {
            this.storage = storage;
        }

        @Override
        public JobType jobType() {
            return JobType.STORAGE_CLEANUP;
        }

        @Override
        public void handle(BackgroundJob job) {
            deleteKeys(storage, job);
        }
    }

    @Component
    public static class AccountDeletionCleanupHandler implements JobHandler {
        private final FileStorageService storage;

        public AccountDeletionCleanupHandler(FileStorageService storage) {
            this.storage = storage;
        }

        @Override
        public JobType jobType() {
            return JobType.ACCOUNT_DELETION_CLEANUP;
        }

        @Override
        public void handle(BackgroundJob job) {
            deleteKeys(storage, job);
        }
    }
}
