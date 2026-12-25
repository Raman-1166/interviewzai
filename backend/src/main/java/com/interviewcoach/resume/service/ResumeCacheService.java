package com.interviewcoach.resume.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.resume.dto.ResumeDtos;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class ResumeCacheService {

    private static final Logger log = LoggerFactory.getLogger(ResumeCacheService.class);
    private static final Duration ACTIVE_TTL = Duration.ofMinutes(10);

    private final ObjectProvider<StringRedisTemplate> redisProvider;
    private final ObjectMapper objectMapper;

    public ResumeCacheService(ObjectProvider<StringRedisTemplate> redisProvider, ObjectMapper objectMapper) {
        this.redisProvider = redisProvider;
        this.objectMapper = objectMapper;
    }

    public Optional<ResumeDtos.ResumeDetailDto> getOrLoadActive(
            UUID userId,
            Supplier<Optional<ResumeDtos.ResumeDetailDto>> loader
    ) {
        String key = activeKey(userId);
        StringRedisTemplate redis = redisProvider.getIfAvailable();
        if (redis != null) {
            try {
                String cached = redis.opsForValue().get(key);
                if (cached != null) {
                    return Optional.of(objectMapper.readValue(cached, ResumeDtos.ResumeDetailDto.class));
                }
            } catch (Exception ex) {
                log.warn("resume_cache_read_failed cause={}", ex.getClass().getSimpleName());
            }
        }

        Optional<ResumeDtos.ResumeDetailDto> loaded = loader.get();
        if (redis != null && loaded.isPresent()) {
            try {
                Duration ttl = ACTIVE_TTL.plusSeconds(ThreadLocalRandom.current().nextInt(61));
                redis.opsForValue().set(key, objectMapper.writeValueAsString(loaded.get()), ttl);
            } catch (Exception ex) {
                log.warn("resume_cache_write_failed cause={}", ex.getClass().getSimpleName());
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
            redis.delete(List.of(activeKey(userId), "dashboard:summary:" + userId));
        } catch (RuntimeException ex) {
            log.warn("resume_cache_invalidate_failed cause={}", ex.getClass().getSimpleName());
        }
    }

    public static String activeKey(UUID userId) {
        return "resume:active:" + userId;
    }
}
