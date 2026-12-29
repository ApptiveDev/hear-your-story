package com.apptive.backend.domain.notification.service;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import com.apptive.backend.common.auth.AuthenticatedUser;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class PushTokenRegistrationFacade {

	private final PushTokenService pushTokenService;

	public void registerToken(AuthenticatedUser authenticatedUser, String token) {
		try {
			pushTokenService.registerToken(authenticatedUser, token);
		} catch (DuplicateKeyException collision) {
			// 다른 계정이 같은 기기 토큰을 동시에 삽입한 경우 롤백 후 새 트랜잭션에서 소유권을 갱신한다.
			pushTokenService.registerToken(authenticatedUser, token);
		}
	}
}
