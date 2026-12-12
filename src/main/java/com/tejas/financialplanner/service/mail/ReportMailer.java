package com.tejas.financialplanner.service.mail;

import com.tejas.financialplanner.exception.MailDeliveryException;
import com.tejas.financialplanner.config.TejasProperties;
import com.tejas.financialplanner.validation.EmailAddresses;
import jakarta.mail.MessagingException;
import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

/**
 * Sends the report PDF and the SMTP test email.
 * Recipient addresses and customer names are never logged.
 */
@Component
public class ReportMailer {

    static final String REPORT_SUBJECT = "Your Tejas Financial Planning Report";
    static final String TEST_SUBJECT = "Tejas Financial Planner - SMTP Test";
    static final String TEST_BODY = "<!doctype html><html><body><h2>Tejas Financial Planner</h2><p>This is a test "
            + "email from the Tejas Financial Planner SMTP service.</p><p>If you received this message, SMTP "
            + "connectivity, authentication, sender acceptance and recipient acceptance were successful.</p>"
            + "</body></html>";
    private static final Logger LOG = LoggerFactory.getLogger(ReportMailer.class);

    private final JavaMailSender sender;
    private final TejasProperties.Mail config;
    private final String reportTemplate;

    public ReportMailer(JavaMailSender sender, TejasProperties properties) throws IOException {
        this.sender = sender;
        this.config = properties.mail();
        try (InputStream in = ReportMailer.class.getResourceAsStream("/mail/report-email.html")) {
            if (in == null) {
                throw new IOException("mail/report-email.html is missing from the classpath");
            }
            this.reportTemplate = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** Settings summary for the smtp-status endpoint. Never includes the password. */
    public record Status(boolean configured, String host, int port, String user, boolean passwordSet) {
    }

    public Status status() {
        boolean passwordSet = hasText(config.password());
        boolean configured = hasText(config.host()) && config.port() > 0 && hasText(config.username())
                && passwordSet && hasText(config.fromEmail());
        return new Status(configured, trim(config.host()), config.port(), trim(config.username()), passwordSet);
    }

    public void sendReport(String to, String customerName, String attachmentName, byte[] pdf) {
        long started = System.nanoTime();
        checkConfiguration(to);
        if (pdf == null || pdf.length == 0) {
            throw new MailDeliveryException("validate attachment: PDF attachment data is empty", null);
        }
        String name = hasText(customerName) ? customerName.trim() : "Customer";
        String html = reportTemplate.replace("{{CUSTOMER_NAME}}", HtmlUtils.htmlEscape(name));
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            address(helper, to, REPORT_SUBJECT);
            helper.setText(html, true);
            helper.addAttachment(attachmentName, new ByteArrayResource(pdf), "application/pdf");
        } catch (MessagingException e) {
            throw new MailDeliveryException("build email message: " + e.getClass().getSimpleName(), e);
        }
        send(message, "send SMTP message");
        LOG.info("SMTP server accepted report email, attachment_bytes={}, duration_ms={}", pdf.length,
                (System.nanoTime() - started) / 1_000_000);
    }

    public void sendTest(String to) {
        checkConfiguration(to);
        MimeMessage message = sender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            address(helper, to, TEST_SUBJECT);
            helper.setText(TEST_BODY, true);
        } catch (MessagingException e) {
            throw new MailDeliveryException("build email message: " + e.getClass().getSimpleName(), e);
        }
        send(message, "send SMTP test message");
        LOG.info("SMTP server accepted test email");
    }

    private void address(MimeMessageHelper helper, String to, String subject) throws MessagingException {
        try {
            helper.setFrom(new InternetAddress(config.fromEmail().trim(), trim(config.fromName()),
                    StandardCharsets.UTF_8.name()));
        } catch (UnsupportedEncodingException e) {
            throw new MessagingException("sender name could not be encoded", e);
        }
        helper.setTo(to.trim());
        helper.setSubject(subject);
    }

    private void send(MimeMessage message, String stage) {
        try {
            sender.send(message);
        } catch (MailException e) {
            // The cause can quote the recipient, so only its type goes into the message.
            LOG.error("SMTP email delivery failed at stage '{}': {}", stage, e.getClass().getSimpleName());
            throw new MailDeliveryException(stage + ": SMTP server rejected or could not be reached ("
                    + e.getClass().getSimpleName() + ")", e);
        }
    }

    private void checkConfiguration(String to) {
        if (!EmailAddresses.isValid(trim(to))) {
            throw new MailDeliveryException("validate recipient email: invalid email address", null);
        }
        if (!EmailAddresses.isValid(trim(config.fromEmail()))) {
            throw new MailDeliveryException("validate sender email: invalid email address", null);
        }
        if (!hasText(config.username())) {
            throw new MailDeliveryException("validate SMTP configuration: SMTP username is empty", null);
        }
        if (!hasText(config.password())) {
            throw new MailDeliveryException("validate SMTP configuration: SMTP password is empty", null);
        }
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }
}
