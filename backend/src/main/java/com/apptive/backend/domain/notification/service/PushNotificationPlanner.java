package com.apptive.backend.domain.notification.service;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.common.config.TimeConfig;
import com.apptive.backend.domain.answer.repository.ChildAnswerRepository;
import com.apptive.backend.domain.assignment.entity.Assignment;
import com.apptive.backend.domain.assignment.repository.AssignmentRepository;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.recording.repository.RecordingRepository;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;
import com.apptive.backend.domain.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PushNotificationPlanner {
	private final PushProperties properties;
	private final PushOutboxRepository outbox;
	private final UserRepository users;
	private final FamilyPairRepository pairs;
	private final AssignmentRepository assignments;
	private final RecordingRepository recordings;
	private final ChildAnswerRepository answers;
	private final Clock clock;
	@Transactional(propagation = Propagation.MANDATORY)
	public void firstAnswer(Assignment assignment, Role author) {
		if (!properties.enabled() || !assignment.getAssignedDate().equals(today()))
			return;
		var pair = assignment.getFamilyPair();
		var recipient = author == Role.PARENT ? pair.getChild() : pair.getParent();
		if (!pair.isActive() || !pair.getParent().isActive() || !pair.getChild().isActive()
		    || !recipient.isPartnerAnswerEnabled())
			return;
		var recording = recordings.findByAssignment_Id(assignment.getId()).orElse(null);
		var answer = answers.findByAssignment_Id(assignment.getId()).orElse(null);
		if ((recording != null && recording.isDeleted()) || (answer != null && answer.isDeleted()))
			return;
		PushKind kind = recording != null && answer != null ? PushKind.STORY_REVEALED : PushKind.PARTNER_ANSWERED;
		outbox.enqueue(recipient.getId(), pair.getId(), assignment.getId(), today(), kind,
		    "answer:" + assignment.getId() + ":" + recipient.getId(), OffsetDateTime.now(clock));
	}
	@Transactional
	public void reminder(String userId) {
		if (!properties.enabled())
			return;
		User user = users.findByIdForUpdate(userId).orElse(null);
		if (user == null || !user.isActive() || !user.isQuestionReminderEnabled()
		    || user.getQuestionReminderTime().compareTo(time()) > 0)
			return;
		var pair = pairs.findActiveByMemberIdForUpdate(userId).orElse(null);
		if (pair == null || !pair.getParent().isActive() || !pair.getChild().isActive())
			return;
		var assignment = assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), today()).orElse(null);
		if (assignment != null && submitted(assignment.getId(), user.getRole()))
			return;
		outbox.enqueue(userId, pair.getId(), null, today(), PushKind.QUESTION_REMINDER,
		    "reminder:" + userId + ":" + today(), OffsetDateTime.now(clock));
	}
	public boolean submitted(String assignmentId, Role role) {
		return role == Role.PARENT
		    ? recordings.findByAssignment_Id(assignmentId).isPresent()
		    : answers.findByAssignment_Id(assignmentId).isPresent();
	}
	public LocalDate today() {
		return LocalDate.now(clock.withZone(TimeConfig.SERVICE_ZONE_ID));
	}
	public String time() {
		return LocalTime.now(clock.withZone(TimeConfig.SERVICE_ZONE_ID)).format(DateTimeFormatter.ofPattern("HH:mm"));
	}
}
