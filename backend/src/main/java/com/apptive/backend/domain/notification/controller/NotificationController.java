package com.apptive.backend.domain.notification.controller;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.domain.notification.dto.NotificationSettingsRequest;
import com.apptive.backend.domain.notification.dto.NotificationSettingsResponse;
import com.apptive.backend.domain.notification.dto.PushTokenRequest;
import com.apptive.backend.domain.notification.service.NotificationSettingsService;
import com.apptive.backend.domain.notification.service.PushTokenRegistrationFacade;
import com.apptive.backend.domain.notification.service.PushTokenService;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@RestController
@RequestMapping("/api/v1/users/me")
public class NotificationController {

	private final NotificationSettingsService notificationSettingsService;
	private final PushTokenRegistrationFacade pushTokenRegistrationFacade;
	private final PushTokenService pushTokenService;

	@GetMapping("/notification-settings")
	public ResponseEntity<NotificationSettingsResponse> getSettings(
	    @AuthenticationPrincipal AuthenticatedUser authenticatedUser) {
		return ResponseEntity.ok(notificationSettingsService.getSettings(authenticatedUser));
	}

	@PutMapping("/notification-settings")
	public ResponseEntity<NotificationSettingsResponse> updateSettings(
	    @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
	    @Valid @RequestBody NotificationSettingsRequest request) {
		return ResponseEntity.ok(notificationSettingsService.updateSettings(authenticatedUser, request));
	}

	@PutMapping("/push-token")
	public ResponseEntity<Void> registerToken(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
	    @Valid @RequestBody PushTokenRequest request) {
		pushTokenRegistrationFacade.registerToken(authenticatedUser, request.token());
		return ResponseEntity.noContent().build();
	}

	@DeleteMapping("/push-token")
	public ResponseEntity<Void> removeToken(@AuthenticationPrincipal AuthenticatedUser authenticatedUser,
	    @Valid @RequestBody PushTokenRequest request) {
		pushTokenService.removeToken(authenticatedUser, request.token());
		return ResponseEntity.noContent().build();
	}
}
