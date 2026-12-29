package com.apptive.backend.common.exception;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.apptive.backend.common.web.TraceIdFilter;
import com.apptive.backend.infra.diagnostics.DependencyFailures;
import com.apptive.backend.infra.monitoring.SentryFailureReporter;
import com.fasterxml.jackson.databind.SerializationFeature;

import software.amazon.awssdk.awscore.exception.AwsErrorDetails;
import software.amazon.awssdk.services.s3.model.S3Exception;

@ExtendWith(OutputCaptureExtension.class)
class FailureHandlingTest {
	@ParameterizedTest
	@EnumSource(value = ErrorCode.class, names = {"ALREADY_PAIRED", "INVITE_CODE_NOT_FOUND", "INVITE_CODE_USED",
	        "INVITE_CODE_EXPIRED", "ANSWER_LOCKED", "ACCOUNT_DELETION_IN_PROGRESS", "KAKAO_ACCOUNT_ALREADY_REGISTERED",
	        "PAIR_NOT_FOUND", "RESOURCE_ACCESS_DENIED", "ANSWER_NOT_FOUND", "ROLE_NOT_ALLOWED", "PAIR_ACCESS_DENIED",
	        "USER_NOT_FOUND", "ASSIGNMENT_NOT_FOUND", "RECORDING_NOT_FOUND", "TODAY_ASSIGNMENT_NOT_FOUND",
	        "RESOURCE_NOT_FOUND"})
	void businessRejectionKeepsErrorContractWithoutReportingServerFailure(ErrorCode code, CapturedOutput output)
	    throws Exception {
		assertClientErrorContract("/test-business/", code, BusinessException.class, output);
	}

	@ParameterizedTest
	@EnumSource(value = ErrorCode.class, names = {"UNAUTHORIZED", "TOKEN_EXPIRED", "KAKAO_ID_TOKEN_INVALID",
	        "REGISTRATION_TOKEN_INVALID", "REFRESH_TOKEN_INVALID"})
	void authenticationRejectionKeepsContractWithoutReportingServerFailure(ErrorCode code, CapturedOutput output)
	    throws Exception {
		assertClientErrorContract("/test-authentication/", code, AuthenticationFailureException.class, output);
	}

	@ParameterizedTest
	@EnumSource(value = ErrorCode.class, names = {"VALIDATION_ERROR", "INVALID_AUDIO_FORMAT", "AUDIO_FILE_TOO_LARGE",
	        "AUDIO_DURATION_OUT_OF_RANGE"})
	void invalidRequestKeepsContractWithoutReportingServerFailure(ErrorCode code, CapturedOutput output)
	    throws Exception {
		assertClientErrorContract("/test-validation/", code, RequestValidationException.class, output);
	}

