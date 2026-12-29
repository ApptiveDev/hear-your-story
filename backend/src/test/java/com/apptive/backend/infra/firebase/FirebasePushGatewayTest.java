package com.apptive.backend.infra.firebase;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.apptive.backend.domain.notification.service.PushGateway;
import com.apptive.backend.domain.notification.service.PushKind;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.gson.Gson;
class FirebasePushGatewayTest {
	@Test
	void sendsGenericNotificationWithHighPriorityTypeTagAndTtl() throws Exception {
		FirebaseMessaging messaging = mock(FirebaseMessaging.class);
		var gateway = new FirebasePushGateway(messaging);
		assertThat(gateway.send("test-device", PushKind.STORY_REVEALED, "pev_test", 60000))
		    .isEqualTo(PushGateway.Result.SENT);
		var captor = ArgumentCaptor.forClass(Message.class);
		verify(messaging).send(captor.capture());
		String json = new Gson().toJson(captor.getValue());
		assertThat(json).contains("두 사람의 이야기가 열렸어요", "지금 함께 확인해 보세요", "STORY_REVEALED", "pev_test", "high", "60s");
		assertThat(json).doesNotContain("userId", "assignmentId", "question", "answerText");
	}
	@Test
	void distinguishesExpiredTokensFromRetryableAndPermanentFailures() throws Exception {
		for (var code : MessagingErrorCode.values()) {
			FirebaseMessaging messaging = mock(FirebaseMessaging.class);
			FirebaseMessagingException error = mock(FirebaseMessagingException.class);
			when(error.getMessagingErrorCode()).thenReturn(code);
			when(messaging.send(any(Message.class))).thenThrow(error);
			var result = new FirebasePushGateway(messaging).send("test-device", PushKind.QUESTION_REMINDER, "pev_test",
			    60000);
			var expected = switch (code) {
				case UNREGISTERED -> PushGateway.Result.UNREGISTERED;
				case INTERNAL, UNAVAILABLE, QUOTA_EXCEEDED -> PushGateway.Result.RETRY;
				default -> PushGateway.Result.FAILED;
			};
			assertThat(result).as(code.name()).isEqualTo(expected);
		}
	}
	@Test
	void disabledConfigurationNeedsNoFirebaseCredentials() {
		var gateway = new FirebasePushConfig()
		    .pushGateway(new com.apptive.backend.domain.notification.service.PushProperties(false, ""));
		assertThat(gateway.send("test", PushKind.QUESTION_REMINDER, "id", 1)).isEqualTo(PushGateway.Result.FAILED);
		gateway.close();
	}
	@Test
	void malformedCredentialsFailWithoutEchoingTheirContents() {
		org.assertj.core.api.Assertions
		    .assertThatThrownBy(() -> new FirebasePushConfig().pushGateway(
		        new com.apptive.backend.domain.notification.service.PushProperties(true, "DO_NOT_LOG_THIS")))
		    .isInstanceOf(IllegalStateException.class).hasMessageNotContaining("DO_NOT_LOG_THIS").hasCause(null);
	}
}
