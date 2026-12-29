package com.apptive.backend.domain.notification.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import com.apptive.backend.domain.user.entity.User;

public record NotificationSettingsRequest(@NotNull Boolean questionReminderEnabled,
    @NotNull @Pattern(regexp = User.NOTIFICATION_TIME_PATTERN) String questionReminderTime,
    @NotNull Boolean partnerAnswerEnabled) {
}
