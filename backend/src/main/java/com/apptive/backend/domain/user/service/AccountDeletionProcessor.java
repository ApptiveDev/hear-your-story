package com.apptive.backend.domain.user.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.apptive.backend.common.exception.FailureLogger;
import com.apptive.backend.domain.user.entity.AccountDeletionTaskType;
import com.apptive.backend.infra.diagnostics.DependencyFailures;
import com.apptive.backend.infra.storage.RecordingStorage;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Component
public class AccountDeletionProcessor {

	private static final int BATCH_SIZE = 50;

	private final AccountDeletionTaskService taskService;
	private final RecordingStorage recordingStorage;
	private final KakaoAccountUnlinker kakaoAccountUnlinker;

	@Scheduled(initialDelayString = "${app.account-deletion.initial-delay:10s}", fixedDelayString = "${app.account-deletion.fixed-delay:1m}")
	public void processPendingTasks() {
		try {
			processBatch();
		} catch (RuntimeException exception) {
			FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_BATCH_FAILED", exception);
		}
	}

	private void processBatch() {
		for (int processed = 0; processed < BATCH_SIZE; processed++) {
			AccountDeletionTaskClaim claim = taskService.claimNext().orElse(null);
			if (claim == null) {
				return;
			}
			process(claim);
		}
	}

	private void process(AccountDeletionTaskClaim claim) {
		try {
			if (claim.type() == AccountDeletionTaskType.STORAGE_OBJECT) {
				recordingStorage.delete(claim.targetValue());
			} else {
				kakaoAccountUnlinker.unlink(claim.targetValue());
			}
		} catch (RuntimeException exception) {
			Throwable diagnostic = claim.type() == AccountDeletionTaskType.KAKAO_UNLINK
			    ? DependencyFailures.wrap("KAKAO", "UNLINK_ACCOUNT", exception)
			    : exception;
			FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_TASK_FAILED", diagnostic);
			taskService.retry(claim.taskId(), exception.getClass().getSimpleName());
			return;
		}
		try {
			taskService.complete(claim.taskId());
		} catch (RuntimeException exception) {
			FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_TASK_FAILED", exception);
			taskService.retry(claim.taskId(), exception.getClass().getSimpleName());
		}
	}
}
