package br.unitins.amigosecreto.service;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.inject.Disposes;
import jakarta.enterprise.inject.Produces;
import java.net.URI;
import java.time.Duration;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;

@ApplicationScoped
public class S3ClientProducer {

    @ConfigProperty(name = "app.storage.s3.endpoint")
    String endpoint;

    @ConfigProperty(name = "app.storage.s3.region", defaultValue = "us-east-1")
    String region;

    @ConfigProperty(name = "app.storage.s3.access-key")
    String accessKey;

    @ConfigProperty(name = "app.storage.s3.secret-key")
    String secretKey;

    @ConfigProperty(name = "app.storage.s3.connect-timeout-ms", defaultValue = "5000")
    long connectTimeoutMs;

    @ConfigProperty(name = "app.storage.s3.read-timeout-ms", defaultValue = "10000")
    long readTimeoutMs;

    @Produces
    @ApplicationScoped
    public S3Client produceS3Client() {
        return S3Client.builder()
            .endpointOverride(URI.create(endpoint))
            .region(Region.of(region))
            .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(accessKey, secretKey)))
            .requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
            .responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
            .serviceConfiguration(
                S3Configuration.builder()
                    .pathStyleAccessEnabled(true)
                    .chunkedEncodingEnabled(false)
                    .build()
            )
            .httpClientBuilder(
                UrlConnectionHttpClient.builder()
                    .connectionTimeout(Duration.ofMillis(connectTimeoutMs))
                    .socketTimeout(Duration.ofMillis(readTimeoutMs))
            )
            .build();
    }

    public void closeS3Client(@Disposes S3Client client) {
        if (client != null) {
            client.close();
        }
    }
}
