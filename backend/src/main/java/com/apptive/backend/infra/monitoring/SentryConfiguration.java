package com.apptive.backend.infra.monitoring;

import jakarta.annotation.PreDestroy;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.EventListener;

import com.apptive.backend.common.exception.FailureDiagnostics;
import com.apptive.backend.common.exception.FailureLogger;

import io.sentry.Sentry;

@Configuration
public class SentryConfiguration {
	private final boolean enabled;
	private final boolean testEventEnabled;

	public SentryConfiguration(@Value("${SENTRY_DSN:}") String dsn,
	    @Value("${SENTRY_ENVIRONMENT:local}") String environment,
	    @Value("${SENTRY_RELEASE:${RAILWAY_GIT_COMMIT_SHA:unknown}}") String release,
	    @Value("${SENTRY_TEST_EVENT_ENABLED:false}") boolean testEventEnabled) {
		this.testEventEnabled = testEventEnabled && "staging".equals(environment);
		enabled = !dsn.isBlank();
		if (enabled) {
			Sentry.init(options -> {
				options.setDsn(dsn);
				options.setEnvironment(environment);
				options.setRelease(release);
				options.setSendDefaultPii(false);
				options.setEnableAutoSessionTracking(false);
				options.getIntegrations().clear();
				// 전송 직전 새 이벤트로 구성하여 SDK/스레드 scope의 요청·사용자·breadcrumb을 제거한다.
				options.setBeforeSend((event, hint) -> sanitize(event, environment, release));
			});
		}
	}

	static io.sentry.SentryEvent sanitize(io.sentry.SentryEvent event, String environment, String release) {
		if (event.getTag("failureCode") == null)
			return null;
		var safe = new io.sentry.SentryEvent();
		safe.setEventId(event.getEventId());
		safe.setLevel(event.getLevel());
		safe.setExceptions(event.getExceptions());
		safe.setTag("stage", event.getTag("stage"));
		safe.setTag("failureCode", event.getTag("failureCode"));
		safe.setTag("traceId", event.getTag("traceId"));
		SentryFailureReporter.addDiagnosticTags(safe,
		    FailureDiagnostics.fromTags(event.getTag("provider"), event.getTag("operation"), event.getTag("httpStatus"),
		        event.getTag("providerCode"), event.getTag("reason")));
		safe.setEnvironment(environment);
		safe.setRelease(release);
		return safe;
	}

	@EventListener(ApplicationReadyEvent.class)
	void verifyStagingConnection() {
		if (enabled && testEventEnabled) {
			FailureLogger.error("MONITORING_TEST", "SENTRY_TEST_EVENT", new IllegalStateException());
		}
	}

	@PreDestroy
	void close() {
		if (enabled)
			Sentry.close();
	}
}
