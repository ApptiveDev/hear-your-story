package com.apptive.backend.domain.notification.service;

import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.domain.user.entity.Role;

class PushTokenRegistrationFacadeTest {

	@Test
	void retriesAfterConcurrentInsert() {
		PushTokenService tokenService = mock(PushTokenService.class);
		PushTokenRegistrationFacade facade = new PushTokenRegistrationFacade(tokenService);
		AuthenticatedUser user = new AuthenticatedUser("usr_test", Role.PARENT);
		doThrow(new DuplicateKeyException("token already registered")).doNothing().when(tokenService)
		    .registerToken(user, "test-fcm-token");

		facade.registerToken(user, "test-fcm-token");

		verify(tokenService, times(2)).registerToken(user, "test-fcm-token");
	}
}
