package com.interviewcoach.queue.service;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Exposes background_jobs depth and dead-letter counts to Prometheus for alerting.
 */
@Component
public class JobQueueMetrics implements MeterBinder {

    private final ObjectProvider<JdbcTemplate> jdbcProvider;

    public JobQueueMetrics(ObjectProvider<JdbcTemplate> jdbcProvider) {
        this.jdbcProvider = jdbcProvider;
    }

    @Override
    public void bindTo(MeterRegistry registry) {
        Gauge.builder("jobs.pending.count", this, m -> m.queryCount("status IN ('PENDING','QUEUED','FAILED')"))
                .description("Number of background jobs waiting to be processed or retried")
                .register(registry);
        Gauge.builder("jobs.dead_letter.count", this, m -> m.queryCount("status = 'DEAD_LETTER'"))
                .description("Number of background jobs routed to DEAD_LETTER")
                .register(registry);
    }

    double queryCount(String whereClause) {
        JdbcTemplate jdbc = jdbcProvider.getIfAvailable();
        if (jdbc == null) {
            return 0.0;
        }
        try {
            Long count = jdbc.queryForObject("SELECT COUNT(*) FROM background_jobs WHERE " + whereClause, Long.class);
            return count == null ? 0.0 : count.doubleValue();
        } catch (RuntimeException ignored) {
            return 0.0;
        }
    }
}
