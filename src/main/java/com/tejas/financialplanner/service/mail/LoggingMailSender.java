package com.tejas.financialplanner.service.mail;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/**
 * Mail sender for the "local" profile: builds messages but never connects to
 * an SMTP server. Only the number of messages is logged, never addresses.
 */
public class LoggingMailSender extends JavaMailSenderImpl {

    private static final Logger LOG = LoggerFactory.getLogger(LoggingMailSender.class);

    private int skipped;

    @Override
    protected void doSend(MimeMessage[] mimeMessages, Object[] originalMessages) {
        skipped += mimeMessages == null ? 0 : mimeMessages.length;
        LOG.info("local profile: email not sent ({} message(s) skipped)", skipped);
    }

    public int skipped() {
        return skipped;
    }
}
