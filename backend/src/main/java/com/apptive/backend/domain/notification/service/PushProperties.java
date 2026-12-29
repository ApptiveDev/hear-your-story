package com.apptive.backend.domain.notification.service;
import org.springframework.boot.context.properties.ConfigurationProperties;
@ConfigurationProperties("app.push")
public record PushProperties(boolean enabled, String firebaseServiceAccountBase64) {

	@Override
	public String toString() {
		return "PushProperties[enabled=" + enabled + ", firebaseServiceAccountBase64=REDACTED]";
	}
}
