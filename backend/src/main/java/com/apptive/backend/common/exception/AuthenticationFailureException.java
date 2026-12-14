package com.apptive.backend.common.exception;

/** 사용자 신원이나 토큰을 확인할 수 없을 때 사용한다. 외부 서비스의 인증 장애에는 사용하지 않는다. */
public final class AuthenticationFailureException extends RuntimeException {

	private final ErrorCode errorCode;

	public AuthenticationFailureException(ErrorCode errorCode) {
		super(errorCode.message());
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}
}
