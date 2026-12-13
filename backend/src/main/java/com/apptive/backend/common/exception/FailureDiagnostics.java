package com.apptive.backend.common.exception;

import java.util.Set;

import org.springframework.web.client.RestClientResponseException;

/** 외부로 전송할 수 있는 고정된 진단 분류만 보관한다. */
public record FailureDiagnostics(String provider, String operation, int httpStatus, String providerCode,
    String reason) {

	private static final Set<String> PROVIDERS = Set.of("OPENAI", "R2", "LOCAL", "KAKAO");
	private static final Set<String> OPERATIONS = Set.of("STT", "LLM", "TTS", "UPLOAD_RECORDING", "UPLOAD_TTS",
	    "READ_AUDIO", "SIGN_READ_URL", "DELETE_AUDIO", "UNLINK_ACCOUNT");
	private static final Set<String> CODES = Set.of("Unauthorized", "InvalidAccessKeyId", "SignatureDoesNotMatch",
	    "AccessDenied", "NoSuchBucket", "NoSuchKey", "SlowDown", "RequestTimeout", "InternalError", "invalid_api_key",
	    "insufficient_quota", "rate_limit_exceeded", "model_not_found", "invalid_request_error", "permission_denied",
	    "server_error");
	private static final Set<String> REASONS = Set.of("QUOTA_EXHAUSTED", "AUTHENTICATION_FAILED", "PERMISSION_DENIED",
	    "RESOURCE_NOT_FOUND", "RATE_LIMITED", "THROTTLED_OR_QUOTA", "UPSTREAM_UNAVAILABLE", "INVALID_REQUEST",
	    "TIMEOUT", "DNS_FAILED", "TLS_FAILED", "FILE_PERMISSION_DENIED", "FILE_NOT_FOUND", "IO_OR_CLIENT_FAILURE");

	public FailureDiagnostics {
		provider = allowed(PROVIDERS, provider, "unknown");
		operation = allowed(OPERATIONS, operation, "unknown");
		httpStatus = httpStatus >= 100 && httpStatus <= 599 ? httpStatus : 0;
		providerCode = safeProviderCode(providerCode);
		reason = allowed(REASONS, reason, "UNCLASSIFIED");
	}

	public static FailureDiagnostics from(Throwable error) {
		DependencyException dependency = null;
		int status = 0;
		Throwable current = error;
		for (int depth = 0; current != null && depth < 16; depth++, current = current.getCause()) {
			if (current instanceof DependencyException value)
				dependency = value;
			if (current instanceof RestClientResponseException response)
				status = response.getStatusCode().value();
		}
		return dependency == null
		    ? new FailureDiagnostics(null, null, status, null, null)
		    : new FailureDiagnostics(dependency.provider(), dependency.operation(), dependency.upstreamStatus(),
		        dependency.providerCode(), dependency.reason());
	}

	public static FailureDiagnostics fromTags(String provider, String operation, String httpStatus, String providerCode,
	    String reason) {
		int status = 0;
		try {
			status = Integer.parseInt(httpStatus);
		} catch (NumberFormatException ignored) {
			// scope 등의 값이 섞여도 임의의 문자열을 전송하지 않는다.
		}
		return new FailureDiagnostics(provider, operation, status, providerCode, reason);
	}

	public static String safeProviderCode(String code) {
		return allowed(CODES, code, "unknown");
	}

	private static String allowed(Set<String> values, String value, String fallback) {
		return value != null && values.contains(value) ? value : fallback;
	}
}
