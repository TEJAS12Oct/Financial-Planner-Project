package com.tejas.financialplanner.service.storage;

import com.tejas.financialplanner.config.StorageConfig;
import com.tejas.financialplanner.exception.StorageException;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tejas.financialplanner.TestSettings;
import com.tejas.financialplanner.config.TejasProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

class S3ReportStorageTest {

    private static final byte[] PDF = {'%', 'P', 'D', 'F'};

    private final S3Client client = mock(S3Client.class);

    @Test
    void uploadsIntoTheFolderAsPdf() {
        S3ReportStorage storage = storage("/reports/");

        ReportStorage.StoredReport stored = storage.upload("a.pdf", PDF);

        ArgumentCaptor<PutObjectRequest> request = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(client).putObject(request.capture(), any(RequestBody.class));
        assertThat(request.getValue().bucket()).isEqualTo("test-bucket");
        assertThat(request.getValue().key()).isEqualTo("reports/a.pdf");
        assertThat(request.getValue().contentType()).isEqualTo("application/pdf");
        assertThat(stored.key()).isEqualTo("reports/a.pdf");
        assertThat(stored.url()).isEqualTo("https://test-bucket.s3.ap-south-1.amazonaws.com/reports/a.pdf");
        assertThat(storage.folder()).isEqualTo("reports");
        assertThat(storage("").upload("b.pdf", PDF).key()).isEqualTo("b.pdf");
    }

    @Test
    void downloadsByKey() {
        when(client.getObjectAsBytes(any(GetObjectRequest.class)))
                .thenReturn(ResponseBytes.fromByteArray(GetObjectResponse.builder().build(), PDF));

        assertThat(storage("").download("//reports/a.pdf")).isEqualTo(PDF);
        ArgumentCaptor<GetObjectRequest> request = ArgumentCaptor.forClass(GetObjectRequest.class);
        verify(client).getObjectAsBytes(request.capture());
        assertThat(request.getValue().key()).isEqualTo("reports/a.pdf");
    }

    @Test
    void sdkErrorsBecomeStorageErrorsWithoutDetails() {
        when(client.putObject(any(PutObjectRequest.class), any(RequestBody.class)))
                .thenThrow(SdkClientException.create("network detail"));
        when(client.getObjectAsBytes(any(GetObjectRequest.class))).thenThrow(SdkClientException.create("nope"));

        assertThatThrownBy(() -> storage("").upload("a.pdf", PDF)).isInstanceOf(StorageException.class)
                .hasMessage("upload PDF to S3 failed");
        assertThatThrownBy(() -> storage("").download("a.pdf")).hasMessage("download PDF from S3 failed");
        assertThatThrownBy(() -> storage("").download(" / ")).hasMessage("S3 object key is required");
        assertThatThrownBy(() -> storage("").download(null)).hasMessage("S3 object key is required");
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {"NULL,''", "' /a/b/ ',a/b", "///,''", "a,a"})
    void trimsFolderSlashes(String value, String expected) {
        assertThat(S3ReportStorage.trimSlashes(value)).isEqualTo(expected);
    }

    @Test
    void configBuildsClientsForStaticAndDefaultCredentials() {
        StorageConfig config = new StorageConfig();
        TejasProperties withKeys = props(new TejasProperties.S3("http://localhost:9000//", "ap-south-1",
                "test-access", "test-secret", "test-bucket", ""));
        TejasProperties withRole = props(new TejasProperties.S3(" ", "ap-south-1", "", "", "test-bucket", "f"));

        try (S3Client staticClient = config.s3Client(withKeys); S3Client roleClient = config.s3Client(withRole)) {
            assertThat(staticClient.serviceClientConfiguration().endpointOverride())
                    .hasValueSatisfying(uri -> assertThat(uri).hasToString("http://localhost:9000"));
            assertThat(roleClient.serviceClientConfiguration().endpointOverride()).isEmpty();
            assertThat(config.reportStorage(roleClient, withRole).folder()).isEqualTo("f");
        }
    }

    private S3ReportStorage storage(String folder) {
        return new S3ReportStorage(client, new TejasProperties.S3("", "ap-south-1", "", "", "test-bucket", folder));
    }

    private static TejasProperties props(TejasProperties.S3 s3) {
        TejasProperties base = TestSettings.properties();
        return new TejasProperties(base.env(), base.security(), base.rateLimit(), base.network(), base.mail(),
                base.brand(), s3, base.encryption());
    }
}
