package com.apptive.backend.common.processing;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.apptive.backend.common.exception.FailureLogger;

class AsyncProcessingRecoverySchedulerTest {
	@Test
	void reportsFailureAndCanRecoverOnNextRun() {
		var service = mock(AsyncProcessingRecoveryService.class);
		var error = new IllegalStateException("private database detail");
		when(service.recoverStale()).thenThrow(error).thenReturn(new ProcessingRecoveryResult(1, 1));
		var scheduler = new AsyncProcessingRecoveryScheduler(service);
		try (var logger = mockStatic(FailureLogger.class)) {
			scheduler.recover();
			scheduler.recover();
			logger.verify(() -> FailureLogger.error("ASYNC_RECOVERY", "ASYNC_RECOVERY_FAILED", error));
			logger.verifyNoMoreInteractions();
			verify(service, times(2)).recoverStale();
		}
	}

	@Test
	void noPendingWorkDoesNotSendAnError() {
		var service = mock(AsyncProcessingRecoveryService.class);
		when(service.recoverStale()).thenReturn(new ProcessingRecoveryResult(0, 0));
		try (var logger = mockStatic(FailureLogger.class)) {
			new AsyncProcessingRecoveryScheduler(service).recover();
			logger.verifyNoInteractions();
		}
	}
}
