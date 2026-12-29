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
	private final PushNotificationPlanner planner;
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
		PushGateway.Result result;
		try {
			long ttl = Duration.between(clock.instant(),
			    planner.today().plusDays(1).atStartOfDay(TimeConfig.SERVICE_ZONE_ID).toInstant()).toMillis();
			result = gateway.send(delivery.token, kind, delivery.eventId, Math.max(0, ttl));
		} catch (RuntimeException exception) {
			FailureLogger.error("PUSH_NOTIFICATION", "PUSH_DELIVERY_FAILED", exception);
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
		if ("FAILED".equals(status))
			FailureLogger.error("PUSH_NOTIFICATION", "PUSH_DELIVERY_EXHAUSTED",
			    new IllegalStateException("Push delivery rejected or retry limit reached"));
		outbox.finish(id, claim, status,
		    OffsetDateTime.now(clock).plusSeconds(30L << Math.min(delivery.attempts - 1, 3)));
	}
}
