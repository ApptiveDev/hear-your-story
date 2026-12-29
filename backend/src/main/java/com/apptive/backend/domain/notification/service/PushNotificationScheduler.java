package com.apptive.backend.domain.notification.service;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.apptive.backend.common.exception.FailureLogger;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository;

import lombok.RequiredArgsConstructor;
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.push.enabled", havingValue = "true")
public class PushNotificationScheduler {
	private final PushOutboxRepository outbox;
	private final PushNotificationPlanner planner;
	private final PushDeliveryService delivery;
	private final Clock clock;
	private LocalDate candidateDate;
	private String afterUserId = "";
	@Scheduled(scheduler = "pushTaskScheduler", initialDelayString = "${app.push.initial-delay:10s}", fixedDelayString = "${app.push.fixed-delay:30s}")
	public void tick() {
		try {
			LocalDate today = planner.today();
			if (!today.equals(candidateDate)) {
				candidateDate = today;
				afterUserId = "";
			}
			var candidates = outbox.reminderCandidates(today, planner.time(), afterUserId);
			if (candidates.isEmpty() && !afterUserId.isEmpty()) {
				afterUserId = "";
				candidates = outbox.reminderCandidates(today, planner.time(), afterUserId);
			}
			for (String userId : candidates) {
				// 질문이 없는 사용자는 다음 순회에서 재확인하고 뒤쪽 후보도 계속 처리한다.
				afterUserId = userId;
				try {
					planner.reminder(userId);
				} catch (RuntimeException exception) {
					FailureLogger.error("PUSH_NOTIFICATION", "PUSH_PLAN_FAILED", exception);
				}
			}
			outbox.recoverExpired(OffsetDateTime.now(clock));
			for (String id : outbox.due(OffsetDateTime.now(clock))) {
				try {
					delivery.deliver(id);
				} catch (RuntimeException exception) {
					FailureLogger.error("PUSH_NOTIFICATION", "PUSH_DELIVERY_FAILED", exception);
				}
			}
			outbox.purge(planner.today().minusDays(7));
		} catch (RuntimeException exception) {
			FailureLogger.error("PUSH_NOTIFICATION", "PUSH_SCHEDULER_FAILED", exception);
		}
	}
}
