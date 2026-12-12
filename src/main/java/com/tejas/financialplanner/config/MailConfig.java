package com.tejas.financialplanner.config;

import java.util.Properties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * SMTP client built from the {@code tejas.mail} settings. Only encrypted
 * connections are used: implicit TLS (SSL) or STARTTLS, which is required
 * rather than optional, with TLS 1.2 or higher and server identity checks.
 */
@Configuration(proxyBeanMethods = false)
@Profile("!local")
public class MailConfig {

    private static final String TIMEOUT_MS = "10000";
    private static final String WRITE_TIMEOUT_MS = "30000";

    @Bean
    public JavaMailSender javaMailSender(TejasProperties properties) {
        TejasProperties.Mail mail = properties.mail();
        JavaMailSenderImpl sender = new JavaMailSenderImpl();
        sender.setHost(mail.host().trim());
        sender.setPort(mail.port());
        sender.setUsername(trimToNull(mail.username()));
        sender.setPassword(mail.password());
        sender.setDefaultEncoding("UTF-8");
        sender.setJavaMailProperties(sessionProperties(mail));
        return sender;
    }

    public static Properties sessionProperties(TejasProperties.Mail mail) {
        String prefix = mail.useSsl() ? "mail.smtps." : "mail.smtp.";
        Properties props = new Properties();
        props.setProperty("mail.transport.protocol", mail.useSsl() ? "smtps" : "smtp");
        props.setProperty(prefix + "auth", String.valueOf(trimToNull(mail.username()) != null));
        if (mail.useSsl()) {
            props.setProperty(prefix + "ssl.enable", "true");
        } else {
            props.setProperty(prefix + "starttls.enable", "true");
            props.setProperty(prefix + "starttls.required", "true");
        }
        props.setProperty(prefix + "ssl.protocols", "TLSv1.2 TLSv1.3");
        props.setProperty(prefix + "ssl.checkserveridentity", "true");
        props.setProperty(prefix + "connectiontimeout", TIMEOUT_MS);
        props.setProperty(prefix + "timeout", TIMEOUT_MS);
        props.setProperty(prefix + "writetimeout", WRITE_TIMEOUT_MS);
        return props;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
