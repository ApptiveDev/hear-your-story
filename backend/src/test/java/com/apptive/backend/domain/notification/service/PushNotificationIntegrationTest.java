package com.apptive.backend.domain.notification.service;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.auth.AuthenticatedUser;
import com.apptive.backend.common.config.TimeConfig;
import com.apptive.backend.domain.answer.repository.ChildAnswerRepository;
import com.apptive.backend.domain.answer.service.ChildAnswerService;
import com.apptive.backend.domain.assignment.entity.Assignment;
import com.apptive.backend.domain.assignment.repository.AssignmentRepository;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository;
import com.apptive.backend.domain.pair.entity.FamilyPair;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.question.entity.Question;
import com.apptive.backend.domain.question.repository.QuestionRepository;
import com.apptive.backend.domain.recording.repository.RecordingRepository;
import com.apptive.backend.domain.recording.service.RecordingUploadService;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;
import com.apptive.backend.domain.user.service.AccountDeletionService;

@SpringBootTest(properties = {"app.push.enabled=true", "app.push.initial-delay=1h"})
@ActiveProfiles("test")
@Transactional
class PushNotificationIntegrationTest {
	@Autowired
	UserRepository users;
	@Autowired
	FamilyPairRepository pairs;
	@Autowired
	QuestionRepository questions;
	@Autowired
	AssignmentRepository assignments;
	@Autowired
	RecordingRepository recordings;
	@Autowired
	ChildAnswerRepository answers;
	@Autowired
	ChildAnswerService childAnswers;
	@Autowired
	RecordingUploadService uploads;
	@Autowired
	PushNotificationPlanner planner;
	@Autowired
	PushDeliveryService delivery;
	@Autowired
	PushOutboxRepository outbox;
	@Autowired
	PushTokenService tokens;
	@Autowired
	AccountDeletionService deletion;
	@Autowired
	JdbcTemplate jdbc;
	@MockitoBean
	PushGateway gateway;
	@MockitoBean
	Clock clock;
	@MockitoSpyBean
	PushEligibilityService eligibility;
	AtomicReference<Instant> instant = new AtomicReference<>();
	User parent, child;
	FamilyPair pair;
	Assignment assignment;

