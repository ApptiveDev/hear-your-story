package com.apptive.backend.common.exception;

/** 업무 상태·역할·소유권·리소스 조건에 따라 요청을 거절한다. 인증과 입력 검증, 기술 장애는 별도 예외로 처리한다. */
public final class BusinessException extends RuntimeException {

	private final ErrorCode errorCode;

	public BusinessException(ErrorCode errorCode) {
		super(errorCode.message());
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}
}
