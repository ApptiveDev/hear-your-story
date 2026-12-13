package com.apptive.backend.infra.monitoring;

import java.util.Arrays;
import java.util.List;

import com.apptive.backend.common.exception.FailureDiagnostics;

import io.sentry.Sentry;
import io.sentry.SentryEvent;
import io.sentry.SentryLevel;
import io.sentry.protocol.SentryException;
import io.sentry.protocol.SentryStackFrame;
import io.sentry.protocol.SentryStackTrace;

/** 자유 형식 오류 메시지와 요청 컨텍스트 대신 코드와 애플리케이션 스택만 전송한다. */
public final class SentryFailureReporter {
	private SentryFailureReporter() {
	}

	public static void capture(String stage, String code, String traceId, Throwable error) {
		if (!Sentry.isEnabled())
			return;
		try {
			Sentry.captureEvent(event(stage, code, traceId, error));
		} catch (RuntimeException ignored) {
			// 모니터링 장애가 기존 오류 처리와 파일 삭제 재시도를 중단하지 않게 한다.
		}
	}

	static SentryEvent event(String stage, String code, String traceId, Throwable error) {
		SentryEvent event = new SentryEvent();
		event.setLevel(SentryLevel.ERROR);
		event.setTag("stage", stage);
		event.setTag("failureCode", code);
		event.setTag("traceId", traceId);
		addDiagnosticTags(event, FailureDiagnostics.from(error));
		SentryException exception = new SentryException();
		exception.setType(error.getClass().getSimpleName());
		exception.setModule(error.getClass().getPackageName());
		List<SentryStackFrame> frames = Arrays.stream(error.getStackTrace())
		    .filter(frame -> frame.getClassName().startsWith("com.apptive.backend.")).map(frame -> {
			    SentryStackFrame safe = new SentryStackFrame();
			    safe.setModule(frame.getClassName());
			    safe.setFunction(frame.getMethodName());
			    safe.setFilename(frame.getFileName());
			    safe.setLineno(frame.getLineNumber());
			    safe.setInApp(true);
			    return safe;
		    }).toList();
		// Sentry 스택 순서는 Java StackTraceElement와 반대다.
		frames = new java.util.ArrayList<>(frames);
		java.util.Collections.reverse(frames);
		exception.setStacktrace(new SentryStackTrace(frames));
		event.setExceptions(List.of(exception));
		return event;
	}

	static void addDiagnosticTags(SentryEvent event, FailureDiagnostics diagnostics) {
		event.setTag("provider", diagnostics.provider());
		event.setTag("operation", diagnostics.operation());
		event.setTag("httpStatus", Integer.toString(diagnostics.httpStatus()));
		event.setTag("providerCode", diagnostics.providerCode());
		event.setTag("reason", diagnostics.reason());
	}
}
