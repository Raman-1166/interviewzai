package com.interviewcoach.auth.email;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

public class SmtpEmailSender implements EmailSender {

    private static final Logger log = LoggerFactory.getLogger(SmtpEmailSender.class);

    private final JavaMailSender mailSender;
    private final String fromAddress;
    private final String frontendBaseUrl;

    public SmtpEmailSender(JavaMailSender mailSender, String fromAddress, String frontendBaseUrl) {
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
        this.frontendBaseUrl = frontendBaseUrl.endsWith("/")
                ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                : frontendBaseUrl;
    }

    @Override
    public void sendVerificationEmail(String toEmail, String displayName, String rawToken) {
        String encoded = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String link = frontendBaseUrl + "/verify-email?token=" + encoded;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject("Verify your AI HR Interview Coach email");
        message.setText("Hi " + displayName + ",\n\n"
                + "Verify your email address to unlock resume upload and live interviews:\n"
                + link + "\n\n"
                + "This link expires in 24 hours. If you did not create an account, ignore this email.");
        mailSender.send(message);
        log.info("smtp_email_dispatched type=EMAIL_VERIFY");
    }

    @Override
    public void sendPasswordResetEmail(String toEmail, String displayName, String rawToken) {
        String encoded = URLEncoder.encode(rawToken, StandardCharsets.UTF_8);
        String link = frontendBaseUrl + "/reset-password?token=" + encoded;
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(toEmail);
        message.setSubject("Reset your AI HR Interview Coach password");
        message.setText("Hi " + displayName + ",\n\n"
                + "Use the link below to reset your password (valid for 30 minutes):\n"
                + link + "\n\n"
                + "If you did not request a password reset, you can ignore this email.");
        mailSender.send(message);
        log.info("smtp_email_dispatched type=PASSWORD_RESET");
    }

    @Override
    public String providerName() {
        return "smtp";
    }
}
