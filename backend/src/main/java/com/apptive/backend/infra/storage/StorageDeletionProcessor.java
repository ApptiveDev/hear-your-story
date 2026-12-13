package com.apptive.backend.infra.storage;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.apptive.backend.common.exception.FailureLogger;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class StorageDeletionProcessor {
	private final StorageDeletionQueue queue;
	private final RecordingStorage storage;

	@Scheduled(initialDelayString = "${app.storage-deletion.initial-delay:10s}", fixedDelayString = "${app.storage-deletion.fixed-delay:1m}")
	public void processPendingTasks() {
		try {
			processBatch();
		} catch (RuntimeException exception) {
			FailureLogger.error("STORAGE_DELETION_RETRY", "STORAGE_DELETION_BATCH_FAILED", exception);
		}
	}

	private void processBatch() {
		for (int i = 0; i < 50; i++) {
			StorageDeletionQueue.StorageDeletionClaim claim = queue.claimNext();
			if (claim == null)
				return;
			try {
				storage.delete(claim.objectKey());
				queue.complete(claim.taskId());
			} catch (RuntimeException exception) {
				FailureLogger.error("STORAGE_DELETION_RETRY", "STORAGE_ERROR", exception);
			}
		}
	}
}
