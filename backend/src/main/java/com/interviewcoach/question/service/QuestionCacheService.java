package com.interviewcoach.question.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.question.dto.QuestionDtos;
import com.interviewcoach.security.TokenHashUtil;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * Redis cache-aside layer for the question bank using O(1) generation versioning
 * instead of blocking KEYS/SCAN invalidation. Fails open to PostgreSQL on Redis errors.
 */
@Service
public class QuestionCacheService {

    static final String KEY_CATEGORIES = "questions:categories";
    static final String KEY_VERSION = "questions:cache_ver";
    private static final Duration CATEGORIES_TTL = Duration.ofMinutes(30);
    private static final Duration PAGE_TTL = Duration.ofMinutes(10);

    private static final Logger log = LoggerFactory.getLogger(QuestionCacheService.class);
    private static final TypeReference<List<QuestionDtos.CategoryCountDto>> CATEGORIES_TYPE = new TypeReference<>() {};
    private static final TypeReference<PageResponse<QuestionDtos.QuestionDto>> PAGE_TYPE = new TypeReference<>() {};

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;

    public QuestionCacheService(ObjectProvider<StringRedisTemplate> redisProvider, ObjectMapper objectMapper) {
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
    }

    public List<QuestionDtos.CategoryCountDto> getOrLoadCategories(Supplier<List<QuestionDtos.CategoryCountDto>> loader) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                String cached = redis.opsForValue().get(KEY_CATEGORIES);
                if (cached != null) {
                    return objectMapper.readValue(cached, CATEGORIES_TYPE);
                }
            } catch (Exception ex) {
                log.warn("question_cache_read_failed key=categories cause={}", ex.getClass().getSimpleName());
            }
        }

        List<QuestionDtos.CategoryCountDto> loaded = loader.get();
        if (redis != null) {
            try {
                Duration ttl = CATEGORIES_TTL.plusSeconds(ThreadLocalRandom.current().nextInt(121));
                redis.opsForValue().set(KEY_CATEGORIES, objectMapper.writeValueAsString(loaded), ttl);
            } catch (Exception ex) {
                log.warn("question_cache_write_failed key=categories cause={}", ex.getClass().getSimpleName());
            }
        }
        return loaded;
    }

    public PageResponse<QuestionDtos.QuestionDto> getOrLoadPage(
            String canonicalQueryKey,
            Supplier<PageResponse<QuestionDtos.QuestionDto>> loader
    ) {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        String cacheKey = null;
        if (redis != null) {
            try {
                String version = redis.opsForValue().get(KEY_VERSION);
                String activeVer = version == null ? "0" : version;
                cacheKey = "questions:page:v" + activeVer + ":" + TokenHashUtil.sha256Hex(canonicalQueryKey);
                String cached = redis.opsForValue().get(cacheKey);
                if (cached != null) {
                    return objectMapper.readValue(cached, PAGE_TYPE);
                }
            } catch (Exception ex) {
                log.warn("question_cache_read_failed key=page cause={}", ex.getClass().getSimpleName());
                cacheKey = null;
            }
        }

        PageResponse<QuestionDtos.QuestionDto> loaded = loader.get();
        if (redis != null && cacheKey != null) {
            try {
                Duration ttl = PAGE_TTL.plusSeconds(ThreadLocalRandom.current().nextInt(61));
                redis.opsForValue().set(cacheKey, objectMapper.writeValueAsString(loaded), ttl);
            } catch (Exception ex) {
                log.warn("question_cache_write_failed key=page cause={}", ex.getClass().getSimpleName());
            }
        }
        return loaded;
    }

    public void invalidateAll() {
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis == null) {
            return;
        }
        try {
            redis.delete(KEY_CATEGORIES);
            redis.opsForValue().increment(KEY_VERSION);
        } catch (RuntimeException ex) {
            log.warn("question_cache_invalidate_failed cause={}", ex.getClass().getSimpleName());
        }
    }
}
