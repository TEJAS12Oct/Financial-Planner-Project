package com.tejas.financialplanner.config;

import com.tejas.financialplanner.service.storage.ReportStorage;
import com.tejas.financialplanner.service.storage.S3ReportStorage;
import java.net.URI;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3ClientBuilder;

/** S3 client and report storage beans; the "local" profile replaces them (LocalProfileConfig). */
@Configuration(proxyBeanMethods = false)
@Profile("!local")
public class StorageConfig {

    private static final Duration CALL_TIMEOUT = Duration.ofSeconds(60);

    @Bean(destroyMethod = "close")
    public S3Client s3Client(TejasProperties properties) {
        TejasProperties.S3 config = properties.s3();
        S3ClientBuilder builder = S3Client.builder()
                .region(Region.of(config.region()))
                .httpClientBuilder(UrlConnectionHttpClient.builder()
                        .connectionTimeout(Duration.ofSeconds(10))
                        .socketTimeout(Duration.ofSeconds(30)))
                .overrideConfiguration(o -> o.apiCallTimeout(CALL_TIMEOUT));
        if (config.usesStaticCredentials()) {
            builder.credentialsProvider(StaticCredentialsProvider.create(
                    AwsBasicCredentials.create(config.accessKey().trim(), config.secretKey().trim())));
        } else {
            builder.credentialsProvider(DefaultCredentialsProvider.builder().build());
        }
        if (config.endpoint() != null && !config.endpoint().isBlank()) {
            String endpoint = config.endpoint().trim();
            while (endpoint.endsWith("/")) {
                endpoint = endpoint.substring(0, endpoint.length() - 1);
            }
            builder.endpointOverride(URI.create(endpoint));
        }
        return builder.build();
    }

    @Bean
    public ReportStorage reportStorage(S3Client s3Client, TejasProperties properties) {
        return new S3ReportStorage(s3Client, properties.s3());
    }
}
