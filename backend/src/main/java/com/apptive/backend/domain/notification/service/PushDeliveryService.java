package com.apptive.backend.domain.notification.service;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.apptive.backend.common.config.TimeConfig;
import com.apptive.backend.common.exception.FailureLogger;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository;

import lombok.RequiredArgsConstructor;
@Service
@RequiredArgsConstructor
public class PushDeliveryService {
	private final PushOutboxRepository outbox;
	private final PushEligibilityService eligibility;
	private final PushGateway gateway;
	private final PushProperties properties;
	private final Clock clock;
	public void deliver(String id) {
		if (!properties.enabled())
			return;
		var now = OffsetDateTime.now(clock);
		String claim = UUID.randomUUID().toString();
		if (!outbox.claim(id, claim, now))
			return;
		var delivery = outbox.delivery(id, claim);
		if (delivery == null) {
			outbox.finish(id, claim, "SKIPPED", now);
			return;
		}
		PushKind kind = eligibility.resolve(delivery);
		if (kind == null) {
			outbox.finish(id, claim, "SKIPPED", now);
			return;
		}
		// 작업 도중 자정이 지나더라도 이벤트 날짜의 만료를 다음 날로 연장하지 않는다.
		long ttl = Duration
		    .between(clock.instant(), delivery.date.plusDays(1).atStartOfDay(TimeConfig.SERVICE_ZONE_ID).toInstant())
		    .toMillis();
		if (ttl <= 0) {
			outbox.finish(id, claim, "SKIPPED", OffsetDateTime.now(clock));
			return;
		}
		PushGateway.Result result;
		RuntimeException unexpectedFailure = null;
		try {
			result = gateway.send(delivery.token, kind, delivery.eventId, ttl);
		} catch (RuntimeException exception) {
			unexpectedFailure = exception;
			result = PushGateway.Result.RETRY;
		}
		if (result == PushGateway.Result.UNREGISTERED) {
			outbox.removeInvalidToken(delivery);
			return;
		}
		String status = switch (result) {
			case SENT -> "SENT";
			case RETRY -> delivery.attempts < 5 ? "PENDING" : "FAILED";
			default -> "FAILED";
		};
		if (unexpectedFailure != null)
			FailureLogger.error("PUSH_NOTIFICATION", "PUSH_DELIVERY_FAILED", unexpectedFailure);
		else if ("FAILED".equals(status))
			FailureLogger.error("PUSH_NOTIFICATION", "PUSH_DELIVERY_EXHAUSTED",
			    new IllegalStateException("Push delivery rejected or retry limit reached"));
		outbox.finish(id, claim, status,
		    OffsetDateTime.now(clock).plusSeconds(30L << Math.min(delivery.attempts - 1, 3)));
	}
}
