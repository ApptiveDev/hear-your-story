package com.apptive.backend.infra.kakao;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import com.apptive.backend.common.exception.AuthenticationFailureException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.auth.service.KakaoIdTokenVerifier;
import com.apptive.backend.domain.auth.service.KakaoIdentity;

@Component
public class KakaoOidcIdTokenVerifier implements KakaoIdTokenVerifier {

	private final JwtDecoder jwtDecoder;

	public KakaoOidcIdTokenVerifier(@Qualifier("kakaoJwtDecoder") JwtDecoder jwtDecoder) {
		this.jwtDecoder = jwtDecoder;
	}

	@Override
	public KakaoIdentity verify(String idToken) {
		try {
			Jwt jwt = jwtDecoder.decode(idToken);
			Object nonce = jwt.getClaims().get("nonce");
			return new KakaoIdentity(jwt.getSubject(), nonce instanceof String value ? value : null);
		} catch (JwtException | IllegalArgumentException exception) {
			throw new AuthenticationFailureException(ErrorCode.KAKAO_ID_TOKEN_INVALID);
		}
	}
}
