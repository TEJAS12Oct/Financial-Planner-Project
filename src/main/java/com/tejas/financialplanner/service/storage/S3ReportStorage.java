package com.tejas.financialplanner.service.storage;

import com.tejas.financialplanner.exception.StorageException;
import com.tejas.financialplanner.config.TejasProperties;
import java.util.Locale;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

/** S3-backed report storage. Enable default encryption on the bucket. */
public class S3ReportStorage implements ReportStorage {

    private final S3Client client;
    private final String bucket;
    private final String region;
    private final String folder;

    public S3ReportStorage(S3Client client, TejasProperties.S3 config) {
        this.client = client;
        this.bucket = config.bucketName();
        this.region = config.region();
        this.folder = trimSlashes(config.publicFolder());
    }

    @Override
    public StoredReport upload(String filename, byte[] pdf) {
        String key = folder.isEmpty() ? filename : folder + "/" + filename;
        try {
            client.putObject(PutObjectRequest.builder()
                            .bucket(bucket)
                            .key(key)
                            .contentType("application/pdf")
                            .build(),
                    RequestBody.fromBytes(pdf));
        } catch (SdkException e) {
            throw new StorageException("upload PDF to S3 failed", e);
        }
        String url = String.format(Locale.ROOT, "https://%s.s3.%s.amazonaws.com/%s", bucket, region, key);
        return new StoredReport(url, key);
    }

    @Override
    public byte[] download(String key) {
        String cleanKey = key == null ? "" : key.trim();
        while (cleanKey.startsWith("/")) {
            cleanKey = cleanKey.substring(1);
        }
        if (cleanKey.isEmpty()) {
            throw new StorageException("S3 object key is required", null);
        }
        try {
            return client.getObjectAsBytes(GetObjectRequest.builder().bucket(bucket).key(cleanKey).build())
                    .asByteArray();
        } catch (SdkException e) {
            throw new StorageException("download PDF from S3 failed", e);
        }
    }

    @Override
    public String folder() {
        return folder;
    }

    static String trimSlashes(String value) {
        String text = value == null ? "" : value.trim();
        int start = 0;
        int end = text.length();
        while (start < end && text.charAt(start) == '/') {
            start++;
        }
        while (end > start && text.charAt(end - 1) == '/') {
            end--;
        }
        return text.substring(start, end);
    }
}
