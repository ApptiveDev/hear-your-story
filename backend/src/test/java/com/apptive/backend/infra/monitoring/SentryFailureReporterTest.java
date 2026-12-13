package com.apptive.backend.infra.monitoring;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import com.apptive.backend.common.exception.DependencyException;

import io.sentry.Breadcrumb;
import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.protocol.Request;
import io.sentry.protocol.User;

class SentryFailureReporterTest {
	@Test
	void disabledSdkDoesNotCapture() {
		try (var sentry = Mockito.mockStatic(Sentry.class)) {
			sentry.when(Sentry::isEnabled).thenReturn(false);
			SentryFailureReporter.capture("HTTP", "INTERNAL_ERROR", "trace", new RuntimeException());
			sentry.verify(Sentry::isEnabled);
			sentry.verifyNoMoreInteractions();
		}
	}

	@Test
	void monitoringFailureDoesNotInterruptErrorHandling() {
		try (var sentry = Mockito.mockStatic(Sentry.class)) {
			sentry.when(Sentry::isEnabled).thenReturn(true);
			sentry.when(() -> Sentry.captureEvent(Mockito.any(SentryEvent.class)))
			    .thenThrow(new IllegalStateException("monitoring unavailable"));
			org.assertj.core.api.Assertions
			    .assertThatCode(
			        () -> SentryFailureReporter.capture("HTTP", "INTERNAL_ERROR", "trace", new RuntimeException()))
			    .doesNotThrowAnyException();
		}
	}

	@Test
	void sendsOnlyApplicationStackAndSafeFailureMetadata() {
		var error = new IllegalStateException("private answer https://storage.example?token=private",
		    new RuntimeException("private cause"));
		error.setStackTrace(new StackTraceElement[]{
		        new StackTraceElement("com.apptive.backend.domain.RecordingProcessor", "process",
		            "RecordingProcessor.java", 42),
		        new StackTraceElement("org.vendor.Client", "request", "Client.java", 8)});
		var event = SentryFailureReporter.event("STT", "STT_FAILED", "test-trace", error);
		assertThat(event.getThrowable()).isNull();
		assertThat(event.getExceptions()).hasSize(1);
		var exception = event.getExceptions().get(0);
		assertThat(exception.getValue()).isNull();
		assertThat(exception.getType()).isEqualTo("IllegalStateException");
		assertThat(exception.getStacktrace().getFrames()).hasSize(1);
		assertThat(exception.getStacktrace().getFrames().get(0).getLineno()).isEqualTo(42);
		assertThat(event.getTag("stage")).isEqualTo("STT");
	}

	@Test
	void discardsScopeDataBeforeSending() {
		var event = SentryFailureReporter.event("HTTP", "INTERNAL_ERROR", "test-trace",
		    new RuntimeException("private"));
		event.setUser(new User());
		event.setRequest(new Request());
		event.setExtra("answer", "private");
		event.setTag("email", "private");
		event.addBreadcrumb(new Breadcrumb("private"));
		event.getContexts().put("privateContext", "private");
		var safe = SentryConfiguration.sanitize(event, "staging", "test-commit");
		assertThat(safe.getRequest()).isNull();
		assertThat(safe.getUser()).isNull();
		assertThat(safe.getExtras()).isNullOrEmpty();
		assertThat(safe.getBreadcrumbs()).isNullOrEmpty();
		assertThat(safe.getContexts().get("privateContext")).isNull();
		assertThat(safe.getTag("email")).isNull();
		assertThat(safe.getTag("traceId")).isEqualTo("test-trace");
		assertThat(safe.getEnvironment()).isEqualTo("staging");
		assertThat(safe.getRelease()).isEqualTo("test-commit");
		assertThat(safe.getEventId()).isEqualTo(event.getEventId());
	}

	@Test
	void dropsUnapprovedEvents() {
		assertThat(SentryConfiguration.sanitize(new SentryEvent(), "staging", "commit")).isNull();
	}

	@Test
	void preservesSafeDependencyDiagnosticsThroughSanitization() {
		var error = new RuntimeException("private wrapper", new DependencyException("OPENAI", "STT", 429,
		    "insufficient_quota", "QUOTA_EXHAUSTED", new RuntimeException("private provider body")));
		var event = SentryFailureReporter.event("STT", "STT_PROCESSING_FAILED", "trace", error);
		var safe = SentryConfiguration.sanitize(event, "staging", "commit");
		assertThat(safe.getTag("provider")).isEqualTo("OPENAI");
		assertThat(safe.getTag("operation")).isEqualTo("STT");
		assertThat(safe.getTag("httpStatus")).isEqualTo("429");
		assertThat(safe.getTag("providerCode")).isEqualTo("insufficient_quota");
		assertThat(safe.getTag("reason")).isEqualTo("QUOTA_EXHAUSTED");
		assertThat(safe.getThrowable()).isNull();
		assertThat(safe.getExceptions().get(0).getValue()).isNull();
	}

	@Test
	void arbitraryDependencyValuesAndScopeTagsCannotLeak() {
		String privateValue = "private answer https://storage.example?token=private";
		var error = new DependencyException(privateValue, privateValue, 999, privateValue, privateValue, null);
		var event = SentryFailureReporter.event("HTTP", "INTERNAL_ERROR", "trace", error);
		assertUnknownDiagnostics(event);
		for (String key : java.util.List.of("provider", "operation", "httpStatus", "providerCode", "reason")) {
			event.setTag(key, privateValue);
		}
		assertUnknownDiagnostics(SentryConfiguration.sanitize(event, "staging", "commit"));
	}

	@Test
	void plainHttpFailureKeepsStatusButDoesNotGuessProviderOrReason() {
		var error = org.springframework.web.client.HttpClientErrorException
		    .create(org.springframework.http.HttpStatus.UNAUTHORIZED, "private", null, new byte[0], null);
		var event = SentryFailureReporter.event("HTTP", "INTERNAL_ERROR", "trace", error);
		assertThat(event.getTag("httpStatus")).isEqualTo("401");
		assertThat(event.getTag("provider")).isEqualTo("unknown");
		assertThat(event.getTag("reason")).isEqualTo("UNCLASSIFIED");
	}

	private void assertUnknownDiagnostics(SentryEvent event) {
		assertThat(event.getTag("provider")).isEqualTo("unknown");
		assertThat(event.getTag("operation")).isEqualTo("unknown");
		assertThat(event.getTag("httpStatus")).isEqualTo("0");
		assertThat(event.getTag("providerCode")).isEqualTo("unknown");
		assertThat(event.getTag("reason")).isEqualTo("UNCLASSIFIED");
	}
}
