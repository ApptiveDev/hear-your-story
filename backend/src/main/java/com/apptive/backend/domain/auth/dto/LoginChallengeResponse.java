package com.apptive.backend.domain.auth.dto;
import java.time.OffsetDateTime;
public record LoginChallengeResponse(String challengeId, String nonce, OffsetDateTime expiresAt) {
	@Override
	public String toString() {
		return "LoginChallengeResponse[REDACTED]";
	}
}
