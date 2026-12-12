package com.tejas.financialplanner.service.mail;

import com.tejas.financialplanner.config.MailConfig;
import com.tejas.financialplanner.exception.MailDeliveryException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import jakarta.mail.Multipart;
import jakarta.mail.Part;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

/** Messages are built for real and captured instead of sent. Addresses are synthetic. */
class ReportMailerTest {

    private static final String TO = "customer@example.com";
    private static final byte[] PDF = {'%', 'P', 'D', 'F'};

    private final JavaMailSender sender = mock(JavaMailSender.class);

    ReportMailerTest() {
        when(sender.createMimeMessage()).thenAnswer(inv -> new MimeMessage(Session.getInstance(new Properties())));
    }

    @Test
    void reportEmailHasEscapedNameAndPdfAttachment() throws Exception {
        mailer(TestSettings.mail(false)).sendReport(" " + TO + " ", "<Test & Co>", "report.pdf", PDF);

        MimeMessage message = sent();
        assertThat(message.getSubject()).isEqualTo(ReportMailer.REPORT_SUBJECT);
        assertThat(message.getAllRecipients()[0]).hasToString(TO);
        assertThat(message.getFrom()[0].toString()).contains("reports@example.com", "Tejas");
        Multipart parts = (Multipart) message.getContent();
        boolean attachment = false;
        StringBuilder html = new StringBuilder();
        collect(parts, html);
        for (int i = 0; i < parts.getCount(); i++) {
            attachment |= Part.ATTACHMENT.equalsIgnoreCase(parts.getBodyPart(i).getDisposition())
                    && "report.pdf".equals(parts.getBodyPart(i).getFileName());
        }
        assertThat(attachment).isTrue();
        assertThat(html).contains("Dear &lt;Test &amp; Co&gt;,").doesNotContain("{{CUSTOMER_NAME}}");
    }

    @Test
    void blankNameFallsBackToCustomer() throws Exception {
        mailer(TestSettings.mail(false)).sendReport(TO, " ", "report.pdf", PDF);
        StringBuilder html = new StringBuilder();
        collect((Multipart) sent().getContent(), html);
        assertThat(html).contains("Dear Customer,");
    }

    @Test
    void testEmailIsSent() throws Exception {
        mailer(TestSettings.mail(false)).sendTest(TO);

        MimeMessage message = sent();
        assertThat(message.getSubject()).isEqualTo(ReportMailer.TEST_SUBJECT);
        assertThat(message.getContent().toString()).contains("SMTP connectivity");
    }

    @Test
    void invalidInputIsRejectedBeforeSending() {
        ReportMailer mailer = mailer(TestSettings.mail(false));

        assertThatThrownBy(() -> mailer.sendTest("Name <" + TO + ">"))
                .hasMessage("validate recipient email: invalid email address");
        assertThatThrownBy(() -> mailer.sendTest(null)).hasMessageContaining("recipient");
        assertThatThrownBy(() -> mailer.sendReport(TO, "x", "r.pdf", new byte[0]))
                .hasMessage("validate attachment: PDF attachment data is empty");
        assertThatThrownBy(() -> mailer.sendReport(TO, "x", "r.pdf", null)).hasMessageContaining("attachment");
        assertThatThrownBy(() -> mailer(mail("", "pw", "reports@example.com")).sendTest(TO))
                .hasMessageContaining("SMTP username is empty");
        assertThatThrownBy(() -> mailer(mail("user", " ", "reports@example.com")).sendTest(TO))
                .hasMessageContaining("SMTP password is empty");
        assertThatThrownBy(() -> mailer(mail("user", "pw", "not-an-email")).sendTest(TO))
                .hasMessageContaining("sender email");
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void smtpFailuresDoNotLeakTheRecipient() {
        doThrow(new MailSendException("550 rejected " + TO)).when(sender).send(any(MimeMessage.class));

        assertThatThrownBy(() -> mailer(TestSettings.mail(false)).sendTest(TO))
                .isInstanceOf(MailDeliveryException.class)
                .hasMessageStartingWith("send SMTP test message:")
                .hasMessageNotContaining(TO);
        assertThatThrownBy(() -> mailer(TestSettings.mail(false)).sendReport(TO, "n", "r.pdf", PDF))
                .hasMessageStartingWith("send SMTP message:");
    }

    @Test
    void statusNeverIncludesThePassword() {
        ReportMailer.Status status = mailer(TestSettings.mail(false)).status();
        assertThat(status.configured()).isTrue();
        assertThat(status.passwordSet()).isTrue();
        assertThat(status.toString()).doesNotContain("test-password");

        ReportMailer.Status incomplete = mailer(mail(null, null, "reports@example.com")).status();
        assertThat(incomplete.configured()).isFalse();
        assertThat(incomplete.user()).isEmpty();
    }

    @Test
    void sessionUsesTlsOnlyWithIdentityChecks() {
        Properties starttls = MailConfig.sessionProperties(TestSettings.mail(false));
        assertThat(starttls).containsEntry("mail.smtp.starttls.required", "true")
                .containsEntry("mail.smtp.ssl.protocols", "TLSv1.2 TLSv1.3")
                .containsEntry("mail.smtp.ssl.checkserveridentity", "true")
                .containsEntry("mail.smtp.auth", "true");

        TejasProperties.Mail ssl = new TejasProperties.Mail("smtp.example.test", 465, "", "", "reports@example.com",
                "Tejas", false, true, false);
        assertThat(MailConfig.sessionProperties(ssl)).containsEntry("mail.transport.protocol", "smtps")
                .containsEntry("mail.smtps.ssl.enable", "true").containsEntry("mail.smtps.auth", "false");

        JavaMailSenderImpl built = (JavaMailSenderImpl) new MailConfig().javaMailSender(TestSettings.properties());
        assertThat(built.getHost()).isEqualTo("smtp.example.test");
        assertThat(built.getUsername()).isEqualTo("test-user");
    }

    private MimeMessage sent() {
        ArgumentCaptor<MimeMessage> captor = ArgumentCaptor.forClass(MimeMessage.class);
        verify(sender).send(captor.capture());
        return captor.getValue();
    }

    private static void collect(Multipart multipart, StringBuilder text) throws Exception {
        for (int i = 0; i < multipart.getCount(); i++) {
            Object content = multipart.getBodyPart(i).getContent();
            if (content instanceof Multipart nested) {
                collect(nested, text);
            } else if (content instanceof String s) {
                text.append(s);
            }
        }
    }

    private ReportMailer mailer(TejasProperties.Mail mail) {
        TejasProperties base = TestSettings.properties();
        TejasProperties props = TestSettings.properties(base.security(), base.rateLimit(), List.of(), mail, "");
        try {
            return new ReportMailer(sender, props);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static TejasProperties.Mail mail(String user, String password, String from) {
        return new TejasProperties.Mail("smtp.example.test", 587, user, password, from, "Tejas", true, false,
                false);
    }
}
