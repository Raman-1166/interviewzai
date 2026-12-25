package com.interviewcoach.auth.email;

import com.interviewcoach.config.AppProperties;
import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSenderImpl;

@Configuration
public class MailConfig {

    @Bean
    public EmailSender emailSender(AppProperties properties) {
        AppProperties.Mail mail = properties.mail();
        if ("smtp".equals(mail.provider())) {
            JavaMailSenderImpl sender = new JavaMailSenderImpl();
            sender.setHost(mail.host());
            sender.setPort(mail.port());
            if (mail.username() != null && !mail.username().isBlank()) {
                sender.setUsername(mail.username());
                sender.setPassword(mail.password());
            }
            Properties javaMail = sender.getJavaMailProperties();
            javaMail.put("mail.transport.protocol", "smtp");
            javaMail.put("mail.smtp.connectiontimeout", "5000");
            javaMail.put("mail.smtp.timeout", "5000");
            javaMail.put("mail.smtp.writetimeout", "5000");
            if (mail.username() != null && !mail.username().isBlank()) {
                javaMail.put("mail.smtp.auth", "true");
                javaMail.put("mail.smtp.starttls.enable", "true");
            }
            String firstOrigin = properties.cors().allowedOrigins().split(",")[0].trim();
            return new SmtpEmailSender(sender, mail.from(), firstOrigin);
        }
        return new MockEmailSender();
    }
}
