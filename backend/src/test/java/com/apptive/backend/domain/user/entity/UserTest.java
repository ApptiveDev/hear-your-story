package com.apptive.backend.domain.user.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.time.LocalTime;
import java.time.OffsetDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class UserTest {

	private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-22T23:00:00+09:00");

	@Test
	void renamesWithNormalizedName() {
		User user = new User("usr_parent", "기존 이름", Role.PARENT, "device", NOW);

		user.renameTo("  새 이름  ");

		assertThat(user.getName()).isEqualTo("새 이름");
	}

	@Test
	void countsEmojiAsUserPerceivedCharacters() {
		User user = new User("usr_parent", "김영희😊😊😊😊", Role.PARENT, "device", NOW);

		user.renameTo("가👨‍👩‍👧‍👦");

		assertThat(user.getName()).isEqualTo("가👨‍👩‍👧‍👦");
	}

	@Test
	void rejectsInvalidNameAtEntityBoundary() {
		User user = new User("usr_parent", "기존 이름", Role.PARENT, "device", NOW);

		assertThatIllegalArgumentException().isThrownBy(() -> user.renameTo("   "));
		assertThatIllegalArgumentException().isThrownBy(() -> user.renameTo("열한글자이름입니다요오"));
		assertThat(user.getName()).isEqualTo("기존 이름");
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "7:10", "20:05", "24:00", "20:60", "20:00:00"})
	void rejectsInvalidReminderTimeWithoutChangingSettings(String time) {
		User user = new User("usr_parent", "부모", Role.PARENT, "device", NOW);
		assertThatIllegalArgumentException().isThrownBy(() -> user.updateNotificationSettings(false, time, false));
		assertThat(user.isQuestionReminderEnabled()).isTrue();
		assertThat(user.isPartnerAnswerEnabled()).isTrue();
		assertThat(user.getQuestionReminderTime()).isEqualTo("20:00");
	}

	@Test
	void reminderRequiresActiveOptedInUserAndConfiguredTime() {
		User user = new User("usr_parent", "부모", Role.PARENT, "device", NOW);
		assertThat(user.canReceiveQuestionReminderAt(LocalTime.of(19, 59))).isFalse();
		assertThat(user.canReceiveQuestionReminderAt(LocalTime.of(20, 0))).isTrue();
		user.updateNotificationSettings(false, "00:00", true);
		assertThat(user.canReceiveQuestionReminderAt(LocalTime.of(23, 59))).isFalse();
		user.updateNotificationSettings(true, "23:50", true);
		assertThat(user.canReceiveQuestionReminderAt(LocalTime.of(23, 50))).isTrue();
		user.requestDeletion(NOW);
		assertThat(user.canReceiveQuestionReminderAt(LocalTime.of(23, 59))).isFalse();
	}

	@Test
	void partnerAnswerNotificationRequiresActiveOptedInUser() {
		User user = new User("usr_parent", "부모", Role.PARENT, "device", NOW);
		assertThat(user.canReceivePartnerAnswerNotification()).isTrue();
		user.updateNotificationSettings(true, "20:00", false);
		assertThat(user.canReceivePartnerAnswerNotification()).isFalse();
		user.updateNotificationSettings(true, "20:00", true);
		user.requestDeletion(NOW);
		assertThat(user.canReceivePartnerAnswerNotification()).isFalse();
	}
}
