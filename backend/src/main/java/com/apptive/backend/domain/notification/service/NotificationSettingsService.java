package com.apptive.backend.domain.notification.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.common.exception.AuthenticationFailureException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.notification.dto.NotificationSettingsRequest;
import com.apptive.backend.domain.notification.dto.NotificationSettingsResponse;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class NotificationSettingsService {

	private final UserRepository userRepository;

	@Transactional(readOnly = true)
	public NotificationSettingsResponse getSettings(AuthenticatedUser authenticatedUser) {
		User user = userRepository.findById(authenticatedUser.userId()).filter(User::isActive)
		    .orElseThrow(() -> new AuthenticationFailureException(ErrorCode.UNAUTHORIZED));
		return NotificationSettingsResponse.from(user);
	}

	@Transactional
	public NotificationSettingsResponse updateSettings(AuthenticatedUser authenticatedUser,
	    NotificationSettingsRequest request) {
		User user = userRepository.findByIdForUpdate(authenticatedUser.userId()).filter(User::isActive)
		    .orElseThrow(() -> new AuthenticationFailureException(ErrorCode.UNAUTHORIZED));
		user.updateNotificationSettings(request.questionReminderEnabled(), request.questionReminderTime(),
		    request.partnerAnswerEnabled());
		return NotificationSettingsResponse.from(user);
	}
}
