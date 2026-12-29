package com.apptive.backend.domain.notification.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.HexFormat;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.common.exception.AuthenticationFailureException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.notification.repository.PushTokenRepository;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Service
public class PushTokenService {

	private final UserRepository userRepository;
	private final PushTokenRepository pushTokenRepository;
	private final Clock clock;

	@Transactional
	public void registerToken(AuthenticatedUser authenticatedUser, String token) {
		requireActiveUserForUpdate(authenticatedUser);
		String tokenHash = hash(token);
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (pushTokenRepository.updateOwner(tokenHash, authenticatedUser.userId(), now) == 0) {
			pushTokenRepository.insert(tokenHash, token, authenticatedUser.userId(), now);
		}
	}

	@Transactional
	public void removeToken(AuthenticatedUser authenticatedUser, String token) {
		requireActiveUserForUpdate(authenticatedUser);
		pushTokenRepository.deleteOwnedToken(authenticatedUser.userId(), hash(token));
	}

	private void requireActiveUserForUpdate(AuthenticatedUser authenticatedUser) {
		userRepository.findByIdForUpdate(authenticatedUser.userId()).filter(User::isActive)
		    .orElseThrow(() -> new AuthenticationFailureException(ErrorCode.UNAUTHORIZED));
	}

	private String hash(String token) {
		try {
			MessageDigest digest = MessageDigest.getInstance("SHA-256");
			return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256을 사용할 수 없습니다.", exception);
		}
	}
}
