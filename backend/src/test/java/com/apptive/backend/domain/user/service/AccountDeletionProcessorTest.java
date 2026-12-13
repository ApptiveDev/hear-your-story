package com.apptive.backend.domain.user.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import com.apptive.backend.common.exception.DependencyException;
import com.apptive.backend.common.exception.FailureLogger;
import com.apptive.backend.domain.user.entity.AccountDeletionTaskType;
import com.apptive.backend.infra.storage.RecordingStorage;

class AccountDeletionProcessorTest {

	private final AccountDeletionTaskService tasks = mock(AccountDeletionTaskService.class);
	private final RecordingStorage storage = mock(RecordingStorage.class);
	private final KakaoAccountUnlinker kakao = mock(KakaoAccountUnlinker.class);
	private final AccountDeletionProcessor processor = new AccountDeletionProcessor(tasks, storage, kakao);

	@Test
	void reportsStorageFailureKeepsRetryAndContinuesNextTask() {
		var failed = new AccountDeletionTaskClaim("failed", AccountDeletionTaskType.STORAGE_OBJECT, "private-key");
		var next = new AccountDeletionTaskClaim("next", AccountDeletionTaskType.KAKAO_UNLINK, "private-subject");
		when(tasks.claimNext()).thenReturn(Optional.of(failed), Optional.of(next), Optional.empty());
		var error = new IllegalStateException("private provider response");
		doThrow(error).when(storage).delete("private-key");
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			logger.verify(() -> FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_TASK_FAILED", error));
			logger.verifyNoMoreInteractions();
			verify(tasks).retry("failed", "IllegalStateException");
			verify(tasks, never()).complete("failed");
			verify(kakao).unlink("private-subject");
			verify(tasks).complete("next");
		}
	}

	@Test
	void reportsKakaoFailureWithProviderAndOperationWithoutSubject() {
		var claim = new AccountDeletionTaskClaim("task", AccountDeletionTaskType.KAKAO_UNLINK, "private-subject");
		when(tasks.claimNext()).thenReturn(Optional.of(claim), Optional.empty());
		doThrow(new HttpClientErrorException(HttpStatus.UNAUTHORIZED)).when(kakao).unlink("private-subject");
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			logger.verify(() -> FailureLogger.error(eq("ACCOUNT_DELETION"), eq("ACCOUNT_DELETION_TASK_FAILED"),
			    argThat(error -> error instanceof DependencyException dependency
			        && dependency.provider().equals("KAKAO") && dependency.operation().equals("UNLINK_ACCOUNT")
			        && dependency.upstreamStatus() == 401 && dependency.reason().equals("AUTHENTICATION_FAILED"))));
			logger.verifyNoMoreInteractions();
			verify(tasks).retry("task", "HttpClientErrorException");
		}
	}

	@Test
	void completionFailureAfterSuccessfulKakaoUnlinkKeepsOriginalDatabaseError() {
		var claim = new AccountDeletionTaskClaim("task", AccountDeletionTaskType.KAKAO_UNLINK, "private-subject");
		when(tasks.claimNext()).thenReturn(Optional.of(claim), Optional.empty());
		var error = new IllegalStateException("private database detail");
		doThrow(error).when(tasks).complete("task");
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			verify(kakao).unlink("private-subject");
			logger.verify(() -> FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_TASK_FAILED", error));
			logger.verifyNoMoreInteractions();
			verify(tasks).retry("task", "IllegalStateException");
		}
	}

	@Test
	void reportsClaimFailureAndNextScheduledRunStillWorks() {
		var error = new IllegalStateException("private db detail");
		when(tasks.claimNext()).thenThrow(error).thenReturn(Optional.empty());
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			processor.processPendingTasks();
			logger.verify(() -> FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_BATCH_FAILED", error));
			logger.verifyNoMoreInteractions();
			verify(tasks, never()).retry(any(), any());
		}
	}

	@Test
	void reportsRetryPersistenceFailureAfterOriginalTaskFailure() {
		var claim = new AccountDeletionTaskClaim("task", AccountDeletionTaskType.STORAGE_OBJECT, "private-key");
		when(tasks.claimNext()).thenReturn(Optional.of(claim));
		var deletionError = new IllegalStateException("private storage error");
		var retryError = new IllegalStateException("private db error");
		doThrow(deletionError).when(storage).delete("private-key");
		doThrow(retryError).when(tasks).retry("task", "IllegalStateException");
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			logger.verify(() -> FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_TASK_FAILED", deletionError));
			logger.verify(() -> FailureLogger.error("ACCOUNT_DELETION", "ACCOUNT_DELETION_BATCH_FAILED", retryError));
			logger.verifyNoMoreInteractions();
		}
	}

	@Test
	void successfulTaskDoesNotSendAnError() {
		var claim = new AccountDeletionTaskClaim("task", AccountDeletionTaskType.STORAGE_OBJECT, "private-key");
		when(tasks.claimNext()).thenReturn(Optional.of(claim), Optional.empty());
		try (var logger = mockStatic(FailureLogger.class)) {
			processor.processPendingTasks();
			verify(tasks).complete("task");
			logger.verifyNoInteractions();
		}
	}
}
