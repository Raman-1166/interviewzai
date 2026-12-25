package com.interviewcoach.voice;

import java.util.UUID;

public class MockBrowserSpeechRealtimeProvider implements RealtimeInterviewProvider {

    public static final String DISCLOSURE_TEXT =
            "Browser speech recognition may send your microphone audio to your browser vendor's servers "
                    + "(for example Google, Apple, or Microsoft) to generate the transcript. "
                    + "You can always type your answers instead. Optional camera preview stays strictly on your "
                    + "device — no video is ever recorded or stored.";

    private static final Capabilities CAPABILITIES = new Capabilities(
            false,
            true,
            true,
            false,
            true
    );

    @Override
    public String providerName() {
        return "mock";
    }

    @Override
    public Capabilities capabilities() {
        return CAPABILITIES;
    }

    @Override
    public ClientSessionConfig createClientSessionConfig(UUID sessionId, UUID userId) {
        return new ClientSessionConfig(
                providerName(),
                sessionId,
                "BROWSER_SPEECH_WITH_TEXT_FALLBACK",
                CAPABILITIES,
                "NO_VIDEO_STORED",
                DISCLOSURE_TEXT
        );
    }
}
