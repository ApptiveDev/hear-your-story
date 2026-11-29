package com.apptive.backend.domain.auth.service;
public record KakaoIdentity(String subject, String nonce) {
	@Override
	public String toString() {
		return "KakaoIdentity[REDACTED]";
	}
}
