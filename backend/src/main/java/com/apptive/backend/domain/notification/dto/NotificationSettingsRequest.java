package com.apptive.backend.domain.notification.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record NotificationSettingsRequest(@NotNull Boolean questionReminderEnabled,
    @NotNull @Pattern(regexp = "(?:[01][0-9]|2[0-3]):[0-5]0") String questionReminderTime,
    @NotNull Boolean partnerAnswerEnabled) {
}