	@BeforeEach
	void setup() {
		instant.set(Instant.parse("2026-12-29T11:00:00Z"));
		when(clock.instant()).thenAnswer(i -> instant.get());
		when(clock.getZone()).thenReturn(TimeConfig.SERVICE_ZONE_ID);
		when(clock.withZone(any())).thenAnswer(i -> Clock.fixed(instant.get(), i.getArgument(0)));
		when(gateway.send(anyString(), any(), anyString(), anyLong())).thenReturn(PushGateway.Result.SENT);
		var now = OffsetDateTime.now(clock);
		parent = users.save(new User("usr_push_flow_parent", "부모", Role.PARENT, "push-parent", now));
		child = users.save(new User("usr_push_flow_child", "자녀", Role.CHILD, "push-child", now));
		pair = pairs.save(new FamilyPair("pair_push_flow", parent, child, now));
		var question = questions.save(new Question("qst_push_flow", null, "예시 질문", "DAILY", null, true));
		assignment = assignments.saveAndFlush(new Assignment("asg_push_flow", pair, question, planner.today(), now));
		tokens.registerToken(auth(parent), "test-parent-token");
		tokens.registerToken(auth(child), "test-child-token");
	}
	@Test
	void reminderIsOncePerDayAcrossDevicesAndRestarts() {
		tokens.registerToken(auth(parent), "test-parent-second-device");
		planner.reminder(parent.getId());
		planner.reminder(parent.getId());
		assertThat(count("push_events")).isEqualTo(1);
		assertThat(count("push_deliveries")).isEqualTo(2);
		sendDue();
		sendDue();
		verify(gateway, times(2)).send(anyString(), eq(PushKind.QUESTION_REMINDER), anyString(), eq(14400000L));
		assertThat(outbox.reminderCandidates(planner.today(), planner.time())).doesNotContain(parent.getId());
	}
	@Test
	void usesSeoulTimeAndDoesNotSendBeforeConfiguredTime() {
		instant.set(Instant.parse("2026-12-29T10:59:00Z"));
		assertThat(outbox.reminderCandidates(planner.today(), planner.time())).isEmpty();
		planner.reminder(parent.getId());
		assertThat(count("push_events")).isZero();
		instant.set(Instant.parse("2026-12-29T11:01:00Z"));
		assertThat(outbox.reminderCandidates(planner.today(), planner.time())).contains(parent.getId(), child.getId());
		planner.reminder(parent.getId());
		sendDue();
		verify(gateway).send(anyString(), eq(PushKind.QUESTION_REMINDER), anyString(), anyLong());
	}
	@Test
	void canRemindWithoutOpeningAppOrCreatingTodaysAssignment() {
		assignments.delete(assignment);
		assignments.flush();
		assignment.getQuestion().updateFromSeed(planner.today(), "예시 질문", "DAILY", null, true);
		questions.flush();
		planner.reminder(parent.getId());
		sendDue();
		verify(gateway).send(eq("test-parent-token"), eq(PushKind.QUESTION_REMINDER), anyString(), anyLong());
		assertThat(assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), planner.today())).isEmpty();
	}
	@Test
	void missingCalendarQuestionDoesNotCreateReminder() {
		assignments.delete(assignment);
		assignments.flush();
		planner.reminder(parent.getId());
		assertThat(count("push_events")).isZero();
		sendDue();
		verifyNoInteractions(gateway);
	}
	@Test
	void inactiveCalendarQuestionDoesNotCreateReminder() {
		assignments.delete(assignment);
		assignments.flush();
		assignment.getQuestion().updateFromSeed(planner.today(), "예시 질문", "DAILY", null, false);
		questions.flush();
		planner.reminder(parent.getId());
		assertThat(count("push_events")).isZero();
	}
	@Test
	void queuedReminderIsSkippedIfUnassignedQuestionBecomesUnavailable() {
		assignments.delete(assignment);
		assignments.flush();
		assignment.getQuestion().updateFromSeed(planner.today(), "예시 질문", "DAILY", null, true);
		questions.flush();
		planner.reminder(parent.getId());
		assertThat(count("push_events")).isEqualTo(1);
		assignment.getQuestion().updateFromSeed(planner.today(), "예시 질문", "DAILY", null, false);
		questions.flush();
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(status()).isEqualTo("SKIPPED");
	}
	@Test
	void firstChildSubmissionQueuesOnceButEditingDoesNot() {
		childAnswers.put(assignment.getId(), "첫 답변", auth(child));
		childAnswers.put(assignment.getId(), "수정한 답변", auth(child));
		assertThat(count("push_events")).isEqualTo(1);
		sendDue();
		verify(gateway).send(eq("test-parent-token"), eq(PushKind.PARTNER_ANSWERED), anyString(), anyLong());
	}
	@Test
	void recordingIdempotencyAndRerecordingDoNotNotifyAgain() {
		upload("first");
		upload("first");
		upload("replacement");
		assertThat(count("push_events")).isEqualTo(1);
		sendDue();
		verify(gateway).send(eq("test-child-token"), eq(PushKind.PARTNER_ANSWERED), anyString(), anyLong());
	}
	@Test
	void bothSubmittedShowsRevealedInsteadOfAnOutdatedPromptToAnswer() {
		childAnswers.put(assignment.getId(), "자녀 답변", auth(child));
		upload("parent");
		sendDue();
		verify(gateway).send(eq("test-parent-token"), eq(PushKind.STORY_REVEALED), anyString(), anyLong());
		verify(gateway).send(eq("test-child-token"), eq(PushKind.STORY_REVEALED), anyString(), anyLong());
		assertThat(outbox.reminderCandidates(planner.today(), planner.time())).isEmpty();
	}
	@Test
	void deletionBeforeSecondSubmissionSuppressesBothPartnerNotifications() {
		childAnswers.put(assignment.getId(), "자녀 답변", auth(child));
		answers.findByAssignment_Id(assignment.getId()).orElseThrow().deletePersonalData(OffsetDateTime.now(clock));
		answers.flush();
		upload("after-deletion");
		assertThat(count("push_events")).isEqualTo(1);
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(status()).isEqualTo("SKIPPED");
	}
	@Test
	void alreadySubmittedUsersAreExcludedIncludingDeletedAnswers() {
		childAnswers.put(assignment.getId(), "답변", auth(child));
		var answer = answers.findByAssignment_Id(assignment.getId()).orElseThrow();
		answer.deletePersonalData(OffsetDateTime.now(clock));
		answers.flush();
		assertThat(outbox.reminderCandidates(planner.today(), planner.time())).contains(parent.getId())
		    .doesNotContain(child.getId());
		planner.reminder(child.getId());
		assertThat(
		    jdbc.queryForObject("select count(*) from push_events where kind = 'QUESTION_REMINDER'", Integer.class))
		    .isZero();
	}
	@Test
	void settingsAndInactivePairAreRecheckedImmediatelyBeforeSending() {
		planner.reminder(parent.getId());
		parent.updateNotificationSettings(false, "20:00", false);
		users.flush();
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(status()).isEqualTo("SKIPPED");
	}
	@Test
	void disconnectedPairsNeverReceiveQueuedAnswerNotifications() {
		childAnswers.put(assignment.getId(), "답변", auth(child));
		pair.deactivate(OffsetDateTime.now(clock));
		pairs.flush();
		sendDue();
		verifyNoInteractions(gateway);
	}
	@Test
	void logoutDeletesPendingDeviceDelivery() {
		planner.reminder(parent.getId());
		tokens.removeToken(auth(parent), "test-parent-token");
		assertThat(count("push_deliveries")).isZero();
		sendDue();
		verifyNoInteractions(gateway);
	}
	@Test
	void repeatedRegistrationPreservesPendingDeliveryButAccountSwitchDoesNot() {
		planner.reminder(parent.getId());
		instant.set(instant.get().plusSeconds(1));
		tokens.registerToken(auth(parent), "test-parent-token");
		sendDue();
		verify(gateway).send(eq("test-parent-token"), eq(PushKind.QUESTION_REMINDER), anyString(), anyLong());
	}
	@Test
	void tokenMovedToAnotherAccountAndBackCannotReviveOldDelivery() {
		planner.reminder(parent.getId());
		instant.set(instant.get().plusSeconds(1));
		tokens.registerToken(auth(child), "test-parent-token");
		instant.set(instant.get().plusSeconds(1));
		tokens.registerToken(auth(parent), "test-parent-token");
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(status()).isEqualTo("SKIPPED");
	}
	@Test
	void unregisteredRemovesOnlyInvalidDeviceToken() {
		planner.reminder(parent.getId());
		when(gateway.send(anyString(), any(), anyString(), anyLong())).thenReturn(PushGateway.Result.UNREGISTERED);
		sendDue();
		assertThat(outbox.devices(parent.getId())).isEmpty();
		assertThat(outbox.devices(child.getId())).hasSize(1);
	}
	@Test
	void transientFailuresRetryUpToFiveTimesWithoutRemovingValidToken() {
		planner.reminder(parent.getId());
		when(gateway.send(anyString(), any(), anyString(), anyLong())).thenReturn(PushGateway.Result.RETRY);
		for (int attempt = 1; attempt <= 5; attempt++) {
			sendDue();
			instant.set(instant.get().plusSeconds(300));
		}
		sendDue();
		verify(gateway, times(5)).send(anyString(), any(), anyString(), anyLong());
		assertThat(status()).isEqualTo("FAILED");
		assertThat(outbox.devices(parent.getId())).hasSize(1);
	}
	@Test
	void permanentFailureDoesNotRetryOrDeleteToken() {
		planner.reminder(parent.getId());
		when(gateway.send(anyString(), any(), anyString(), anyLong())).thenReturn(PushGateway.Result.FAILED);
		sendDue();
		instant.set(instant.get().plusSeconds(300));
		sendDue();
		verify(gateway).send(anyString(), any(), anyString(), anyLong());
		assertThat(status()).isEqualTo("FAILED");
		assertThat(outbox.devices(parent.getId())).hasSize(1);
	}
	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void unexpectedGatewayFailurePreservesAnswerAndReportsOncePerAttemptWithoutSensitiveMessage(CapturedOutput output) {
		childAnswers.put(assignment.getId(), "보존할 예시 답변", auth(child));
		when(gateway.send(anyString(), any(), anyString(), anyLong()))
		    .thenThrow(new IllegalStateException("private-provider-response test-parent-token"));
		for (int attempt = 0; attempt < 5; attempt++) {
			sendDue();
			instant.set(instant.get().plusSeconds(300));
		}
		assertThat(status()).isEqualTo("FAILED");
		assertThat(answers.findByAssignment_Id(assignment.getId()).orElseThrow().getText()).isEqualTo("보존할 예시 답변");
		assertThat(output.getAll()).doesNotContain("private-provider-response", "test-parent-token");
		assertThat(output.getAll().lines().filter(line -> line.contains("Operation failed:")).count()).isEqualTo(5);
	}
	@Test
	void expiredClaimCanRecoverButOldWorkerCannotAcknowledgeNewClaim() {
		planner.reminder(parent.getId());
		String id = outbox.due(OffsetDateTime.now(clock)).get(0);
		assertThat(outbox.claim(id, "old", OffsetDateTime.now(clock))).isTrue();
		outbox.recoverExpired(OffsetDateTime.now(clock));
		assertThat(outbox.due(OffsetDateTime.now(clock))).isEmpty();
		instant.set(instant.get().plusSeconds(121));
		outbox.recoverExpired(OffsetDateTime.now(clock));
		assertThat(outbox.claim(id, "new", OffsetDateTime.now(clock))).isTrue();
		outbox.finish(id, "old", "SENT", OffsetDateTime.now(clock));
		assertThat(status()).isEqualTo("SENDING");
		outbox.finish(id, "new", "SENT", OffsetDateTime.now(clock));
		assertThat(status()).isEqualTo("SENT");
	}
	@Test
	void neverDeliversYesterdaysPendingMessagesAndPurgesOldMetadata() {
		planner.reminder(parent.getId());
		instant.set(instant.get().plusSeconds(86400));
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(status()).isEqualTo("SKIPPED");
		outbox.purge(planner.today().plusDays(1));
		assertThat(count("push_events")).isZero();
		assertThat(count("push_deliveries")).isZero();
	}
	@Test
	void expiresIfMidnightPassesAfterEligibilityCheck() {
		planner.reminder(parent.getId());
		doAnswer(invocation -> {
			PushKind kind = (PushKind) invocation.callRealMethod();
			instant.set(Instant.parse("2026-12-29T15:00:00Z"));
			return kind;
		}).when(eligibility).resolve(any());
		sendDue();
		verifyNoInteractions(gateway);
		assertThat(status()).isEqualTo("SKIPPED");
	}
	@Test
	void accountDeletionRemovesTokensAndOutboxImmediately() {
		planner.reminder(parent.getId());
		deletion.requestDeletion(auth(parent));
		assertThat(outbox.devices(parent.getId())).isEmpty();
		assertThat(count("push_events")).isZero();
		assertThat(count("push_deliveries")).isZero();
	}
	private void upload(String key) {
		var audio = new MockMultipartFile("audioFile", "answer.m4a", "audio/mp4",
		    new byte[]{0, 0, 0, 16, 'f', 't', 'y', 'p', 'M', '4', 'A', ' '});
		uploads.put(assignment.getId(), audio, key, auth(parent));
	}
	private void sendDue() {
		for (String id : outbox.due(OffsetDateTime.now(clock)))
			delivery.deliver(id);
	}
	private AuthenticatedUser auth(User u) {
		return new AuthenticatedUser(u.getId(), u.getRole());
	}
	private int count(String table) {
		if (!List.of("push_events", "push_deliveries").contains(table))
			throw new IllegalArgumentException();
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}
	private String status() {
		return jdbc.queryForObject("select status from push_deliveries", String.class);
	}
}
