package com.apptive.backend.domain.auth.service;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.exception.AuthenticationFailureException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.common.id.IdGenerator;
import com.apptive.backend.domain.auth.dto.LoginChallengeResponse;
import com.apptive.backend.domain.auth.entity.LoginChallenge;
import com.apptive.backend.domain.auth.repository.LoginChallengeRepository;

import lombok.RequiredArgsConstructor;
@Service
@RequiredArgsConstructor
public class LoginChallengeService {
	private final LoginChallengeRepository repository;
	private final IdGenerator idGenerator;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();
	@Transactional
	public LoginChallengeResponse issue() {
		byte[] bytes = new byte[32];
		random.nextBytes(bytes);
		String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
		String id = idGenerator.generate("lch");
		OffsetDateTime expires = OffsetDateTime.now(clock).plusMinutes(5);
		repository.save(new LoginChallenge(id, hash(nonce), expires));
		return new LoginChallengeResponse(id, nonce, expires);
	}
	@Transactional
	public void consume(String challengeId, String verifiedNonce) {
		if (verifiedNonce == null || verifiedNonce.length() != 43
		    || repository.consume(challengeId, hash(verifiedNonce), OffsetDateTime.now(clock)) != 1) {
			throw new AuthenticationFailureException(ErrorCode.KAKAO_ID_TOKEN_INVALID);
		}
	}
	@Scheduled(fixedDelayString = "60000", initialDelayString = "60000")
	@Transactional
	public void cleanExpired() {
		repository.deleteExpired(OffsetDateTime.now(clock));
	}
	private static String hash(String nonce) {
		try {
			return HexFormat.of()
			    .formatHex(MessageDigest.getInstance("SHA-256").digest(nonce.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException exception) {
			throw new IllegalStateException("SHA-256 unavailable", exception);
		}
	}
}
