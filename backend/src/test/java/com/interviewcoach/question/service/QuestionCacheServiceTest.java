package com.interviewcoach.question.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.common.api.PageResponse;
import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.question.domain.QuestionDifficulty;
import com.interviewcoach.question.dto.QuestionDtos;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

class QuestionCacheServiceTest {

    @SuppressWarnings("unchecked")
    @Test
    void cachesCategoriesAndUsesVersionedPageKeysWithO1Invalidation() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(ops);

        QuestionCacheService cache = new QuestionCacheService(provider, new ObjectMapper());

        // Categories miss -> store
        when(ops.get(QuestionCacheService.KEY_CATEGORIES)).thenReturn(null);
        List<QuestionDtos.CategoryCountDto> loaded = cache.getOrLoadCategories(
                () -> List.of(new QuestionDtos.CategoryCountDto("Introduction", 5)));
        assertThat(loaded).hasSize(1);
        verify(ops).set(eq(QuestionCacheService.KEY_CATEGORIES), anyString(), any(Duration.class));

        // Categories hit -> loader not invoked
        when(ops.get(QuestionCacheService.KEY_CATEGORIES))
                .thenReturn("[{\"category\":\"Introduction\",\"count\":5}]");
        AtomicInteger calls = new AtomicInteger();
        List<QuestionDtos.CategoryCountDto> cached = cache.getOrLoadCategories(() -> {
            calls.incrementAndGet();
            return List.of();
        });
        assertThat(calls.get()).isZero();
        assertThat(cached).containsExactly(new QuestionDtos.CategoryCountDto("Introduction", 5));

        // Page miss under version 4 -> stores under questions:page:v4:<hash>
        when(ops.get(QuestionCacheService.KEY_VERSION)).thenReturn("4");
        PageResponse<QuestionDtos.QuestionDto> page = cache.getOrLoadPage("q=|p=0",
                () -> new PageResponse<>(List.of(new QuestionDtos.QuestionDto(
                        UuidV7.generate(), "Intro", QuestionDifficulty.EASY, "Tell me about yourself.", null, List.of())),
                        0, 20, 1, 1, false, false));
        assertThat(page.totalItems()).isEqualTo(1);
        verify(ops).set(org.mockito.ArgumentMatchers.startsWith("questions:page:v4:"), anyString(), any(Duration.class));

        // Invalidation deletes categories and increments version key (no blocking KEYS/SCAN)
        cache.invalidateAll();
        verify(redis).delete(QuestionCacheService.KEY_CATEGORIES);
        verify(ops).increment(QuestionCacheService.KEY_VERSION);
        verify(redis, never()).keys(anyString());
    }

    @SuppressWarnings("unchecked")
    @Test
    void failsOpenToLoaderWhenRedisThrows() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(anyString())).thenThrow(new RuntimeException("Redis connection lost"));

        QuestionCacheService cache = new QuestionCacheService(provider, new ObjectMapper());
        List<QuestionDtos.CategoryCountDto> result = cache.getOrLoadCategories(
                () -> List.of(new QuestionDtos.CategoryCountDto("Leadership", 4)));
        assertThat(result).containsExactly(new QuestionDtos.CategoryCountDto("Leadership", 4));
    }
}
