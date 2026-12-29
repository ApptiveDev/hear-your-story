package com.apptive.backend.domain.notification.service;
import java.time.LocalTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.domain.answer.repository.ChildAnswerRepository;
import com.apptive.backend.domain.assignment.repository.AssignmentRepository;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository.Delivery;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.question.QuestionSelector;
import com.apptive.backend.domain.recording.repository.RecordingRepository;
import com.apptive.backend.domain.user.repository.UserRepository;

import lombok.RequiredArgsConstructor;
@Service
@RequiredArgsConstructor
public class PushEligibilityService {
	private final UserRepository users;
	private final FamilyPairRepository pairs;
	private final AssignmentRepository assignments;
	private final RecordingRepository recordings;
	private final ChildAnswerRepository answers;
	private final PushNotificationPlanner planner;
	private final PartnerAnswerNotificationPolicy partnerAnswerPolicy;
	private final QuestionSelector questionSelector;
	@Transactional(readOnly = true)
	public PushKind resolve(Delivery delivery) {
		if (!delivery.date.equals(planner.today()))
			return null;
		var user = users.findById(delivery.userId).orElse(null);
		var pair = pairs.findById(delivery.pairId).orElse(null);
		if (user == null || pair == null || !pair.hasActiveMembers())
			return null;
		if (!pair.hasMember(user.getId()))
			return null;
		if (delivery.kind == PushKind.QUESTION_REMINDER) {
			if (!user.canReceiveQuestionReminderAt(LocalTime.parse(planner.time())))
				return null;
			var assignment = assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), delivery.date).orElse(null);
			if (assignment == null && questionSelector.findAvailable(pair, delivery.date).isEmpty())
				return null;
			return assignment != null && planner.submitted(assignment.getId(), user.getRole())
			    ? null
			    : PushKind.QUESTION_REMINDER;
		}
		var recording = recordings.findByAssignment_Id(delivery.assignmentId).orElse(null);
		var answer = answers.findByAssignment_Id(delivery.assignmentId).orElse(null);
		return partnerAnswerPolicy.resolve(user, recording, answer);
	}
}
