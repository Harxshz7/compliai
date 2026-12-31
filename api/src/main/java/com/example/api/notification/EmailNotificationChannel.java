package com.example.api.notification;

import java.nio.charset.StandardCharsets;

import jakarta.mail.internet.MimeMessage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

/** Sends HTML email through SMTP using Thymeleaf templates. */
@Component
public class EmailNotificationChannel implements NotificationChannel {

    private static final Logger log = LoggerFactory.getLogger(EmailNotificationChannel.class);

    private final JavaMailSender mailSender;
    private final TemplateEngine templateEngine;
    private final String from;

    public EmailNotificationChannel(JavaMailSender mailSender,
            TemplateEngine templateEngine,
            @Value("${app.notifications.email.from:no-reply@example.test}") String from) {
        this.mailSender = mailSender;
        this.templateEngine = templateEngine;
        this.from = from;
    }

    @Override
    public NotificationChannelType type() {
        return NotificationChannelType.EMAIL;
    }

    @Override
    public boolean enabled() {
        return true;
    }

    @Override
    public ChannelResult send(NotificationMessage message) {
        if (message.recipientEmail() == null || message.recipientEmail().isBlank()) {
            return ChannelResult.failed("Recipient has no email address");
        }
        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper =
                    new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());
            helper.setFrom(from);
            helper.setTo(message.recipientEmail());
            helper.setSubject(message.subject());
            helper.setText(render(message), true);
            if (message.unsubscribeUrl() != null) {
                mimeMessage.setHeader("List-Unsubscribe", "<" + message.unsubscribeUrl() + ">");
                mimeMessage.setHeader("List-Unsubscribe-Post", "List-Unsubscribe=One-Click");
            }
            mailSender.send(mimeMessage);
            return ChannelResult.sent(mimeMessage.getMessageID());
        } catch (Exception ex) {
            log.warn("Email delivery to {} failed: {}", message.recipientEmail(), ex.getMessage());
            return ChannelResult.failed(rootMessage(ex));
        }
    }

    private String render(NotificationMessage message) {
        Context context = new Context();
        String name = message.recipientName() == null || message.recipientName().isBlank()
                ? "there"
                : message.recipientName();
        context.setVariable("recipientName", name);
        context.setVariable("subject", message.subject());
        context.setVariable("body", message.body());
        context.setVariable("actionUrl", message.linkUrl());
        context.setVariable("unsubscribeUrl", message.unsubscribeUrl());
        return templateEngine.process(templateFor(message.eventType()), context);
    }

    private static String templateFor(NotificationEventType eventType) {
        return switch (eventType) {
            case REMINDER -> "notifications/email/reminder";
            case STATUS_CHANGE -> "notifications/email/status-change";
            case QUERY_RAISED -> "notifications/email/query-raised";
        };
    }

    private static String rootMessage(Throwable ex) {
        Throwable current = ex;
        while (current.getCause() != null && current.getCause() != current) {
            current = current.getCause();
        }
        String message = current.getMessage();
        return message == null || message.isBlank()
                ? current.getClass().getSimpleName()
                : message;
    }
}
