package com.apptive.backend.domain.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.common.config.TimeConfig;
import com.apptive.backend.common.exception.BusinessException;
import com.apptive.backend.common.exception.ErrorCode;
import com.apptive.backend.domain.assignment.repository.AssignmentRepository;
import com.apptive.backend.domain.assignment.service.TodayService;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository;
import com.apptive.backend.domain.pair.entity.FamilyPair;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.question.entity.Question;
import com.apptive.backend.domain.question.repository.QuestionRepository;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

@SpringBootTest(properties = {"app.push.enabled=true", "app.push.initial-delay=1h",
        "app.questions.sequence-enabled=true"})
@ActiveProfiles("test")
@Transactional
class PushSequentialQuestionIntegrationTest {
	@Autowired
	UserRepository users;
	@Autowired
	FamilyPairRepository pairs;
	@Autowired
	QuestionRepository questions;
	@Autowired
	AssignmentRepository assignments;
	@Autowired
	PushNotificationPlanner planner;
	@Autowired
	PushDeliveryService delivery;
	@Autowired
	PushOutboxRepository outbox;
	@Autowired
	PushTokenService tokens;
	@Autowired
	PushNotificationScheduler scheduler;
	@Autowired
	TodayService today;
	@Autowired
	JdbcTemplate jdbc;
	@MockitoBean
	PushGateway gateway;
	@MockitoBean
	Clock clock;
	private final AtomicReference<Instant> instant = new AtomicReference<>();
	private User parent;
	private FamilyPair pair;
	private Question firstQuestion;

	@BeforeEach
	void setup() {
		instant.set(Instant.parse("2026-12-29T11:00:00Z"));
		when(clock.instant()).thenAnswer(i -> instant.get());
		when(clock.getZone()).thenReturn(TimeConfig.SERVICE_ZONE_ID);
		when(clock.withZone(any())).thenAnswer(i -> Clock.fixed(instant.get(), i.getArgument(0)));
		when(gateway.send(anyString(), any(), anyString(), anyLong())).thenReturn(PushGateway.Result.SENT);
		var now = OffsetDateTime.now(clock);
		parent = users.save(new User("usr_push_seq_parent", "부모", Role.PARENT, "seq-parent", now));
		var child = users.save(new User("usr_push_seq_child", "자녀", Role.CHILD, "seq-child", now));
		pair = pairs.saveAndFlush(new FamilyPair("pair_push_seq", parent, child, now));
		firstQuestion = questions.saveAndFlush(Question.sequential("qst_push_seq_1", 1, "부모 질문", "자녀 질문", "FAMILY"));
		tokens.registerToken(auth(), "test-sequential-token");
	}

	@Test
	void availableSequentialQuestionAllowsReminderWithoutCreatingAssignment() {
		planner.reminder(parent.getId());
		sendDue();
		verify(gateway).send(eq("test-sequential-token"), eq(PushKind.QUESTION_REMINDER), anyString(), anyLong());
		assertThat(assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), planner.today())).isEmpty();
		assertThat(today.getToday(auth()).assignment().question().id()).isEqualTo(firstQuestion.getId());
	}

	@Test
	void inactiveSequentialQuestionDoesNotFallBackToAvailableCalendarQuestion() {
		firstQuestion.updateFromSeed(null, "부모 질문", "FAMILY", null, false);
		questions.saveAndFlush(new Question("qst_push_seq_calendar", planner.today(), "날짜별 질문", "DAILY", null, true));
		planner.reminder(parent.getId());
		assertNoReminderOrTodayQuestion();
	}

	@Test
	void exhaustedSequenceDoesNotFallBackOrRepeatEarlierQuestion() {
		instant.set(instant.get().plusSeconds(86400));
		questions.saveAndFlush(new Question("qst_push_seq_calendar", planner.today(), "날짜별 질문", "DAILY", null, true));
		planner.reminder(parent.getId());
		assertNoReminderOrTodayQuestion();
	}

	@Test
	void availabilityIsRecheckedForQueuedReminderBeforeSending() {
		planner.reminder(parent.getId());
		firstQuestion.updateFromSeed(null, "부모 질문", "FAMILY", null, false);
		questions.flush();
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(jdbc.queryForObject("select status from push_deliveries", String.class)).isEqualTo("SKIPPED");
	}

	@Test
	void existingAssignmentIsPreservedWhenCatalogQuestionBecomesInactive() {
		String assignmentId = today.getToday(auth()).assignment().id();
		firstQuestion.updateFromSeed(null, "부모 질문", "FAMILY", null, false);
		questions.flush();
		planner.reminder(parent.getId());
		sendDue();
		verify(gateway).send(eq("test-sequential-token"), eq(PushKind.QUESTION_REMINDER), anyString(), anyLong());
		assertThat(today.getToday(auth()).assignment().id()).isEqualTo(assignmentId);
	}

	@Test
	void unavailableFirstBatchDoesNotStarveLaterEligibleUser() {
		var now = OffsetDateTime.now(clock);
		for (int i = 0; i < 200; i++) {
			var otherParent = users.save(new User("usr_000_parent_" + i, "부모", Role.PARENT, "parent-" + i, now));
			var otherChild = users.save(new User("usr_000_child_" + i, "자녀", Role.CHILD, "child-" + i, now));
			pairs.save(new FamilyPair("pair_000_exhausted_" + i, otherParent, otherChild, now.minusDays(100)));
			tokens.registerToken(new AuthenticatedUser(otherParent.getId(), Role.PARENT), "test-exhausted-token-" + i);
		}
		scheduler.tick();
		verifyNoInteractions(gateway);
		scheduler.tick();
		verify(gateway).send(eq("test-sequential-token"), eq(PushKind.QUESTION_REMINDER), anyString(), anyLong());
	}

	private void assertNoReminderOrTodayQuestion() {
		assertThat(
		    jdbc.queryForObject("select count(*) from push_events where user_id = ?", Integer.class, parent.getId()))
		    .isZero();
		sendDue();
		verifyNoInteractions(gateway);
		assertThatThrownBy(() -> today.getToday(auth())).isInstanceOfSatisfying(BusinessException.class,
		    exception -> assertThat(exception.getErrorCode()).isEqualTo(ErrorCode.TODAY_ASSIGNMENT_NOT_FOUND));
	}

	private void sendDue() {
		for (String id : outbox.due(OffsetDateTime.now(clock)))
			delivery.deliver(id);
	}

	private AuthenticatedUser auth() {
		return new AuthenticatedUser(parent.getId(), parent.getRole());
	}
}
