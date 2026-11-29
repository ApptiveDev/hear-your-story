package com.apptive.backend.infra.storage;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties("app.r2")
@Validated
public record R2Properties(@NotBlank String accountId, @NotBlank String accessKeyId, @NotBlank String secretAccessKey,
    @NotBlank String bucketName, Duration signedUrlDuration,
    @Pattern(regexp = "default|us|eu|fedramp") String jurisdiction) {

	public R2Properties {
		jurisdiction = jurisdiction == null ? "default" : jurisdiction;
	}

	public Duration effectiveSignedUrlDuration() {
		return signedUrlDuration == null ? Duration.ofMinutes(15) : signedUrlDuration;
	}
}
