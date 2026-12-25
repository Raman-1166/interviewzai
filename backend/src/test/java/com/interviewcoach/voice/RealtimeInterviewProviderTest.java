package com.interviewcoach.voice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.interviewcoach.common.id.UuidV7;
import com.interviewcoach.config.AppProperties;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RealtimeInterviewProviderTest {

    private static AppProperties props(String realtimeProvider) {
        return new AppProperties(
                new AppProperties.Jwt("a-very-strong-test-secret-key-with-at-least-32-bytes", 15, 7),
                new AppProperties.Cookie(false, "Lax", "access_token", "refresh_token", "/api/v1/auth"),
                new AppProperties.Cors("http://localhost:3000"),
                new AppProperties.Auth(true, 16, 32, 1, 16384, 1, 24, 30),
                new AppProperties.Storage("local", "./target/test-uploads", 5242880, "", "us-east-1", "", "", ""),
                new AppProperties.Mail("mock", "localhost", 1025, "", "", "no-reply@interviewcoach.local"),
                new AppProperties.RateLimit(false, 10, 120, 10),
                new AppProperties.Swagger(false),
                new AppProperties.Ai("mock", "", "", "", 20, 2, 250),
                new AppProperties.Realtime(realtimeProvider)
        );
    }

    @Test
    void mockProviderDisclosesBrowserVendorAudioAndNeverStoresVideo() {
        RealtimeConfig config = new RealtimeConfig();
        RealtimeInterviewProvider provider = config.realtimeInterviewProvider(props("mock"));
        UUID sessionId = UuidV7.generate();
        RealtimeInterviewProvider.ClientSessionConfig clientCfg = provider.createClientSessionConfig(sessionId, UuidV7.generate());

        assertThat(clientCfg.provider()).isEqualTo("mock");
        assertThat(clientCfg.capabilities().storesVideo()).isFalse();
        assertThat(clientCfg.capabilities().optionalLocalCameraPreview()).isTrue();
        assertThat(clientCfg.capabilities().requiresBrowserSpeechVendorDisclosure()).isTrue();
        assertThat(clientCfg.cameraStoragePolicy()).isEqualTo("NO_VIDEO_STORED");
        assertThat(clientCfg.browserSpeechDisclosure()).contains("browser vendor");
    }

    @Test
    void unimplementedRealtimeApiProviderFailsFast() {
        RealtimeConfig config = new RealtimeConfig();
        assertThatThrownBy(() -> config.realtimeInterviewProvider(props("realtime-api")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("not yet implemented");
    }
}
