package com.apptive.backend.domain.notification.service;
public interface PushGateway extends AutoCloseable {
	enum Result {
		SENT, UNREGISTERED, RETRY, FAILED
	}
	Result send(String token, PushKind kind, String eventId, long ttlMillis);
	@Override
	default void close() {
	}
}
