package com.interviewcoach.auth.email;

public interface EmailSender {

    void sendVerificationEmail(String toEmail, String displayName, String rawToken);

    void sendPasswordResetEmail(String toEmail, String displayName, String rawToken);

    String providerName();
}
