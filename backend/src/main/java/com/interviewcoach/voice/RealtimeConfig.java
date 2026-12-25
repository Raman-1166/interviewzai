package com.interviewcoach.voice;

import com.interviewcoach.config.AppProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RealtimeConfig {

    @Bean
    public RealtimeInterviewProvider realtimeInterviewProvider(AppProperties properties) {
        String provider = properties.realtime().provider();
        if ("mock".equals(provider)) {
            return new MockBrowserSpeechRealtimeProvider();
        }
        throw new IllegalStateException(
                "REALTIME_PROVIDER=" + provider + " is not yet implemented. Use 'mock' (browser speech + text fallback).");
    }
}
