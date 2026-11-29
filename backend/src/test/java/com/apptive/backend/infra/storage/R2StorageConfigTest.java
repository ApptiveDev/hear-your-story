package com.apptive.backend.infra.storage;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.validation.ValidationAutoConfiguration;
import org.springframework.boot.context.properties.bind.validation.BindValidationException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

class R2StorageConfigTest {

	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
	    .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
	    .withUserConfiguration(R2StorageConfig.class).withPropertyValues("app.storage.type=r2",
	        "app.r2.account-id=test-account", "app.r2.access-key-id=test-access-key",
	        "app.r2.secret-access-key=test-secret-key", "app.r2.bucket-name=test-bucket");

	@Test
	void missingJurisdictionKeepsExistingDefaultEndpoint() {
		assertEndpoint(contextRunner, "test-account.r2.cloudflarestorage.com");
	}

	@ParameterizedTest
	@CsvSource({"default,test-account.r2.cloudflarestorage.com", "us,test-account.us.r2.cloudflarestorage.com",
	        "eu,test-account.eu.r2.cloudflarestorage.com", "fedramp,test-account.fedramp.r2.cloudflarestorage.com"})
	void clientAndPlaybackSigningUseTheSelectedJurisdiction(String jurisdiction, String host) {
		assertEndpoint(contextRunner.withPropertyValues("app.r2.jurisdiction=" + jurisdiction), host);
	}

	@ParameterizedTest
	@ValueSource(strings = {"sg", "apac", "us.example.com", ""})
	void unsupportedJurisdictionPreventsStartup(String jurisdiction) {
		contextRunner.withPropertyValues("app.r2.jurisdiction=" + jurisdiction).run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(BindValidationException.class);
		});
	}

	private void assertEndpoint(ApplicationContextRunner runner, String host) {
		runner.run(context -> {
			assertThat(context).hasNotFailed();
			S3Client client = context.getBean(S3Client.class);
			assertThat(client.serviceClientConfiguration().endpointOverride()).contains(URI.create("https://" + host));
			S3Presigner presigner = context.getBean(S3Presigner.class);
			var request = GetObjectPresignRequest.builder().signatureDuration(Duration.ofMinutes(1))
			    .getObjectRequest(GetObjectRequest.builder().bucket("test-bucket").key("test-audio.m4a").build())
			    .build();
			var signed = presigner.presignGetObject(request);
			assertThat(signed.url().getProtocol()).isEqualTo("https");
			assertThat(signed.url().getHost()).isEqualTo(host);
			assertThat(signed.url().getPath()).isEqualTo("/test-bucket/test-audio.m4a");
		});
	}
}
