package com.apptive.backend.domain.notification.dto;

import com.apptive.backend.domain.user.entity.User;

public record NotificationSettingsResponse(boolean questionReminderEnabled, String questionReminderTime,
    boolean partnerAnswerEnabled) {

	public static NotificationSettingsResponse from(User user) {
		return new NotificationSettingsResponse(user.isQuestionReminderEnabled(), user.getQuestionReminderTime(),
		    user.isPartnerAnswerEnabled());
	}
}