	private void assertClientErrorContract(String prefix, ErrorCode code, Class<? extends RuntimeException> type,
	    CapturedOutput output) throws Exception {
		try (var sentry = mockStatic(SentryFailureReporter.class)) {
			Clock clock = Clock.fixed(Instant.parse("2026-12-14T00:00:00Z"), ZoneOffset.UTC);
			var mvc = MockMvcBuilders.standaloneSetup(new FailingController())
			    .setMessageConverters(new MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json()
			        .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build()))
			    .setControllerAdvice(new GlobalExceptionHandler(new ApiErrorFactory(clock)))
			    .addFilters(new TraceIdFilter()).build();
			String path = prefix + code.name();
			var result = mvc.perform(get(path)).andExpect(status().is(code.status().value()))
			    .andExpect(jsonPath("$.length()").value(7))
			    .andExpect(jsonPath("$.timestamp").value("2026-12-14T00:00:00Z"))
			    .andExpect(jsonPath("$.status").value(code.status().value()))
			    .andExpect(jsonPath("$.errorCode").value(code.name()))
			    .andExpect(jsonPath("$.message").value(code.message())).andExpect(jsonPath("$.path").value(path))
			    .andExpect(jsonPath("$.fieldErrors").isEmpty()).andReturn();
			assertThat(result.getResolvedException()).isExactlyInstanceOf(type);
			String trace = result.getResponse().getHeader(TraceIdFilter.TRACE_ID_HEADER);
			assertThat(trace).isNotBlank();
			assertThat(result.getResponse().getContentAsString()).contains(trace);
			assertThat(output.getOut()).doesNotContain("Operation failed:");
			sentry.verifyNoInteractions();
		}
	}

	@Test
	void preservesContractAndMatchesResponseTraceToSafeLog(CapturedOutput output) throws Exception {
		try (var sentry = mockStatic(SentryFailureReporter.class)) {
			var mvc = MockMvcBuilders.standaloneSetup(new FailingController())
			    .setMessageConverters(new MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json()
			        .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build()))
			    .setControllerAdvice(new GlobalExceptionHandler(new ApiErrorFactory(Clock.systemUTC())))
			    .addFilters(new TraceIdFilter()).build();
			var result = mvc.perform(get("/test-storage")).andExpect(status().isBadGateway())
			    .andExpect(jsonPath("$.errorCode").value("STORAGE_ERROR"))
			    .andExpect(jsonPath("$.message").value(ErrorCode.STORAGE_ERROR.message())).andReturn();
			String trace = result.getResponse().getHeader("X-Trace-Id");
			assertThat(result.getResponse().getContentAsString()).contains(trace).doesNotContain("private-key");
			assertThat(output.getOut()).contains("traceId=" + trace, "provider=R2", "reason=AUTHENTICATION_FAILED")
			    .doesNotContain("private-key", "private-signed-url");
			sentry.verify(() -> SentryFailureReporter.capture(eq("HTTP"), eq("STORAGE_ERROR"), eq(trace),
			    any(StorageException.class)));
			sentry.verifyNoMoreInteractions();
		}
	}

	@Test
	void unexpectedFailureKeepsSafeResponseAndReportsOnce(CapturedOutput output) throws Exception {
		try (var sentry = mockStatic(SentryFailureReporter.class)) {
			var mvc = MockMvcBuilders.standaloneSetup(new FailingController())
			    .setMessageConverters(new MappingJackson2HttpMessageConverter(Jackson2ObjectMapperBuilder.json()
			        .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build()))
			    .setControllerAdvice(new GlobalExceptionHandler(new ApiErrorFactory(Clock.systemUTC())))
			    .addFilters(new TraceIdFilter()).build();
			var result = mvc.perform(get("/test-unexpected")).andExpect(status().isInternalServerError())
			    .andExpect(jsonPath("$.errorCode").value("INTERNAL_ERROR"))
			    .andExpect(jsonPath("$.message").value(ErrorCode.INTERNAL_ERROR.message())).andReturn();
			String trace = result.getResponse().getHeader(TraceIdFilter.TRACE_ID_HEADER);
			assertThat(result.getResponse().getContentAsString()).contains(trace).doesNotContain("private-message");
			assertThat(output.getOut()).contains("traceId=" + trace, "failureCode=INTERNAL_ERROR")
			    .doesNotContain("private-message");
			sentry.verify(() -> SentryFailureReporter.capture(eq("HTTP"), eq("INTERNAL_ERROR"), eq(trace),
			    any(IllegalStateException.class)));
			sentry.verifyNoMoreInteractions();
		}
	}

	@RestController
	static class FailingController {
		@GetMapping("/test-business/{code}")
		void reject(@PathVariable ErrorCode code) {
			throw new BusinessException(code);
		}

		@GetMapping("/test-authentication/{code}")
		void rejectAuthentication(@PathVariable ErrorCode code) {
			throw new AuthenticationFailureException(code);
		}

		@GetMapping("/test-validation/{code}")
		void rejectInput(@PathVariable ErrorCode code) {
			throw new RequestValidationException(code);
		}

		@GetMapping("/test-unexpected")
		void unexpected() {
			throw new IllegalStateException("private-message");
		}

		@GetMapping("/test-storage")
		void fail() {
			var cause = S3Exception.builder().statusCode(401).message("private-key private-signed-url")
			    .awsErrorDetails(AwsErrorDetails.builder().errorCode("Unauthorized").build()).build();
			throw new StorageException(DependencyFailures.wrap("R2", "UPLOAD_RECORDING", cause));
		}
	}
}
