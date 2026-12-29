package com.apptive.backend.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import com.apptive.backend.domain.answer.entity.ChildAnswer;
import com.apptive.backend.domain.answer.entity.TtsStatus;
import com.apptive.backend.domain.recording.entity.Recording;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;

class PartnerAnswerNotificationPolicyTest {
	private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-29T11:00:00Z");
	private final PartnerAnswerNotificationPolicy policy = new PartnerAnswerNotificationPolicy();
	private final Recording recording = new Recording("rec_test", null, "test.m4a", "test.m4a", "audio/mp4", 12,
	    "test-key", "test-version", NOW);
	private final ChildAnswer answer = new ChildAnswer("ans_test", null, "예시 답변", TtsStatus.PROCESSING, "test-version",
	    NOW, NOW);

	@ParameterizedTest
	@EnumSource(Role.class)
	void choosesNotificationFromSubmissionPresenceBeforeAsyncProcessingCompletes(Role role) {
		User recipient = recipient(role);
		assertThat(policy.resolve(recipient, null, null)).isNull();
		if (role == Role.PARENT) {
			assertThat(policy.resolve(recipient, recording, null)).isNull();
			assertThat(policy.resolve(recipient, null, answer)).isEqualTo(PushKind.PARTNER_ANSWERED);
		} else {
			assertThat(policy.resolve(recipient, null, answer)).isNull();
			assertThat(policy.resolve(recipient, recording, null)).isEqualTo(PushKind.PARTNER_ANSWERED);
		}
		assertThat(policy.resolve(recipient, recording, answer)).isEqualTo(PushKind.STORY_REVEALED);
	}

	@ParameterizedTest
	@EnumSource(Role.class)
	void eitherDeletedAnswerSuppressesNotification(Role role) {
		answer.deletePersonalData(NOW);
		assertThat(policy.resolve(recipient(role), recording, answer)).isNull();
	}

	@ParameterizedTest
	@EnumSource(Role.class)
	void deletedRecordingSuppressesNotification(Role role) {
		recording.deletePersonalData(NOW);
		assertThat(policy.resolve(recipient(role), recording, answer)).isNull();
	}

	@Test
	void optedOutOrInactiveRecipientCannotReceiveNotification() {
		User recipient = recipient(Role.PARENT);
		recipient.updateNotificationSettings(true, "20:00", false);
		assertThat(policy.resolve(recipient, recording, answer)).isNull();
		recipient.updateNotificationSettings(true, "20:00", true);
		recipient.requestDeletion(NOW);
		assertThat(policy.resolve(recipient, recording, answer)).isNull();
	}

	private User recipient(Role role) {
		return new User("usr_recipient", "예시", role, "test-device", NOW);
	}
}
