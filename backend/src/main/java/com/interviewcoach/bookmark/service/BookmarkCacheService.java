package com.interviewcoach.bookmark.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.bookmark.dto.BookmarkDtos;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class BookmarkCacheService {

    private static final Logger log = LoggerFactory.getLogger(BookmarkCacheService.class);
    private static final Duration KEYS_TTL = Duration.ofMinutes(5);

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;

    public BookmarkCacheService(ObjectProvider<StringRedisTemplate> redisProvider, ObjectMapper objectMapper) {
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
    }

    public BookmarkDtos.BookmarkKeysDto getOrLoadKeys(UUID userId, Supplier<BookmarkDtos.BookmarkKeysDto> loader) {
        String key = keysKey(userId);
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    return objectMapper.readValue(cached, BookmarkDtos.BookmarkKeysDto.class);
                }
            } catch (Exception ex) {
                log.warn("bookmark_cache_read_failed cause={}", ex.getClass().getSimpleName());
            }
        }
        BookmarkDtos.BookmarkKeysDto loaded = loader.get();
        if (redis != null) {
            try {
                Duration ttl = KEYS_TTL.plusSeconds(ThreadLocalRandom.current().nextInt(61));
                redis.opsForValue().set(key, objectMapper.writeValueAsString(loaded), ttl);
            } catch (Exception ex) {
                log.warn("bookmark_cache_write_failed cause={}", ex.getClass().getSimpleName());
            }
        }
        return loaded;
    }

    public void invalidateUser(UUID userId) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.delete(keysKey(userId));
        } catch (RuntimeException ex) {
            log.warn("bookmark_cache_invalidate_failed cause={}", ex.getClass().getSimpleName());
        }
    }

    public static String keysKey(UUID userId) {
        return "bookmarks:keys:" + userId;
    }
}
