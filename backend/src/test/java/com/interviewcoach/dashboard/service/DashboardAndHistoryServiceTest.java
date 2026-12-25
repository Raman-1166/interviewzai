package com.interviewcoach.dashboard.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.interviewcoach.dashboard.dto.DashboardDtos;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.jdbc.core.JdbcTemplate;

class DashboardAndHistoryServiceTest {

    @Test
    void resolvesWeakestAndStrongestDimensionsAndHandlesEmpty() {
        DashboardDtos.DimensionAveragesDto empty = new DashboardDtos.DimensionAveragesDto(null, null, null, null, null, null);
        assertThat(DashboardService.resolveWeakestAndStrongest(empty)).containsExactly(null, null);

        DashboardDtos.DimensionAveragesDto populated = new DashboardDtos.DimensionAveragesDto(
                new BigDecimal("8.50"),
                new BigDecimal("9.10"),
                new BigDecimal("6.20"),
                new BigDecimal("7.40"),
                new BigDecimal("8.00"),
                new BigDecimal("7.84")
        );
        assertThat(DashboardService.resolveWeakestAndStrongest(populated)).containsExactly("Structure", "Clarity");
    }

    @Test
    void historyEscapesLikeWildcards() {
        assertThat(HistoryService.escapeLike("100%_test\\path")).isEqualTo("100\\%\\_test\\\\path");
    }

    @SuppressWarnings("unchecked")
    @Test
    void dashboardReturnsCachedSummaryWithoutTouchingDatabase() throws Exception {
        ObjectProvider<JdbcTemplate> jdbcProvider = mock(ObjectProvider.class);
        ObjectProvider<StringRedisTemplate> redisProvider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);

        UUID userId = UUID.randomUUID();
        DashboardDtos.DashboardSummaryDto expected = new DashboardDtos.DashboardSummaryDto(
                2, 1, 5, 15, 3, true, 6, 2, "COMPLETED",
                new DashboardDtos.DimensionAveragesDto(null, null, null, null, null, new BigDecimal("7.50")),
                "Structure", "Clarity", List.of(), List.of(), true
        );
        ObjectMapper mapper = new ObjectMapper();
        when(redisProvider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.get(DashboardService.cacheKey(userId))).thenReturn(mapper.writeValueAsString(expected));

        DashboardService service = new DashboardService(jdbcProvider, redisProvider, mapper);
        DashboardDtos.DashboardSummaryDto actual = service.getSummary(userId);
        assertThat(actual.containsDemoScores()).isTrue();
        assertThat(actual.totalInterviews()).isEqualTo(2);
    }
}
