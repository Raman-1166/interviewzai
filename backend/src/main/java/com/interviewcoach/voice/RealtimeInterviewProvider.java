package com.interviewcoach.voice;

import java.util.UUID;

/**
 * Abstraction over voice interview transport.
 * Default implementation uses browser Web Speech API (+ optional local-only camera preview
 * and typed fallback). Future realtime voice APIs (e.g., WebRTC/WebSocket speech-to-speech)
 * plug in behind this interface without changing frontend consent or interview APIs.
 */
public interface RealtimeInterviewProvider {

    String providerName();

    Capabilities capabilities();

    ClientSessionConfig createClientSessionConfig(UUID sessionId, UUID userId);

    record Capabilities(
            boolean serverRealtimeAudio,
            boolean browserWebSpeech,
            boolean optionalLocalCameraPreview,
            boolean storesVideo,
            boolean requiresBrowserSpeechVendorDisclosure
    ) {
    }

    record ClientSessionConfig(
            String provider,
            UUID sessionId,
            String mode,
            Capabilities capabilities,
            String cameraStoragePolicy,
            String browserSpeechDisclosure
    ) {
    }
}
