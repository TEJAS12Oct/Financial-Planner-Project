package com.tejas.financialplanner.config;

import com.tejas.financialplanner.controller.LocalPdfController;
import com.tejas.financialplanner.service.mail.LoggingMailSender;
import com.tejas.financialplanner.service.storage.LocalFileReportStorage;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.service.report.ReportRequests;
import com.tejas.financialplanner.service.report.ReportService;
import com.tejas.financialplanner.service.storage.ReportStorage;
import com.tejas.financialplanner.exception.StorageException;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mockito;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class LocalProfileTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F'};

    @TempDir
    Path dir;

    @Test
    void storesAndReadsPdfsInTheLocalFolder() throws Exception {
        LocalFileReportStorage storage = new LocalFileReportStorage(dir);

        ReportStorage.StoredReport stored = storage.upload("a.pdf", PDF);

        assertThat(stored.key()).isEqualTo("local-reports/a.pdf");
        assertThat(stored.url()).startsWith("file:");
        assertThat(Files.readAllBytes(dir.resolve("local-reports/a.pdf"))).isEqualTo(PDF);
        assertThat(storage.download("local-reports/a.pdf")).isEqualTo(PDF);
        assertThat(storage.folder()).isEqualTo("local-reports");
    }

    @ParameterizedTest
    @ValueSource(strings = {"../outside.pdf", "local-reports/../../outside.pdf", ""})
    void neverLeavesTheLocalFolder(String key) {
        LocalFileReportStorage storage = new LocalFileReportStorage(dir);
        assertThatThrownBy(() -> storage.download(key)).isInstanceOf(StorageException.class)
                .hasMessage("invalid report path");
        assertThatThrownBy(() -> storage.download(null)).isInstanceOf(StorageException.class);
    }

    @Test
    void ioErrorsBecomeStorageErrors() throws Exception {
        LocalFileReportStorage storage = new LocalFileReportStorage(dir);
        assertThatThrownBy(() -> storage.download("local-reports/missing.pdf"))
                .hasMessage("read PDF from local folder failed");
        Files.writeString(dir.resolve("local-reports"), "a file where the folder should be");
        assertThatThrownBy(() -> storage.upload("a.pdf", PDF)).hasMessage("store PDF in local folder failed");
    }

    @Test
    void mailSenderNeverConnects() {
        LoggingMailSender sender = new LoggingMailSender();
        sender.setHost("smtp.invalid");

        sender.send(new MimeMessage(Session.getInstance(new Properties())));
        sender.send(new MimeMessage[0]);

        assertThat(sender.skipped()).isEqualTo(1);
    }

    @Test
    void localProfileRefusesProduction() {
        TejasProperties base = TestSettings.properties();
        TejasProperties production = new TejasProperties("production", base.security(), base.rateLimit(),
                base.network(), base.mail(), base.brand(), base.s3(), base.encryption());

        assertThatThrownBy(() -> new LocalProfileConfig(production)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ENV=production");
        LocalProfileConfig config = new LocalProfileConfig(base);
        assertThat(config.reportStorage(dir.toString())).isInstanceOf(LocalFileReportStorage.class);
        assertThat(config.javaMailSender()).isInstanceOf(LoggingMailSender.class);
    }

    @Test
    void localBeansExistOnlyWithTheLocalProfile() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
                .withBean(TejasProperties.class, TestSettings::properties)
                .withBean(ReportRequests.class, () -> Mockito.mock(ReportRequests.class))
                .withBean(ReportService.class, () -> Mockito.mock(ReportService.class))
                .withUserConfiguration(LocalProfileConfig.class, LocalPdfController.class);

        runner.run(context -> {
            assertThat(context).doesNotHaveBean(LocalPdfController.class);
            assertThat(context).doesNotHaveBean(ReportStorage.class);
        });
        runner.withPropertyValues("spring.profiles.active=local").run(context -> {
            assertThat(context).hasSingleBean(LocalPdfController.class);
            assertThat(context).hasSingleBean(LocalFileReportStorage.class);
            assertThat(context).hasSingleBean(LoggingMailSender.class);
        });
    }
}
