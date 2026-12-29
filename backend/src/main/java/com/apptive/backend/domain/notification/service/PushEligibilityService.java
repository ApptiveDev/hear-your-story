package com.apptive.backend.domain.notification.service;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.apptive.backend.domain.answer.repository.ChildAnswerRepository;
import com.apptive.backend.domain.assignment.repository.AssignmentRepository;
import com.apptive.backend.domain.notification.repository.PushOutboxRepository.Delivery;
import com.apptive.backend.domain.pair.repository.FamilyPairRepository;
import com.apptive.backend.domain.recording.repository.RecordingRepository;
import com.apptive.backend.domain.user.entity.Role;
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
	@Transactional(readOnly = true)
	public PushKind resolve(Delivery delivery) {
		if (!delivery.date.equals(planner.today()))
			return null;
		var user = users.findById(delivery.userId).orElse(null);
		var pair = pairs.findById(delivery.pairId).orElse(null);
		if (user == null || !user.isActive() || pair == null || !pair.isActive() || !pair.getParent().isActive()
		    || !pair.getChild().isActive())
			return null;
		if (!pair.hasParent(user.getId()) && !pair.hasChild(user.getId()))
			return null;
		if (delivery.kind == PushKind.QUESTION_REMINDER) {
			if (!user.isQuestionReminderEnabled() || user.getQuestionReminderTime().compareTo(planner.time()) > 0)
				return null;
			var assignment = assignments.findByFamilyPair_IdAndAssignedDate(pair.getId(), delivery.date).orElse(null);
			return assignment != null && planner.submitted(assignment.getId(), user.getRole())
			    ? null
			    : PushKind.QUESTION_REMINDER;
		}
		if (!user.isPartnerAnswerEnabled())
			return null;
		var recording = recordings.findByAssignment_Id(delivery.assignmentId).orElse(null);
		var answer = answers.findByAssignment_Id(delivery.assignmentId).orElse(null);
		if ((recording != null && recording.isDeleted()) || (answer != null && answer.isDeleted()))
			return null;
		if ((user.getRole() == Role.PARENT && answer == null) || (user.getRole() == Role.CHILD && recording == null))
			return null;
		return recording != null && answer != null ? PushKind.STORY_REVEALED : PushKind.PARTNER_ANSWERED;
	}
}
