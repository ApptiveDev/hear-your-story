package com.apptive.backend.domain.notification.service;

import org.springframework.stereotype.Component;

import com.apptive.backend.domain.answer.entity.ChildAnswer;
import com.apptive.backend.domain.recording.entity.Recording;
import com.apptive.backend.domain.user.entity.Role;
import com.apptive.backend.domain.user.entity.User;

/** 두 답변의 제출·삭제 상태를 조합하는 규칙. 조회와 트랜잭션은 호출 서비스가 담당한다. */
@Component
public class PartnerAnswerNotificationPolicy {

	public PushKind resolve(User recipient, Recording recording, ChildAnswer answer) {
		if (!recipient.canReceivePartnerAnswerNotification())
			return null;
		if ((recording != null && recording.isDeleted()) || (answer != null && answer.isDeleted()))
			return null;
		boolean partnerSubmitted = recipient.getRole() == Role.PARENT ? answer != null : recording != null;
		if (!partnerSubmitted)
			return null;
		return recording != null && answer != null ? PushKind.STORY_REVEALED : PushKind.PARTNER_ANSWERED;
	}
}
