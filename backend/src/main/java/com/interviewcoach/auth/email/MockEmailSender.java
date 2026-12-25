package com.interviewcoach.auth.email;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default non-SMTP email sender for tests and key-free local runs.
 * Never logs raw recipient email addresses or verification/reset tokens.
 */
public class MockEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(MockEmailSender.class);
    private final List<SentEmail> sent = new CopyOnWriteArrayList<>();

    @Override
    public void sendVerificationEmail(String toEmail, String displayName, String rawToken) {
        sent.add(new SentEmail("EMAIL_VERIFY", toEmail, rawToken));
        log.info("mock_email_dispatched type=EMAIL_VERIFY");
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String displayName, String rawToken) {
        sent.add(new SentEmail("PASSWORD_RESET", toEmail, rawToken));
        log.info("mock_email_dispatched type=PASSWORD_RESET");
    }

    @Override
    public String providerName() {
        return "mock";
    }

    public List<SentEmail> getSentEmails() {
        return List.copyOf(sent);
    }

    public void clear() {
        sent.clear();
    }

    public record SentEmail(String type, String recipient, String token) {
    }
}
