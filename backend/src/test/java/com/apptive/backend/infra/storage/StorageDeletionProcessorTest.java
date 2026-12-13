package com.apptive.backend.infra.storage;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.apptive.backend.common.exception.FailureLogger;

class StorageDeletionProcessorTest {
	private final StorageDeletionQueue queue = mock(StorageDeletionQueue.class);
	private final RecordingStorage storage = mock(RecordingStorage.class);
	private final StorageDeletionProcessor processor = new StorageDeletionProcessor(queue, storage);

	@Test
	void reportsClaimFailureAndNextRunCanStillProcessWork() {
		var error = new IllegalStateException("private database detail");
		when(queue.claimNext()).thenThrow(error)
		    .thenReturn(new StorageDeletionQueue.StorageDeletionClaim("task", "key")).thenReturn(null);
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			processor.processPendingTasks();
			logger.verify(() -> FailureLogger.error("STORAGE_DELETION_RETRY", "STORAGE_DELETION_BATCH_FAILED", error));
			logger.verifyNoMoreInteractions();
			verify(storage).delete("key");
			verify(queue).complete("task");
		}
	}

	@Test
	void reportsTaskFailureOnceAndKeepsItForRetry() {
		var error = new IllegalStateException("private storage response");
		when(queue.claimNext()).thenReturn(new StorageDeletionQueue.StorageDeletionClaim("task", "key"))
		    .thenReturn(null);
		doThrow(error).when(storage).delete("key");
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			logger.verify(() -> FailureLogger.error("STORAGE_DELETION_RETRY", "STORAGE_ERROR", error));
			logger.verifyNoMoreInteractions();
			verify(queue, never()).complete("task");
		}
	}
}
