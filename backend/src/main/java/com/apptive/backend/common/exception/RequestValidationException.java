package com.apptive.backend.common.exception;

/** 서비스의 직접 호출을 포함해 요청값·파일 형식을 검증할 때 사용한다. */
public final class RequestValidationException extends RuntimeException {

	private final ErrorCode errorCode;

	public RequestValidationException(ErrorCode errorCode) {
		super(errorCode.message());
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}
}
